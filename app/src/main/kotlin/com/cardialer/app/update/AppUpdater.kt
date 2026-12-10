package com.cardialer.app.update

import kotlinx.coroutines.delay
import com.cardialer.app.ui.common.withAppLocale
import com.cardialer.app.R
import com.cardialer.app.MainActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.NotificationCompat
import android.app.NotificationManager
import android.app.NotificationChannel
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.cardialer.app.BuildConfig
import com.cardialer.core.data.ApplicationScope
import com.cardialer.core.model.AppVersion
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class ReleaseInfo(
    val version: AppVersion,
    val tag: String,
    val notes: String,
    val apkName: String,
    val apkSize: Long,
    /** Endpoint API dell'asset: funziona anche per i repository privati (con token). */
    val apkApiUrl: String,
)

data class UpdateState(
    val checking: Boolean = false,
    val latest: ReleaseInfo? = null,
    /** 0–1 durante il download, `null` se non si sta scaricando. */
    val progress: Float? = null,
    val installing: Boolean = false,
    val error: UpdateError? = null,
    val lastCheckMillis: Long = 0,
) {
    val current: AppVersion = AppVersion.parse(BuildConfig.VERSION_NAME) ?: AppVersion(listOf(0), "")
    val updateAvailable: Boolean get() = latest != null && latest.version > current
}

enum class UpdateError { NO_REPO, UNAUTHORIZED, NOT_FOUND, NO_APK, NETWORK, INSTALL_FAILED, INSTALL_NOT_ALLOWED }

/**
 * Aggiornamenti dalle release GitHub: legge l'ultima release, scarica l'APK allegato e lo
 * installa con l'installer di Android (chiede conferma all'utente). L'APK nuovo deve essere
 * firmato con la stessa chiave di quello installato.
 */
@Singleton
class AppUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(UpdateState(lastCheckMillis = prefs.getLong(KEY_LAST_CHECK, 0)))
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var job: Job? = null

    val repo: String get() = prefs.getString(KEY_REPO, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.UPDATE_REPO

    /** Token inserito nell'app, altrimenti quello incluso nella build (local.properties). */
    var token: String
        get() = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.UPDATE_TOKEN
        set(value) = prefs.edit().putString(KEY_TOKEN, value.trim()).apply()

    val hasBuildToken: Boolean get() = BuildConfig.UPDATE_TOKEN.isNotBlank()

    var checkOnStart: Boolean
        get() = prefs.getBoolean(KEY_CHECK_ON_START, true)
        set(value) = prefs.edit().putBoolean(KEY_CHECK_ON_START, value).apply()

    /**
     * Con l'app sempre attiva non si passa dall'avvio: si controlla ogni [PERIODIC_MS] e si
     * avvisa con una notifica discreta (una volta per versione).
     */
    fun startPeriodic() {
        scope.launch {
            while (true) {
                checkIfDue()
                delay(PERIODIC_MS)
            }
        }
        scope.launch {
            state.collect { s ->
                val latest = s.latest ?: return@collect
                if (s.updateAvailable && prefs.getString(KEY_NOTIFIED, null) != latest.tag) {
                    prefs.edit().putString(KEY_NOTIFIED, latest.tag).apply()
                    notifyUpdate(latest)
                }
            }
        }
    }

    private fun notifyUpdate(latest: ReleaseInfo) {
        val res = context.withAppLocale()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_UPDATES, res.getString(R.string.update_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            context, 3, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(res.getString(R.string.update_available, latest.version.toString()))
            .setContentText(res.getString(R.string.update_notification_text))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        val compat = NotificationManagerCompat.from(context)
        if (compat.areNotificationsEnabled()) {
            @Suppress("MissingPermission") // permesso verificato da areNotificationsEnabled()
            runCatching { compat.notify(NOTIFICATION_UPDATE, notification) }
        }
    }

    /** Controllo all'avvio, al massimo ogni [MIN_INTERVAL_MS]. */
    fun checkIfDue() {
        if (checkOnStart && System.currentTimeMillis() - _state.value.lastCheckMillis > MIN_INTERVAL_MS) check()
    }

    fun check() {
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.IO) {
            _state.update { it.copy(checking = true, error = null) }
            val result = runCatching { fetchLatest() }
            val now = System.currentTimeMillis()
            prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
            _state.update {
                it.copy(
                    checking = false,
                    lastCheckMillis = now,
                    latest = result.getOrNull() ?: it.latest,
                    error = result.exceptionOrNull()?.let(::errorOf),
                )
            }
        }
    }

    fun downloadAndInstall() {
        val release = _state.value.latest ?: return
        if (job?.isActive == true) return
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.update { it.copy(error = UpdateError.INSTALL_NOT_ALLOWED) }
            return
        }
        job = scope.launch(Dispatchers.IO) {
            _state.update { it.copy(progress = 0f, error = null) }
            try {
                val file = download(release)
                _state.update { it.copy(progress = null, installing = true) }
                install(file)
            } catch (e: Exception) {
                _state.update { it.copy(progress = null, installing = false, error = errorOf(e)) }
            }
        }
    }

    /** Installa un APK già presente (usato dagli strumenti di test della build debug). */
    fun installLocal(file: File) {
        scope.launch(Dispatchers.IO) {
            _state.update { it.copy(installing = true, error = null) }
            runCatching { install(file) }.onFailure { _state.update { it.copy(installing = false, error = UpdateError.INSTALL_FAILED) } }
        }
    }

    /** Esito dell'installer di Android (vedi [UpdateInstallReceiver]). */
    fun onInstallResult(success: Boolean) {
        _state.update { it.copy(installing = false, error = if (success) null else UpdateError.INSTALL_FAILED) }
    }

    private class HttpError(val code: Int) : IOException("HTTP $code")
    private class NoRepo : IOException("no repo")
    private class NoApk : IOException("no apk")

    private fun errorOf(e: Throwable): UpdateError = when (e) {
        is NoRepo -> UpdateError.NO_REPO
        is NoApk -> UpdateError.NO_APK
        is HttpError -> when (e.code) {
            401, 403 -> UpdateError.UNAUTHORIZED
            404 -> if (token.isBlank()) UpdateError.UNAUTHORIZED else UpdateError.NOT_FOUND
            else -> UpdateError.NETWORK
        }
        else -> UpdateError.NETWORK
    }

    private fun open(url: String, accept: String, auth: Boolean): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", "CarDialer-updater")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            if (auth && token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
        }

    private fun fetchLatest(): ReleaseInfo {
        if (!repo.matches(Regex("[\\w.-]+/[\\w.-]+"))) throw NoRepo()
        val conn = open("https://api.github.com/repos/$repo/releases/latest", "application/vnd.github+json", auth = true)
        try {
            if (conn.responseCode != 200) throw HttpError(conn.responseCode)
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.getString("tag_name")
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").endsWith(".apk", ignoreCase = true) } ?: throw NoApk()
            return ReleaseInfo(
                version = AppVersion.parse(tag) ?: throw NoApk(),
                tag = tag,
                notes = json.optString("body").trim(),
                apkName = apk.getString("name"),
                apkSize = apk.optLong("size"),
                apkApiUrl = apk.getString("url"),
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun download(release: ReleaseInfo): File {
        // L'API risponde con un redirect a un indirizzo temporaneo firmato: lì il token non
        // va mandato (è un altro host).
        var conn = open(release.apkApiUrl, "application/octet-stream", auth = true)
        var hops = 0
        while (conn.responseCode in 300..399 && hops++ < 5) {
            val location = conn.getHeaderField("Location") ?: break
            conn.disconnect()
            conn = open(location, "application/octet-stream", auth = false)
        }
        if (conn.responseCode != 200) throw HttpError(conn.responseCode).also { conn.disconnect() }
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val file = File(dir, "update.apk")
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
        try {
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) _state.update { it.copy(progress = (done.toFloat() / total).coerceAtMost(1f)) }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        return file
    }

    private suspend fun install(file: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val callback = PendingIntent.getBroadcast(
                context, id,
                Intent(context, UpdateInstallReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0),
            )
            session.commit(callback.intentSender)
        }
    }

    private companion object {
        const val KEY_TOKEN = "token"
        const val KEY_REPO = "repo"
        const val KEY_LAST_CHECK = "last_check"
        const val KEY_CHECK_ON_START = "check_on_start"
        const val MIN_INTERVAL_MS = 30 * 60 * 1000L
        const val PERIODIC_MS = 6 * 60 * 60 * 1000L
        const val KEY_NOTIFIED = "notified_tag"
        const val CHANNEL_UPDATES = "updates"
        const val NOTIFICATION_UPDATE = 3
    }
}
