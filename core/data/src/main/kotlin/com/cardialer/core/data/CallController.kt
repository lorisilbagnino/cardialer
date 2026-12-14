package com.cardialer.core.data

import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.CallMode
import com.cardialer.core.model.CallState
import com.cardialer.core.model.DialFormats
import com.cardialer.core.model.NumberFormatMode
import com.cardialer.telephony.api.BackendId
import com.cardialer.telephony.api.CallBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** Chiamata in corso e il canale che la gestisce. */
data class CurrentCall(val backend: BackendId, val state: CallState.Active)

sealed interface DialStatus {
    /** Il formato precedente non ha funzionato: nuovo tentativo con [number]. */
    data class Retrying(val number: String) : DialStatus
    data class Failed(val number: String) : DialStatus
}

/**
 * Punto unico per fare e controllare le chiamate: sceglie il canale in base alla modalità
 * nelle impostazioni e, in modalità numero "Automatico", riprova con altri formati se la
 * chiamata non parte (es. autoradio che tolgono il "+").
 */
@Singleton
class CallController internal constructor(
    backends: Set<CallBackend>,
    settingsFlow: Flow<AppSettings>,
    private val scope: CoroutineScope,
) {
    @Inject
    constructor(
        backends: Set<@JvmSuppressWildcards CallBackend>,
        settingsRepository: SettingsRepository,
        @ApplicationScope scope: CoroutineScope,
    ) : this(backends, settingsRepository.settings, scope)

    private val backends: Map<BackendId, CallBackend> = backends.associateBy { it.id }
    private val settings = settingsFlow.stateIn(scope, SharingStarted.Eagerly, AppSettings())

    val current: StateFlow<CurrentCall?> = (
        if (backends.isEmpty()) flowOf(null)
        else combine(backends.map { b -> b.callState.map { s -> (s as? CallState.Active)?.let { CurrentCall(b.id, it) } } }) { all ->
            all.filterNotNull().minByOrNull { STATUS_PRIORITY.indexOf(it.state.status) }
        }
        ).stateIn(scope, SharingStarted.Eagerly, null)

    private val _dialStatus = MutableStateFlow<DialStatus?>(null)
    val dialStatus: StateFlow<DialStatus?> = _dialStatus.asStateFlow()

    private var dialJob: Job? = null

    /** Canale che verrebbe usato adesso, per la modalità indicata. */
    fun resolveBackend(mode: CallMode = settings.value.callMode): CallBackend {
        val order = when (mode) {
            CallMode.BLUETOOTH -> listOf(BackendId.FYT, BackendId.TELECOM_BLUETOOTH)
            CallMode.STANDALONE_SIM -> listOf(BackendId.TELECOM_SIM)
            CallMode.AUTO -> listOf(BackendId.FYT, BackendId.TELECOM_BLUETOOTH, BackendId.TELECOM_SIM)
        }
        return order.firstNotNullOfOrNull { id -> backends[id]?.takeIf { it.isAvailable() } }
            ?: backends.getValue(BackendId.SYSTEM_DIALER)
    }

    fun availableBackends(): List<BackendId> = backends.values.filter { it.isAvailable() }.map { it.id }

    fun dial(number: String) {
        if (number.isBlank()) return
        dialJob?.cancel()
        dialJob = scope.launch {
            val s = settings.value
            val backend = resolveBackend(s.callMode)
            val candidates = DialFormats.candidates(number, s.countryPrefix, s.numberFormatMode, backend.prefersZeroZeroPrefix)
            val retry = s.numberFormatMode == NumberFormatMode.AUTO && backend.observesCalls && candidates.size > 1
            _dialStatus.value = null
            for ((i, candidate) in candidates.withIndex()) {
                if (i > 0) _dialStatus.value = DialStatus.Retrying(candidate)
                if (!retry) {
                    backend.dial(candidate)
                    return@launch
                }
                if (!attemptFailed(backend, candidate)) {
                    _dialStatus.value = null
                    return@launch
                }
            }
            _dialStatus.value = DialStatus.Failed(number)
            delay(STATUS_VISIBLE_MS)
            _dialStatus.value = null
        }
    }

    /**
     * Prova un formato. Fallito se la chiamata termina per errore senza risposta, o se non
     * parte proprio entro [ATTEMPT_WINDOW_MS]. Se l'utente riaggancia non si ritenta.
     */
    private suspend fun attemptFailed(backend: CallBackend, number: String): Boolean = coroutineScope {
        val sawCall = AtomicBoolean(false)
        val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
            backend.callState.collect { if (it is CallState.Active) sawCall.set(true) }
        }
        val end = async(start = CoroutineStart.UNDISPATCHED) { backend.callEnds.first() }
        val accepted = backend.dial(number)
        val ended = if (accepted) withTimeoutOrNull(ATTEMPT_WINDOW_MS) { end.await() } else null
        watcher.cancel()
        end.cancel()
        when {
            !accepted -> true
            ended != null -> ended.failed
            else -> !sawCall.get()
        }
    }

    private fun currentBackend(): CallBackend? = current.value?.let { backends[it.backend] }

    suspend fun answer() = currentBackend()?.answer()
    suspend fun reject() = currentBackend()?.reject()
    suspend fun hangup() {
        dialJob?.cancel()
        _dialStatus.value = null
        currentBackend()?.hangup()
    }
    suspend fun setHold(onHold: Boolean) = currentBackend()?.setHold(onHold)
    suspend fun sendDtmf(digit: Char) = currentBackend()?.sendDtmf(digit)
    suspend fun setMuted(muted: Boolean) = currentBackend()?.setMuted(muted)
    suspend fun setAudioOnPhone(onPhone: Boolean) = currentBackend()?.setAudioOnPhone(onPhone)
    suspend fun selectAccount(key: String) = currentBackend()?.selectAccount(key)

    private companion object {
        const val ATTEMPT_WINDOW_MS = 10_000L
        const val STATUS_VISIBLE_MS = 4_000L
        val STATUS_PRIORITY = listOf(
            CallState.Status.RINGING_INCOMING, CallState.Status.SELECTING_ACCOUNT, CallState.Status.DIALING, CallState.Status.ACTIVE,
            CallState.Status.ON_HOLD, CallState.Status.DISCONNECTING,
        )
    }
}
