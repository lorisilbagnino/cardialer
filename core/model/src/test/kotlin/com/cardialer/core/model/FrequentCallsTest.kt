package com.cardialer.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FrequentCallsTest {
    private val now = 10_000_000_000L
    private val day = 24 * 60 * 60 * 1000L

    private fun call(number: String, dir: CallDirection, daysAgo: Int) =
        CallLogEntry("$number-$daysAgo-$dir", number, null, dir, now - daysAgo * day, 30, DataSource.BLUETOOTH_PHONE)

    @Test
    fun ranksByCountAndMergesFormats() {
        val log = listOf(
            call("+393331234567", CallDirection.OUTGOING, 1),
            call("3331234567", CallDirection.INCOMING, 2),
            call("0039 333 1234567", CallDirection.OUTGOING, 3),
            call("3470000000", CallDirection.OUTGOING, 1),
            call("3470000000", CallDirection.OUTGOING, 5),
            call("3490000000", CallDirection.MISSED, 1),
            call("3490000000", CallDirection.MISSED, 2),
            call("3400000000", CallDirection.OUTGOING, 90),
            call("3400000000", CallDirection.OUTGOING, 91),
        )
        val top = FrequentCalls.top(log, now)
        assertEquals(listOf(3, 2), top.map { it.count })
        assertEquals("+393331234567", top.first().number)
    }

    @Test
    fun excludesFavorites() {
        val log = listOf(call("3331234567", CallDirection.OUTGOING, 1), call("3331234567", CallDirection.OUTGOING, 2))
        assertEquals(emptyList<FrequentNumber>(), FrequentCalls.top(log, now) { PhoneNumbers.sameNumber(it, "+393331234567") })
    }
}
