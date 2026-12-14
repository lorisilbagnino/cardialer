package com.cardialer.app.call

import com.cardialer.core.model.PhoneNumbers
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.appcompat.app.AppCompatDelegate
import com.cardialer.app.R
import com.cardialer.app.ui.common.withAppLocale
import com.cardialer.app.voice.VoiceDialActivity
import com.cardialer.core.data.ApplicationScope
import com.cardialer.core.data.CallController
import com.cardialer.core.data.ContactsRepository
import com.cardialer.core.data.SettingsRepository
import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.CallState
import com.cardialer.telephony.api.VehicleSignals
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Aiuti alla guida: annuncia chi chiama, risponde da solo se richiesto, apre la chiamata vocale
 * col tasto del volante.
 */
@Singleton
class CallAssistant @Inject constructor(
    @ApplicationContext private val context: Context,
    private val controller: CallController,
    private val contacts: ContactsRepository,
    settingsRepository: SettingsRepository,
    private val vehicle: VehicleSignals,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val settings = settingsRepository.settings.stateIn(scope, SharingStarted.Eagerly, AppSettings())
    private val contactList = contacts.contacts.stateIn(scope, SharingStarted.Eagerly, emptyList())
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    fun start() {
        // Una sola esecuzione per chiamata in arrivo: se lo stato cambia, la precedente si annulla.
        scope.launch {
            controller.current
                .map { c -> c?.state?.takeIf { it.status == CallState.Status.RINGING_INCOMING } }
                .distinctUntilChanged { a, b -> a?.id == b?.id && a?.number == b?.number }
                .collectLatest { ringing -> if (ringing != null) onRinging(ringing) }
        }
        scope.launch {
            vehicle.voiceKeyPresses.collect {
                if (settings.value.steeringVoiceKey && controller.current.value == null) {
                    withContext(Dispatchers.Main) {
                        runCatching {
                            context.startActivity(Intent(context, VoiceDialActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }
            }
        }
    }

    private suspend fun onRinging(call: CallState.Active) {
        val s = settings.value
        if (s.announceCaller) {
            delay(ANNOUNCE_DELAY_MS)
            val name = contacts.findByNumber(contactList.value, call.number)?.displayName ?: call.name
            val res = context.withAppLocale()
            val text = when {
                name != null -> res.getString(R.string.announce_caller, name)
                call.number.isNotBlank() -> res.getString(R.string.announce_number, PhoneNumbers.international(call.number).toList().joinToString(" "))
                else -> res.getString(R.string.announce_private)
            }
            speak(text)
        }
        if (s.autoAnswerSeconds > 0) {
            delay(s.autoAnswerSeconds * 1000L - if (s.announceCaller) ANNOUNCE_DELAY_MS else 0)
            if (controller.current.value?.state?.status == CallState.Status.RINGING_INCOMING) controller.answer()
        }
    }

    private suspend fun speak(text: String) = withContext(Dispatchers.Main) {
        val engine = tts
        if (engine != null && ttsReady) {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "announce")
            return@withContext
        }
        tts = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.language = AppCompatDelegate.getApplicationLocales()[0] ?: Locale.getDefault()
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "announce")
            }
        }
    }

    private companion object {
        const val ANNOUNCE_DELAY_MS = 1_200L
    }
}
