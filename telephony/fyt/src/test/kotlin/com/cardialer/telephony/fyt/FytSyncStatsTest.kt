package com.cardialer.telephony.fyt

import com.cardialer.telephony.api.SyncProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FytSyncStatsTest {
    private val day = 24 * 3600 * 1000L
    private val now = 1_800_000_000_000L

    private fun stats(missedAgeDays: Long?, others: Int = 30, extraType: Int? = null) = FytSyncStats().apply {
        repeat(others) { addCall(if (it % 2 == 0) 1 else 2, now - it * day / 4) }
        missedAgeDays?.let { addCall(3, now - it * day) }
        extraType?.let { addCall(it, now) }
    }

    @Test fun recentMissedIsFine() = assertNull(stats(missedAgeDays = 2).problem())

    @Test fun staleMissedIsReported() = assertEquals(SyncProblem.MISSED_CALLS_STALE, stats(missedAgeDays = 90).problem())

    @Test fun noMissedAtAllIsReported() = assertEquals(SyncProblem.MISSED_CALLS_STALE, stats(missedAgeDays = null).problem())

    @Test fun smallLogsAreNotJudged() = assertNull(stats(missedAgeDays = null, others = 5).problem())

    @Test fun unknownTypeIsReported() = assertEquals(SyncProblem.UNKNOWN_CALL_TYPES, stats(missedAgeDays = 1, extraType = 9).problem())

    @Test fun countsAndRanges() {
        val s = FytSyncStats()
        s.addCall(3, 100)
        s.addCall(3, 50)
        s.addCall(3, 0)
        assertEquals(TypeStats(3, 50, 100, 1), s.byType[3])
        assertEquals(3, s.calls)
        assertEquals(100L, s.newestMissed())
    }
}
