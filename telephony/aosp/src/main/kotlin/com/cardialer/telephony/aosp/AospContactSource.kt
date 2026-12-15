package com.cardialer.telephony.aosp

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.core.content.ContextCompat
import com.cardialer.core.model.Contact
import com.cardialer.core.model.DataSource
import com.cardialer.core.model.PhoneNumber
import com.cardialer.core.model.PhoneNumberType
import com.cardialer.telephony.api.ContactSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Legge la rubrica di Android (ContactsProvider). Sulle autoradio con stack Bluetooth AOSP
 * contiene anche i contatti scaricati dal telefono via PBAP, riconoscibili dal tipo di account.
 */
@Singleton
class AospContactSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : ContactSource {

    private val refreshTrigger = MutableStateFlow(0)

    @OptIn(FlowPreview::class)
    override val contacts: Flow<List<Contact>> =
        merge(providerChanges(context.contentResolver), refreshTrigger.map { })
            .debounce(300)
            .conflate()
            .map { query() }
            .flowOn(Dispatchers.IO)

    override fun isAvailable(): Boolean = hasPermission()

    override fun refresh() {
        refreshTrigger.value++
    }

    private fun hasPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun providerChanges(resolver: ContentResolver): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        // Senza permesso Android rifiuta l'osservatore (SecurityException): si aspetta che
        // l'utente lo conceda, al primo avvio la richiesta arriva dopo.
        while (!hasPermission() || runCatching { resolver.registerContentObserver(ContactsContract.AUTHORITY_URI, true, observer) }.isFailure) {
            delay(PERMISSION_POLL_MS)
        }
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }

    private fun query(): List<Contact> {
        if (!hasPermission()) return emptyList()
        val cursor = runCatching {
            context.contentResolver.query(
                Phone.CONTENT_URI,
                PROJECTION,
                null,
                null,
                "${Phone.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC",
            )
        }.getOrNull() ?: return emptyList()

        // Un contatto Android può unire account diversi: lo si divide per sorgente, così il
        // filtro delle sorgenti nelle impostazioni lavora riga per riga.
        val byContactAndSource = LinkedHashMap<Pair<String, DataSource>, Contact>()
        cursor.use { c ->
            val iLookup = c.getColumnIndexOrThrow(Phone.LOOKUP_KEY)
            val iName = c.getColumnIndexOrThrow(Phone.DISPLAY_NAME_PRIMARY)
            val iNumber = c.getColumnIndexOrThrow(Phone.NUMBER)
            val iType = c.getColumnIndexOrThrow(Phone.TYPE)
            val iLabel = c.getColumnIndexOrThrow(Phone.LABEL)
            val iPrimary = c.getColumnIndexOrThrow(Phone.IS_PRIMARY)
            val iPhoto = c.getColumnIndexOrThrow(Phone.PHOTO_THUMBNAIL_URI)
            val iStarred = c.getColumnIndexOrThrow(Phone.STARRED)
            val iAccount = c.getColumnIndexOrThrow(ContactsContract.RawContacts.ACCOUNT_TYPE)
            while (c.moveToNext()) {
                val number = c.getString(iNumber)?.trim().orEmpty()
                // Solo numeri veri: un contatto senza numeri con cifre non compare in rubrica.
                if (number.none { it.isDigit() }) continue
                val lookup = c.getString(iLookup) ?: continue
                // Senza nome (Android usa il numero come nome) non è un contatto da mostrare: il
                // numero resta comunque nel registro chiamate.
                val name = c.getString(iName)?.trim()?.takeIf { n -> n.any(Char::isLetter) } ?: continue
                val source = sourceOf(c.getString(iAccount))
                val phone = PhoneNumber(
                    number = number,
                    type = typeOf(c.getInt(iType)),
                    label = c.getString(iLabel),
                    isPrimary = c.getInt(iPrimary) != 0,
                )
                val key = lookup to source
                val existing = byContactAndSource[key]
                byContactAndSource[key] = existing?.copy(numbers = existing.numbers + phone)
                    ?: Contact(
                        id = lookup,
                        displayName = name,
                        numbers = listOf(phone),
                        source = source,
                        photoUri = c.getString(iPhoto),
                        isStarred = c.getInt(iStarred) != 0,
                    )
            }
        }
        return byContactAndSource.values.toList()
    }

    companion object {
        private const val PERMISSION_POLL_MS = 2_000L
        /** Tipo di account usato dal client PBAP di AOSP per i contatti del telefono collegato. */
        const val PBAP_ACCOUNT_TYPE = "com.android.bluetooth.pbapsync"
        private const val GOOGLE_ACCOUNT_TYPE = "com.google"

        private val PROJECTION = arrayOf(
            Phone.LOOKUP_KEY,
            Phone.DISPLAY_NAME_PRIMARY,
            Phone.NUMBER,
            Phone.TYPE,
            Phone.LABEL,
            Phone.IS_PRIMARY,
            Phone.PHOTO_THUMBNAIL_URI,
            Phone.STARRED,
            ContactsContract.RawContacts.ACCOUNT_TYPE,
        )

        fun sourceOf(accountType: String?): DataSource = when {
            accountType == null -> DataSource.DEVICE
            accountType == PBAP_ACCOUNT_TYPE -> DataSource.BLUETOOTH_PHONE
            // Alcuni produttori usano account propri per la rubrica scaricata dal telefono.
            accountType.contains("bluetooth", ignoreCase = true) ||
                accountType.contains("pbap", ignoreCase = true) -> DataSource.BLUETOOTH_PHONE
            accountType == GOOGLE_ACCOUNT_TYPE -> DataSource.GOOGLE
            else -> DataSource.DEVICE
        }

        private fun typeOf(type: Int): PhoneNumberType = when (type) {
            Phone.TYPE_MOBILE, Phone.TYPE_WORK_MOBILE -> PhoneNumberType.MOBILE
            Phone.TYPE_HOME -> PhoneNumberType.HOME
            Phone.TYPE_WORK, Phone.TYPE_COMPANY_MAIN -> PhoneNumberType.WORK
            Phone.TYPE_MAIN -> PhoneNumberType.MAIN
            else -> PhoneNumberType.OTHER
        }
    }
}
