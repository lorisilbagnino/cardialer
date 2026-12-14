package com.cardialer.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class SunPositionTest {
    private val rome = 41.9 to 12.5
    private fun at(iso: String) = ZonedDateTime.parse(iso).toInstant().toEpochMilli()

    @Test fun summerNoonInRomeIsHigh() =
        assertEquals(71.5, SunPosition.elevationDegrees(rome.first, rome.second, at("2026-06-21T13:15:00+02:00")), 1.5)

    @Test fun dayAndNightInRome() {
        assertFalse(SunPosition.isNight(rome.first, rome.second, at("2026-12-14T12:00:00+01:00")))
        // Tramonto a Roma il 14 dicembre verso le 16:40.
        assertFalse(SunPosition.isNight(rome.first, rome.second, at("2026-12-14T16:30:00+01:00")))
        assertTrue(SunPosition.isNight(rome.first, rome.second, at("2026-12-14T17:00:00+01:00")))
        assertTrue(SunPosition.isNight(rome.first, rome.second, at("2026-12-14T07:00:00+01:00")))
        assertFalse(SunPosition.isNight(rome.first, rome.second, at("2026-12-14T08:00:00+01:00")))
    }
}
