package com.cardialer.app.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import com.cardialer.core.data.ApplicationScope
import com.cardialer.core.data.CallController
import com.cardialer.core.data.SettingsRepository
import com.cardialer.core.model.CallState
import com.cardialer.telephony.api.BackendId
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Suoneria di CarDialer per le chiamate del modulo Bluetooth FYT: su queste autoradio la
 * suoneria del telefono spesso non arriva agli altoparlanti. Per le chiamate gestite da
 * Android (SIM, Bluetooth standard) suona già il sistema.
 */
@Singleton
class CallRinger @Inject constructor(
    @ApplicationContext private val context: Context,
    private val controller: CallController,
    private val settings: SettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private var track: AudioTrack? = null
    private var player: MediaPlayer? = null

    fun start() {
        scope.launch(Dispatchers.Main) {
            combine(controller.current, settings.settings) { call, s ->
                val ringing = call?.state?.status == CallState.Status.RINGING_INCOMING && call.backend == BackendId.FYT
                if (ringing && s.ownRingtone) s.ringtoneUri.orEmpty() else null
            }.distinctUntilChanged().collect { uri ->
                stop()
                if (uri != null) play(uri.ifEmpty { null })
            }
        }
    }

    /** [uri] `null` = tono di CarDialer. Usata anche dal pulsante "Prova". */
    fun play(uri: String?) {
        stop()
        if (uri != null && playUri(Uri.parse(uri))) return
        playBuiltIn()
    }

    fun stop() {
        track?.let { runCatching { it.stop() }; it.release() }
        track = null
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
    }

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun playUri(uri: Uri): Boolean = runCatching {
        player = MediaPlayer().apply {
            setAudioAttributes(attributes)
            setDataSource(context, uri)
            isLooping = true
            prepare()
            start()
        }
    }.onFailure {
        Log.w(TAG, "suoneria $uri non riproducibile: $it")
        player?.release()
        player = null
    }.isSuccess

    private fun playBuiltIn() {
        val samples = builtInTone()
        runCatching {
            track = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
                .apply {
                    write(samples, 0, samples.size)
                    setLoopPoints(0, samples.size, -1)
                    play()
                }
        }.onFailure { Log.w(TAG, "tono non riproducibile: $it") }
    }

    companion object {
        private const val TAG = "CallRinger"
        private const val RATE = 22_050

        /**
         * Tono di CarDialer: due arpeggi di quattro note morbide (con armonica e decadimento,
         * tipo marimba) e una pausa; ~2,4 s, si ripete.
         */
        fun builtInTone(): ShortArray {
            val notes = doubleArrayOf(1318.5, 1046.5, 1568.0, 2093.0)
            val noteLen = (RATE * 0.13).toInt()
            val phrase = notes.size * noteLen
            val total = (RATE * 2.4).toInt()
            val out = ShortArray(total)
            for (rep in 0 until 2) {
                val start = rep * (phrase + (RATE * 0.12).toInt())
                notes.forEachIndexed { n, f ->
                    for (i in 0 until noteLen * 3) {
                        val idx = start + n * noteLen + i
                        if (idx >= total) break
                        val t = i.toDouble() / RATE
                        val env = exp(-t * 9) * minOf(1.0, i / (RATE * 0.004))
                        val v = (sin(2 * PI * f * t) + 0.3 * sin(4 * PI * f * t)) * env * 0.45
                        out[idx] = (out[idx] + v * Short.MAX_VALUE).coerceIn(-32767.0, 32767.0).toInt().toShort()
                    }
                }
            }
            return out
        }
    }
}
