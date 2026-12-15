package com.cardialer.app.call

import com.cardialer.app.ui.common.displayNumber
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.R
import com.cardialer.app.ui.common.ContactAvatar
import com.cardialer.app.ui.theme.CallGreen
import com.cardialer.app.ui.theme.HangupRed
import com.cardialer.core.data.DialStatus
import com.cardialer.core.model.CallRoute
import com.cardialer.core.model.CallState
import com.cardialer.core.model.Contact
import com.cardialer.core.model.DataSource
import kotlinx.coroutines.delay
import com.cardialer.app.ui.common.CallerDetails
import com.cardialer.app.ui.common.historyText
import com.cardialer.app.ui.common.originText

@Composable
fun InCallScreen(viewModel: InCallViewModel) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val dialStatus by viewModel.dialStatus.collectAsStateWithLifecycle()
    // Mantiene l'ultimo stato visibile mentre la schermata si chiude.
    var last by remember { mutableStateOf<CallState.Active?>(null) }
    var lastContact by remember { mutableStateOf<Contact?>(null) }
    val caller by viewModel.caller.collectAsStateWithLifecycle()
    var lastCaller by remember { mutableStateOf<CallerDetails?>(null) }
    ui.call?.state?.let {
        last = it
        lastContact = ui.contact
        lastCaller = caller
    }
    val state = last
    val ended = ui.call == null
    var showKeypad by rememberSaveable { mutableStateOf(false) }
    var showMic by rememberSaveable { mutableStateOf(false) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp)) {
            val landscape = maxWidth > maxHeight
            val info = @Composable { modifier: Modifier ->
                CallInfo(state, lastContact, lastCaller, ended, dialStatus, modifier)
            }
            val controls = @Composable { modifier: Modifier ->
                Box(modifier) {
                    when {
                        state == null || ended -> Unit
                        state.status == CallState.Status.RINGING_INCOMING -> IncomingButtons(viewModel::answer, viewModel::reject)
                        state.status == CallState.Status.SELECTING_ACCOUNT -> AccountChooser(state, viewModel::selectAccount, viewModel::hangup)
                        showKeypad -> DtmfKeypad(onDigit = viewModel::sendDtmf, onClose = { showKeypad = false })
                        showMic -> CallMicPanel(viewModel, onClose = { showMic = false })
                        else -> OngoingControls(state, viewModel, onKeypad = { showKeypad = true }, onMic = { showMic = true })
                    }
                }
            }
            if (landscape) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    info(Modifier.weight(1f).fillMaxHeight())
                    controls(Modifier.weight(1.2f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    info(Modifier.fillMaxWidth())
                    controls(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun CallInfo(state: CallState.Active?, contact: Contact?, caller: CallerDetails?, ended: Boolean, dialStatus: DialStatus?, modifier: Modifier) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        val online = caller?.online?.takeIf { contact == null && state?.name == null }
        val name = contact?.displayName ?: state?.name ?: online?.name
        val number = displayNumber(state?.number.orEmpty())
        ContactAvatar(
            contact ?: Contact(id = number, displayName = name ?: number.ifEmpty { "?" }, numbers = emptyList(), source = DataSource.DEVICE),
            size = 128.dp,
        )
        Text(
            name ?: number.ifEmpty { stringResource(R.string.call_unknown_number) },
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (name != null && number.isNotEmpty()) {
            Text(number, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (contact == null && caller != null) CallerLines(caller, online != null)
        Text(
            when {
                ended || state == null -> stringResource(R.string.call_status_ended)
                else -> statusText(state)
            },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        state?.let { RouteChip(it.route, it.accountLabel) }
        when (dialStatus) {
            is DialStatus.Retrying -> Notice(stringResource(R.string.call_retrying, displayNumber(dialStatus.number)))
            is DialStatus.Failed -> Notice(stringResource(R.string.call_failed))
            null -> Unit
        }
    }
}

/** Per i numeri non in rubrica: da dove arriva, se ha già chiamato, cosa si è trovato online. */
@Composable
private fun CallerLines(caller: CallerDetails, onlineShown: Boolean) {
    val context = LocalContext.current
    val lines = listOfNotNull(
        caller.online?.takeIf { onlineShown }?.let { o -> listOfNotNull(stringResource(R.string.online_found), o.address).joinToString(" · ") },
        caller.origin?.let { originText(context.resources, it) },
        caller.history?.let { historyText(context, it) },
    )
    lines.forEach { line ->
        Text(
            line,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun statusText(state: CallState.Active): String {
    val connectedAt = state.connectedAtMillis
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connectedAt) {
        while (connectedAt != null) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    return when (state.status) {
        CallState.Status.DIALING -> stringResource(R.string.call_status_dialing)
        CallState.Status.RINGING_INCOMING -> stringResource(R.string.call_status_incoming)
        CallState.Status.ON_HOLD -> stringResource(R.string.call_status_on_hold)
        CallState.Status.DISCONNECTING -> stringResource(R.string.call_status_ended)
        CallState.Status.SELECTING_ACCOUNT -> stringResource(R.string.call_status_choose_sim)
        CallState.Status.ACTIVE -> connectedAt?.let { formatDuration((now - it) / 1000) } ?: stringResource(R.string.call_status_ongoing)
    }
}

fun formatDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
}

@Composable
private fun RouteChip(route: CallRoute, accountLabel: String?) {
    Row(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(if (route == CallRoute.SIM) Icons.Filled.SimCard else Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(24.dp))
        Text(
            accountLabel ?: stringResource(if (route == CallRoute.SIM) R.string.call_mode_sim else R.string.call_mode_bluetooth),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun Notice(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

/** Doppia SIM senza predefinita: un pulsante per SIM, più Annulla. */
@Composable
private fun AccountChooser(state: CallState.Active, onSelect: (String) -> Unit, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.call_choose_sim), style = MaterialTheme.typography.headlineSmall)
        state.accountChoices.forEach { choice ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable(role = Role.Button) { onSelect(choice.key) }
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(Icons.Filled.SimCard, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(choice.label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        RoundAction(Icons.Filled.CallEnd, R.string.voice_cancel, HangupRed, 88.dp, onCancel)
    }
}

@Composable
private fun IncomingButtons(onAnswer: () -> Unit, onReject: () -> Unit) {
    Row(
        Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundAction(Icons.Filled.CallEnd, R.string.call_reject, HangupRed, 128.dp, onReject)
        RoundAction(Icons.Filled.Call, R.string.call_answer, CallGreen, 128.dp, onAnswer)
    }
}

@Composable
private fun OngoingControls(state: CallState.Active, viewModel: InCallViewModel, onKeypad: () -> Unit, onMic: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Solo i comandi che il canale supporta: sulle FYT mute, tastierino e attesa non ci sono.
        // (Attesa resta visibile, disattivata, sulle chiamate Telecom che la abilitano più tardi.)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (state.canMute) {
                ToggleAction(
                    icon = if (state.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    label = R.string.call_mute,
                    active = state.isMuted,
                    enabled = true,
                    modifier = Modifier.weight(1f),
                ) { viewModel.setMuted(!state.isMuted) }
            }
            if (state.canSendDtmf) {
                ToggleAction(Icons.Filled.Dialpad, R.string.nav_keypad, active = false, enabled = true, modifier = Modifier.weight(1f), onClick = onKeypad)
            }
            if (state.canHold || state.canMute) {
                ToggleAction(
                    icon = Icons.Filled.Pause,
                    label = R.string.call_hold,
                    active = state.status == CallState.Status.ON_HOLD,
                    enabled = state.canHold,
                    modifier = Modifier.weight(1f),
                ) { viewModel.setHold(state.status != CallState.Status.ON_HOLD) }
            }
            if (state.canTransferAudio) {
                ToggleAction(
                    icon = Icons.Filled.PhoneAndroid,
                    label = R.string.call_audio_on_phone,
                    active = state.audioOnPhone,
                    enabled = true,
                    modifier = Modifier.weight(1f),
                ) { viewModel.setAudioOnPhone(!state.audioOnPhone) }
            }
            ToggleAction(Icons.Filled.GraphicEq, R.string.call_mic_panel, active = false, enabled = true, modifier = Modifier.weight(1f), onClick = onMic)
        }
        VolumeControl(viewModel)
        RoundAction(Icons.Filled.CallEnd, R.string.call_hangup, HangupRed, 104.dp, viewModel::hangup)
    }
}

@Composable
private fun VolumeControl(viewModel: InCallViewModel) {
    val volume by viewModel.audio.callVolume.collectAsStateWithLifecycle()
    val max = viewModel.audio.maxCallVolume.coerceAtLeast(1)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SquareIcon(Icons.AutoMirrored.Filled.VolumeDown, R.string.call_volume_down) { viewModel.audio.setCallVolume(volume - 1) }
        Slider(
            value = volume.toFloat(),
            onValueChange = { viewModel.audio.setCallVolume(it.toInt()) },
            valueRange = 0f..max.toFloat(),
            steps = (max - 1).coerceAtLeast(0),
            modifier = Modifier.weight(1f).heightIn(min = 64.dp),
        )
        SquareIcon(Icons.AutoMirrored.Filled.VolumeUp, R.string.call_volume_up) { viewModel.audio.setCallVolume(volume + 1) }
    }
}

@Composable
private fun SquareIcon(icon: ImageVector, @StringRes label: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(72.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = stringResource(label), modifier = Modifier.size(36.dp))
    }
}

@Composable
internal fun ToggleAction(
    icon: ImageVector,
    @StringRes label: Int,
    active: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val bg = if (active) colors.primary else colors.surfaceContainerHigh
    val fg = if (active) colors.onPrimary else colors.onSurface
    Column(
        modifier
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(bg.copy(alpha = if (enabled) 1f else 0.4f))
            .clickable(enabled = enabled, role = Role.Switch, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg.copy(alpha = if (enabled) 1f else 0.5f), modifier = Modifier.size(36.dp))
        Text(stringResource(label), color = fg.copy(alpha = if (enabled) 1f else 0.5f), style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun RoundAction(icon: ImageVector, @StringRes label: Int, color: Color, size: Dp, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.size(size).clip(CircleShape).background(color).clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = stringResource(label), tint = Color.White, modifier = Modifier.size(size * 0.45f))
        }
        Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun DtmfKeypad(onDigit: (Char) -> Unit, onClose: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(typed, style = MaterialTheme.typography.headlineMedium, maxLines = 1, modifier = Modifier.weight(1f))
            Text(
                stringResource(R.string.call_keypad_hide),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClose).padding(12.dp),
            )
        }
        Column(Modifier.weight(1f).aspectRatio(1f, matchHeightConstraintsFirst = true).widthIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("123", "456", "789", "*0#").forEach { row ->
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { c ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable(role = Role.Button) {
                                    typed = (typed + c).takeLast(20)
                                    onDigit(c)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(c.toString(), style = MaterialTheme.typography.headlineLarge)
                        }
                    }
                }
            }
        }
    }
}
