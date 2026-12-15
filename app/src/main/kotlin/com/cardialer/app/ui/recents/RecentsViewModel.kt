package com.cardialer.app.ui.recents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardialer.core.data.CallLogRepository
import com.cardialer.core.data.ContactsRepository
import com.cardialer.core.data.SettingsRepository
import kotlinx.coroutines.launch
import com.cardialer.core.model.CallDirection
import com.cardialer.core.model.CallLogEntry
import com.cardialer.core.model.Contact
import com.cardialer.core.model.PhoneNumbers
import dagger.hilt.android.lifecycle.HiltViewModel
import com.cardialer.telephony.api.PhoneSync
import com.cardialer.telephony.api.PhoneSyncState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

enum class RecentsFilter { ALL, MISSED, INCOMING, OUTGOING }

sealed interface RecentsRow {
    val key: String

    data class Day(val date: LocalDate) : RecentsRow {
        override val key get() = "d:$date"
    }

    /**
     * Chiamate consecutive allo stesso numero e nella stessa direzione, raggruppate; le perse
     * dello stesso numero nello stesso giorno si raggruppano anche se non consecutive, finché non
     * c'è stata una telefonata con quel numero. [logName] è il nome che il registro del telefono
     * dà al numero, se non è in rubrica.
     */
    data class Item(val entry: CallLogEntry, val contact: Contact?, val count: Int, val logName: String? = null) : RecentsRow {
        val name: String? get() = contact?.displayName ?: entry.name ?: logName

        override val key get() = "c:${entry.source}:${entry.id}"
    }
}

data class RecentsUi(val loading: Boolean = true, val rows: List<RecentsRow> = emptyList())

@HiltViewModel
class RecentsViewModel @Inject constructor(
    private val callLog: CallLogRepository,
    contacts: ContactsRepository,
    private val settings: SettingsRepository,
    private val lookup: com.cardialer.core.data.CallerLookup,
    phoneSyncs: Set<@JvmSuppressWildcards PhoneSync>,
) : ViewModel() {
    /** Azzera il contatore delle perse. */
    fun markSeen() {
        viewModelScope.launch { settings.markRecentsSeen() }
    }

    private val _filter = MutableStateFlow(RecentsFilter.ALL)
    val filter: StateFlow<RecentsFilter> = _filter.asStateFlow()

    val ui: StateFlow<RecentsUi> = combine(callLog.entries, contacts.contacts, _filter) { entries, all, filter ->
        RecentsUi(loading = false, rows = group(entries.filter { it.matches(filter) }, entries) { contacts.findByNumber(all, it) })
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecentsUi())

    private val syncs = phoneSyncs.toList()

    /** Download dal telefono (autoradio FYT); `null` se l'autoradio non lo gestisce. */
    val sync: StateFlow<PhoneSyncState?> =
        (syncs.firstOrNull { it.isAvailable() }?.state ?: MutableStateFlow(null))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun syncNow() {
        syncs.filter { it.isAvailable() }.forEach { it.refresh() }
        callLog.refresh()
    }

    fun dismissSyncProblem() = syncs.forEach { it.dismissProblem() }

    fun syncReport(): String = syncs.filter { it.isAvailable() }.joinToString("\n") { it.report() }

    companion object {
        /** Raggruppa le voci (già ordinate dalla più recente) per giorno; vedi [RecentsRow.Item]. */
        fun group(entries: List<CallLogEntry>, allEntries: List<CallLogEntry>, contactOf: (String) -> Contact?): List<RecentsRow> {
            val zone = ZoneId.systemDefault()
            val logNames = allEntries.asReversed().asSequence()
                .filter { !it.name.isNullOrBlank() && PhoneNumbers.matchKey(it.number).isNotEmpty() }
                .associate { PhoneNumbers.matchKey(it.number) to it.name!! }
            val rows = mutableListOf<RecentsRow>()
            var day: LocalDate? = null
            var last: RecentsRow.Item? = null
            val openMissed = mutableMapOf<String, Int>()
            entries.forEach { e ->
                val date = Instant.ofEpochMilli(e.timestampMillis).atZone(zone).toLocalDate()
                if (date != day) {
                    day = date
                    last = null
                    openMissed.clear()
                    rows += RecentsRow.Day(date)
                }
                val key = PhoneNumbers.matchKey(e.number)
                val missed = e.direction == CallDirection.MISSED
                val prev = last
                val missedIndex = if (missed && key.isNotEmpty()) openMissed[key] else null
                when {
                    missedIndex != null -> {
                        val item = rows[missedIndex] as RecentsRow.Item
                        rows[missedIndex] = item.copy(count = item.count + 1)
                        if (prev === item) last = rows[missedIndex] as RecentsRow.Item
                    }
                    prev != null && prev.entry.direction == e.direction && PhoneNumbers.sameNumber(prev.entry.number, e.number) -> {
                        val merged = prev.copy(count = prev.count + 1)
                        rows[rows.lastIndex] = merged
                        last = merged
                    }
                    else -> {
                        val item = RecentsRow.Item(e, contactOf(e.number), 1, logNames[key])
                        rows += item
                        last = item
                        if (missed && key.isNotEmpty()) openMissed[key] = rows.lastIndex
                    }
                }
                // Una telefonata con quel numero chiude il gruppo delle perse: le precedenti restano a parte.
                if (!missed && key.isNotEmpty()) openMissed.remove(key)
            }
            return rows
        }
    }

    /** Nome trovato online in passato (nessuna richiesta in rete da qui). */
    fun cachedOnline(number: String): com.cardialer.core.data.OnlineMatch? = lookup.cached(number)

    fun setFilter(f: RecentsFilter) {
        _filter.value = f
    }

    fun refresh() = callLog.refresh()

    fun saveContact(context: android.content.Context, name: String, number: String) =
        viewModelScope.launch(Dispatchers.IO) { com.cardialer.app.ui.common.LocalContacts.insert(context, name, PhoneNumbers.international(number)) }

    private fun CallLogEntry.matches(f: RecentsFilter) = when (f) {
        RecentsFilter.ALL -> true
        RecentsFilter.MISSED -> direction == CallDirection.MISSED || direction == CallDirection.REJECTED
        RecentsFilter.INCOMING -> direction == CallDirection.INCOMING
        RecentsFilter.OUTGOING -> direction == CallDirection.OUTGOING
    }
}
