package com.cardialer.core.model

import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Riduzione del rumore di fondo per il microfono, usata quando Android non offre la sua:
 * - filtro passa-alto: toglie rombo del motore e rotolamento (sotto ~120 Hz);
 * - espansore: stima il livello del rumore e lo abbassa quando non si parla.
 *
 * Lavora a blocchi di campioni in [-1, 1].
 */
class NoiseReducer(
    sampleRate: Int,
    cutoffHz: Float = 120f,
    /** Attenuazione massima del rumore, in dB. */
    private val maxReductionDb: Float = 18f,
) {
    private val hpAlpha: Float = run {
        val rc = 1f / (2f * PI.toFloat() * cutoffHz)
        val dt = 1f / sampleRate
        rc / (rc + dt)
    }
    private var prevIn = 0f
    private var prevOut = 0f

    /** Livello stimato del rumore di fondo (RMS); `null` finché non c'è il primo blocco. */
    var noiseFloor: Float? = null
        private set
    private var gain = 1f

    fun process(block: FloatArray, size: Int = block.size) {
        if (size <= 0) return
        var sumSq = 0.0
        for (i in 0 until size) {
            val x = block[i]
            val y = hpAlpha * (prevOut + x - prevIn)
            prevIn = x
            prevOut = y
            block[i] = y
            sumSq += y * y
        }
        val rms = sqrt(sumSq / size).toFloat().coerceAtLeast(1e-6f)

        // Il rumore è il minimo che si osserva: scende subito, risale piano (~3 dB/s a 20 blocchi/s).
        val floor = noiseFloor?.let { if (rms < it) 0.6f * it + 0.4f * rms else it * FLOOR_RISE } ?: rms
        noiseFloor = floor

        val snrDb = 20f * log10(rms / floor)
        val target = when {
            snrDb >= OPEN_DB -> 1f
            snrDb <= CLOSED_DB -> 10f.pow(-maxReductionDb / 20f)
            else -> 10f.pow(-maxReductionDb * (OPEN_DB - snrDb) / (OPEN_DB - CLOSED_DB) / 20f)
        }
        // Si apre subito (le parole non vanno tagliate), si chiude con calma.
        val next = if (target > gain) target else max(target, gain * CLOSE_STEP)
        for (i in 0 until size) {
            val g = gain + (next - gain) * (i + 1) / size
            block[i] *= g
        }
        gain = next
    }

    private companion object {
        const val FLOOR_RISE = 1.02f
        const val OPEN_DB = 10f
        const val CLOSED_DB = 3f
        const val CLOSE_STEP = 0.85f
    }
}
