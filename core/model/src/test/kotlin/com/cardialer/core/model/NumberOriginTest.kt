package com.cardialer.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class NumberOriginTest {
    private val it = Locale.ITALIAN

    @Test fun italianMobile() = assertEquals(NumberOrigin(NumberKind.MOBILE, null, null), NumberOrigins.of("+39 333 123 4567", "IT", it))

    @Test fun italianLandlineHasPlace() {
        val o = NumberOrigins.of("030 1234567", "IT", it)!!
        assertEquals(NumberKind.LANDLINE, o.kind)
        assertEquals("Brescia", o.place)
        assertNull(o.country)
    }

    @Test fun zeroZeroPrefixIsInternational() = assertEquals("Brescia", NumberOrigins.of("0039 030 1234567", "IT", it)?.place)

    @Test fun milan() = assertEquals(NumberKind.LANDLINE, NumberOrigins.of("02 12345678", "IT", it)?.kind)

    @Test fun tollFree() = assertEquals(NumberKind.TOLL_FREE, NumberOrigins.of("800 123456", "IT", it)?.kind)

    @Test fun foreignMobileHasCountry() {
        val o = NumberOrigins.of("+49 151 12345678", "IT", it)!!
        assertEquals(NumberKind.MOBILE, o.kind)
        assertEquals("Germania", o.country)
    }

    @Test fun shortAndInvalidNumbersHaveNoOrigin() {
        assertNull(NumberOrigins.of("112", "IT", it))
        assertNull(NumberOrigins.of("Privato", "IT", it))
        assertNull(NumberOrigins.of("", "IT", it))
    }

    @Test fun e164() {
        assertEquals("+390301234567", NumberOrigins.e164("030 1234567", "IT"))
        assertEquals("+393331234567", NumberOrigins.e164("0039 333 1234567", "IT"))
        assertNull(NumberOrigins.e164("112", "IT"))
    }
}
