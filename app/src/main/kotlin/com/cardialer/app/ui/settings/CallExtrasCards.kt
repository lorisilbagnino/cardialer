package com.cardialer.app.ui.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.cardialer.telephony.aosp.SimSelection
import com.cardialer.telephony.aosp.PhoneAccounts
import com.cardialer.app.BuildConfig
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.Icons
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilledTonalButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.cardialer.app.MainViewModel
import com.cardialer.app.R
import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.IncomingCallDisplay

@Composable
fun IncomingCallCard(settings: AppSettings, viewModel: MainViewModel) {
    SettingCard {
        Text(stringResource(R.string.incoming_title), style = MaterialTheme.typography.titleLarge)
        listOf(
            IncomingCallDisplay.FULL_SCREEN to R.string.incoming_full_screen,
            IncomingCallDisplay.WINDOW to R.string.incoming_window,
            IncomingCallDisplay.NONE to R.string.incoming_none,
        ).forEach { (value, label) ->
            RadioRow(stringResource(label), selected = settings.incomingCallDisplay == value) { viewModel.setIncomingCallDisplay(value) }
        }
        RingtoneSettings(settings, viewModel)
        SwitchRow(R.string.incoming_notification, settings.incomingNotification) { viewModel.setIncomingNotification(it) }
        Text(
            stringResource(R.string.incoming_notification_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SwitchRow(R.string.always_on, settings.alwaysOn) { viewModel.setAlwaysOn(it) }
        Text(
            stringResource(R.string.always_on_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RingtoneSettings(settings: AppSettings, viewModel: MainViewModel) {
    val context = LocalContext.current
    val playing by viewModel.ringtonePlaying.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        @Suppress("DEPRECATION")
        val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (result.resultCode == Activity.RESULT_OK) viewModel.setRingtoneUri(uri?.toString())
    }
    SwitchRow(R.string.ringtone_own, settings.ownRingtone) { viewModel.setOwnRingtone(it) }
    Text(
        stringResource(R.string.ringtone_own_desc),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (!settings.ownRingtone) return
    val name = remember(settings.ringtoneUri) {
        settings.ringtoneUri?.let { runCatching { RingtoneManager.getRingtone(context, Uri.parse(it))?.getTitle(context) }.getOrNull() }
    } ?: stringResource(R.string.ringtone_builtin)
    Text(stringResource(R.string.ringtone_sound, name), style = MaterialTheme.typography.bodyLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilledTonalButton(
            onClick = {
                val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, settings.ringtoneUri?.let(Uri::parse))
                runCatching { picker.launch(intent) }
                    .onFailure { Toast.makeText(context, R.string.ringtone_picker_missing, Toast.LENGTH_LONG).show() }
            },
            modifier = Modifier.heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.ringtone_choose)) }
        if (settings.ringtoneUri != null) {
            FilledTonalButton(onClick = { viewModel.setRingtoneUri(null) }, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(stringResource(R.string.ringtone_builtin))
            }
        }
        FilledTonalButton(onClick = { viewModel.testRingtone(settings.ringtoneUri) }, modifier = Modifier.heightIn(min = 56.dp)) {
            Text(stringResource(if (playing) R.string.mic_stop else R.string.ringtone_test))
        }
    }
}

@Composable
fun CallOverlayCard(settings: AppSettings, viewModel: MainViewModel) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val allowed = remember(tick) { Settings.canDrawOverlays(context) }
    SettingCard {
        Text(stringResource(R.string.overlay_title), style = MaterialTheme.typography.titleLarge)
        SwitchRow(R.string.overlay_enabled, settings.callOverlay) { viewModel.setCallOverlay(it) }
        Text(
            stringResource(R.string.overlay_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (settings.callOverlay && !allowed) {
            Text(stringResource(R.string.overlay_permission_missing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            Button(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                        )
                    }
                },
                modifier = Modifier.heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.overlay_permission_grant), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

@Composable
fun VoiceDialCard(settings: AppSettings, viewModel: MainViewModel) {
    SettingCard {
        Text(stringResource(R.string.voice_dial), style = MaterialTheme.typography.titleLarge)
        SwitchRow(R.string.voice_setting_speech, settings.voiceDialSpeech) { viewModel.setVoiceDialSpeech(it) }
        SwitchRow(R.string.voice_setting_auto_call, settings.voiceDialAutoCall) { viewModel.setVoiceDialAutoCall(it) }
        Text(
            stringResource(R.string.voice_setting_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun DrivingCard(settings: AppSettings, viewModel: MainViewModel) {
    SettingCard {
        Text(stringResource(R.string.driving_title), style = MaterialTheme.typography.titleLarge)
        SwitchRow(R.string.driving_announce, settings.announceCaller) { viewModel.setAnnounceCaller(it) }
        Text(stringResource(R.string.driving_auto_answer), style = MaterialTheme.typography.bodyLarge)
        listOf(0, 5, 10, 15).forEach { seconds ->
            RadioRow(
                if (seconds == 0) stringResource(R.string.driving_auto_answer_off) else stringResource(R.string.driving_auto_answer_after, seconds),
                selected = settings.autoAnswerSeconds == seconds,
            ) { viewModel.setAutoAnswerSeconds(seconds) }
        }
        SwitchRow(R.string.driving_steering_voice, settings.steeringVoiceKey) { viewModel.setSteeringVoiceKey(it) }
        Text(
            stringResource(R.string.driving_keys_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Ricerca online dei numeri non in rubrica (Google Places, chiave dell'utente). */
@Composable
fun LookupCard(settings: AppSettings, viewModel: MainViewModel) {
    val context = LocalContext.current
    SettingCard {
        Text(stringResource(R.string.lookup_title), style = MaterialTheme.typography.titleLarge)
        SwitchRow(R.string.lookup_enable, settings.onlineLookup) { viewModel.setOnlineLookup(it) }
        Text(
            stringResource(R.string.lookup_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (settings.onlineLookup) {
            var key by remember { mutableStateOf(settings.placesApiKey) }
            OutlinedTextField(
                value = key,
                onValueChange = {
                    key = it
                    viewModel.setPlacesApiKey(it)
                },
                label = { Text(stringResource(R.string.lookup_key)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            FilledTonalButton(
                onClick = {
                    viewModel.clearLookupCache()
                    Toast.makeText(context, R.string.lookup_cleared, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.lookup_clear), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** Donazioni: apre la pagina Ko-fi nel browser. */
@Composable
fun SupportCard() {
    val context = LocalContext.current
    SettingCard {
        Text(stringResource(R.string.support_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.support_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.DONATE_URL))) }
                    .onFailure { Toast.makeText(context, R.string.crash_no_browser, Toast.LENGTH_LONG).show() }
            },
            modifier = Modifier.heightIn(min = 56.dp),
        ) {
            Icon(Icons.Filled.Coffee, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.support_button), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Doppia SIM: con quale SIM chiamare (visibile solo se l'autoradio ne ha almeno due). */
@Composable
fun SimChoiceCard() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val sims = remember(tick) { PhoneAccounts.sims(context) }
    if (sims.size < 2) return
    var selected by remember { mutableStateOf(SimSelection.get(context)?.takeIf { key -> sims.any { it.key == key } }) }
    SettingCard {
        Text(stringResource(R.string.sim_choice_title), style = MaterialTheme.typography.titleLarge)
        RadioRow(stringResource(R.string.sim_choice_android), selected = selected == null) {
            selected = null
            SimSelection.set(context, null)
        }
        sims.forEach { sim ->
            RadioRow(sim.label, selected = selected == sim.key) {
                selected = sim.key
                SimSelection.set(context, sim.key)
            }
        }
        Text(
            stringResource(R.string.sim_choice_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
