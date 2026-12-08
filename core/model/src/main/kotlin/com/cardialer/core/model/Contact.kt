package com.cardialer.core.model

/** Origine di un contatto o di una voce del registro chiamate. */
enum class DataSource { BLUETOOTH_PHONE, DEVICE, GOOGLE }

enum class PhoneNumberType { MOBILE, HOME, WORK, MAIN, OTHER }

data class PhoneNumber(
    val number: String,
    val type: PhoneNumberType = PhoneNumberType.OTHER,
    val label: String? = null,
    /** Indicato come principale dalla rubrica di origine. */
    val isPrimary: Boolean = false,
)

data class Contact(
    val id: String,
    val displayName: String,
    val numbers: List<PhoneNumber>,
    val source: DataSource,
    val photoUri: String? = null,
    /** Contrassegnato come preferito nella rubrica di origine. */
    val isStarred: Boolean = false,
    /** Numero scelto dall'utente per il tap singolo (gestito dall'app, non dalla rubrica). */
    val preferredNumber: String? = null,
) {
    /**
     * Numero da chiamare con il tap singolo: quello scelto dall'utente, altrimenti
     * il principale della rubrica, altrimenti il cellulare, altrimenti il primo.
     */
    /**
     * Chiave stabile per i dati propri dell'app (numero predefinito, preferiti). Non si usa
     * l'id della rubrica perché la sincronizzazione Bluetooth ricrea i contatti a ogni
     * collegamento, cambiandone gli id.
     */
    val key: String get() = ContactText.key(displayName)

    val defaultNumber: PhoneNumber?
        get() = numbers.firstOrNull { it.number == preferredNumber }
            ?: numbers.firstOrNull { it.isPrimary }
            ?: numbers.firstOrNull { it.type == PhoneNumberType.MOBILE }
            ?: numbers.firstOrNull()
}
