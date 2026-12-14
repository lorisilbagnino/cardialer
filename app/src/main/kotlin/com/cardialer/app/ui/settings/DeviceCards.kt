package com.cardialer.app.ui.settings

import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.telecom.TelecomManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import android.widget.Toast
import com.cardialer.app.crash.GitHubIssue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.R
import com.cardialer.telephony.api.AudioControl
import com.cardialer.telephony.api.BackendId

@Composable
fun DefaultDialerCard(vm: DeviceStatusViewModel) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }
    val isDefault = remember(tick) { vm.isDefaultDialer() }
    SettingCard {
        Text(stringResource(R.string.default_dialer_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(if (isDefault) R.string.default_dialer_yes else R.string.default_dialer_no),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!isDefault) {
            Button(
                onClick = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        context.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_DIALER)
                    } else {
                        Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                            .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
                    }
                    runCatching { launcher.launch(intent) }
                },
                modifier = Modifier.heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.default_dialer_set), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

@Composable
fun CallChannelsCard(vm: DeviceStatusViewModel, onOpenFytLog: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val fytConnected by vm.fyt.connected.collectAsStateWithLifecycle()
    val channels = remember(tick, fytConnected) { vm.channels() }
    val accounts = remember(tick) { vm.phoneAccounts() }
    SettingCard {
        Text(stringResource(R.string.channels_title), style = MaterialTheme.typography.titleLarge)
        channels.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    if (c.available) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (c.available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
                Text(stringResource(backendLabel(c.id)), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (c.inUse) {
                    Text(
                        stringResource(R.string.channel_in_use),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
        if (accounts.isNotEmpty()) {
            Text(
                stringResource(R.string.channels_accounts, accounts.joinToString("\n")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (vm.fyt.isPresent) {
            FilledTonalButton(onClick = onOpenFytLog, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(stringResource(R.string.fyt_diagnostics), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

private fun backendLabel(id: BackendId) = when (id) {
    BackendId.FYT -> R.string.backend_fyt
    BackendId.TELECOM_BLUETOOTH -> R.string.backend_hfp
    BackendId.TELECOM_SIM -> R.string.backend_sim
    BackendId.SYSTEM_DIALER -> R.string.backend_system
}

@Composable
fun CallAudioCard(audio: AudioControl, onOpenMicTest: () -> Unit) {
    SettingCard {
        Text(stringResource(R.string.audio_title), style = MaterialTheme.typography.titleLarge)
        val supported = audio.capabilities
        Text(
            stringResource(if (supported.isEmpty()) R.string.audio_mic_unsupported else R.string.audio_mic_supported),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilledTonalButton(onClick = onOpenMicTest, modifier = Modifier.heightIn(min = 56.dp)) {
            Text(stringResource(R.string.mic_test), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Registro grezzo del modulo FYT, da copiare e condividere per tarare il protocollo. */
@Composable
fun FytDiagnosticsPage(vm: DeviceStatusViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val log by vm.fyt.log.collectAsStateWithLifecycle()
    val connected by vm.fyt.connected.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    LaunchedEffect(log.size) { if (log.isNotEmpty()) listState.scrollToItem(log.lastIndex) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(64.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back), modifier = Modifier.size(32.dp))
            }
            Text(stringResource(R.string.fyt_diagnostics), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Text(
                stringResource(if (connected) R.string.fyt_connected else R.string.fyt_not_connected),
                color = if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(onClick = { vm.downloadFytPhonebook() }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.fyt_download_phonebook)) }
            FilledTonalButton(
                onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("FYT log", log.joinToString("\n")))
                },
                modifier = Modifier.heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.fyt_copy_log)) }
            FilledTonalButton(
                onClick = {
                    val (uri, omitted) = GitHubIssue.logUri(context, "Diagnostica FYT", log, summary = vm.fytSyncReport())
                    if (omitted > 0) {
                        Toast.makeText(context, context.getString(R.string.fyt_send_trimmed, omitted), Toast.LENGTH_LONG).show()
                    }
                    GitHubIssue.open(context, uri)
                },
                enabled = log.isNotEmpty(),
                modifier = Modifier.heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.crash_send_github)) }
            FilledTonalButton(onClick = { vm.fyt.clearLog() }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.fyt_clear_log)) }
        }
        Text(stringResource(R.string.fyt_diagnostics_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer),
            contentPadding = PaddingValues(12.dp),
        ) {
            items(log) { line -> Text(line, fontFamily = FontFamily.Monospace, fontSize = 13.sp) }
        }
    }
}
