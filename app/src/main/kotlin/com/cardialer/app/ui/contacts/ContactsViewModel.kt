package com.cardialer.app.ui.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardialer.core.data.ContactsRepository
import com.cardialer.core.data.FavoritesRepository
import com.cardialer.core.model.FuzzyMatch
import kotlinx.coroutines.flow.map
import com.cardialer.core.model.Contact
import com.cardialer.core.model.ContactSearch
import com.cardialer.core.model.ContactText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ContactRow {
    val key: String

    data class Header(val letter: Char) : ContactRow {
        override val key get() = "h:$letter"
    }

    data class Item(val contact: Contact) : ContactRow {
        override val key get() = "c:${contact.source}:${contact.id}:${contact.key}"
    }
}

data class ContactsUiState(
    val loading: Boolean = true,
    val rows: List<ContactRow> = emptyList(),
    /** Lettera → posizione della sua intestazione in [rows], per l'indice A–Z. */
    val sections: List<Pair<Char, Int>> = emptyList(),
    val totalContacts: Int = 0,
)

@HiltViewModel
class ContactsViewModel @Inject constructor(
    private val repository: ContactsRepository,
    private val favorites: FavoritesRepository,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    /** L'ultima ricerca è stata dettata: si accettano nomi simili, non solo uguali. */
    private val voiceMode = MutableStateFlow(false)

    val favoriteKeys: StateFlow<Set<String>> = favorites.favorites
        .map { list -> list.map { it.key }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val state: StateFlow<ContactsUiState> = combine(repository.contacts, _query, voiceMode) { contacts, query, voice ->
        val exact = contacts.filter { ContactSearch.matches(it, query) }
        val filtered = if (voice && query.isNotBlank()) {
            // Prima i più simili a quanto dettato, poi gli altri risultati esatti.
            val fuzzy = FuzzyMatch.rank(contacts, query)
            (fuzzy + exact).distinctBy { it.key to it.id }
        } else exact
        val rows = mutableListOf<ContactRow>()
        val sections = mutableListOf<Pair<Char, Int>>()
        var current: Char? = null
        for (c in filtered) {
            val letter = ContactText.sectionOf(c.displayName)
            if (letter != current) {
                current = letter
                sections += letter to rows.size
                rows += ContactRow.Header(letter)
            }
            rows += ContactRow.Item(c)
        }
        // Nella ricerca vocale l'ordine è per somiglianza: niente intestazioni A–Z.
        if (voice && query.isNotBlank()) {
            ContactsUiState(loading = false, rows = filtered.map { ContactRow.Item(it) }, totalContacts = contacts.size)
        } else {
            ContactsUiState(loading = false, rows = rows, sections = sections, totalContacts = contacts.size)
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ContactsUiState())

    fun setQuery(text: String) {
        voiceMode.value = false
        _query.value = text
    }

    /** Testo dettato: toglie "chiama"/"call" iniziale, così "chiama Mario" cerca "Mario". */
    fun setVoiceQuery(text: String) {
        voiceMode.value = true
        _query.value = text.trim().replace(VOICE_PREFIX, "")
    }

    fun toggleFavorite(contact: Contact) {
        viewModelScope.launch {
            if (contact.key in favoriteKeys.value) favorites.remove(contact.key) else favorites.add(contact)
        }
    }

    fun refresh() = repository.refresh()

    fun setPreferredNumber(contact: Contact, number: String) {
        viewModelScope.launch { repository.setPreferredNumber(contact, number) }
    }

    private companion object {
        val VOICE_PREFIX = "^(chiama|telefona a|call|dial)\\s+".toRegex(RegexOption.IGNORE_CASE)
    }
}
