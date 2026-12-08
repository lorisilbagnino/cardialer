package com.cardialer.core.model

/** Come scrivere il numero quando lo si passa al telefono o alla SIM. */
enum class NumberFormatMode {
    /** Come salvato; se la chiamata non parte, riprova con gli altri formati. */
    AUTO,
    AS_SAVED,
    /** +39 333 1234567 */
    INTERNATIONAL_PLUS,
    /** 0039 333 1234567: utile sulle autoradio che tolgono il "+" (segnalato su ATOTO). */
    INTERNATIONAL_00,
    /** 333 1234567 */
    NATIONAL,
}

object DialFormats {
    /**
     * Prefissi senza "0" iniziale nei numeri nazionali: in Italia, San Marino e Vaticano lo
     * 0 dei fissi fa parte del numero (+39 030…), nel Nord America non c'è. Negli altri
     * paesi il formato nazionale aggiunge lo 0 (+44 20… → 020…).
     */
    private val NO_TRUNK_PREFIX = setOf("1", "39", "378", "379")

    /** "+39", "0039", "39" → "39"; `null` se non valido. */
    fun countryCode(prefix: String): String? {
        val digits = prefix.trim().removePrefix("+").let { if (it.startsWith("00")) it.drop(2) else it }
        return digits.takeIf { it.length in 1..3 && it.all(Char::isDigit) && it.first() != '0' }
    }

    /** Toglie spazi e simboli; tiene il "+" iniziale, "*" e "#". */
    fun clean(number: String): String {
        val trimmed = number.trim()
        val body = trimmed.filter { it.isDigit() || it == '*' || it == '#' }
        return if (trimmed.startsWith("+")) "+$body" else body
    }

    /**
     * Numeri da provare, in ordine. In [NumberFormatMode.AUTO] il primo è quello salvato (o,
     * con [preferZeroZero], la forma con 00) e seguono le alternative: si passa alla successiva
     * solo se la chiamata non parte.
     *
     * I numeri brevi (112, 803116…) e i codici con * o # non vengono mai modificati.
     */
    fun candidates(
        number: String,
        defaultPrefix: String,
        mode: NumberFormatMode,
        preferZeroZero: Boolean = false,
    ): List<String> {
        val cleaned = clean(number)
        if (cleaned.isEmpty()) return emptyList()
        val isInternational = cleaned.startsWith("+") || cleaned.startsWith("00")
        if (cleaned.any { it == '*' || it == '#' } || (!isInternational && cleaned.length <= 6)) {
            return listOf(cleaned)
        }
        val cc = countryCode(defaultPrefix)
        val digits = cleaned.filter(Char::isDigit)

        // Numero internazionale senza prefisso di uscita, es. "39333…".
        val international: String? = when {
            cleaned.startsWith("+") -> digits
            cleaned.startsWith("00") -> digits.drop(2)
            cc == null -> null
            cc in NO_TRUNK_PREFIX -> cc + digits
            else -> cc + digits.removePrefix("0")
        }
        val plus = international?.let { "+$it" }
        val zeroZero = international?.let { "00$it" }
        val national = if (cc != null && international != null && international.startsWith(cc)) {
            val nsn = international.drop(cc.length)
            if (cc in NO_TRUNK_PREFIX) nsn else "0$nsn"
        } else null

        val ordered = when (mode) {
            NumberFormatMode.AS_SAVED -> listOf(cleaned)
            NumberFormatMode.INTERNATIONAL_PLUS -> listOf(plus ?: cleaned)
            NumberFormatMode.INTERNATIONAL_00 -> listOf(zeroZero ?: cleaned)
            NumberFormatMode.NATIONAL -> listOf(national ?: zeroZero ?: cleaned)
            NumberFormatMode.AUTO ->
                if (preferZeroZero) listOf(zeroZero, cleaned, national, plus)
                else listOf(cleaned, zeroZero, plus, national)
        }
        return ordered.filterNotNull().distinct()
    }
}
