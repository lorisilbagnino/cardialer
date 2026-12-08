package com.cardialer.app.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardialer.core.data.ContactsRepository
import com.cardialer.core.data.Favorite
import com.cardialer.core.data.FavoritesRepository
import com.cardialer.core.data.SettingsRepository
import com.cardialer.core.model.Contact
import com.cardialer.core.model.FavoritesLayout
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val repository: FavoritesRepository,
    private val contactsRepository: ContactsRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    val favorites: StateFlow<List<Favorite>?> = repository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val layout: StateFlow<FavoritesLayout> = settingsRepository.settings.map { it.favoritesLayout }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FavoritesLayout.GRID)

    /** Contatti con la stella nella rubrica non ancora tra i preferiti. */
    val importable: StateFlow<List<Contact>> = combine(contactsRepository.contacts, repository.favorites) { contacts, favs ->
        val keys = favs.map { it.key }.toSet()
        contacts.filter { it.isStarred && it.key !in keys }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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
