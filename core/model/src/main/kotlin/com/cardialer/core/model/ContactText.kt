package com.cardialer.core.model

import java.text.Normalizer

object ContactText {
    private val DIACRITICS = "\\p{Mn}+".toRegex()
    private val SPACES = "\\s+".toRegex()

    /** Minuscolo, senza accenti e spazi doppi: "  Nicolò  D'Àngelo" → "nicolo d'angelo". */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .lowercase()
            .replace(SPACES, " ")
            .trim()

    fun key(displayName: String): String = normalize(displayName)

    /** Lettera della sezione per l'indice A–Z; '#' per numeri e simboli. */
    fun sectionOf(displayName: String): Char {
        val c = normalize(displayName).firstOrNull()?.uppercaseChar() ?: return '#'
        return if (c in 'A'..'Z') c else '#'
    }
}

object PhoneNumbers {
    private const val MATCH_DIGITS = 9

    /** Solo cifre, con il prefisso internazionale "00" trattato come "+". */
    fun digits(number: String): String {
        val d = number.filter { it.isDigit() }
        return if (number.trimStart().startsWith("00")) d.removePrefix("00") else d
    }

    /**
     * Chiave per riconoscere lo stesso numero scritto in modi diversi
     * ("+39 333 1234567", "0039333…", "333-1234567"): le ultime 9 cifre.
     */
    fun matchKey(number: String): String = digits(number).takeLast(MATCH_DIGITS)

    /** Per lo schermo: il prefisso internazionale "00" diventa "+" ("0039 333…" → "+39 333…"). */
    fun international(number: String): String {
        val t = number.trim()
        return if (t.startsWith("00") && t.length > 4) "+" + t.substring(2).trimStart() else t
    }

    fun sameNumber(a: String, b: String): Boolean {
        val ka = matchKey(a)
        return ka.isNotEmpty() && ka == matchKey(b)
    }
}
