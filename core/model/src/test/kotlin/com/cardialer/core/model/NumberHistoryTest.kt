package com.cardialer.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberHistoryTest {
    private fun e(number: String, time: Long, dir: CallDirection = CallDirection.MISSED) =
        CallLogEntry("$number$time", number, null, dir, time, 0, DataSource.DEVICE)

    private val log = listOf(
        e("+393331234567", 300, CallDirection.INCOMING),
        e("3331234567", 200),
        e("0301234567", 250),
        e("00393331234567", 100, CallDirection.OUTGOING),
    )

    @Test fun countsAllFormatsOfTheNumber() {
        val h = NumberHistory.of("333 123 4567", log, beforeMillis = 1_000)!!
        assertEquals(3, h.calls)
        assertEquals(300L, h.last?.timestampMillis)
    }

    @Test fun ignoresTheCurrentCall() = assertEquals(2, NumberHistory.of("3331234567", log, beforeMillis = 300)?.calls)

    @Test fun firstCall() {
        val h = NumberHistory.of("3489998877", log, 1_000)!!
        assertEquals(0, h.calls)
        assertNull(h.last)
    }

    @Test fun noNumberNoHistory() = assertNull(NumberHistory.of("", log, 1_000))
}
