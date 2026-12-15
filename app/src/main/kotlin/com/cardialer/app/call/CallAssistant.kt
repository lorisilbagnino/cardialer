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
import kotlinx.coroutines.withTimeoutOrNull
import com.cardialer.app.ui.common.originOf
import com.cardialer.app.ui.common.spokenOrigin
import com.cardialer.core.data.CallerLookup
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
    private val lookup: CallerLookup,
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
        val ringingSince = System.currentTimeMillis()
        if (s.announceCaller) {
            val name = contacts.findByNumber(contactList.value, call.number)?.displayName ?: call.name
            // Per i numeri sconosciuti la ricerca online ha il tempo dell'attesa prima dell'annuncio.
            val online = if (name == null && call.number.isNotBlank()) {
                lookup.cached(call.number) ?: withTimeoutOrNull(ONLINE_WAIT_MS) { lookup.lookup(call.number) }
            } else null
            delay(ANNOUNCE_DELAY_MS)
            val res = context.withAppLocale()
            val origin = originOf(call.number)
            val digits = PhoneNumbers.international(call.number).toList().joinToString(" ")
            val text = when {
                name != null -> res.getString(R.string.announce_caller, name)
                online != null -> res.getString(R.string.announce_online, online.name)
                origin != null -> res.getString(R.string.announce_origin, spokenOrigin(res.resources, origin)) + ". " +
                    res.getString(R.string.announce_number, digits)
                call.number.isNotBlank() -> res.getString(R.string.announce_number, digits)
                else -> res.getString(R.string.announce_private)
            }
            speak(text)
        }
        if (s.autoAnswerSeconds > 0) {
            delay(s.autoAnswerSeconds * 1000L - (System.currentTimeMillis() - ringingSince))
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
        const val ONLINE_WAIT_MS = 2_500L
    }
}
