package com.cardialer.telephony.fyt

import com.cardialer.core.model.CallEnd
import com.cardialer.core.model.CallRoute
import com.cardialer.core.model.CallState
import com.cardialer.core.model.PhoneNumbers
import com.cardialer.telephony.api.BackendId
import com.cardialer.telephony.api.CallBackend
import com.cardialer.telephony.fyt.FytProtocol.PhoneState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Chiamate tramite il chip Bluetooth delle autoradio FYT (ATOTO S8, ecc.). Su queste unità
 * lo stack Bluetooth di Android non gestisce le chiamate: passano dall'app di sistema.
 */
@Singleton
class FytCallBackend @Inject constructor(
    private val toolkit: FytToolkit,
) : CallBackend {
    override val id = BackendId.FYT
    override val route = CallRoute.BLUETOOTH_PHONE

    /** Segnalato su ATOTO: il "+" viene tolto dal numero, quindi si usa 00. */
    override val prefersZeroZeroPrefix = true

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow<CallState>(CallState.Idle)
    override val callState: StateFlow<CallState> = _state.asStateFlow()
    private val _ends = MutableSharedFlow<CallEnd>(extraBufferCapacity = 8)
    override val callEnds: SharedFlow<CallEnd> = _ends.asSharedFlow()

    private var phoneState: PhoneState? = null
    private var number: String = ""
    private var dialedNumber: String? = null
    private var dialedAt = 0L
    private var connectedAt: Long? = null
    private var startedAt = 0L
    private var sawOutgoing = false
    private var hangupRequested = false
    private var audioOnPhone = false
    private var endedAt = 0L

    override val observesCalls: Boolean get() = phoneState != null

    init {
        scope.launch {
            toolkit.updates.collect { u ->
                if (u.module != FytProtocol.MODULE_BT) return@collect
                when (u.code) {
                    FytProtocol.U_PHONE_STATE -> u.int()?.let { onPhoneState(FytProtocol.phoneState(it)) }
                    FytProtocol.U_AUDIO_ON_PHONE -> {
                        audioOnPhone = (u.int() ?: 0) != 0
                        publish()
                    }
                    FytProtocol.U_CALL_NUMBER -> {
                        val new = FytProtocol.callNumber(u.strings)
                        if (acceptNumber(new)) {
                            number = new
                            publish()
                        }
                    }
                }
            }
        }
    }

    override fun isAvailable(): Boolean =
        toolkit.connected.value && phoneState != null && phoneState != PhoneState.DISCONNECTED && phoneState != PhoneState.CONNECTING

    /**
     * Alla fine della chiamata alcuni moduli rimandano il numero in un altro formato o con altri
     * dati ("00…"), e la schermata mostrerebbe per un attimo un contatto sconosciuto: il numero
     * resta quello della chiamata finché non ne inizia un'altra.
     */
    private fun acceptNumber(new: String): Boolean {
        if (new.isEmpty() || new == number) return false
        val s = phoneState
        return when {
            number.isEmpty() -> s in CALL_STATES || System.currentTimeMillis() - endedAt > AFTER_END_MS
            // Una nuova chiamata (in arrivo o in uscita) può cambiare numero; quella in corso no.
            s == PhoneState.RINGING || s == PhoneState.DIALING -> !PhoneNumbers.sameNumber(new, number)
            s in CALL_STATES -> false
            else -> true
        }
    }

    private fun onPhoneState(new: PhoneState) {
        val old = phoneState
        phoneState = new
        val inCall = new in CALL_STATES
        if (inCall && old !in CALL_STATES) startedAt = System.currentTimeMillis()
        when {
            new == PhoneState.DIALING -> sawOutgoing = true
            new == PhoneState.ACTIVE && connectedAt == null -> connectedAt = System.currentTimeMillis()
        }
        if (old in CALL_STATES && !inCall) {
            val endedNumber = number.ifEmpty { dialedNumber.orEmpty() }
            val quick = System.currentTimeMillis() - dialedAt < QUICK_FAILURE_MS
            _ends.tryEmit(
                CallEnd(
                    number = endedNumber,
                    wasOutgoing = sawOutgoing,
                    wasConnected = connectedAt != null,
                    // Il modulo FYT non dice perché la chiamata è finita: una chiamata in uscita
                    // chiusa da sola entro pochi secondi, senza risposta, si considera fallita.
                    failed = sawOutgoing && connectedAt == null && quick && !hangupRequested,
                    startedAtMillis = startedAt,
                    connectedAtMillis = connectedAt,
                ),
            )
            number = ""
            endedAt = System.currentTimeMillis()
            audioOnPhone = false
            dialedNumber = null
            connectedAt = null
            sawOutgoing = false
            hangupRequested = false
        }
        publish()
    }

    private fun publish() {
        val s = phoneState
        _state.value = if (s !in CALL_STATES) CallState.Idle else CallState.Active(
            id = "fyt:$dialedAt",
            number = number.ifEmpty { dialedNumber.orEmpty() },
            name = null,
            status = when (s) {
                PhoneState.DIALING -> CallState.Status.DIALING
                PhoneState.RINGING -> CallState.Status.RINGING_INCOMING
                else -> CallState.Status.ACTIVE
            },
            route = route,
            connectedAtMillis = connectedAt,
            isMuted = false,
            canHold = false,
            canMute = false,
            canSendDtmf = false,
            canTransferAudio = s == PhoneState.ACTIVE,
            audioOnPhone = audioOnPhone,
        )
    }

    override suspend fun dial(number: String): Boolean {
        toolkit.connect()
        dialedNumber = number
        dialedAt = System.currentTimeMillis()
        hangupRequested = false
        return toolkit.cmd(FytProtocol.C_DIAL, strings = arrayOf(number))
    }

    override suspend fun setAudioOnPhone(onPhone: Boolean) {
        // Stato aggiornato subito: non tutte le unità rimandano l'aggiornamento 18.
        audioOnPhone = onPhone
        publish()
        toolkit.cmd(FytProtocol.C_AUDIO_TRANSFER, ints = intArrayOf(if (onPhone) 1 else 0))
    }

    override suspend fun answer() {
        toolkit.cmd(FytProtocol.C_ANSWER)
    }

    override suspend fun reject() {
        hangupRequested = true
        toolkit.cmd(FytProtocol.C_HANGUP)
    }

    override suspend fun hangup() {
        hangupRequested = true
        toolkit.cmd(FytProtocol.C_HANGUP)
    }

    private companion object {
        val CALL_STATES = setOf(PhoneState.DIALING, PhoneState.RINGING, PhoneState.ACTIVE)
        const val QUICK_FAILURE_MS = 5_000L
        const val AFTER_END_MS = 3_000L
    }
}
