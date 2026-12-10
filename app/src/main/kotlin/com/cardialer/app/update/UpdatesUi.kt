package com.cardialer.app.update

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.R
import com.cardialer.app.ui.settings.SettingCard
import com.cardialer.app.ui.settings.SwitchRow
import kotlin.math.roundToInt

@Composable
private fun errorText(e: UpdateError): String = stringResource(
    when (e) {
        UpdateError.NO_REPO -> R.string.update_error_no_repo
        UpdateError.UNAUTHORIZED -> R.string.update_error_unauthorized
        UpdateError.NOT_FOUND -> R.string.update_error_not_found
        UpdateError.NO_APK -> R.string.update_error_no_apk
        UpdateError.NETWORK -> R.string.update_error_network
        UpdateError.INSTALL_FAILED -> R.string.update_error_install
        UpdateError.INSTALL_NOT_ALLOWED -> R.string.update_error_not_allowed
    },
)

@Composable
private fun InstallAction(state: UpdateState, onInstall: () -> Unit) {
    val context = LocalContext.current
    when {
        state.progress != null -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.update_downloading, (state.progress * 100).roundToInt()), style = MaterialTheme.typography.bodyLarge)
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth().heightIn(min = 8.dp))
        }
        state.installing -> Text(stringResource(R.string.update_installing), style = MaterialTheme.typography.bodyLarge)
        state.error == UpdateError.INSTALL_NOT_ALLOWED -> Button(
            onClick = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                }
            },
            modifier = Modifier.heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.update_allow_install), style = MaterialTheme.typography.titleMedium) }
        else -> Button(onClick = onInstall, modifier = Modifier.heightIn(min = 56.dp)) {
            Icon(Icons.Filled.SystemUpdate, contentDescription = null)
            Text(stringResource(R.string.update_install), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/** Barra in cima all'app quando c'è una versione nuova. */
@Composable
fun UpdateBanner(vm: UpdatesViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val dismissed by vm.dismissedBanner.collectAsStateWithLifecycle()
    val latest = state.latest
    if (!state.updateAvailable || latest == null || (dismissed && state.progress == null && !state.installing)) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(32.dp))
        Text(
            stringResource(R.string.update_available, latest.version.toString()),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.weight(1f, fill = false)) { InstallAction(state, vm::install) }
        IconButton(onClick = { vm.dismissedBanner.value = true }, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.voice_cancel))
        }
    }
}

/** Obtainium: gestore di aggiornamenti che segue le release GitHub. */
@Composable
private fun ObtainiumRow(repo: String) {
    val context = LocalContext.current
    Text(stringResource(R.string.update_obtainium_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FilledTonalButton(
        onClick = {
            val add = Intent(Intent.ACTION_VIEW, Uri.parse("obtainium://add/https://github.com/$repo"))
            runCatching { context.startActivity(add) }.onFailure {
                // Obtainium non installato: pagina per scaricarlo.
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(OBTAINIUM_DOWNLOAD))) }
            }
        },
        modifier = Modifier.heightIn(min = 56.dp),
    ) { Text(stringResource(R.string.update_obtainium), style = MaterialTheme.typography.titleMedium) }
}

private const val OBTAINIUM_DOWNLOAD = "https://github.com/ImranR98/Obtainium/releases/latest"

@Composable
fun UpdatesCard(vm: UpdatesViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val checkOnStart by vm.checkOnStart.collectAsStateWithLifecycle()
    val hasToken by vm.hasToken.collectAsStateWithLifecycle()
    var tokenInput by remember { mutableStateOf("") }
    SettingCard {
        Text(stringResource(R.string.update_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.update_current, state.current.toString()) +
                if (state.lastCheckMillis > 0) " · " + stringResource(
                    R.string.update_last_check,
                    DateUtils.getRelativeTimeSpanString(state.lastCheckMillis).toString(),
                ) else "",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val latest = state.latest
        when {
            state.checking -> Text(stringResource(R.string.update_checking), style = MaterialTheme.typography.bodyLarge)
            state.updateAvailable && latest != null -> {
                Text(stringResource(R.string.update_available, latest.version.toString()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                if (latest.notes.isNotBlank()) {
                    Text(latest.notes, style = MaterialTheme.typography.bodyMedium, maxLines = 8, overflow = TextOverflow.Ellipsis)
                }
                InstallAction(state, vm::install)
            }
            latest != null && state.error == null -> Text(stringResource(R.string.update_up_to_date), style = MaterialTheme.typography.bodyLarge)
        }
        state.error?.takeIf { it != UpdateError.INSTALL_NOT_ALLOWED || !state.updateAvailable }?.let {
            Text(errorText(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        FilledTonalButton(onClick = vm::check, enabled = !state.checking, modifier = Modifier.heightIn(min = 56.dp)) {
            Text(stringResource(R.string.update_check_now), style = MaterialTheme.typography.titleMedium)
        }
        SwitchRow(R.string.update_check_on_start, checkOnStart) { vm.setCheckOnStart(it) }
        ObtainiumRow(vm.repo)

        // Il token serve solo se il repository è privato.
        if (state.error != UpdateError.UNAUTHORIZED && !hasToken && !vm.hasBuildToken) return@SettingCard
        Text(
            stringResource(
                when {
                    vm.hasBuildToken -> R.string.update_token_build
                    hasToken -> R.string.update_token_saved
                    else -> R.string.update_token_missing
                },
                vm.repo,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it.trim() },
                singleLine = true,
                label = { Text(stringResource(R.string.update_token_label)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = {
                    vm.saveToken(tokenInput)
                    tokenInput = ""
                },
                enabled = tokenInput.isNotBlank(),
                modifier = Modifier.heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.update_token_save)) }
        }
    }
}
