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

    /** Chiamate consecutive allo stesso numero e nella stessa direzione, raggruppate. */
    data class Item(val entry: CallLogEntry, val contact: Contact?, val count: Int) : RecentsRow {
        override val key get() = "c:${entry.source}:${entry.id}"
    }
}

data class RecentsUi(val loading: Boolean = true, val rows: List<RecentsRow> = emptyList())

@HiltViewModel
class RecentsViewModel @Inject constructor(
    private val callLog: CallLogRepository,
    contacts: ContactsRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    /** Azzera il contatore delle perse. */
    fun markSeen() {
        viewModelScope.launch { settings.markRecentsSeen() }
    }

    private val _filter = MutableStateFlow(RecentsFilter.ALL)
    val filter: StateFlow<RecentsFilter> = _filter.asStateFlow()

    val ui: StateFlow<RecentsUi> = combine(callLog.entries, contacts.contacts, _filter) { entries, all, filter ->
        val zone = ZoneId.systemDefault()
        val rows = mutableListOf<RecentsRow>()
        var day: LocalDate? = null
        var last: RecentsRow.Item? = null
        entries.filter { it.matches(filter) }.forEach { e ->
            val date = Instant.ofEpochMilli(e.timestampMillis).atZone(zone).toLocalDate()
            if (date != day) {
                day = date
                last = null
                rows += RecentsRow.Day(date)
            }
            val prev = last
            if (prev != null && prev.entry.direction == e.direction && PhoneNumbers.sameNumber(prev.entry.number, e.number)) {
                val merged = prev.copy(count = prev.count + 1)
                rows[rows.lastIndex] = merged
                last = merged
            } else {
                val item = RecentsRow.Item(e, contacts.findByNumber(all, e.number), 1)
                rows += item
                last = item
            }
        }
        RecentsUi(loading = false, rows = rows)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecentsUi())

    fun setFilter(f: RecentsFilter) {
        _filter.value = f
    }

    fun refresh() = callLog.refresh()

    private fun CallLogEntry.matches(f: RecentsFilter) = when (f) {
        RecentsFilter.ALL -> true
        RecentsFilter.MISSED -> direction == CallDirection.MISSED || direction == CallDirection.REJECTED
        RecentsFilter.INCOMING -> direction == CallDirection.INCOMING
        RecentsFilter.OUTGOING -> direction == CallDirection.OUTGOING
    }
}
