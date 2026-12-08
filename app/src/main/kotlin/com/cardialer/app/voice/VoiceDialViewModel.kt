package com.cardialer.app.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardialer.core.data.CallController
import com.cardialer.core.data.ContactsRepository
import com.cardialer.core.data.SettingsRepository
import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.Contact
import com.cardialer.core.model.PhoneNumber
import com.cardialer.core.model.VoiceDial
import com.cardialer.core.model.VoiceDialResult
import com.cardialer.telephony.api.VehicleSignals
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface VoiceUi {
    data class Listening(val partial: String = "", val level: Float = 0f) : VoiceUi
    /** In attesa di conferma; [secondsLeft] `null` se la chiamata automatica è disattivata. */
    data class Confirm(val contact: Contact?, val number: PhoneNumber, val secondsLeft: Int?) : VoiceUi
    data class Choose(val options: List<Pair<Contact, PhoneNumber>>) : VoiceUi
    data class NotFound(val heard: String) : VoiceUi
    data class Error(val unavailable: Boolean) : VoiceUi
    data object Done : VoiceUi
}

@HiltViewModel
class VoiceDialViewModel @Inject constructor(
    private val contacts: ContactsRepository,
    settingsRepository: SettingsRepository,
    private val controller: CallController,
    vehicle: VehicleSignals,
) : ViewModel() {
    val settings: StateFlow<AppSettings?> = settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val headlightsOn = vehicle.headlightsOn
    private val allContacts = contacts.contacts.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _ui = MutableStateFlow<VoiceUi>(VoiceUi.Listening())
    val ui: StateFlow<VoiceUi> = _ui.asStateFlow()

    private var countdown: Job? = null

    fun onListening() {
        countdown?.cancel()
        _ui.value = VoiceUi.Listening()
    }

    fun onPartial(text: String) {
        (_ui.value as? VoiceUi.Listening)?.let { _ui.value = it.copy(partial = text) }
    }

    fun onLevel(level: Float) {
        (_ui.value as? VoiceUi.Listening)?.let { _ui.value = it.copy(level = level) }
    }

    fun onError(unavailable: Boolean) {
        _ui.value = VoiceUi.Error(unavailable)
    }

    fun onResults(hypotheses: List<String>) {
        viewModelScope.launch {
            val list = allContacts.first { it != null }.orEmpty()
            _ui.value = when (val r = VoiceDial.resolve(list, hypotheses)) {
                is VoiceDialResult.Call -> confirm(r.contact, r.number)
                is VoiceDialResult.Choose -> VoiceUi.Choose(r.options)
                is VoiceDialResult.NotFound -> VoiceUi.NotFound(r.heard)
            }
        }
    }

    fun choose(contact: Contact, number: PhoneNumber) {
        _ui.value = confirm(contact, number)
    }

    private fun confirm(contact: Contact?, number: PhoneNumber): VoiceUi {
        val auto = settings.value?.voiceDialAutoCall ?: true
        if (auto) {
            countdown?.cancel()
            countdown = viewModelScope.launch {
                for (s in COUNTDOWN_SECONDS downTo 1) {
                    _ui.value = VoiceUi.Confirm(contact, number, s)
                    delay(1_000)
                }
                call(number.number)
            }
        }
        return VoiceUi.Confirm(contact, number, if (auto) COUNTDOWN_SECONDS else null)
    }

    fun call(number: String) {
        countdown?.cancel()
        controller.dial(number)
        _ui.value = VoiceUi.Done
    }

    fun cancel() {
        countdown?.cancel()
        _ui.value = VoiceUi.Done
    }

    private companion object {
        const val COUNTDOWN_SECONDS = 3
    }
}
