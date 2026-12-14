package com.cardialer.app.voice

import com.cardialer.app.ui.common.displayNumber
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.R
import com.cardialer.app.ui.common.ContactAvatar
import com.cardialer.app.ui.common.numberTypeLabel
import com.cardialer.app.ui.theme.CallGreen
import com.cardialer.app.ui.theme.HangupRed
import com.cardialer.core.model.Contact
import com.cardialer.core.model.DataSource
import com.cardialer.core.model.PhoneNumber

@Composable
fun VoiceDialScreen(viewModel: VoiceDialViewModel, onRetry: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp)) {
            IconButton(onClick = viewModel::cancel, modifier = Modifier.align(Alignment.TopEnd).size(72.dp)) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.voice_cancel), modifier = Modifier.size(40.dp))
            }
            Column(
                Modifier.fillMaxSize().padding(horizontal = 72.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            ) {
                when (val u = ui) {
                    is VoiceUi.Listening -> Listening(u)
                    is VoiceUi.Confirm -> Confirm(u, onCall = { viewModel.call(u.number.number) }, onCancel = viewModel::cancel)
                    is VoiceUi.Choose -> Choose(u, onPick = viewModel::choose, onRetry = onRetry)
                    is VoiceUi.NotFound -> Message(stringResource(R.string.voice_not_found, u.heard), onRetry, viewModel::cancel)
                    is VoiceUi.Error -> Message(
                        stringResource(if (u.unavailable) R.string.voice_unavailable else R.string.voice_error),
                        onRetry.takeUnless { u.unavailable },
                        viewModel::cancel,
                    )
                    VoiceUi.Done -> Unit
                }
            }
        }
    }
}

@Composable
private fun Listening(u: VoiceUi.Listening) {
    val pulse by animateFloatAsState(1f + u.level * 0.25f, label = "mic")
    Text(stringResource(R.string.voice_tts_prompt), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
    Box(
        Modifier.size(168.dp).scale(pulse).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(84.dp))
    }
    Text(
        u.partial.ifEmpty { stringResource(R.string.voice_hint) },
        style = MaterialTheme.typography.headlineSmall,
        color = if (u.partial.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        maxLines = 2,
    )
}

@Composable
private fun Confirm(u: VoiceUi.Confirm, onCall: () -> Unit, onCancel: () -> Unit) {
    val contact = u.contact ?: Contact(u.number.number, u.number.number, listOf(u.number), DataSource.DEVICE)
    ContactAvatar(contact, size = 128.dp)
    Text(contact.displayName, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center, maxLines = 2)
    Text(
        if (u.contact != null) "${numberTypeLabel(u.number)} · ${displayNumber(u.number.number)}" else displayNumber(u.number.number),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    u.secondsLeft?.let {
        Text(stringResource(R.string.voice_calling_in, it), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        OutlinedButton(onClick = onCancel, modifier = Modifier.heightIn(min = 72.dp).widthIn(min = 200.dp)) {
            Text(stringResource(R.string.voice_cancel), style = MaterialTheme.typography.titleLarge, color = HangupRed)
        }
        Button(
            onClick = onCall,
            colors = ButtonDefaults.buttonColors(containerColor = CallGreen, contentColor = Color.White),
            modifier = Modifier.heightIn(min = 72.dp).widthIn(min = 200.dp),
        ) {
            Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(28.dp))
            Text(stringResource(R.string.voice_call_now), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

@Composable
private fun Choose(u: VoiceUi.Choose, onPick: (Contact, PhoneNumber) -> Unit, onRetry: () -> Unit) {
    Text(stringResource(R.string.voice_choose), style = MaterialTheme.typography.headlineMedium)
    LazyColumn(
        Modifier.widthIn(max = 720.dp).fillMaxWidth().heightIn(max = 400.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(u.options, key = { it.first.key + it.second.number }) { (c, n) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 88.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(role = Role.Button) { onPick(c, n) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ContactAvatar(c)
                Column(Modifier.weight(1f)) {
                    Text(c.displayName, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${numberTypeLabel(n)} · ${displayNumber(n.number)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Filled.Call, contentDescription = null, tint = CallGreen, modifier = Modifier.size(32.dp))
            }
        }
    }
    OutlinedButton(onClick = onRetry, modifier = Modifier.heightIn(min = 64.dp), contentPadding = PaddingValues(horizontal = 32.dp)) {
        Icon(Icons.Filled.Mic, contentDescription = null)
        Text(stringResource(R.string.voice_retry), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun Message(text: String, onRetry: (() -> Unit)?, onCancel: () -> Unit) {
    Icon(Icons.Filled.MicOff, contentDescription = null, modifier = Modifier.size(96.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        OutlinedButton(onClick = onCancel, modifier = Modifier.heightIn(min = 64.dp).widthIn(min = 180.dp)) {
            Text(stringResource(R.string.voice_cancel), style = MaterialTheme.typography.titleMedium)
        }
        if (onRetry != null) {
            Button(onClick = onRetry, modifier = Modifier.heightIn(min = 64.dp).widthIn(min = 180.dp)) {
                Icon(Icons.Filled.Mic, contentDescription = null)
                Text(stringResource(R.string.voice_retry), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}
