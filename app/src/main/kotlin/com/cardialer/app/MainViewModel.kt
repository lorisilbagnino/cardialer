package com.cardialer.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardialer.core.data.SettingsRepository
import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.CallMode
import com.cardialer.core.model.DataSource
import com.cardialer.core.model.FavoritesLayout
import com.cardialer.core.model.NumberFormatMode
import com.cardialer.core.model.ThemeMode
import com.cardialer.telephony.api.VehicleSignals
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    vehicle: VehicleSignals,
) : ViewModel() {
    val headlightsOn: StateFlow<Boolean?> = vehicle.headlightsOn


    /** `null` finché le impostazioni non sono state lette (evita lo sfarfallio di tema e scala). */
    val settings: StateFlow<AppSettings?> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _dialRequest = MutableStateFlow<String?>(null)
    /** Numero arrivato da un'altra app (link tel:, azione "componi"): apre il tastierino. */
    val dialRequest: StateFlow<String?> = _dialRequest.asStateFlow()

    fun onDialRequest(number: String) {
        _dialRequest.value = number
    }

    fun consumeDialRequest() {
        _dialRequest.value = null
    }

    fun setCallMode(mode: CallMode) = update { setCallMode(mode) }
    fun setCountryPrefix(prefix: String) = update { setCountryPrefix(prefix) }
    fun setNumberFormatMode(mode: NumberFormatMode) = update { setNumberFormatMode(mode) }
    fun setUiScale(scale: Float?) = update { setUiScale(scale) }
    fun setFontScale(scale: Float) = update { setFontScale(scale) }
    fun setThemeMode(mode: ThemeMode) = update { setThemeMode(mode) }
    fun setAccentColor(argb: Long) = update { setAccentColor(argb) }
    fun setFavoritesLayout(layout: FavoritesLayout) = update { setFavoritesLayout(layout) }
    fun setCallOverlay(enabled: Boolean) = update { setCallOverlay(enabled) }
    fun setVoiceDialSpeech(enabled: Boolean) = update { setVoiceDialSpeech(enabled) }
    fun setVoiceDialAutoCall(enabled: Boolean) = update { setVoiceDialAutoCall(enabled) }
    fun setContactSourceEnabled(source: DataSource, enabled: Boolean) =
        update { setContactSourceEnabled(source, enabled) }

    private fun update(block: suspend SettingsRepository.() -> Unit) {
        viewModelScope.launch { settingsRepository.block() }
    }
}
