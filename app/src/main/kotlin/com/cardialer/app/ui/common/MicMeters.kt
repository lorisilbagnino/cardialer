package com.cardialer.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cardialer.app.ui.settings.MicLevel

private val Green = Color(0xFF43A047)
private val Yellow = Color(0xFFFDD835)
private val Red = Color(0xFFE53935)

private fun fractionOf(db: Float) = ((db - MicLevel.MIN_DB) / -MicLevel.MIN_DB).coerceIn(0f, 1f)

private fun colorAt(fraction: Float) = when {
    fraction > 0.9f -> Red
    fraction > 0.75f -> Yellow
    else -> Green
}

/** Barra a segmenti verde/giallo/rossa da -60 a 0 dB, con il picco segnato. */
@Composable
fun LevelMeter(level: MicLevel) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(Modifier.fillMaxWidth().widthIn(max = 900.dp).height(40.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val segments = 30
            val gap = 4f
            val w = (size.width - gap * (segments - 1)) / segments
            val fraction = fractionOf(level.rmsDb)
            val peakFraction = fractionOf(level.peakDb)
            for (i in 0 until segments) {
                val pos = (i + 1f) / segments
                drawRoundRect(
                    color = if (pos <= fraction) colorAt(pos) else track,
                    topLeft = Offset(i * (w + gap), 0f),
                    size = Size(w, size.height),
                    cornerRadius = CornerRadius(6f),
                )
            }
            val px = peakFraction * size.width
            drawRect(Color.White, topLeft = Offset((px - 3f).coerceAtLeast(0f), 0f), size = Size(6f, size.height))
        }
    }
}

/**
 * Storico del livello (un valore RMS in dB per blocco, il più recente a destra): barre
 * verticali colorate come [LevelMeter].
 */
@Composable
fun LevelHistory(history: List<Float>, modifier: Modifier = Modifier, height: Dp = 120.dp, slots: Int = HISTORY_SIZE) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier.fillMaxWidth().height(height)) {
        val gap = 2f
        val w = (size.width - gap * (slots - 1)) / slots
        drawRoundRect(track, size = size, cornerRadius = CornerRadius(8f), alpha = 0.4f)
        val start = slots - history.size.coerceAtMost(slots)
        history.takeLast(slots).forEachIndexed { i, db ->
            val f = fractionOf(db)
            if (f <= 0f) return@forEachIndexed
            val h = (f * size.height).coerceAtLeast(2f)
            drawRoundRect(
                color = colorAt(f),
                topLeft = Offset((start + i) * (w + gap), size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(3f),
            )
        }
    }
}

/** Blocchi da 50 ms: 80 barre = 4 secondi. */
const val HISTORY_SIZE = 80
