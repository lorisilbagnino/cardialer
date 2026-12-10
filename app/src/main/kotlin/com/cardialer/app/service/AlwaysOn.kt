package com.cardialer.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.cardialer.app.MainActivity
import com.cardialer.app.R
import com.cardialer.app.ui.common.withAppLocale
import com.cardialer.core.data.ApplicationScope
import com.cardialer.core.data.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Sempre attiva": l'app parte con l'autoradio e un servizio in primo piano la tiene in vita,
 * così vede subito le chiamate (sulle FYT riceve gli eventi solo finché è in esecuzione).
 */
@Singleton
class AlwaysOn @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    @Volatile private var enabled = false

    fun start() {
        scope.launch {
            settings.settings.map { it.alwaysOn }.distinctUntilChanged().collect { on ->
                enabled = on
                if (on) startService() else context.stopService(Intent(context, AlwaysOnService::class.java))
            }
        }
    }

    /** All'apertura dell'app (in primo piano l'avvio è sempre permesso). */
    fun ensureRunning() {
        if (enabled) startService()
    }

    /** Da background Android 12+ può rifiutare l'avvio: riprova all'apertura dell'app. */
    fun startService() {
        runCatching { ContextCompat.startForegroundService(context, Intent(context, AlwaysOnService::class.java)) }
            .onFailure { Log.w("AlwaysOn", "servizio non avviato: $it") }
    }
}

class AlwaysOnService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val res = withAppLocale()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, res.getString(R.string.always_on_channel), NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
            },
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(res.getString(R.string.always_on_notification))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setShowWhen(false)
            .setContentIntent(open)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type) }
            .onFailure {
                Log.w("AlwaysOn", "startForeground: $it")
                stopSelf()
            }
        return START_STICKY
    }

    private companion object {
        const val CHANNEL = "always_on"
        const val NOTIFICATION_ID = 2
    }
}

/**
 * All'accensione dell'autoradio (e dopo un aggiornamento) Android avvia il processo: l'app si
 * collega al modulo Bluetooth e, se "Sempre attiva", avvia il servizio.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.i("AlwaysOn", "avvio: ${intent.action}")
    }
}
