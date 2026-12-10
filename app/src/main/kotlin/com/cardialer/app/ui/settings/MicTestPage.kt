package com.cardialer.app.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cardialer.app.R
import com.cardialer.app.ui.common.LevelHistory
import com.cardialer.app.ui.common.LevelMeter
import kotlin.math.roundToInt

@Composable
fun MicTestPage(vm: MicTestViewModel = viewModel(), onBack: () -> Unit) {
    val context = LocalContext.current
    val level by vm.level.collectAsStateWithLifecycle()
    val phase by vm.phase.collectAsStateWithLifecycle()
    val gain by vm.gainDb.collectAsStateWithLifecycle()
    val limiter by vm.limiter.collectAsStateWithLifecycle()
    val ns by vm.noiseSuppression.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) vm.startListening() }
    val start = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.startListening()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
    DisposableEffect(Unit) { onDispose { vm.stop() } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(64.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back), modifier = Modifier.size(32.dp))
            }
            Text(stringResource(R.string.mic_test), style = MaterialTheme.typography.headlineSmall)
        }
        Text(stringResource(R.string.mic_test_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        SettingCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.mic_level), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text(
                    if (level.clipping) stringResource(R.string.mic_clipping) else "${level.peakDb.roundToInt()} dB",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (level.clipping) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
            LevelMeter(level)
            LevelHistory(history)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (phase == MicTestPhase.IDLE) {
                    Button(onClick = start, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.mic_listen)) }
                    FilledTonalButton(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.recordAndPlay()
                            else permission.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.heightIn(min = 56.dp),
                    ) { Text(stringResource(R.string.mic_record_play)) }
                } else {
                    Button(onClick = vm::stop, modifier = Modifier.heightIn(min = 56.dp)) {
                        Text(
                            stringResource(
                                when (phase) {
                                    MicTestPhase.RECORDING -> R.string.mic_recording
                                    MicTestPhase.PLAYING -> R.string.mic_playing
                                    else -> R.string.mic_stop
                                },
                            ),
                        )
                    }
                }
            }
        }

        SettingCard {
            Text(stringResource(R.string.mic_gain, gain.roundToInt()), style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.gainDb.value = (gain - 1).coerceAtLeast(-12f) }, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.Filled.Remove, contentDescription = null, modifier = Modifier.size(32.dp))
                }
                Slider(value = gain, onValueChange = { vm.gainDb.value = it.roundToInt().toFloat() }, valueRange = -12f..24f, modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.gainDb.value = (gain + 1).coerceAtMost(24f) }, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(32.dp))
                }
            }
            SwitchRow(R.string.mic_limiter, limiter) { vm.limiter.value = it }
            SwitchRow(R.string.mic_noise_suppression, ns) {
                vm.noiseSuppression.value = it
                if (phase == MicTestPhase.LISTENING) vm.startListening()
            }
            Text(
                stringResource(if (vm.systemNoiseSuppressor) R.string.mic_noise_system else R.string.mic_noise_app),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
