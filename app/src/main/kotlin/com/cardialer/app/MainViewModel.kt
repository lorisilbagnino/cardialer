package com.cardialer.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardialer.core.data.SettingsRepository
import com.cardialer.core.model.IncomingCallDisplay
import com.cardialer.app.call.CallRinger
import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.CallMode
import com.cardialer.core.model.DataSource
import com.cardialer.core.model.FavoritesLayout
import com.cardialer.core.model.NumberFormatMode
import com.cardialer.core.model.ThemeMode
import com.cardialer.telephony.api.VehicleSignals
import com.cardialer.core.data.CallLogRepository
import com.cardialer.core.model.CallDirection
import kotlinx.coroutines.flow.combine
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
    callLog: CallLogRepository,
    private val ringer: CallRinger,
    private val callerLookup: com.cardialer.core.data.CallerLookup,
) : ViewModel() {
    private val _ringtonePlaying = MutableStateFlow(false)
    val ringtonePlaying: StateFlow<Boolean> = _ringtonePlaying

    /** Prova della suoneria scelta; si ferma da sola dopo qualche secondo. */
    fun testRingtone(uri: String?) {
        if (_ringtonePlaying.value) {
            stopRingtoneTest()
            return
        }
        ringer.play(uri)
        _ringtonePlaying.value = true
        viewModelScope.launch {
            kotlinx.coroutines.delay(6_000)
            stopRingtoneTest()
        }
    }

    fun stopRingtoneTest() {
        if (!_ringtonePlaying.value) return
        ringer.stop()
        _ringtonePlaying.value = false
    }

    override fun onCleared() {
        stopRingtoneTest()
    }

    /** Chiamate perse dopo l'ultima apertura del registro. */
    val missedCount: StateFlow<Int> = combine(callLog.entries, settingsRepository.settings) { entries, s ->
        entries.count { it.direction == CallDirection.MISSED && it.timestampMillis > s.recentsSeenMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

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

    private val _openRecents = MutableStateFlow(0)
    /** Il tasto chiamata (CALL_BUTTON) apre il registro chiamate. */
    val openRecents: StateFlow<Int> = _openRecents.asStateFlow()

    fun onOpenRecents() {
        _openRecents.value++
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
    fun setIncomingCallDisplay(display: IncomingCallDisplay) = update { setIncomingCallDisplay(display) }
    fun setIncomingNotification(enabled: Boolean) = update { setIncomingNotification(enabled) }
    fun setAlwaysOn(enabled: Boolean) = update { setAlwaysOn(enabled) }
    fun setOwnRingtone(enabled: Boolean) = update { setOwnRingtone(enabled) }
    fun setRingtoneUri(uri: String?) = update { setRingtoneUri(uri) }
    fun setShowFrequent(enabled: Boolean) = update { setShowFrequent(enabled) }
    fun setFavoritesPerPhone(enabled: Boolean) = update { setFavoritesPerPhone(enabled) }
    fun setOnlineLookup(enabled: Boolean) = update { setOnlineLookup(enabled) }
    fun setPlacesApiKey(key: String) = update { setPlacesApiKey(key) }
    fun clearLookupCache() = callerLookup.clearCache()
    fun setVoiceDialSpeech(enabled: Boolean) = update { setVoiceDialSpeech(enabled) }
    fun setVoiceDialAutoCall(enabled: Boolean) = update { setVoiceDialAutoCall(enabled) }
    fun setAnnounceCaller(enabled: Boolean) = update { setAnnounceCaller(enabled) }
    fun setAutoAnswerSeconds(seconds: Int) = update { setAutoAnswerSeconds(seconds) }
    fun setSteeringVoiceKey(enabled: Boolean) = update { setSteeringVoiceKey(enabled) }
    fun setContactSourceEnabled(source: DataSource, enabled: Boolean) =
        update { setContactSourceEnabled(source, enabled) }

    private fun update(block: suspend SettingsRepository.() -> Unit) {
        viewModelScope.launch { settingsRepository.block() }
    }
}
