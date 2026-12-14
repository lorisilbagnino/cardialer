package com.cardialer.app.call

import com.cardialer.app.ui.common.displayNumber
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import com.cardialer.core.data.SettingsRepository
import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.IncomingCallDisplay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cardialer.app.R
import com.cardialer.app.ui.common.withAppLocale
import com.cardialer.core.data.ApplicationScope
import com.cardialer.core.data.CallController
import com.cardialer.core.data.CurrentCall
import com.cardialer.core.data.DialStatus
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.cardialer.core.model.CallState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mostra la schermata della chiamata e la notifica (con Rispondi/Rifiuta/Riaggancia) per
 * qualunque canale: Telecom (SIM, HFP) o modulo FYT.
 */
@Singleton
class CallNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val controller: CallController,
    settingsRepository: SettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val settings = settingsRepository.settings.stateIn(scope, SharingStarted.Eagerly, AppSettings())

    /**
     * Senza il permesso "mostra sopra altre app" Android può bloccare l'apertura della
     * schermata da background: allora la si apre tramite la notifica a schermo intero.
     */
    private fun needsFullScreenNotification() =
        settings.value.incomingCallDisplay == IncomingCallDisplay.FULL_SCREEN && !Settings.canDrawOverlays(context)

    fun start() {
        createChannel()
        scope.launch {
            // Avviso anche fuori dalla schermata di chiamata (es. canale senza stato visibile).
            controller.dialStatus.collect { status ->
                val text = when (status) {
                    is DialStatus.Retrying -> context.withAppLocale().getString(R.string.call_retrying, displayNumber(status.number))
                    is DialStatus.Failed -> context.withAppLocale().getString(R.string.call_failed)
                    null -> return@collect
                }
                withContext(Dispatchers.Main) { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
            }
        }
        scope.launch {
            var previous: CurrentCall? = null
            controller.current
                .map { it?.let { c -> c.copy(state = c.state.copy(isMuted = false)) } } // il mute non cambia la notifica
                .distinctUntilChanged { a, b -> a?.state?.id == b?.state?.id && a?.state?.status == b?.state?.status && a?.state?.number == b?.state?.number }
                .collect { call ->
                    if (call != null && previous == null && settings.value.incomingCallDisplay == IncomingCallDisplay.FULL_SCREEN) showScreen()
                    if (call == null) cancel() else notify(call)
                    previous = call
                }
        }
    }

    private fun showScreen() {
        runCatching {
            context.startActivity(Intent(context, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun createChannel() {
        val res = context.withAppLocale()
        val manager = context.getSystemService(NotificationManager::class.java)
        // In arrivo: a comparsa. In corso: silenziosa, solo nella barra (non copre la schermata).
        listOf(
            NotificationChannel(CHANNEL_INCOMING, res.getString(R.string.notification_channel_incoming), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CHANNEL_ONGOING, res.getString(R.string.notification_channel_ongoing), NotificationManager.IMPORTANCE_LOW),
        ).forEach {
            it.setSound(null, null) // la suoneria la gestisce Android o l'app Bluetooth dell'autoradio
            it.enableVibration(false)
            manager.createNotificationChannel(it)
        }
    }

    private fun notify(call: CurrentCall) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33
        ) return
        val res = context.withAppLocale()
        val ringing = call.state.status == CallState.Status.RINGING_INCOMING
        // A comparsa solo se richiesta (o indispensabile per aprire la schermata); altrimenti
        // la notifica resta solo nella barra, senza coprire schermata o finestra.
        val headsUp = ringing && (settings.value.incomingNotification || needsFullScreenNotification())
        val screen = PendingIntent.getActivity(
            context, 0,
            Intent(context, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = call.state.name ?: displayNumber(call.state.number).ifEmpty { res.getString(R.string.call_unknown_number) }
        val builder = NotificationCompat.Builder(context, if (headsUp) CHANNEL_INCOMING else CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(title)
            .setContentText(res.getString(if (ringing) R.string.call_status_incoming else R.string.call_status_ongoing))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(if (headsUp) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(!headsUp)
            .setOngoing(true)
            .setContentIntent(screen)
        if (ringing) {
            if (needsFullScreenNotification()) builder.setFullScreenIntent(screen, true)
            builder.addAction(0, res.getString(R.string.call_reject), action(CallActionReceiver.ACTION_REJECT))
            builder.addAction(0, res.getString(R.string.call_answer), action(CallActionReceiver.ACTION_ANSWER))
        } else {
            builder.addAction(0, res.getString(R.string.call_hangup), action(CallActionReceiver.ACTION_HANGUP))
        }
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build()) }
    }

    private fun action(action: String) = PendingIntent.getBroadcast(
        context, action.hashCode(),
        Intent(context, CallActionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun cancel() = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    private companion object {
        const val CHANNEL_INCOMING = "calls_incoming"
        const val CHANNEL_ONGOING = "calls_ongoing"
        const val NOTIFICATION_ID = 1
    }
}
