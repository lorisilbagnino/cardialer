package com.cardialer.core.model

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class NoiseReducerTest {
    private val rate = 16_000
    private val block = 800
    private val random = Random(42)

    private fun noise(amplitude: Float) = FloatArray(block) { (random.nextFloat() * 2 - 1) * amplitude }

    private fun tone(amplitude: Float, hz: Float, offset: Int) =
        FloatArray(block) { amplitude * sin(2 * PI * hz * (offset + it) / rate).toFloat() }

    private fun rmsDb(x: FloatArray) = 20 * log10(sqrt(x.sumOf { (it * it).toDouble() } / x.size)).toFloat()

    @Test
    fun steadyNoiseIsReduced() {
        val nr = NoiseReducer(rate)
        var inDb = 0f
        var outDb = 0f
        repeat(60) {
            val b = noise(0.02f)
            inDb = rmsDb(b)
            nr.process(b)
            outDb = rmsDb(b)
        }
        assertTrue("rumore ridotto di ${inDb - outDb} dB", inDb - outDb > 12)
    }

    @Test
    fun speechAboveNoiseIsKept() {
        val nr = NoiseReducer(rate)
        repeat(60) { nr.process(noise(0.01f)) }
        var inDb = 0f
        var outDb = 0f
        repeat(4) { i ->
            val n = noise(0.01f)
            val b = tone(0.3f, 800f, i * block).also { t -> for (k in t.indices) t[k] += n[k] }
            inDb = rmsDb(b)
            nr.process(b)
            outDb = rmsDb(b)
        }
        assertTrue("voce attenuata di ${inDb - outDb} dB", inDb - outDb < 1.5f)
    }

    @Test
    fun engineRumbleIsFiltered() {
        val nr = NoiseReducer(rate, maxReductionDb = 0f)
        var inDb = 0f
        var outDb = 0f
        repeat(10) { i ->
            val b = tone(0.3f, 40f, i * block)
            inDb = rmsDb(b)
            nr.process(b)
            outDb = rmsDb(b)
        }
        assertTrue("rombo a 40 Hz attenuato di ${inDb - outDb} dB", inDb - outDb > 7)
    }
}
