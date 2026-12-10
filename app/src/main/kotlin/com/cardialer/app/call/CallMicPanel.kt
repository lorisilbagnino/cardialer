package com.cardialer.app.call

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.R
import com.cardialer.app.ui.common.LevelHistory
import com.cardialer.app.ui.common.LevelMeter

/** Microfono durante la chiamata: livello in tempo reale, storico e guadagno (se regolabile). */
@Composable
fun CallMicPanel(viewModel: InCallViewModel, onClose: () -> Unit) {
    val monitor = viewModel.mic
    val status by monitor.status.collectAsStateWithLifecycle()
    val level by monitor.level.collectAsStateWithLifecycle()
    val history by monitor.history.collectAsStateWithLifecycle()
    val boost by viewModel.micBoost.collectAsStateWithLifecycle()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) monitor.start() }

    DisposableEffect(Unit) {
        monitor.start()
        onDispose { monitor.stop() }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.call_mic_panel), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Text(
                stringResource(R.string.call_keypad_hide),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClose).padding(12.dp),
            )
        }

        when (status) {
            CallMicMonitor.Status.NO_PERMISSION -> FilledTonalButton(
                onClick = { permission.launch(Manifest.permission.RECORD_AUDIO) },
                modifier = Modifier.heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.call_mic_allow)) }
            CallMicMonitor.Status.UNAVAILABLE, CallMicMonitor.Status.SILENT -> Note(stringResource(R.string.call_mic_blocked))
            else -> Unit
        }
        LevelMeter(level)
        LevelHistory(history, modifier = Modifier.weight(1f, fill = false), height = 110.dp)

        Text(stringResource(R.string.call_mic_gain), style = MaterialTheme.typography.titleMedium)
        val current = boost
        if (current != null) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(false to R.string.call_mic_gain_normal, true to R.string.call_mic_gain_high).forEachIndexed { i, (value, label) ->
                    SegmentedButton(
                        selected = current == value,
                        onClick = { viewModel.setMicBoost(value) },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                        modifier = Modifier.heightIn(min = 56.dp),
                    ) { Text(stringResource(label), style = MaterialTheme.typography.titleMedium) }
                }
            }
            Note(stringResource(R.string.call_mic_gain_fyt))
        } else {
            Note(stringResource(R.string.call_mic_gain_unavailable))
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
