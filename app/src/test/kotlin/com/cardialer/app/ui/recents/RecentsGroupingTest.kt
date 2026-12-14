package com.cardialer.app.ui.recents

import com.cardialer.core.model.CallDirection
import com.cardialer.core.model.CallDirection.INCOMING
import com.cardialer.core.model.CallDirection.MISSED
import com.cardialer.core.model.CallDirection.OUTGOING
import com.cardialer.core.model.CallLogEntry
import com.cardialer.core.model.DataSource
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RecentsGroupingTest {
    private val noon = LocalDate.of(2026, 12, 14).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private var n = 0

    /** Voci dalla più recente: ogni voce è un minuto prima della precedente. */
    private fun log(vararg calls: Pair<String, CallDirection>, name: String? = null) = calls.map { (number, dir) ->
        n++
        CallLogEntry("$n", number, name, dir, noon - n * 60_000L, 0, DataSource.BLUETOOTH_PHONE)
    }

    private fun items(entries: List<CallLogEntry>) =
        RecentsViewModel.group(entries, entries) { null }.filterIsInstance<RecentsRow.Item>()

    @Test fun missedFromSameNumberGroupedEvenIfNotConsecutive() {
        val rows = items(log("333111" + "2222" to MISSED, "347000" + "0000" to INCOMING, "+39 3331112222" to MISSED))
        assertEquals(listOf(2, 1), rows.map { it.count })
    }

    @Test fun callBackSplitsMissedGroups() {
        val rows = items(log("3331112222" to MISSED, "3331112222" to OUTGOING, "3331112222" to MISSED))
        assertEquals(listOf(1, 1, 1), rows.map { it.count })
    }

    @Test fun nameFromPhoneLogForUnknownNumbers() {
        val named = log("3331112222" to INCOMING, name = "Idraulico")
        val unnamed = log("3331112222" to MISSED)
        val all = (unnamed + named).sortedByDescending { it.timestampMillis }
        val rows = RecentsViewModel.group(all, all) { null }.filterIsInstance<RecentsRow.Item>()
        assertEquals(listOf("Idraulico", "Idraulico"), rows.map { it.name })
    }
}
