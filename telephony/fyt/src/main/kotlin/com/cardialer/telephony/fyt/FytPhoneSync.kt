package com.cardialer.telephony.fyt

import android.content.Context
import com.cardialer.core.model.CallLogEntry
import com.cardialer.telephony.api.PhoneSync
import com.cardialer.telephony.api.PhoneSyncState
import com.cardialer.telephony.api.SyncPhase
import com.cardialer.telephony.api.SyncProblem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Download di rubrica e registro dal modulo Bluetooth FYT. Il comando della rubrica non scarica
 * il registro: le sue liste (effettuate, ricevute, perse) si chiedono una alla volta dopo la
 * rubrica, e il registro completo si pubblica in [callLogs] alla fine. Tiene lo stato e un controllo del
 * registro scaricato: se qualcosa non torna (tipi sconosciuti, chiamate perse ferme a mesi
 * prima, nessuna risposta) lo segnala, così si può inviare la diagnostica.
 */
@Singleton
class FytPhoneSync @Inject constructor(
    @ApplicationContext context: Context,
    private val toolkit: FytToolkit,
) : PhoneSync {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val prefs = context.getSharedPreferences("fyt_sync", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        PhoneSyncState(
            contacts = prefs.getInt(KEY_CONTACTS, -1).takeIf { it >= 0 },
            calls = prefs.getInt(KEY_CALLS, -1).takeIf { it >= 0 },
            lastSyncMillis = prefs.getLong(KEY_LAST, 0).takeIf { it > 0 },
            problem = prefs.getString(KEY_PROBLEM, null)?.let { runCatching { SyncProblem.valueOf(it) }.getOrNull() },
            newestMissedMillis = prefs.getLong(KEY_NEWEST_MISSED, 0).takeIf { it > 0 },
        ),
    )
    override val state: StateFlow<PhoneSyncState> = _state.asStateFlow()

    private val stats = FytSyncStats()
    private var sawContacts = false
    private var sawCalls = false
    private var requested = false
    /** Download guidato dall'app: dopo ogni parte si chiede la lista successiva del registro. */
    private var chained = false
    private val statuses = mutableListOf<Int>()
    private var timer: Job? = null

    /** Comandi del registro ancora da inviare in questo download. */
    private val queue = ArrayDeque<Int>()
    /** Comando del registro in corso, per attribuirgli le voci nel riepilogo. */
    private var currentCommand: Int? = null
    private val calls = LinkedHashMap<String, CallLogEntry>()

    private val _callLogs = MutableSharedFlow<List<CallLogEntry>>(replay = 1)
    /** Registro scaricato dal telefono, alla fine di ogni download che ne contiene. */
    val callLogs: SharedFlow<List<CallLogEntry>> = _callLogs

    init {
        scope.launch {
            toolkit.latest.collect { latest ->
                val name = latest[FytProtocol.MODULE_BT to FytProtocol.U_PHONE_NAME]?.string()?.takeIf { it.isNotBlank() }
                val phone = latest[FytProtocol.MODULE_BT to FytProtocol.U_PHONE_STATE]?.int()?.let(FytProtocol::phoneState)
                val connected = toolkit.connected.value && phone != null &&
                    phone != FytProtocol.PhoneState.DISCONNECTED && phone != FytProtocol.PhoneState.CONNECTING
                _state.update { it.copy(phoneName = name, connected = connected) }
            }
        }
        scope.launch {
            toolkit.updates.collect { u ->
                if (u.module != FytProtocol.MODULE_BT || toolkit.isReplay()) return@collect
                when (u.code) {
                    FytProtocol.U_PHONEBOOK_STATUS -> onStatus(u.int() ?: 0)
                    FytProtocol.U_PHONEBOOK_ENTRY -> {
                        enter(SyncPhase.CONTACTS)
                        val entry = FytContactSource.parseEntry(u.strings?.filterNotNull().orEmpty())
                        stats.addContact(named = entry?.first != null)
                        received()
                    }
                    FytProtocol.U_CALL_LOG_ENTRY -> {
                        enter(SyncPhase.CALL_LOG)
                        val type = u.int() ?: 0
                        val strings = u.strings?.filterNotNull().orEmpty()
                        stats.addCall(type, FytCallLog.parseTime(strings.getOrNull(2).orEmpty()), currentCommand)
                        FytCallLog.phoneEntry(type, strings, calls.size)?.let { e ->
                            // Le liste possono sovrapporsi: la stessa chiamata una volta sola.
                            calls.putIfAbsent("${e.direction}|${e.number}|${e.timestampMillis}", e)
                        }
                        received()
                    }
                }
            }
        }
    }

    override fun isAvailable() = toolkit.isPresent

    override fun refresh() {
        if (!toolkit.isPresent) return
        toolkit.connect()
        scope.launch {
            // Un download alla volta: rubrica e registro chiedono lo stesso comando.
            if (_state.value.phase != SyncPhase.IDLE || awaitingCallLog) return@launch
            startSession()
            requested = true
            startCallLists()
            _state.update { it.copy(phase = SyncPhase.REQUESTED, received = 0) }
            toolkit.cmd(FytProtocol.C_DOWNLOAD_PHONEBOOK)
            restartTimer(NO_RESPONSE_MS) {
                if (_state.value.connected) {
                    // La rubrica non risponde: si prova comunque il registro.
                    nextCallList()
                } else {
                    // Senza telefono collegato il silenzio del modulo è normale.
                    queue.clear()
                    _state.update { it.copy(phase = SyncPhase.IDLE) }
                }
            }
        }
    }

    private fun startCallLists() {
        chained = true
        queue.clear()
        queue.addAll(FytProtocol.C_DOWNLOAD_CALL_LISTS)
    }

    /** Chiede la prossima lista del registro, o chiude il download se non ce ne sono altre. */
    private fun nextCallList() {
        val command = queue.removeFirstOrNull() ?: return finish()
        currentCommand = command
        stats.commandSent(command)
        _state.update { it.copy(phase = SyncPhase.REQUESTED, received = 0) }
        toolkit.cmd(command)
        restartTimer(LIST_NO_RESPONSE_MS) { nextCallList() }
    }

    override fun dismissProblem() {
        scope.launch {
            _state.value.problem?.let { prefs.edit().putString(KEY_DISMISSED, it.name).remove(KEY_PROBLEM).apply() }
            _state.update { it.copy(problem = null) }
        }
    }

    private fun startSession() {
        stats.clear()
        statuses.clear()
        sawContacts = false
        sawCalls = false
        requested = false
        chained = false
        queue.clear()
        currentCommand = null
        calls.clear()
    }

    private fun onStatus(status: Int) {
        if (statuses.lastOrNull() != status) statuses += status
        when (status) {
            FytProtocol.PHONEBOOK_DOWNLOADING -> enter(SyncPhase.CONTACTS)
            FytProtocol.CALL_LOG_DOWNLOADING -> enter(SyncPhase.CALL_LOG)
            // Fine senza voci (lista vuota): si passa subito alla successiva.
            else -> if (_state.value.phase == SyncPhase.REQUESTED && chained) nextCallList() else phaseEnded()
        }
    }

    private fun enter(phase: SyncPhase) {
        val current = _state.value.phase
        if (current == phase) return
        if (current == SyncPhase.IDLE && !awaitingCallLog) startSession()
        awaitingCallLog = false
        if (phase == SyncPhase.CONTACTS) sawContacts = true
        if (phase == SyncPhase.CALL_LOG) sawCalls = true
        _state.update { it.copy(phase = phase, received = 0) }
        restartTimer(IDLE_MS) { phaseEnded() }
    }

    private fun received() {
        _state.update { it.copy(received = it.received + 1) }
        restartTimer(IDLE_MS) { phaseEnded() }
    }

    /** Dopo la rubrica il modulo scarica il registro: si aspetta un po' prima di chiudere. */
    private var awaitingCallLog = false

    private fun phaseEnded() {
        when (_state.value.phase) {
            // Download chiesto dall'app: dopo ogni parte si chiede la lista successiva.
            SyncPhase.CONTACTS, SyncPhase.CALL_LOG -> if (chained) {
                nextCallList()
                return
            }
            else -> Unit
        }
        when (_state.value.phase) {
            SyncPhase.CONTACTS -> {
                awaitingCallLog = true
                _state.update { it.copy(phase = SyncPhase.IDLE) }
                restartTimer(CALL_LOG_WAIT_MS) {
                    awaitingCallLog = false
                    // Il modulo ha scaricato solo la rubrica: il registro lo chiede l'app.
                    if (_state.value.connected) {
                        startCallLists()
                        nextCallList()
                    } else {
                        finish()
                    }
                }
            }
            SyncPhase.CALL_LOG -> finish()
            else -> Unit
        }
    }

    private fun finish() {
        timer?.cancel()
        val now = System.currentTimeMillis()
        val problem = when {
            sawCalls -> stats.problem()
            sawContacts && stats.contacts > 0 && chained -> SyncProblem.EMPTY_CALL_LOG
            requested && !sawContacts && _state.value.connected -> SyncProblem.NO_RESPONSE
            else -> null
        }
        if (calls.isNotEmpty()) _callLogs.tryEmit(calls.values.toList())
        _state.update {
            it.copy(
                phase = SyncPhase.IDLE,
                received = 0,
                contacts = if (sawContacts) stats.contacts else it.contacts,
                calls = if (sawCalls) stats.calls else it.calls,
                lastSyncMillis = now,
                newestMissedMillis = if (sawCalls) stats.newestMissed() else it.newestMissedMillis,
            )
        }
        val s = _state.value
        prefs.edit()
            .putInt(KEY_CONTACTS, s.contacts ?: -1)
            .putInt(KEY_CALLS, s.calls ?: -1)
            .putLong(KEY_LAST, now)
            .putLong(KEY_NEWEST_MISSED, s.newestMissedMillis ?: 0)
            .putString(KEY_REPORT, buildReport(now, problem))
            .apply()
        if (sawCalls || problem != null) setProblem(problem)
    }

    private fun setProblem(problem: SyncProblem?) {
        val shown = problem?.takeIf { it.name != prefs.getString(KEY_DISMISSED, null) }
        prefs.edit().putString(KEY_PROBLEM, shown?.name).apply()
        // Tutto a posto: un problema ignorato in passato potrà essere segnalato di nuovo.
        if (problem == null) prefs.edit().remove(KEY_DISMISSED).apply()
        _state.update { it.copy(problem = shown) }
    }

    private fun restartTimer(ms: Long, onTimeout: () -> Unit) {
        timer?.cancel()
        timer = scope.launch {
            delay(ms)
            onTimeout()
        }
    }

    private val dateFormat get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)

    private fun date(millis: Long) = if (millis <= 0 || millis == Long.MAX_VALUE) "-" else dateFormat.format(Date(millis))

    private fun buildReport(now: Long, problem: SyncProblem?): String = buildString {
        appendLine("Download: ${date(now)}${if (requested) " (richiesto dall'app)" else " (avviato dal modulo)"}")
        appendLine("Telefono collegato: ${if (_state.value.connected) "sì" else "no"}")
        appendLine(
            "Rubrica: " + if (sawContacts) "${stats.contacts} voci" + (if (stats.namelessContacts > 0) ", ${stats.namelessContacts} senza nome (ignorate)" else "") else "non scaricata",
        )
        appendLine("Registro: ${if (sawCalls) "${stats.calls} voci" else "non scaricato"}")
        stats.byCommand.forEach { (command, types) ->
            appendLine(
                "  comando $command (${FytProtocol.downloadCommandName(command)}): " +
                    if (types.isEmpty()) "nessuna voce" else types.entries.joinToString(", ") { "tipo ${it.key} ×${it.value}" },
            )
        }
        stats.byType.forEach { (type, t) ->
            appendLine(
                "  tipo $type (${FytCallLog.direction(type).name.lowercase()}): ${t.count} voci, " +
                    "dal ${date(t.oldestMillis)} al ${date(t.newestMillis)}" + if (t.undated > 0) ", senza data ${t.undated}" else "",
            )
        }
        appendLine("Stati 29 ricevuti: ${statuses.joinToString(",").ifEmpty { "nessuno" }}")
        appendLine("Problema: ${problem?.name ?: "nessuno"}")
    }

    override fun report(): String = buildString {
        appendLine(prefs.getString(KEY_REPORT, null) ?: "Nessun download registrato.")
        val s = _state.value
        appendLine("Stato attuale: ${s.phase}, ricevute ${s.received}, problema ${s.problem?.name ?: "nessuno"}")
        appendLine("Servizio FYT collegato: ${toolkit.connected.value}")
    }

    private companion object {
        const val NO_RESPONSE_MS = 25_000L
        /** Attesa della risposta a una lista del registro: se non arriva si passa alla successiva. */
        const val LIST_NO_RESPONSE_MS = 12_000L
        const val IDLE_MS = 6_000L
        const val CALL_LOG_WAIT_MS = 20_000L
        const val KEY_CONTACTS = "contacts"
        const val KEY_CALLS = "calls"
        const val KEY_LAST = "last"
        const val KEY_PROBLEM = "problem"
        const val KEY_DISMISSED = "dismissed"
        const val KEY_REPORT = "report"
        const val KEY_NEWEST_MISSED = "newest_missed"
    }
}
