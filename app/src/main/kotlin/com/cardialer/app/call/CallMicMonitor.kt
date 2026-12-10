package com.cardialer.app.call

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.cardialer.app.ui.common.HISTORY_SIZE
import com.cardialer.app.ui.settings.MicLevel
import com.cardialer.app.ui.settings.MicTestViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Livello del microfono durante la chiamata, solo in lettura. Sulle autoradio FYT la chiamata
 * passa dal chip Bluetooth e Android può di solito ascoltare lo stesso microfono; con le
 * chiamate gestite da Android (SIM, Bluetooth standard) il sistema dà alle app solo silenzio.
 */
class CallMicMonitor(private val context: Context, private val scope: CoroutineScope) {
    enum class Status { OFF, LISTENING, NO_PERMISSION, UNAVAILABLE, SILENT }

    private val _status = MutableStateFlow(Status.OFF)
    val status: StateFlow<Status> = _status.asStateFlow()
    private val _level = MutableStateFlow(MicLevel())
    val level: StateFlow<MicLevel> = _level.asStateFlow()
    private val _history = MutableStateFlow<List<Float>>(emptyList())
    val history: StateFlow<List<Float>> = _history.asStateFlow()

    private var job: Job? = null

    fun hasPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun start() {
        if (job?.isActive == true) return
        if (!hasPermission()) {
            _status.value = Status.NO_PERMISSION
            return
        }
        job = scope.launch(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val recorder = runCatching {
                AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minBuf, BLOCK * 4))
            }.getOrNull()
            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder?.release()
                _status.value = Status.UNAVAILABLE
                return@launch
            }
            _status.value = Status.LISTENING
            val buf = ShortArray(BLOCK)
            var silentBlocks = 0
            try {
                recorder.startRecording()
                while (isActive) {
                    val n = recorder.read(buf, 0, BLOCK)
                    if (n <= 0) {
                        if (n < 0) {
                            _status.value = Status.UNAVAILABLE
                            break
                        }
                        continue
                    }
                    var sumSq = 0.0
                    var peak = 0
                    for (i in 0 until n) {
                        val v = buf[i].toInt()
                        peak = max(peak, abs(v))
                        sumSq += v.toDouble() * v
                    }
                    // Solo zeri per un paio di secondi: Android non passa il microfono durante la chiamata.
                    silentBlocks = if (peak == 0) silentBlocks + 1 else 0
                    _status.value = if (silentBlocks >= SILENT_BLOCKS) Status.SILENT else Status.LISTENING
                    val level = MicLevel(
                        rmsDb = MicTestViewModel.toDb(sqrt(sumSq / n).toFloat() / 32768f),
                        peakDb = MicTestViewModel.toDb(peak / 32768f),
                        clipping = peak >= 32700,
                    )
                    _level.value = level
                    _history.value = (_history.value + level.rmsDb).takeLast(HISTORY_SIZE)
                }
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _status.value = Status.OFF
        _level.value = MicLevel()
        _history.value = emptyList()
    }

    private companion object {
        const val RATE = 16_000
        const val BLOCK = 800 // 50 ms
        const val SILENT_BLOCKS = 40
    }
}
