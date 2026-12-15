package com.cardialer.core.model

/** Chiamate precedenti con un numero: quante e l'ultima (di qualsiasi direzione). */
data class NumberHistory(val calls: Int, val last: CallLogEntry?) {
    companion object {
        /**
         * Storico di [number] nel registro, contando solo le chiamate prima di [beforeMillis]
         * (così la chiamata in corso, se è già nel registro, non conta).
         */
        fun of(number: String, entries: List<CallLogEntry>, beforeMillis: Long): NumberHistory? {
            if (PhoneNumbers.matchKey(number).isEmpty()) return null
            val previous = entries.filter { it.timestampMillis < beforeMillis && PhoneNumbers.sameNumber(it.number, number) }
            return NumberHistory(previous.size, previous.maxByOrNull { it.timestampMillis })
        }
    }
}
