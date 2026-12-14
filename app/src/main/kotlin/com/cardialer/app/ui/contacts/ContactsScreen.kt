package com.cardialer.app.ui.contacts

import com.cardialer.app.ui.common.displayNumber
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.R
import com.cardialer.app.ui.common.ContactAvatar
import com.cardialer.app.ui.common.numberTypeLabel
import com.cardialer.app.ui.common.placeCall
import com.cardialer.core.model.Contact
import com.cardialer.core.model.DataSource
import kotlinx.coroutines.launch

@Composable
fun ContactsScreen(modifier: Modifier = Modifier, viewModel: ContactsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasContactsPermission()) }
    LifecycleResumeEffect(Unit) {
        val now = context.hasContactsPermission()
        if (now && !granted) viewModel.refresh()
        granted = now
        onPauseOrDispose { }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        if (it) viewModel.refresh()
    }

    if (!granted) {
        PermissionRequest(modifier) { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) }
        return
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val favoriteKeys by viewModel.favoriteKeys.collectAsStateWithLifecycle()
    var sheetContact by remember { mutableStateOf<Contact?>(null) }

    Column(modifier.fillMaxSize().padding(start = 16.dp, top = 16.dp, end = 8.dp)) {
        SearchBar(query, viewModel::setQuery, viewModel::setVoiceQuery)
        when {
            state.loading -> Unit
            state.totalContacts == 0 -> Message(Icons.Filled.Contacts, R.string.contacts_none)
            state.rows.isEmpty() -> Message(Icons.Filled.SearchOff, R.string.contacts_no_results)
            else -> ContactList(
                state = state,
                onCall = { contact -> contact.defaultNumber?.let { placeCall(context, it.number) } },
                onShowNumbers = { sheetContact = it },
            )
        }
    }

    sheetContact?.let { shown ->
        // Riprende il contatto aggiornato (es. dopo aver cambiato il numero predefinito).
        val live = state.rows.firstNotNullOfOrNull { (it as? ContactRow.Item)?.contact?.takeIf { c -> c.key == shown.key && c.id == shown.id } } ?: shown
        NumbersSheet(
            contact = live,
            onDismiss = { sheetContact = null },
            onCall = { number ->
                sheetContact = null
                placeCall(context, number)
            },
            onSetDefault = { number -> viewModel.setPreferredNumber(live, number) },
            isFavorite = live.key in favoriteKeys,
            onToggleFavorite = { viewModel.toggleFavorite(live) },
        )
    }
}

private fun Context.hasContactsPermission() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

@Composable
private fun SearchBar(query: String, onQuery: (String) -> Unit, onVoice: (String) -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val prompt = stringResource(R.string.voice_prompt)
    val voiceIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    }
    val voiceAvailable = remember { voiceIntent.resolveActivity(context.packageManager) != null }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !text.isNullOrBlank()) {
            focus.clearFocus()
            onVoice(text)
        }
    }

    Row(
        Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = MaterialTheme.typography.titleLarge,
            placeholder = { Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.titleLarge) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(32.dp)) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.search_clear), modifier = Modifier.size(32.dp))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            shape = RoundedCornerShape(32.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
        )
        if (voiceAvailable) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .combinedClickableButton {
                        voiceIntent.putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
                        runCatching { voiceLauncher.launch(voiceIntent) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Mic,
                    contentDescription = stringResource(R.string.voice_search),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
    }
}

@Composable
private fun ContactList(
    state: ContactsUiState,
    onCall: (Contact) -> Unit,
    onShowNumbers: (Contact) -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(state.rows, key = { it.key }, contentType = { it::class }) { row ->
                when (row) {
                    is ContactRow.Header -> Text(
                        row.letter.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
                    )
                    is ContactRow.Item -> ContactItem(row.contact, onCall, onShowNumbers)
                }
            }
        }
        if (state.sections.size > 1) {
            AlphabetIndex(state.sections.map { it.first }) { i ->
                scope.launch { listState.scrollToItem(state.sections[i].second) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContactItem(contact: Contact, onCall: (Contact) -> Unit, onShowNumbers: (Contact) -> Unit) {
    val number = contact.defaultNumber
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                role = Role.Button,
                onClick = { onCall(contact) },
                onLongClick = { onShowNumbers(contact) },
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ContactAvatar(contact)
        Column(Modifier.weight(1f)) {
            Text(contact.displayName, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (number != null) {
                Text(
                    "${numberTypeLabel(number)} · ${displayNumber(number.number)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (contact.numbers.size > 1) {
            Text(
                "+${contact.numbers.size - 1}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        if (contact.source == DataSource.BLUETOOTH_PHONE) {
            Icon(
                Icons.Filled.Bluetooth,
                contentDescription = stringResource(R.string.source_bluetooth),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** Indice laterale A–Z: si tocca o si trascina per saltare alla lettera. */
@Composable
private fun AlphabetIndex(letters: List<Char>, onSelect: (Int) -> Unit) {
    var active by remember { mutableIntStateOf(-1) }
    Column(
        Modifier
            .width(48.dp)
            .fillMaxHeight()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .pointerInput(letters) {
                fun select(y: Float) {
                    val i = (y / size.height * letters.size).toInt().coerceIn(0, letters.lastIndex)
                    if (i != active) {
                        active = i
                        onSelect(i)
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    select(down.position.y)
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { change ->
                            select(change.position.y)
                            change.consume()
                        }
                    } while (event.changes.any { it.pressed })
                    active = -1
                }
            },
    ) {
        // Le lettere si rimpiccioliscono se l'altezza non basta (schermi bassi o scala alta).
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val perLetter = maxHeight / letters.size
            val fontSize = with(LocalDensity.current) { (perLetter * 0.75f).coerceAtMost(18.dp).toSp() }
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                letters.forEachIndexed { i, letter ->
                    Text(
                        letter.toString(),
                        fontSize = fontSize,
                        lineHeight = fontSize,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (i == active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRequest(modifier: Modifier, onRequest: () -> Unit) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Icon(Icons.Filled.Contacts, contentDescription = null, modifier = Modifier.size(72.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.contacts_permission_text), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Button(onClick = onRequest, modifier = Modifier.heightIn(min = 64.dp), contentPadding = PaddingValues(horizontal = 32.dp)) {
            Text(stringResource(R.string.contacts_permission_button), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Message(icon: androidx.compose.ui.graphics.vector.ImageVector, text: Int) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(text), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableButton(onClick: () -> Unit) =
    combinedClickable(role = Role.Button, onClick = onClick)
