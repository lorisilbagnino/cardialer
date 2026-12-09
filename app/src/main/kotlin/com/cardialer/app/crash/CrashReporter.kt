package com.cardialer.app.crash

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import com.cardialer.app.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Raccoglie gli errori che chiudono l'app e li mostra in [CrashActivity] (processo separato),
 * da dove si possono inviare senza PC: segnalazione su GitHub dal browser dell'autoradio,
 * codice QR da inquadrare col telefono, condivisione o copia.
 */
object CrashReporter {
    private const val FILE_NAME = "last_crash.txt"
    private const val PROCESS_SUFFIX = ":crash"

    fun isCrashProcess(): Boolean = processName().endsWith(PROCESS_SUFFIX)

    private fun processName(): String =
        if (Build.VERSION.SDK_INT >= 28) Application.getProcessName()
        else runCatching { File("/proc/self/cmdline").readText().trim('\u0000', ' ') }.getOrDefault("")

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val shown = runCatching {
                file(context).writeText(buildReport(context, thread, error))
                context.startActivity(
                    Intent(context, CrashActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                )
            }.isSuccess
            if (!shown) previous?.uncaughtException(thread, error)
            Process.killProcess(Process.myPid())
            exitProcess(10)
        }
    }

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    /** Segnalazione ancora da vedere (per esempio se l'errore è avvenuto in background). */
    fun pendingReport(context: Context): String? = file(context).takeIf { it.exists() }?.readText()

    fun clear(context: Context) {
        file(context).delete()
    }

    private fun buildReport(context: Context, thread: Thread, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return buildString {
            appendLine("CarDialer ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.BUILD_TYPE})")
            appendLine("Data: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())}")
            appendLine(deviceInfo(context))
            appendLine("Thread: ${thread.name}")
            appendLine()
            appendLine(trace.trimEnd())
            appendLine()
            appendLine("--- logcat ---")
            append(ownLogcat())
        }
    }

    fun deviceInfo(context: Context): String = buildString {
        appendLine("Dispositivo: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}, ${Build.HARDWARE})")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), build ${Build.DISPLAY}")
        val dm = context.resources.displayMetrics
        appendLine("Schermo: ${dm.widthPixels}x${dm.heightPixels} @${dm.densityDpi}dpi")
        val pm = context.packageManager
        val vendorApps = listOf("com.syu.ms", "com.syu.bt").mapNotNull { pkg ->
            runCatching { "$pkg ${pm.getPackageInfo(pkg, 0).versionName}" }.getOrNull()
        }
        append("App di sistema FYT: ${vendorApps.ifEmpty { listOf("nessuna") }.joinToString()}")
    }

    /** Le app possono leggere senza permessi il logcat del proprio processo. */
    private fun ownLogcat(): String = runCatching {
        val p = ProcessBuilder("logcat", "-d", "-t", "200", "-v", "time", "--pid=${Process.myPid()}")
            .redirectErrorStream(true).start()
        val text = p.inputStream.bufferedReader().readText()
        p.waitFor(2, TimeUnit.SECONDS)
        text
    }.getOrElse { "non disponibile: $it" }

    /** Titolo della segnalazione: tipo e messaggio dell'errore. */
    fun title(report: String): String {
        // Lo stack trace inizia dopo la riga "Thread:" e una riga vuota.
        val error = report.substringAfter("\nThread: ", "").lines().drop(2).firstOrNull { it.isNotBlank() }
        return "Crash ${BuildConfig.VERSION_NAME}: ${error?.take(120) ?: "errore"}"
    }

    /** Parte essenziale (intestazione e stack trace, senza logcat) entro [maxChars]. */
    fun essential(report: String, maxChars: Int): String {
        val main = report.substringBefore("\n--- logcat ---").trimEnd()
        return if (main.length <= maxChars) main else main.take(maxChars) + "\n…"
    }

    /**
     * Versione ridotta per il QR: intestazione, poi per ogni errore della catena ("Caused by")
     * la riga del messaggio e le prime righe dello stack.
     */
    fun compact(report: String, maxChars: Int): String {
        val main = report.substringBefore("\n--- logcat ---").trimEnd()
        val header = main.substringBefore("\nThread: ")
        var framesLeft = 0
        val trace = main.substringAfter("\nThread: ", "").lines().drop(2).mapNotNull { line ->
            when {
                line.isBlank() -> null
                !line.startsWith("\t") && !line.startsWith(" ") -> line.also { framesLeft = FRAMES_PER_CAUSE }
                line.trimStart().startsWith("at ") && framesLeft > 0 -> line.trim().also { framesLeft-- }
                else -> null
            }
        }
        return (header + "\n" + trace.joinToString("\n")).take(maxChars)
    }

    private const val FRAMES_PER_CAUSE = 4

    /** Pagina "nuova issue" di GitHub già compilata: basta confermare dal browser. */
    fun gitHubIssueUri(repo: String, report: String): Uri =
        GitHubIssue.uri(repo, title(report)) { size -> essential(report, size) }
}
