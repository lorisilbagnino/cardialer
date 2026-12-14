package com.cardialer.telephony.fyt

import com.cardialer.telephony.api.SyncProblem

/** Riepilogo di un download del registro chiamate: per tipo, quante voci e di quando. */
data class TypeStats(val count: Int, val oldestMillis: Long, val newestMillis: Long, val undated: Int)

/** Conti e analisi del download (logica pura, provata dai test). */
class FytSyncStats {
    val byType = sortedMapOf<Int, TypeStats>()
    var contacts = 0
        private set

    val calls: Int get() = byType.values.sumOf { it.count }

    fun addContact() {
        contacts++
    }

    fun addCall(type: Int, timeMillis: Long) {
        val old = byType[type]
        val dated = timeMillis > 0
        byType[type] = if (old == null) {
            TypeStats(1, if (dated) timeMillis else Long.MAX_VALUE, if (dated) timeMillis else 0, if (dated) 0 else 1)
        } else {
            TypeStats(
                old.count + 1,
                if (dated) minOf(old.oldestMillis, timeMillis) else old.oldestMillis,
                if (dated) maxOf(old.newestMillis, timeMillis) else old.newestMillis,
                old.undated + if (dated) 0 else 1,
            )
        }
    }

    /** Chiamata persa più recente secondo i tipi assunti in [FytCallLog.direction]. */
    fun newestMissed(): Long? =
        byType.filterKeys { FytCallLog.direction(it) == com.cardialer.core.model.CallDirection.MISSED }
            .values.maxOfOrNull { it.newestMillis }?.takeIf { it > 0 }

    /** Primo problema evidente nel registro scaricato, o `null`. */
    fun problem(): SyncProblem? {
        if (byType.keys.any { it !in KNOWN_TYPES }) return SyncProblem.UNKNOWN_CALL_TYPES
        if (calls < MIN_CALLS_FOR_MISSED_CHECK) return null
        val newest = byType.values.maxOf { it.newestMillis }
        val missed = newestMissed()
        return if (missed == null || newest - missed > STALE_MISSED_MS) SyncProblem.MISSED_CALLS_STALE else null
    }

    fun clear() {
        byType.clear()
        contacts = 0
    }

    companion object {
        val KNOWN_TYPES = 1..6
        const val MIN_CALLS_FOR_MISSED_CHECK = 20
        const val STALE_MISSED_MS = 30L * 24 * 3600 * 1000
    }
}
