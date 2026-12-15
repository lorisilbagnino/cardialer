package com.cardialer.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.FilledTonalButton
import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import com.cardialer.app.update.UpdatesCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import com.cardialer.core.model.NumberFormatMode
import com.cardialer.core.model.DialFormats
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.RadioButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cardialer.app.MainViewModel
import com.cardialer.app.R
import com.cardialer.app.ui.scale.LocalUiScaleInfo
import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.CallMode
import com.cardialer.core.model.DataSource
import com.cardialer.core.model.FavoritesLayout
import com.cardialer.core.model.ThemeMode
import kotlin.math.roundToInt

private enum class SettingsPage { MAIN, FYT_LOG, MIC_TEST }

@Composable
fun SettingsScreen(
    settings: AppSettings,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
    deviceStatus: DeviceStatusViewModel = hiltViewModel(),
) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.MAIN) }
    BackHandler(enabled = page != SettingsPage.MAIN) { page = SettingsPage.MAIN }
    when (page) {
        SettingsPage.FYT_LOG -> {
            FytDiagnosticsPage(deviceStatus) { page = SettingsPage.MAIN }
            return
        }
        SettingsPage.MIC_TEST -> {
            MicTestPage { page = SettingsPage.MAIN }
            return
        }
        SettingsPage.MAIN -> Unit
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 960.dp).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { UpdatesCard() }
            item { SupportCard() }
            item { SectionTitle(R.string.settings_calls) }
            item {
                SettingCard {
                    Label(R.string.settings_call_mode)
                    Choices(
                        listOf(
                            CallMode.AUTO to R.string.call_mode_auto,
                            CallMode.BLUETOOTH to R.string.call_mode_bluetooth,
                            CallMode.STANDALONE_SIM to R.string.call_mode_sim,
                        ),
                        settings.callMode,
                        viewModel::setCallMode,
                    )
                    Text(
                        stringResource(R.string.settings_call_mode_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item { NumberFormatCard(settings, viewModel) }
            item { SimChoiceCard() }
            item { IncomingCallCard(settings, viewModel) }
            item { CallOverlayCard(settings, viewModel) }
            item { VoiceDialCard(settings, viewModel) }
            item { DrivingCard(settings, viewModel) }
            item { LookupCard(settings, viewModel) }
            item { DefaultDialerCard(deviceStatus) }
            item { CallChannelsCard(deviceStatus) { page = SettingsPage.FYT_LOG } }
            item { HeadUnitCard() }
            item { CallAudioCard(deviceStatus.audio) { page = SettingsPage.MIC_TEST } }

            item { SectionTitle(R.string.settings_contacts) }
            item {
                SettingCard {
                    listOf(
                        DataSource.BLUETOOTH_PHONE to R.string.source_bluetooth,
                        DataSource.DEVICE to R.string.source_device,
                        DataSource.GOOGLE to R.string.source_google,
                    ).forEach { (source, label) ->
                        SwitchRow(label, source in settings.contactSources) {
                            viewModel.setContactSourceEnabled(source, it)
                        }
                    }
                }
            }

            item { SectionTitle(R.string.settings_appearance) }
            item { LanguageCard() }
            item {
                SettingCard {
                    Label(R.string.settings_theme)
                    Choices(
                        listOf(
                            ThemeMode.AUTO to R.string.theme_auto,
                            ThemeMode.LIGHT to R.string.theme_light,
                            ThemeMode.DARK to R.string.theme_dark,
                            ThemeMode.HEADLIGHTS to R.string.theme_headlights,
                            ThemeMode.SUN to R.string.theme_sun,
                        ),
                        settings.themeMode,
                        viewModel::setThemeMode,
                    )
                    if (settings.themeMode == ThemeMode.SUN) SunThemeInfo()
                    if (settings.themeMode == ThemeMode.HEADLIGHTS) {
                        val headlights by viewModel.headlightsOn.collectAsStateWithLifecycle()
                        Text(
                            stringResource(
                                when (headlights) {
                                    true -> R.string.theme_headlights_on
                                    false -> R.string.theme_headlights_off
                                    null -> R.string.theme_headlights_unknown
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { AccentColorCard(settings.accentColor, viewModel::setAccentColor) }
            item { UiScaleCard(settings, viewModel) }
            item {
                SettingCard {
                    Label(R.string.settings_favorites_layout)
                    Choices(
                        listOf(FavoritesLayout.GRID to R.string.layout_grid, FavoritesLayout.LIST to R.string.layout_list),
                        settings.favoritesLayout,
                        viewModel::setFavoritesLayout,
                    )
                    SwitchRow(R.string.favorites_show_frequent, settings.showFrequent) { viewModel.setShowFrequent(it) }
                    SwitchRow(R.string.favorites_per_phone, settings.favoritesPerPhone) { viewModel.setFavoritesPerPhone(it) }
                    Text(
                        stringResource(R.string.favorites_per_phone_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item { SectionTitle(R.string.settings_device) }
            item { DeviceInfoCard() }
        }
    }
}

@Composable
private fun UiScaleCard(settings: AppSettings, viewModel: MainViewModel) {
    val info = LocalUiScaleInfo.current
    SettingCard {
        Label(R.string.settings_ui_scale)
        SwitchRow(
            label = R.string.settings_ui_scale_auto,
            labelArg = (info.autoScale * 100).roundToInt(),
            checked = settings.uiScale == null,
        ) { auto -> viewModel.setUiScale(if (auto) null else info.autoScale) }

        // Il valore si applica al rilascio: cambiare la scala durante il trascinamento
        // ridisegnerebbe lo slider sotto il dito.
        if (settings.uiScale != null) {
            PercentSlider(
                initial = settings.uiScale!!,
                range = AppSettings.MIN_UI_SCALE..AppSettings.MAX_UI_SCALE,
                onCommit = viewModel::setUiScale,
            )
        }
        Label(R.string.settings_font_scale)
        PercentSlider(
            initial = settings.fontScale,
            range = AppSettings.MIN_FONT_SCALE..AppSettings.MAX_FONT_SCALE,
            onCommit = viewModel::setFontScale,
        )
    }
}

@Composable
private fun LanguageCard() {
    var current by remember { mutableStateOf(AppLanguage.current()) }
    SettingCard {
        Label(R.string.settings_language)
        val options = listOf("" to stringResource(R.string.language_auto)) + APP_LANGUAGES
        options.forEach { (tag, name) ->
            RadioRow(name, selected = current == tag) {
                current = tag
                AppLanguage.set(tag)
            }
        }
    }
}

@Composable
private fun NumberFormatCard(settings: AppSettings, viewModel: MainViewModel) {
    val cc = DialFormats.countryCode(settings.countryPrefix)
    var prefix by remember(settings.countryPrefix) { mutableStateOf(settings.countryPrefix) }
    val prefixValid = DialFormats.countryCode(prefix) != null
    SettingCard {
        Label(R.string.settings_country_prefix)
        OutlinedTextField(
            value = prefix,
            onValueChange = { text ->
                prefix = text.filter { it.isDigit() || it == '+' }.take(5)
                if (DialFormats.countryCode(prefix) != null) viewModel.setCountryPrefix("+" + DialFormats.countryCode(prefix))
            },
            singleLine = true,
            isError = !prefixValid,
            textStyle = MaterialTheme.typography.titleLarge,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            supportingText = {
                Text(stringResource(if (prefixValid) R.string.settings_country_prefix_desc else R.string.settings_country_prefix_invalid))
            },
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
        )
        Label(R.string.settings_number_format)
        val sample = "${cc ?: "39"} 333 1234567"
        listOf(
            NumberFormatMode.AUTO to stringResource(R.string.format_auto),
            NumberFormatMode.AS_SAVED to stringResource(R.string.format_as_saved),
            NumberFormatMode.INTERNATIONAL_PLUS to stringResource(R.string.format_plus, "+$sample"),
            NumberFormatMode.INTERNATIONAL_00 to stringResource(R.string.format_00, "00$sample"),
            NumberFormatMode.NATIONAL to stringResource(R.string.format_national, "333 1234567"),
        ).forEach { (mode, label) ->
            RadioRow(label, selected = settings.numberFormatMode == mode) { viewModel.setNumberFormatMode(mode) }
        }
    }
}

@Composable
internal fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PercentSlider(initial: Float, range: ClosedFloatingPointRange<Float>, onCommit: (Float) -> Unit) {
    var value by remember(initial) { mutableFloatStateOf(initial) }
    val steps = ((range.endInclusive - range.start) / 0.05f).roundToInt() - 1
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Slider(
            value = value,
            onValueChange = { value = it },
            onValueChangeFinished = { onCommit(value) },
            valueRange = range,
            steps = steps,
            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
        )
        Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium, modifier = Modifier.widthIn(min = 64.dp))
    }
}

@Composable
private fun DeviceInfoCard() {
    val context = LocalContext.current
    val device = remember { readDeviceInfo(context) }
    val scale = LocalUiScaleInfo.current
    val d = scale.display
    val yes = stringResource(R.string.yes)
    val no = stringResource(R.string.no)
    SettingCard {
        InfoRow(R.string.device_model, device.model)
        InfoRow(R.string.device_android, device.android)
        InfoRow(R.string.device_screen, "${d.widthPx}×${d.heightPx} px · ${d.densityDpi} dpi")
        InfoRow(
            R.string.device_ui_area,
            "${(d.longSideDp / scale.scale).roundToInt()}×${(d.shortSideDp / scale.scale).roundToInt()} dp · " +
                "${(scale.scale * 100).roundToInt()}%",
        )
        InfoRow(R.string.device_telephony, if (device.hasTelephony) "$yes · ${device.simState ?: "?"}" else no)
        InfoRow(R.string.device_bluetooth, if (device.hasBluetooth) yes else no)
    }
}

@Composable
private fun SectionTitle(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 8.dp),
    )
}

@Composable
internal fun SettingCard(content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            content()
        }
    }
}

@Composable
private fun Label(@StringRes text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.titleLarge)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Choices(options: List<Pair<T, Int>>, selected: T, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                modifier = Modifier.heightIn(min = 56.dp),
            ) {
                Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun SwitchRow(@StringRes label: Int, checked: Boolean, labelArg: Int? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (labelArg != null) stringResource(label, labelArg) else stringResource(label),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun InfoRow(@StringRes label: Int, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.4f))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.6f))
    }
}

/** Stato del tema "Tramonto" e richiesta della posizione, se manca. */
@Composable
private fun SunThemeInfo() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(com.cardialer.app.ui.theme.SunLocation.hasPermission(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val night = com.cardialer.app.ui.theme.rememberSunNight()
    Text(
        stringResource(if (night) R.string.theme_sun_now_dark else R.string.theme_sun_now_light),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (!granted) {
        Text(stringResource(R.string.theme_sun_location), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FilledTonalButton(
            onClick = { permission.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION) },
            modifier = Modifier.heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.theme_sun_allow)) }
    }
}
