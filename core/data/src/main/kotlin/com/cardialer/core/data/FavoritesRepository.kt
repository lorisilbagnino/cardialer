package com.cardialer.core.data

import com.cardialer.core.data.db.FavoriteEntity
import com.cardialer.core.data.db.FavoritesDao
import com.cardialer.core.model.Contact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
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
) {
    val favorites: Flow<List<Favorite>> = combine(dao.observeAll(), contactsRepository.contacts) { favs, contacts ->
        val byKey = contacts.associateBy { it.key }
        favs.map { f -> Favorite(f.contactKey, byKey[f.contactKey]?.displayName ?: f.displayName, byKey[f.contactKey], f.number) }
    }

    suspend fun add(contact: Contact) {
        val number = contact.defaultNumber?.number ?: return
        dao.upsert(FavoriteEntity(contact.key, contact.displayName, number, dao.nextPosition()))
    }

    suspend fun remove(key: String) = dao.delete(key)

    suspend fun reorder(keysInOrder: List<String>) = dao.reorder(keysInOrder)

    /** Aggiunge in coda i contatti contrassegnati con la stella nella rubrica di origine. */
    suspend fun importStarred(contacts: List<Contact>, existing: Set<String>) {
        var position = dao.nextPosition()
        val starred = contacts.filter { it.isStarred && it.key !in existing }.mapNotNull { c ->
            c.defaultNumber?.let { FavoriteEntity(c.key, c.displayName, it.number, position++) }
        }
        dao.upsertAll(starred)
    }
}
