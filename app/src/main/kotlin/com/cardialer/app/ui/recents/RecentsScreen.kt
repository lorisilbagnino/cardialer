package com.cardialer.app.ui.recents

import com.cardialer.app.ui.common.displayNumber
import com.cardialer.app.ui.common.originOf
import com.cardialer.app.ui.common.originText
import com.cardialer.core.data.OnlineMatch
import android.Manifest
import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.R
import com.cardialer.app.call.formatDuration
import com.cardialer.app.ui.common.ContactAvatar
import com.cardialer.app.ui.common.PermissionGate
import com.cardialer.app.ui.common.placeCall
import com.cardialer.app.ui.contacts.NumbersSheet
import com.cardialer.core.model.CallDirection
import com.cardialer.core.model.Contact
import com.cardialer.core.model.DataSource
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

@Composable
fun RecentsScreen(modifier: Modifier = Modifier, viewModel: RecentsViewModel = hiltViewModel()) {
    DisposableEffect(Unit) {
        viewModel.markSeen()
        onDispose { viewModel.markSeen() }
    }
    PermissionGate(Manifest.permission.READ_CALL_LOG, Icons.Filled.History, R.string.recents_permission_text, onGranted = viewModel::refresh) {
        Recents(modifier, viewModel)
    }
}

@Composable
private fun Recents(modifier: Modifier, viewModel: RecentsViewModel) {
    val context = LocalContext.current
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<Contact?>(null) }
    var save by remember { mutableStateOf<RecentsRow.Item?>(null) }
    val sync by viewModel.sync.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize().padding(start = 16.dp, top = 16.dp, end = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                RecentsFilter.ALL to R.string.recents_all,
                RecentsFilter.MISSED to R.string.recents_missed,
                RecentsFilter.INCOMING to R.string.recents_incoming,
                RecentsFilter.OUTGOING to R.string.recents_outgoing,
            ).forEach { (f, label) ->
                FilterChip(
                    selected = filter == f,
                    onClick = { viewModel.setFilter(f) },
                    label = { Text(stringResource(label), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp)) },
                )
            }
        }
            SyncButton(sync, onRefresh = viewModel::syncNow)
        }
        sync?.let { state ->
            SyncStatusLine(state)
            SyncProblemBanner(state, report = viewModel::syncReport, onDismiss = viewModel::dismissSyncProblem)
        }
        if (!ui.loading && ui.rows.isEmpty()) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.recents_none), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            }
        } else {
            val listState = rememberLazyListState()
            // Nuove chiamate (o un download) in cima: si torna all'inizio invece di restare più in basso.
            val newest = ui.rows.firstOrNull { it is RecentsRow.Item }?.key
            LaunchedEffect(newest) { listState.scrollToItem(0) }
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
                items(ui.rows, key = { it.key }) { row ->
                    when (row) {
                        is RecentsRow.Day -> Text(
                            dayLabel(row.date),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
                        )
                        is RecentsRow.Item -> RecentItem(
                            row,
                            online = remember(row.key) { if (row.name == null) viewModel.cachedOnline(row.entry.number) else null },
                            onCall = { placeCall(context, row.entry.number) },
                            onLongPress = { if (row.contact != null) sheet = row.contact else if (row.entry.number.isNotBlank()) save = row },
                        )
                    }
                }
            }
        }
    }

    save?.let { row ->
        SaveContactDialog(
            number = row.entry.number,
            suggestedName = row.name ?: viewModel.cachedOnline(row.entry.number)?.name.orEmpty(),
            onDismiss = { save = null },
            onSave = { name ->
                save = null
                viewModel.saveContact(context.applicationContext, name, row.entry.number)
            },
        )
    }

    sheet?.let { c ->
        NumbersSheet(
            contact = c,
            onDismiss = { sheet = null },
            onCall = { number ->
                sheet = null
                placeCall(context, number)
            },
            onSetDefault = {},
        )
    }
}

@Composable
private fun dayLabel(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> stringResource(R.string.recents_today)
        today.minusDays(1) -> stringResource(R.string.recents_yesterday)
        else -> date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentItem(row: RecentsRow.Item, online: OnlineMatch?, onCall: () -> Unit, onLongPress: () -> Unit) {
    val context = LocalContext.current
    val e = row.entry
    val missed = e.direction == CallDirection.MISSED || e.direction == CallDirection.REJECTED
    val shownName = row.name ?: online?.name
    val name = shownName ?: displayNumber(e.number).ifEmpty { stringResource(R.string.call_unknown_number) }
    // Per i numeri sconosciuti: da dove arrivano ("Fisso · Brescia").
    val origin = remember(e.number, row.name) { if (row.name == null) originOf(e.number)?.let { originText(context.resources, it) } else null }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(role = Role.Button, onClick = onCall, onLongClick = if (e.number.isNotBlank()) onLongPress else null)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ContactAvatar(row.contact ?: Contact(e.number, name, emptyList(), DataSource.DEVICE))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (row.count > 1) CountBadge(row.count, missed)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    when (e.direction) {
                        CallDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
                        CallDirection.INCOMING -> Icons.AutoMirrored.Filled.CallReceived
                        else -> Icons.AutoMirrored.Filled.CallMissed
                    },
                    contentDescription = null,
                    tint = when (e.direction) {
                        CallDirection.OUTGOING -> Color(0xFF42A5F5)
                        CallDirection.INCOMING -> Color(0xFF66BB6A)
                        else -> MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.size(20.dp),
                )
                val time = DateFormat.getTimeFormat(context).format(Date(e.timestampMillis))
                val detail = buildString {
                    if (shownName != null) append(displayNumber(e.number)).append(" · ")
                    if (origin != null) append(origin).append(" · ")
                    append(time)
                    if (e.durationSeconds > 0) append(" · ").append(formatDuration(e.durationSeconds))
                }
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Numero di chiamate raggruppate nella riga (×3). */
@Composable
private fun CountBadge(count: Int, missed: Boolean) {
    val colors = MaterialTheme.colorScheme
    Text(
        "×$count",
        style = MaterialTheme.typography.titleMedium,
        color = if (missed) colors.onError else colors.onSecondaryContainer,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (missed) colors.error else colors.secondaryContainer)
            .padding(horizontal = 10.dp, vertical = 2.dp),
    )
}
