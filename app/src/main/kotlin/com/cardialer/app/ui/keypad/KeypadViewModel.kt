package com.cardialer.app.ui.keypad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cardialer.core.data.ContactsRepository
import com.cardialer.core.model.Contact
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class KeypadViewModel @Inject constructor(contacts: ContactsRepository) : ViewModel() {
    val contacts: StateFlow<List<Contact>> = contacts.contacts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
