package com.cardialer.app.call

import com.cardialer.app.ui.common.displayNumber
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.R
import com.cardialer.app.ui.common.ContactAvatar
import com.cardialer.app.ui.scale.ScaledUi
import com.cardialer.app.ui.theme.CallGreen
import com.cardialer.app.ui.theme.CarDialerTheme
import com.cardialer.app.ui.theme.HangupRed
import com.cardialer.app.ui.theme.isDarkTheme
import com.cardialer.core.model.CallState
import com.cardialer.core.model.Contact
import com.cardialer.core.model.DataSource
import kotlinx.coroutines.launch

/** Contenuto della finestra flottante: compatta (pallino) o estesa (nome, stato, pulsanti). */
@Composable
fun CallBubble(overlay: CallOverlay) {
    val settings by overlay.settings.collectAsStateWithLifecycle()
    val headlights by overlay.headlightsOn.collectAsStateWithLifecycle()
    val call by overlay.current.collectAsStateWithLifecycle()
    val contact by overlay.contact.collectAsStateWithLifecycle()
    val state = call?.state ?: return
    val scope = rememberCoroutineScope()
    var compact by rememberSaveable { mutableStateOf(false) }
    val ringing = state.status == CallState.Status.RINGING_INCOMING

    CarDialerTheme(darkTheme = isDarkTheme(settings.themeMode, headlights), accent = Color(settings.accentColor)) {
        ScaledUi(uiScale = settings.uiScale, fontScale = settings.fontScale) {
            val drag = Modifier.pointerInput(Unit) {
                detectDragGestures(onDragEnd = overlay::savePosition) { change, amount ->
                    change.consume()
                    overlay.moveBy(amount.x, amount.y)
                }
            }
            val person = contact ?: Contact(state.number, state.name ?: displayNumber(state.number).ifEmpty { stringResource(R.string.call_unknown_number) }, emptyList(), DataSource.DEVICE)
            if (compact && !ringing) {
                Column(
                    drag
                        .clip(RoundedCornerShape(28.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(28.dp))
                        .clickable(role = Role.Button) { compact = false }
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ContactAvatar(person, size = 56.dp)
                    Text(statusText(state), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                return@ScaledUi
            }
            Surface(
                modifier = drag.widthIn(max = 520.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
            ) {
                Row(
                    Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(role = Role.Button, onClick = overlay::openCallScreen)
                            .padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ContactAvatar(person, size = 56.dp)
                        Column(Modifier.widthIn(max = 220.dp)) {
                            Text(person.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(statusText(state), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                        }
                    }
                    if (ringing) {
                        BubbleButton(Icons.Filled.CallEnd, R.string.call_reject, HangupRed, Color.White) { scope.launch { overlay.controller.reject() } }
                        BubbleButton(Icons.Filled.Call, R.string.call_answer, CallGreen, Color.White) { scope.launch { overlay.controller.answer() } }
                    } else {
                        if (state.canMute) {
                            BubbleButton(
                                if (state.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                R.string.call_mute,
                                if (state.isMuted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                if (state.isMuted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            ) { scope.launch { overlay.controller.setMuted(!state.isMuted) } }
                        }
                        BubbleButton(Icons.Filled.CallEnd, R.string.call_hangup, HangupRed, Color.White) { scope.launch { overlay.controller.hangup() } }
                        BubbleButton(
                            Icons.Filled.CloseFullscreen,
                            R.string.overlay_minimize,
                            Color.Transparent,
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            size = 48.dp,
                        ) { compact = true }
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleButton(icon: ImageVector, label: Int, bg: Color, fg: Color, size: Dp = 64.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(bg).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = stringResource(label), tint = fg, modifier = Modifier.size(size * 0.5f))
    }
}
