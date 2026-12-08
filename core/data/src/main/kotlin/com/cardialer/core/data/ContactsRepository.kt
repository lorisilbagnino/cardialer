package com.cardialer.core.data

import com.cardialer.core.data.db.ContactPrefsDao
import com.cardialer.core.data.db.ContactPrefsEntity
import com.cardialer.core.model.Contact
import com.cardialer.core.model.ContactMerger
import com.cardialer.core.model.PhoneNumbers
import com.cardialer.telephony.api.ContactSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.text.Collator
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContactsRepository @Inject constructor(
    private val sources: Set<@JvmSuppressWildcards ContactSource>,
    private val prefsDao: ContactPrefsDao,
    settingsRepository: SettingsRepository,
) {
    private val enabledSources = settingsRepository.settings.map { it.contactSources }.distinctUntilChanged()

    private val allSourceContacts: Flow<List<Contact>> =
        if (sources.isEmpty()) flowOf(emptyList())
        else combine(sources.map { it.contacts }) { lists -> lists.flatMap { it } }

    /** Rubrica unificata: sorgenti abilitate, doppioni uniti, numero predefinito, ordine alfabetico. */
    val contacts: Flow<List<Contact>> = combine(
        allSourceContacts,
        enabledSources,
        prefsDao.observeAll(),
    ) { contacts, enabled, prefs ->
        val preferred = prefs.associate { it.contactKey to it.preferredNumber }
        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        ContactMerger.merge(contacts.filter { it.source in enabled })
            .map { it.copy(preferredNumber = preferred[it.key]) }
            .sortedWith(compareBy(collator) { it.displayName })
    }.flowOn(Dispatchers.Default)

    fun refresh() = sources.forEach { it.refresh() }

    /** Contatto a cui appartiene un numero (formati diversi riconosciuti), per chiamate e registro. */
    fun findByNumber(contacts: List<Contact>, number: String): Contact? =
        if (number.isBlank()) null
        else contacts.firstOrNull { c -> c.numbers.any { PhoneNumbers.sameNumber(it.number, number) } }

    suspend fun setPreferredNumber(contact: Contact, number: String?) =
        prefsDao.upsert(ContactPrefsEntity(contact.key, number))
}
