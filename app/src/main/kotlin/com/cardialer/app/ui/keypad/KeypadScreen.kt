package com.cardialer.app.ui.keypad

import com.cardialer.app.ui.common.displayNumber
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cardialer.app.R
import com.cardialer.app.ui.common.placeCall
import com.cardialer.app.ui.common.ContactAvatar
import com.cardialer.app.ui.common.numberTypeLabel
import com.cardialer.core.model.Contact
import com.cardialer.core.model.PhoneNumber
import com.cardialer.core.model.T9
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.ui.theme.CallGreen

private data class Key(val digit: Char, val letters: String = "", val longPress: Char? = null)

private val KEYS = listOf(
    Key('1'), Key('2', "ABC"), Key('3', "DEF"),
    Key('4', "GHI"), Key('5', "JKL"), Key('6', "MNO"),
    Key('7', "PQRS"), Key('8', "TUV"), Key('9', "WXYZ"),
    Key('*'), Key('0', "+", longPress = '+'), Key('#'),
)

@Composable
fun KeypadScreen(modifier: Modifier = Modifier, initialNumber: String = "", viewModel: KeypadViewModel = hiltViewModel()) {
    var number by rememberSaveable(initialNumber) { mutableStateOf(initialNumber) }
    val context = LocalContext.current
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val suggestions = remember(number, contacts) { T9.suggestions(contacts, number) }
    val suggestionList = @Composable { maxItems: Int ->
        Suggestions(suggestions.take(maxItems)) { placeCall(context, it) }
    }
    val call = { placeCall(context, number) }
    val onKey = { c: Char -> if (number.length < 32) number += c }
    val onDelete = { number = number.dropLast(1) }
    val onClear = { number = "" }

    BoxWithConstraints(modifier.fillMaxSize().padding(16.dp)) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    NumberDisplay(number, onDelete, onClear)
                    suggestionList(3)
                    CallButton(enabled = number.isNotEmpty(), onClick = call)
                }
                KeyGrid(onKey, Modifier.fillMaxHeight().aspectRatio(0.95f, matchHeightConstraintsFirst = true))
            }
        } else {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                NumberDisplay(number, onDelete, onClear)
                suggestionList(2)
                KeyGrid(onKey, Modifier.weight(1f).widthIn(max = 480.dp).fillMaxWidth())
                CallButton(enabled = number.isNotEmpty(), onClick = call)
            }
        }
    }
}

/** Contatti che corrispondono a quanto digitato: un tocco li chiama. */
@Composable
private fun Suggestions(items: List<Pair<Contact, PhoneNumber>>, onCall: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { (contact, number) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .combinedClickableCompat(true) { onCall(number.number) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ContactAvatar(contact, size = 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(contact.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${numberTypeLabel(number)} · ${displayNumber(number.number)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                Icon(Icons.Filled.Call, contentDescription = stringResource(R.string.keypad_call), tint = CallGreen, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NumberDisplay(number: String, onDelete: () -> Unit, onClear: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = number.ifEmpty { stringResource(R.string.keypad_hint) },
            style = when {
                number.isEmpty() -> MaterialTheme.typography.headlineSmall
                number.length > 13 -> MaterialTheme.typography.headlineMedium
                else -> MaterialTheme.typography.displaySmall
            },
            color = if (number.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = if (number.isEmpty()) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .alpha(if (number.isEmpty()) 0f else 1f)
                .combinedClickable(
                    enabled = number.isNotEmpty(),
                    role = Role.Button,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onClear()
                    },
                    onClick = onDelete,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Backspace,
                contentDescription = stringResource(R.string.keypad_delete),
                modifier = Modifier.size(36.dp),
            )
        }
    }
}

@Composable
private fun KeyGrid(onKey: (Char) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KEYS.chunked(3).forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key -> KeyButton(key, onKey, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyButton(key: Key, onKey: (Char) -> Unit, modifier: Modifier) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(
                role = Role.Button,
                onLongClick = key.longPress?.let { c ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onKey(c)
                    }
                },
                onClick = { onKey(key.digit) },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(key.digit.toString(), style = MaterialTheme.typography.headlineLarge)
        if (key.letters.isNotEmpty()) {
            Text(key.letters, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CallButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(96.dp)
            .clip(CircleShape)
            .background(if (enabled) CallGreen else CallGreen.copy(alpha = 0.35f))
            .combinedClickableCompat(enabled, onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Call,
            contentDescription = stringResource(R.string.keypad_call),
            tint = Color.White,
            modifier = Modifier.size(48.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(enabled: Boolean, onClick: () -> Unit) =
    combinedClickable(enabled = enabled, role = Role.Button, onClick = onClick)
