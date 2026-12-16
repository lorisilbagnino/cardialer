package com.cardialer.app.ui.favorites

import com.cardialer.app.ui.common.displayNumber
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardialer.core.data.CallLogRepository
import com.cardialer.core.data.ContactsRepository
import com.cardialer.core.data.Favorite
import com.cardialer.core.data.FavoritesRepository
import com.cardialer.core.data.SettingsRepository
import com.cardialer.core.model.Contact
import com.cardialer.core.model.FavoritesLayout
import com.cardialer.core.model.FrequentCalls
import com.cardialer.core.model.PhoneNumbers
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Contatto frequente: [contact] `null` se il numero non è in rubrica. */
data class FrequentItem(val number: String, val contact: Contact?, val name: String)

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val repository: FavoritesRepository,
    private val contactsRepository: ContactsRepository,
    private val settingsRepository: SettingsRepository,
    callLog: CallLogRepository,
) : ViewModel() {
    /** Numeri chiamati spesso che non sono già tra i preferiti. */
    val frequent: StateFlow<List<FrequentItem>> = combine(
        callLog.entries, contactsRepository.contacts, repository.favorites, settingsRepository.settings,
    ) { entries, contacts, favs, settings ->
        if (!settings.showFrequent) return@combine emptyList()
        val favNumbers = favs.flatMap { f -> f.contact?.numbers?.map { it.number }.orEmpty() + f.fallbackNumber }
        FrequentCalls.top(entries, System.currentTimeMillis()) { n -> favNumbers.any { PhoneNumbers.sameNumber(it, n) } }
            .map { f ->
                val contact = contactsRepository.findByNumber(contacts, f.number)
                FrequentItem(f.number, contact, contact?.displayName ?: f.name ?: displayNumber(f.number))
            }
            .distinctBy { it.contact?.key ?: it.number }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addFavorite(contact: Contact) {
        viewModelScope.launch { repository.add(contact) }
    }

    val favorites: StateFlow<List<Favorite>?> = repository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val layout: StateFlow<FavoritesLayout> = settingsRepository.settings.map { it.favoritesLayout }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FavoritesLayout.GRID)

    /** Contatti con la stella nella rubrica non ancora tra i preferiti. */
    val importable: StateFlow<List<Contact>> = combine(contactsRepository.contacts, repository.favorites) { contacts, favs ->
        val keys = favs.map { it.key }.toSet()
        contacts.filter { it.isStarred && it.key !in keys }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val frequentTab: StateFlow<Boolean> = settingsRepository.settings.map { it.frequentTab }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun showFrequentTab(show: Boolean) {
        viewModelScope.launch { settingsRepository.setFrequentTab(show) }
    }

    fun toggleLayout() {
        viewModelScope.launch {
            settingsRepository.setFavoritesLayout(if (layout.value == FavoritesLayout.GRID) FavoritesLayout.LIST else FavoritesLayout.GRID)
        }
    }

    fun remove(key: String) {
        viewModelScope.launch { repository.remove(key) }
    }

    fun reorder(keys: List<String>) {
        viewModelScope.launch { repository.reorder(keys) }
    }

    fun importStarred() {
        viewModelScope.launch {
            repository.importStarred(importable.value, favorites.value.orEmpty().map { it.key }.toSet())
        }
    }

    fun setPreferredNumber(contact: Contact, number: String) {
        viewModelScope.launch {
            contactsRepository.setPreferredNumber(contact, number)
        }
    }
}
