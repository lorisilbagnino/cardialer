package com.cardialer.core.data

import com.cardialer.core.data.db.FavoriteEntity
import com.cardialer.core.data.db.FavoritesDao
import com.cardialer.core.model.Contact
import kotlinx.coroutines.flow.Flow
import com.cardialer.telephony.api.PhoneSync
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Preferito pronto per la UI: il contatto aggiornato se è in rubrica, altrimenti nome e numero salvati. */
data class Favorite(val key: String, val name: String, val contact: Contact?, val fallbackNumber: String) {
    val numberToCall: String get() = contact?.defaultNumber?.number ?: fallbackNumber
}

@Singleton
class FavoritesRepository @Inject constructor(
    private val dao: FavoritesDao,
    contactsRepository: ContactsRepository,
    settings: SettingsRepository,
    phoneSyncs: Set<@JvmSuppressWildcards PhoneSync>,
) {
    /**
     * Telefono a cui legare i preferiti: `null` se i preferiti sono in comune (impostazione
     * spenta) o se non si sa quale telefono è collegato.
     */
    private val phone: Flow<String?> = combine(
        settings.settings.map { it.favoritesPerPhone },
        phoneSyncs.firstOrNull { it.isAvailable() }?.state?.map { it.phoneName } ?: flowOf(null),
    ) { perPhone, name -> name?.takeIf { perPhone } }.distinctUntilChanged()

    private var currentPhone: String? = null

    val favorites: Flow<List<Favorite>> = combine(dao.observeAll(), contactsRepository.contacts, phone) { favs, contacts, phone ->
        currentPhone = phone
        val byKey = contacts.associateBy { it.key }
        favs.filter { phone == null || it.phone.isEmpty() || it.phone == phone }
            .distinctBy { it.contactKey }
            .map { f -> Favorite(f.contactKey, byKey[f.contactKey]?.displayName ?: f.displayName, byKey[f.contactKey], f.number) }
    }

    suspend fun add(contact: Contact) {
        val number = contact.defaultNumber?.number ?: return
        dao.upsert(FavoriteEntity(contact.key, contact.displayName, number, dao.nextPosition(), currentPhone.orEmpty()))
    }

    /** Toglie il preferito visibile: quello del telefono collegato e quello in comune. */
    suspend fun remove(key: String) {
        val phone = currentPhone
        if (phone == null) dao.delete(key) else dao.delete(key, listOf(phone, ""))
    }

    suspend fun reorder(keysInOrder: List<String>) = dao.reorder(keysInOrder)

    /** Aggiunge in coda i contatti contrassegnati con la stella nella rubrica di origine. */
    suspend fun importStarred(contacts: List<Contact>, existing: Set<String>) {
        var position = dao.nextPosition()
        val starred = contacts.filter { it.isStarred && it.key !in existing }.mapNotNull { c ->
            c.defaultNumber?.let { FavoriteEntity(c.key, c.displayName, it.number, position++, currentPhone.orEmpty()) }
        }
        dao.upsertAll(starred)
    }
}
