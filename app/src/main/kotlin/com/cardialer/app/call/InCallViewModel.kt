package com.cardialer.app.call

import android.content.Context
import androidx.lifecycle.ViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.lifecycle.viewModelScope
import com.cardialer.core.data.CallController
import com.cardialer.core.data.ContactsRepository
import com.cardialer.core.data.CurrentCall
import com.cardialer.core.data.DialStatus
import com.cardialer.core.data.SettingsRepository
import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.Contact
import com.cardialer.telephony.api.AudioControl
import com.cardialer.telephony.api.VehicleSignals
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InCallUi(val call: CurrentCall?, val contact: Contact?)

@HiltViewModel
class InCallViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val controller: CallController,
    contacts: ContactsRepository,
    settingsRepository: SettingsRepository,
    val audio: AudioControl,
    vehicle: VehicleSignals,
) : ViewModel() {
    val headlightsOn: StateFlow<Boolean?> = vehicle.headlightsOn
    val settings: StateFlow<AppSettings?> = settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val ui: StateFlow<InCallUi> = combine(controller.current, contacts.contacts) { call, all ->
        InCallUi(call, call?.let { contacts.findByNumber(all, it.state.number) })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, InCallUi(controller.current.value, null))

    val dialStatus: StateFlow<DialStatus?> = controller.dialStatus

    /** Livello del microfono, attivo solo con il pannello aperto. */
    val mic = CallMicMonitor(context, viewModelScope)
    val micBoost: StateFlow<Boolean?> = audio.micBoost
    fun setMicBoost(enabled: Boolean) = audio.setMicBoost(enabled)

    override fun onCleared() {
        mic.stop()
    }

    fun answer() = launch { controller.answer() }
    fun reject() = launch { controller.reject() }
    fun hangup() = launch { controller.hangup() }
    fun setMuted(muted: Boolean) = launch { controller.setMuted(muted) }
    fun setHold(hold: Boolean) = launch { controller.setHold(hold) }
    fun setAudioOnPhone(onPhone: Boolean) = launch { controller.setAudioOnPhone(onPhone) }
    fun selectAccount(key: String) = launch { controller.selectAccount(key) }
    fun sendDtmf(digit: Char) = launch { controller.sendDtmf(digit) }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
