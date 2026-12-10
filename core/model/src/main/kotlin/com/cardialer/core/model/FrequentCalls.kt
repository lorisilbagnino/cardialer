package com.cardialer.core.model

/** Numero chiamato spesso, con il conteggio delle chiamate nel periodo considerato. */
data class FrequentNumber(val number: String, val name: String?, val count: Int, val lastMillis: Long)

object FrequentCalls {
    const val WINDOW_MS = 60L * 24 * 60 * 60 * 1000

    /**
     * I numeri più usati negli ultimi [WINDOW_MS]: chiamate fatte e ricevute con risposta (le
     * perse non contano), lo stesso numero scritto in modi diversi conta una volta. Ordine per
     * numero di chiamate, poi la più recente. Esclusi quelli per cui [exclude] è vero.
     */
    fun top(
        entries: List<CallLogEntry>,
        nowMillis: Long,
        limit: Int = 8,
        minCalls: Int = 2,
        exclude: (String) -> Boolean = { false },
    ): List<FrequentNumber> =
        entries.asSequence()
            .filter { it.number.isNotBlank() && nowMillis - it.timestampMillis <= WINDOW_MS }
            .filter { it.direction == CallDirection.OUTGOING || it.direction == CallDirection.INCOMING }
            .groupBy { PhoneNumbers.matchKey(it.number) }
            .filterKeys { it.isNotEmpty() }
            .values
            .map { calls ->
                val latest = calls.maxBy { it.timestampMillis }
                FrequentNumber(latest.number, calls.firstNotNullOfOrNull { it.name }, calls.size, latest.timestampMillis)
            }
            .filter { it.count >= minCalls && !exclude(it.number) }
            .sortedWith(compareByDescending<FrequentNumber> { it.count }.thenByDescending { it.lastMillis })
            .take(limit)
}
