package com.cardialer.core.model

/** Esito di una richiesta di chiamata vocale. */
sealed interface VoiceDialResult {
    /** Un solo candidato sicuro: si può chiamare (con conferma). */
    data class Call(val contact: Contact?, val number: PhoneNumber) : VoiceDialResult

    /** Più contatti simili: si chiede quale. */
    data class Choose(val options: List<Pair<Contact, PhoneNumber>>) : VoiceDialResult

    data class NotFound(val heard: String) : VoiceDialResult
}

object VoiceDial {
    private val PREFIX = Regex(
        "^(per favore\\s+)?(chiama(re)?|telefona(re)?( a)?|fai una chiamata a|call|dial|phone|ring)\\s+",
        RegexOption.IGNORE_CASE,
    )

    private val TYPE_WORDS: List<Pair<Regex, PhoneNumberType>> = listOf(
        Regex("(cellulare|telefonino|cell|mobile|cellphone)") to PhoneNumberType.MOBILE,
        Regex("(casa|home)") to PhoneNumberType.HOME,
        Regex("(lavoro|ufficio|work|office)") to PhoneNumberType.WORK,
    )
    private val TYPE_SUFFIX = Regex("\\s+(al|sul|a|in|on|at|the)?\\s*(cellulare|telefonino|cell|mobile|cellphone|casa|home|lavoro|ufficio|work|office)$", RegexOption.IGNORE_CASE)

    private const val SURE_SCORE = 0.8
    private const val MIN_GAP = 0.12
    private const val MIN_SCORE = 0.6

    /** Testo dettato → (cosa cercare, tipo di numero chiesto). */
    fun parse(text: String): Pair<String, PhoneNumberType?> {
        var t = text.trim().replace(PREFIX, "")
        var type: PhoneNumberType? = null
        TYPE_SUFFIX.find(t)?.let { m ->
            val word = m.groupValues[2].lowercase()
            type = TYPE_WORDS.firstOrNull { it.first.matches(word) }?.second
            t = t.removeRange(m.range)
        }
        return t.trim() to type
    }

    private fun looksLikeNumber(text: String): Boolean {
        val digits = text.count(Char::isDigit)
        return digits >= 3 && text.all { it.isDigit() || it.isWhitespace() || it in "+-./()" }
    }

    /**
     * @param hypotheses frasi riconosciute, dalla più probabile; si usano tutte perché il
     * riconoscitore a volte mette il nome giusto in seconda posizione.
     */
    fun resolve(contacts: List<Contact>, hypotheses: List<String>): VoiceDialResult {
        val heard = hypotheses.firstOrNull().orEmpty()
        val parsed = hypotheses.filter { it.isNotBlank() }.map(::parse)

        parsed.firstOrNull { looksLikeNumber(it.first) }?.let { (number, _) ->
            val clean = DialFormats.clean(number)
            val contact = contacts.firstOrNull { c -> c.numbers.any { PhoneNumbers.sameNumber(it.number, clean) } }
            return VoiceDialResult.Call(contact, PhoneNumber(clean))
        }

        // Miglior punteggio per contatto tra tutte le ipotesi.
        val scores = HashMap<Contact, Double>()
        var type: PhoneNumberType? = null
        for ((query, t) in parsed) {
            if (query.isBlank()) continue
            if (type == null) type = t
            for (c in contacts) {
                val s = FuzzyMatch.score(c.displayName, query)
                if (s > (scores[c] ?: 0.0)) scores[c] = s
            }
        }
        val ranked = scores.entries.filter { it.value >= MIN_SCORE }.sortedByDescending { it.value }
        if (ranked.isEmpty()) return VoiceDialResult.NotFound(heard)

        fun numberFor(c: Contact): PhoneNumber? =
            type?.let { wanted -> c.numbers.firstOrNull { it.type == wanted } } ?: c.defaultNumber

        val best = ranked.first()
        val second = ranked.getOrNull(1)?.value ?: 0.0
        val bestNumber = numberFor(best.key)
        // Sicuro se il nome detto è esatto (e l'altro no), o se stacca bene il secondo.
        val exact = best.value >= 0.999 && second < 0.999
        if (bestNumber != null && (exact || (best.value >= SURE_SCORE && best.value - second >= MIN_GAP))) {
            return VoiceDialResult.Call(best.key, bestNumber)
        }
        val options = ranked.take(4).mapNotNull { e -> numberFor(e.key)?.let { e.key to it } }
        return if (options.isEmpty()) VoiceDialResult.NotFound(heard) else VoiceDialResult.Choose(options)
    }
}
