package com.cardialer.telephony.aosp

import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import com.cardialer.core.model.AccountChoice
import android.telecom.VideoProfile
import com.cardialer.core.model.CallEnd
import com.cardialer.core.model.CallRoute
import com.cardialer.core.model.CallState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Chiamate gestite da Android (Telecom), viste tramite l'InCallService dell'app. Funziona solo
 * quando l'app è il telefono predefinito: altrimenti Android non le comunica all'app.
 */
object TelecomCalls {
    private var service: InCallService? = null
    private val calls = mutableListOf<Call>()
    private val outgoing = mutableSetOf<Call>()
    private val connected = mutableSetOf<Call>()
    private var muted = false

    private val _states = MutableStateFlow<List<CallState.Active>>(emptyList())
    /** Chiamate in corso, la più importante per prima (squillo, poi attiva, poi in attesa). */
    val states: StateFlow<List<CallState.Active>> = _states.asStateFlow()

    private val _ends = MutableSharedFlow<Pair<CallRoute, CallEnd>>(extraBufferCapacity = 8)
    val ends: SharedFlow<Pair<CallRoute, CallEnd>> = _ends.asSharedFlow()

    val isBound: Boolean get() = service != null

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = onCallChanged(call)
        override fun onDetailsChanged(call: Call, details: Call.Details) = publish()
    }

    // --- chiamati dall'InCallService dell'app ---

    fun onServiceBound(s: InCallService) {
        service = s
    }

    fun onServiceUnbound() {
        service = null
        calls.toList().forEach { it.unregisterCallback(callback) }
        calls.clear()
        publish()
    }

    fun onCallAdded(call: Call) {
        calls += call
        if (call.stateCompat() in OUTGOING_STATES) outgoing += call
        call.registerCallback(callback)
        publish()
    }

    fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        calls -= call
        outgoing -= call
        connected -= call
        publish()
    }

    fun onAudioStateChanged(state: CallAudioState?) {
        muted = state?.isMuted ?: false
        publish()
    }

    // --- comandi ---

    fun answer() = calls.firstOrNull { it.stateCompat() == Call.STATE_RINGING }?.answer(VideoProfile.STATE_AUDIO_ONLY)

    fun reject() = calls.firstOrNull { it.stateCompat() == Call.STATE_RINGING }?.reject(false, null)

    fun hangup() {
        (primary() ?: return).disconnect()
    }

    fun setHold(onHold: Boolean) {
        val call = primary() ?: return
        if (onHold) call.hold() else call.unhold()
    }

    suspend fun sendDtmf(digit: Char) {
        val call = primary() ?: return
        call.playDtmfTone(digit)
        delay(150)
        call.stopDtmfTone()
    }

    /** Doppia SIM senza predefinita: Android aspetta la scelta della linea. */
    fun selectAccount(key: String) {
        val call = calls.firstOrNull { it.stateCompat() == Call.STATE_SELECT_PHONE_ACCOUNT } ?: return
        val handle = call.availableAccounts().firstOrNull { PhoneAccounts.key(it) == key } ?: return
        call.phoneAccountSelected(handle, false)
    }

    @Suppress("DEPRECATION")
    private fun Call.availableAccounts(): List<PhoneAccountHandle> =
        details.intentExtras?.getParcelableArrayList<PhoneAccountHandle>(Call.AVAILABLE_PHONE_ACCOUNTS).orEmpty()

    fun setMuted(value: Boolean) {
        service?.setMuted(value)
    }

    private fun primary(): Call? =
        calls.sortedBy { PRIORITY.indexOf(it.stateCompat()).let { i -> if (i < 0) PRIORITY.size else i } }.firstOrNull()

    private fun onCallChanged(call: Call) {
        val state = call.stateCompat()
        if (state == Call.STATE_ACTIVE) connected += call
        if (state == Call.STATE_DISCONNECTED) {
            val code = call.details.disconnectCause?.code ?: DisconnectCause.UNKNOWN
            val wasConnected = call in connected
            _ends.tryEmit(
                routeOf(call) to CallEnd(
                    number = call.number(),
                    wasOutgoing = call in outgoing,
                    wasConnected = wasConnected,
                    failed = !wasConnected && code !in NORMAL_END_CAUSES,
                ),
            )
        }
        publish()
    }

    private fun publish() {
        _states.value = calls
            .filter { it.stateCompat() != Call.STATE_DISCONNECTED }
            .sortedBy { PRIORITY.indexOf(it.stateCompat()).let { i -> if (i < 0) PRIORITY.size else i } }
            .map { it.toState() }
    }

    private fun Call.toState(): CallState.Active {
        val d = details
        val name = d.callerDisplayName?.takeIf { it.isNotBlank() }
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) d.contactDisplayName?.takeIf { it.isNotBlank() } else null
        return CallState.Active(
            id = d.handle?.toString() + "@" + System.identityHashCode(this),
            number = number(),
            name = name,
            status = when (stateCompat()) {
                Call.STATE_SELECT_PHONE_ACCOUNT -> CallState.Status.SELECTING_ACCOUNT
                Call.STATE_RINGING -> CallState.Status.RINGING_INCOMING
                Call.STATE_ACTIVE -> CallState.Status.ACTIVE
                Call.STATE_HOLDING -> CallState.Status.ON_HOLD
                Call.STATE_DISCONNECTING -> CallState.Status.DISCONNECTING
                else -> CallState.Status.DIALING
            },
            route = routeOf(this),
            connectedAtMillis = d.connectTimeMillis.takeIf { it > 0 },
            isMuted = muted,
            canHold = d.can(Call.Details.CAPABILITY_HOLD) || d.can(Call.Details.CAPABILITY_SUPPORT_HOLD),
            canMute = true,
            accountLabel = accountLabel(),
            accountChoices = if (stateCompat() == Call.STATE_SELECT_PHONE_ACCOUNT) {
                val ctx = service
                availableAccounts().map { AccountChoice(PhoneAccounts.key(it), ctx?.let { c -> PhoneAccounts.label(c, it) } ?: it.id) }
            } else emptyList(),
        )
    }

    /** Nome della SIM usata, solo se ce n'è più d'una (con una sola è ovvio). */
    private fun Call.accountLabel(): String? {
        val ctx = service ?: return null
        val handle = details.accountHandle ?: return null
        if (PhoneAccounts.isBluetooth(handle) || PhoneAccounts.sims(ctx).size < 2) return null
        return PhoneAccounts.label(ctx, handle)
    }

    private fun Call.number(): String = details.handle?.schemeSpecificPart.orEmpty()

    @Suppress("DEPRECATION")
    private fun Call.stateCompat(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) details.state else state

    private fun routeOf(call: Call): CallRoute =
        if (PhoneAccounts.isBluetooth(call.details.accountHandle)) CallRoute.BLUETOOTH_PHONE else CallRoute.SIM

    private val OUTGOING_STATES = setOf(Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT, Call.STATE_NEW)
    private val PRIORITY = listOf(
        Call.STATE_RINGING, Call.STATE_SELECT_PHONE_ACCOUNT, Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_ACTIVE,
        Call.STATE_HOLDING, Call.STATE_DISCONNECTING,
    )

    /** Fine "normale": qualcuno ha riagganciato, occupato, rifiutata… Tutto il resto è un errore. */
    private val NORMAL_END_CAUSES = setOf(
        DisconnectCause.LOCAL, DisconnectCause.REMOTE, DisconnectCause.BUSY, DisconnectCause.REJECTED,
        DisconnectCause.MISSED, DisconnectCause.CANCELED, DisconnectCause.ANSWERED_ELSEWHERE,
        DisconnectCause.CALL_PULLED,
    )
}
