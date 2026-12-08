package com.cardialer.core.model

/** Versione "1.2.3" (anche "v1.2.3", "1.2.3-beta"): si confrontano i numeri, il suffisso conta meno. */
data class AppVersion(val parts: List<Int>, val suffix: String) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion): Int {
        for (i in 0 until maxOf(parts.size, other.parts.size)) {
            val c = (parts.getOrElse(i) { 0 }).compareTo(other.parts.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        // A parità di numeri, la versione senza suffisso (definitiva) è più recente.
        return when {
            suffix == other.suffix -> 0
            suffix.isEmpty() -> 1
            other.suffix.isEmpty() -> -1
            else -> suffix.compareTo(other.suffix)
        }
    }

    override fun toString() = parts.joinToString(".") + if (suffix.isEmpty()) "" else "-$suffix"

    companion object {
        fun parse(text: String): AppVersion? {
            val t = text.trim().removePrefix("v").removePrefix("V")
            val main = t.substringBefore('-')
            val parts = main.split('.').map { it.toIntOrNull() ?: return null }
            if (parts.isEmpty()) return null
            return AppVersion(parts, if ('-' in t) t.substringAfter('-') else "")
        }
    }
}
