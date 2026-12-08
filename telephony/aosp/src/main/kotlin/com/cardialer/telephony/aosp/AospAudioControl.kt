package com.cardialer.telephony.aosp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.core.content.ContextCompat
import com.cardialer.telephony.api.AudioControl
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Volume della chiamata tramite il flusso audio "voce" di Android.
 *
 * Gain del microfono, limiter e riduzione del rumore non sono accessibili alle app: durante una
 * chiamata il microfono è gestito dal chip Bluetooth o dal modem. Restano disponibili solo se un
 * adapter del produttore li espone.
 */
@Singleton
class AospAudioControl @Inject constructor(
    @ApplicationContext context: Context,
) : AudioControl {
    private val audio = context.getSystemService(AudioManager::class.java)

    override val capabilities: Set<AudioControl.Capability> = emptySet()
    override val maxCallVolume: Int = audio.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)

    private val _volume = MutableStateFlow(audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL))
    override val callVolume: StateFlow<Int> = _volume.asStateFlow()

    init {
        // Azione non documentata ma presente in tutte le versioni: aggiorna lo slider quando
        // il volume cambia dai tasti fisici o dal volante.
        ContextCompat.registerReceiver(
            context,
            object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    _volume.value = audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
                }
            },
            IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun setCallVolume(level: Int) {
        val v = level.coerceIn(0, maxCallVolume)
        runCatching { audio.setStreamVolume(AudioManager.STREAM_VOICE_CALL, v, 0) }
        _volume.value = audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
    }
}
