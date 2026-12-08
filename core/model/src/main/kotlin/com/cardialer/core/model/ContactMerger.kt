package com.cardialer.core.model

object ContactMerger {
    /** Priorità della sorgente quando lo stesso contatto arriva da più rubriche. */
    private val SOURCE_PRIORITY = listOf(DataSource.BLUETOOTH_PHONE, DataSource.DEVICE, DataSource.GOOGLE)

    /**
     * Unisce i contatti con lo stesso nome (senza distinzione di maiuscole e accenti) che
     * condividono almeno un numero, o di cui uno non ha numeri in comune ma lo stesso nome e
     * la stessa sorgente. I numeri doppi vengono tolti.
     */
    fun merge(contacts: List<Contact>): List<Contact> {
        val result = mutableListOf<Contact>()
        contacts
            .sortedBy { SOURCE_PRIORITY.indexOf(it.source) }
            .groupBy { it.key }
            .values
            .forEach { sameName ->
                val groups = mutableListOf<MutableList<Contact>>()
                for (c in sameName) {
                    val target = groups.firstOrNull { g -> g.any { overlaps(it, c) } }
                    if (target != null) target += c else groups += mutableListOf(c)
                }
                groups.forEach { result += combine(it) }
            }
        return result
    }

    private fun overlaps(a: Contact, b: Contact): Boolean =
        (a.source == b.source && a.id == b.id) ||
            a.numbers.any { na -> b.numbers.any { nb -> PhoneNumbers.sameNumber(na.number, nb.number) } }

    private fun combine(group: List<Contact>): Contact {
        val first = group.first()
        if (group.size == 1) return first.copy(numbers = dedupe(first.numbers))
        return first.copy(
            numbers = dedupe(group.flatMap { it.numbers }),
            photoUri = group.firstNotNullOfOrNull { it.photoUri },
            isStarred = group.any { it.isStarred },
        )
    }

    private fun dedupe(numbers: List<PhoneNumber>): List<PhoneNumber> {
        val out = mutableListOf<PhoneNumber>()
        for (n in numbers) {
            val i = out.indexOfFirst { PhoneNumbers.sameNumber(it.number, n.number) || it.number == n.number }
            when {
                i < 0 -> out += n
                // Tiene la versione più informativa (tipo noto o principale).
                out[i].type == PhoneNumberType.OTHER && n.type != PhoneNumberType.OTHER -> out[i] = n.copy(isPrimary = n.isPrimary || out[i].isPrimary)
                n.isPrimary -> out[i] = out[i].copy(isPrimary = true)
            }
        }
        return out
    }
}

object ContactSearch {
    /**
     * Ogni parola della ricerca deve essere l'inizio di una parola del nome ("mar ros" trova
     * "Mario Rossi"); una ricerca di sole cifre cerca anche dentro i numeri.
     */
    fun matches(contact: Contact, query: String): Boolean {
        val q = ContactText.normalize(query)
        if (q.isEmpty()) return true
        val words = ContactText.normalize(contact.displayName).split(' ', '-', '\'', '.')
        val nameMatch = q.split(' ').all { token -> words.any { it.startsWith(token) } }
        if (nameMatch) return true
        val digits = query.filter { it.isDigit() }
        val looksNumeric = digits.length >= 3 && query.all { it.isDigit() || it in " +-()/." }
        return looksNumeric && contact.numbers.any { PhoneNumbers.digits(it.number).contains(PhoneNumbers.digits(digits)) }
    }
}
