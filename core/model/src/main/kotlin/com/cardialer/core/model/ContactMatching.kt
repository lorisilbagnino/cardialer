package com.cardialer.core.model

/** Ricerca dal tastierino: lettere sui tasti (2 = ABC…) e cifre del numero. */
object T9 {
    private val KEYS = mapOf(
        '2' to "abc", '3' to "def", '4' to "ghi", '5' to "jkl",
        '6' to "mno", '7' to "pqrs", '8' to "tuv", '9' to "wxyz",
    )
    private val LETTER_TO_DIGIT: Map<Char, Char> = KEYS.flatMap { (d, letters) -> letters.map { it to d } }.toMap()

    fun encode(text: String): String =
        ContactText.normalize(text).map { c -> if (c.isDigit()) c else LETTER_TO_DIGIT[c] ?: ' ' }.joinToString("")

    /**
     * Contatti che corrispondono alle cifre digitate: il numero contiene le cifre, oppure una
     * parola del nome inizia con le lettere di quei tasti (es. 627 → "Mario"). Prima chi
     * corrisponde per nome, poi per numero.
     */
    fun suggestions(contacts: List<Contact>, digits: String, limit: Int = 3): List<Pair<Contact, PhoneNumber>> {
        val typed = digits.filter(Char::isDigit)
        if (typed.length < 2) return emptyList()
        val byName = mutableListOf<Pair<Contact, PhoneNumber>>()
        val byNumber = mutableListOf<Pair<Contact, PhoneNumber>>()
        for (c in contacts) {
            val numberMatch = c.numbers.firstOrNull { PhoneNumbers.digits(it.number).contains(typed) }
            val nameMatch = encode(c.displayName).split(' ').any { it.startsWith(typed) }
            when {
                nameMatch -> c.defaultNumber?.let { byName += c to it }
                numberMatch != null -> byNumber += c to numberMatch
            }
        }
        return (byName + byNumber).take(limit)
    }
}

object FuzzyMatch {
    /**
     * Somiglianza tra la ricerca dettata e il nome (0–1). Tollera gli errori tipici del
     * riconoscimento vocale ("Giulia Bianchi" → "giulia bianki", "Nicolò" → "nicola") e l'ordine
     * delle parole: ogni parola dettata si confronta con la parola del nome più simile.
     */
    fun score(name: String, query: String): Double {
        val q = ContactText.normalize(query).split(' ').filter { it.isNotEmpty() }
        val n = ContactText.normalize(name).split(' ', '-', '\'').filter { it.isNotEmpty() }
        if (q.isEmpty() || n.isEmpty()) return 0.0
        return q.map { qw -> n.maxOf { similarity(qw, it) } }.average()
    }

    /** Ordina per somiglianza, tenendo solo chi supera [threshold]. */
    fun rank(contacts: List<Contact>, query: String, threshold: Double = 0.6): List<Contact> =
        contacts.map { it to score(it.displayName, query) }
            .filter { it.second >= threshold }
            .sortedByDescending { it.second }
            .map { it.first }

    private fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        // Inizio di parola: "ale" per "alessandro" conta quasi come uguale.
        if (a.length >= 3 && b.startsWith(a)) return 0.9
        val d = distance(a, b)
        return 1.0 - d.toDouble() / maxOf(a.length, b.length)
    }

    /** Distanza di Damerau-Levenshtein (con scambio di lettere adiacenti). */
    private fun distance(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                dp[i][j] = minOf(dp[i][j], dp[i - 2][j - 2] + 1)
            }
        }
        return dp[a.length][b.length]
    }
}
