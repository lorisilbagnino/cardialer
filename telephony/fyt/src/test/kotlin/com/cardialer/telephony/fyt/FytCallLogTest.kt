package com.cardialer.telephony.fyt

import com.cardialer.core.model.CallDirection
import com.cardialer.core.model.CallEnd
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class FytCallLogTest {
    @Test
    fun parsesPhoneEntry() {
        val e = FytCallLog.phoneEntry(3, listOf("Mario Rossi", "+393331234567", "2026/12/09 18:30:00"), 0)
        assertNotNull(e)
        assertEquals("Mario Rossi", e!!.name)
        assertEquals(CallDirection.MISSED, e.direction)
        assertEquals(FytCallLog.parseTime("20261209183000"), e.timestampMillis)
    }

    @Test
    fun ownCallsAlreadyInPhoneLogAreNotDuplicated() {
        val t = FytCallLog.parseTime("2026/12/09 18:30:00")
        val phone = listOf(FytCallLog.phoneEntry(1, listOf("", "00393331234567", "2026/12/09 18:30:00"), 0)!!)
        val same = FytCallLog.ownEntry(CallEnd("3331234567", wasOutgoing = true, wasConnected = true, failed = false, startedAtMillis = t + 20_000, connectedAtMillis = t + 30_000), t + 90_000)
        val other = FytCallLog.ownEntry(CallEnd("3470000000", wasOutgoing = false, wasConnected = false, failed = false, startedAtMillis = t + 3_600_000), t + 3_620_000)
        val merged = FytCallLog.merge(phone, listOf(same, other))
        assertEquals(2, merged.size)
        assertEquals(CallDirection.MISSED, merged.first().direction)
        assertEquals(60L, same.durationSeconds)
    }

    @Test
    fun answeredCallbackRightAfterMissedCallIsKept() {
        val t = FytCallLog.parseTime("2026/12/09 18:30:00")
        val phone = listOf(FytCallLog.phoneEntry(3, listOf("", "3331234567", "2026/12/09 18:30:00"), 0)!!)
        val callback = FytCallLog.ownEntry(CallEnd("3331234567", wasOutgoing = false, wasConnected = true, failed = false, startedAtMillis = t + 20_000, connectedAtMillis = t + 25_000), t + 60_000)
        assertEquals(2, FytCallLog.merge(phone, listOf(callback)).size)
    }

    @Test
    fun serializationRoundTrip() {
        val e = FytCallLog.phoneEntry(2, listOf("Anna\tF", "3391112222", "2026/12/01 08:00:00"), 4)!!
        val back = FytCallLog.deserialize(FytCallLog.serialize(listOf(e)))
        assertEquals(listOf(e.copy(name = "Anna F")), back)
    }

    @Test
    fun callNumberSkipsNonNumericStrings() {
        assertEquals("3331234567", FytProtocol.callNumber(arrayOf("1", "3331234567")))
        assertEquals("+39 333 1234567", FytProtocol.callNumber(arrayOf("+39 333 1234567")))
    }
}
