package com.cardialer.app.ui.recents

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cardialer.app.R
import com.cardialer.app.crash.GitHubIssue
import com.cardialer.telephony.api.PhoneSyncState
import com.cardialer.telephony.api.SyncPhase
import com.cardialer.telephony.api.SyncProblem
import java.util.Date

/** Pulsante "aggiorna" con lo stato del download dal telefono. */
@Composable
fun SyncButton(state: PhoneSyncState?, onRefresh: () -> Unit) {
    val busy = state != null && state.phase != SyncPhase.IDLE
    FilledTonalIconButton(onClick = onRefresh, enabled = !busy, modifier = Modifier.size(56.dp)) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
        } else {
            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.sync_refresh), modifier = Modifier.size(30.dp))
        }
    }
}

@Composable
fun SyncStatusLine(state: PhoneSyncState) {
    val context = LocalContext.current
    val text = when (state.phase) {
        SyncPhase.REQUESTED -> stringResource(R.string.sync_requested)
        SyncPhase.CONTACTS -> stringResource(R.string.sync_contacts, state.received)
        SyncPhase.CALL_LOG -> stringResource(R.string.sync_calls, state.received)
        SyncPhase.IDLE -> when (val last = state.lastSyncMillis) {
            null -> stringResource(if (state.connected) R.string.sync_never else R.string.sync_no_phone)
            else -> buildString {
                append(stringResource(R.string.sync_done, state.calls ?: 0, state.contacts ?: 0, whenText(context, last)))
                if (!state.connected) append(" · ").append(stringResource(R.string.sync_no_phone))
            }
        }
    }
    val prefix = state.phoneName?.takeIf { state.connected }?.let { "$it · " }.orEmpty()
    Text(
        prefix + text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 12.dp),
    )
}

private fun whenText(context: Context, millis: Long): String =
    if (DateUtils.isToday(millis)) DateFormat.getTimeFormat(context).format(Date(millis))
    else DateFormat.getDateFormat(context).format(Date(millis)) + " " + DateFormat.getTimeFormat(context).format(Date(millis))

/** Avviso quando il download dal telefono sembra sbagliato, con l'invio della diagnostica. */
@Composable
fun SyncProblemBanner(state: PhoneSyncState, report: () -> String, onDismiss: () -> Unit) {
    val problem = state.problem ?: return
    val context = LocalContext.current
    val message = when (problem) {
        SyncProblem.NO_RESPONSE -> stringResource(R.string.sync_problem_no_response)
        SyncProblem.EMPTY_CALL_LOG -> stringResource(R.string.sync_problem_empty_log)
        SyncProblem.UNKNOWN_CALL_TYPES -> stringResource(R.string.sync_problem_unknown_types)
        SyncProblem.MISSED_CALLS_STALE -> state.newestMissedMillis
            ?.let { stringResource(R.string.sync_problem_missed_stale, DateFormat.getDateFormat(context).format(Date(it))) }
            ?: stringResource(R.string.sync_problem_missed_none)
    }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.errorContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = colors.onErrorContainer)
            Column(Modifier.weight(1f)) {
                Text(message, style = MaterialTheme.typography.titleMedium, color = colors.onErrorContainer)
                Text(stringResource(R.string.sync_problem_hint), style = MaterialTheme.typography.bodyMedium, color = colors.onErrorContainer)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(stringResource(R.string.sync_ignore), style = MaterialTheme.typography.titleMedium, color = colors.onErrorContainer)
            }
            FilledTonalButton(
                onClick = {
                    val (uri, _) = GitHubIssue.logUri(context, "Diagnostica registro (${problem.name})", emptyList(), summary = report())
                    GitHubIssue.open(context, uri)
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.sync_send), style = MaterialTheme.typography.titleMedium) }
        }
    }
}
