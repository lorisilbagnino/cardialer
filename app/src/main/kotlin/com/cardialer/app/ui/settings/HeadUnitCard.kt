package com.cardialer.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cardialer.app.R
import com.cardialer.app.crash.GitHubIssue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Famiglia dell'autoradio riconosciuta e invio della diagnostica per supportarne di nuove. */
@Composable
fun HeadUnitCard() {
    val context = LocalContext.current
    val report by produceState<HeadUnitReport?>(null) {
        value = withContext(Dispatchers.IO) { HeadUnitProbe.run(context.applicationContext) }
    }
    var details by remember { mutableStateOf(false) }
    SettingCard {
        Text(stringResource(R.string.head_unit_title), style = MaterialTheme.typography.titleLarge)
        val r = report
        val text = when {
            r == null -> stringResource(R.string.head_unit_probing)
            r.families.isEmpty() -> stringResource(R.string.head_unit_unknown)
            r.supported -> stringResource(R.string.head_unit_supported, r.families.joinToString { it.label })
            else -> stringResource(R.string.head_unit_unsupported, r.families.joinToString { it.label })
        }
        Text(text, style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.head_unit_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (details && r != null) {
            Text(
                (r.summary() + "\n" + r.details().take(MAX_SHOWN_LINES).joinToString("\n")).trimEnd(),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = { details = !details }, enabled = r != null, modifier = Modifier.heightIn(min = 56.dp)) {
            Text(stringResource(if (details) R.string.head_unit_hide else R.string.head_unit_show), style = MaterialTheme.typography.titleMedium)
        }
        FilledTonalButton(
            enabled = r != null,
            onClick = {
                val rep = r ?: return@FilledTonalButton
                val title = "Autoradio: ${rep.families.joinToString { it.label }.ifEmpty { "non riconosciuta" }}"
                // Il testo completo va negli appunti: la segnalazione via indirizzo ha un limite di lunghezza.
                val full = rep.summary() + "\n" + rep.details().joinToString("\n")
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(title, full))
                val (uri, omitted) = GitHubIssue.logUri(context, title, rep.details(), summary = rep.summary())
                Toast.makeText(
                    context,
                    if (omitted > 0) context.getString(R.string.head_unit_trimmed, omitted) else context.getString(R.string.head_unit_copied),
                    Toast.LENGTH_LONG,
                ).show()
                GitHubIssue.open(context, uri)
            },
            modifier = Modifier.heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.head_unit_send), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

private const val MAX_SHOWN_LINES = 80
