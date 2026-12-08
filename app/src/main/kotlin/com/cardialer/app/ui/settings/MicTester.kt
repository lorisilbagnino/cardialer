package com.cardialer.app.ui.settings

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt
import kotlin.math.tanh

data class MicLevel(val rmsDb: Float = MIN_DB, val peakDb: Float = MIN_DB, val clipping: Boolean = false) {
    companion object {
        const val MIN_DB = -60f
    }
}

enum class MicTestPhase { IDLE, LISTENING, RECORDING, PLAYING }

/**
 * Test del microfono: misura il livello dopo guadagno e limitatore, e registra qualche secondo
 * da riascoltare. Lavora solo fuori dalle chiamate: durante una chiamata Android non permette
 * alle app di usare il microfono.
 */
class MicTestViewModel : ViewModel() {
    private val _level = MutableStateFlow(MicLevel())
    val level: StateFlow<MicLevel> = _level.asStateFlow()
    private val _phase = MutableStateFlow(MicTestPhase.IDLE)
    val phase: StateFlow<MicTestPhase> = _phase.asStateFlow()

    val gainDb = MutableStateFlow(0f)
    val limiter = MutableStateFlow(true)
    val noiseSuppression = MutableStateFlow(false)
    val noiseSuppressionAvailable: Boolean = NoiseSuppressor.isAvailable()

    private var job: Job? = null
    private var recorded: ShortArray? = null

    fun startListening() = run(record = false)

    fun recordAndPlay() = run(record = true)

    fun stop() {
        job?.cancel()
        _phase.value = MicTestPhase.IDLE
        _level.value = MicLevel()
    }

    @SuppressLint("MissingPermission")
    private fun run(record: Boolean) {
        job?.cancel()
        job = viewModelScope.launch(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val recorder = runCatching {
                AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minBuf, BLOCK * 4))
            }.getOrNull()
            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                _phase.value = MicTestPhase.IDLE
                return@launch
            }
            val ns = if (noiseSuppression.value && noiseSuppressionAvailable) NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true } else null
            val out = if (record) ShortArray(RATE * RECORD_SECONDS) else null
            var written = 0
            _phase.value = if (record) MicTestPhase.RECORDING else MicTestPhase.LISTENING
            val buf = ShortArray(BLOCK)
            try {
                recorder.startRecording()
                while (isActive) {
                    val n = recorder.read(buf, 0, BLOCK)
                    if (n <= 0) continue
                    val gain = 10f.pow(gainDb.value / 20f)
                    var sumSq = 0.0
                    var peak = 0f
                    var clipped = false
                    for (i in 0 until n) {
                        var x = buf[i] / 32768f * gain
                        if (abs(x) >= 1f && !limiter.value) clipped = true
                        x = if (limiter.value) limit(x) else x.coerceIn(-1f, 1f)
                        peak = max(peak, abs(x))
                        sumSq += x * x
                        buf[i] = (x * 32767f).toInt().toShort()
                    }
                    _level.value = MicLevel(toDb(sqrt(sumSq / n).toFloat()), toDb(peak), clipped)
                    if (out != null) {
                        val count = minOf(n, out.size - written)
                        System.arraycopy(buf, 0, out, written, count)
                        written += count
                        if (written >= out.size) break
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
                ns?.release()
            }
            if (out != null && isActive) {
                recorded = out
                play(out)
            }
            _phase.value = MicTestPhase.IDLE
            _level.value = MicLevel()
        }
    }

    private fun play(samples: ShortArray) {
        _phase.value = MicTestPhase.PLAYING
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
        try {
            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep(samples.size * 1000L / RATE + 200)
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    override fun onCleared() {
        job?.cancel()
    }

    companion object {
        private const val RATE = 16_000
        private const val BLOCK = 800 // 50 ms
        private const val RECORD_SECONDS = 5
        private const val LIMIT_THRESHOLD = 0.7f

        /** Limitatore morbido: sotto la soglia non tocca nulla, sopra comprime fino a non superare mai il fondo scala. */
        fun limit(x: Float): Float {
            val a = abs(x)
            if (a <= LIMIT_THRESHOLD) return x
            val room = 1f - LIMIT_THRESHOLD
            return sign(x) * (LIMIT_THRESHOLD + room * tanh((a - LIMIT_THRESHOLD) / room))
        }

        fun toDb(v: Float): Float = if (v <= 0f) MicLevel.MIN_DB else max(MicLevel.MIN_DB, 20f * log10(v))
    }
}
