package com.cardialer.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DialFormatsTest {
    private fun auto(n: String, zz: Boolean = false, prefix: String = "+39") =
        DialFormats.candidates(n, prefix, NumberFormatMode.AUTO, zz)

    @Test fun countryCode() {
        assertEquals("39", DialFormats.countryCode("+39"))
        assertEquals("39", DialFormats.countryCode("0039"))
        assertEquals("44", DialFormats.countryCode(" 44 "))
        assertNull(DialFormats.countryCode("+"))
        assertNull(DialFormats.countryCode("+3a"))
    }

    @Test fun autoFromInternational() = assertEquals(
        listOf("+393331234567", "00393331234567", "3331234567"),
        auto("+39 333 123 4567"),
    )

    @Test fun autoFromNationalMobile() = assertEquals(
        listOf("3331234567", "00393331234567", "+393331234567"),
        auto("333-1234567"),
    )

    @Test fun italianLandlineKeepsZero() = assertEquals(
        listOf("0302345678", "00390302345678", "+390302345678"),
        auto("030 2345678"),
    )

    @Test fun autoFrom00() = assertEquals(
        listOf("00393331234567", "+393331234567", "3331234567"),
        auto("0039 333 1234567"),
    )

    @Test fun preferZeroZeroGoesFirst() = assertEquals(
        listOf("00393331234567", "+393331234567", "3331234567"),
        auto("+39 333 1234567", zz = true),
    )

    @Test fun foreignNumberHasNoNationalForm() = assertEquals(
        listOf("+447700900123", "00447700900123"),
        auto("+44 7700 900123"),
    )

    @Test fun trunkZeroForOtherCountries() = assertEquals(
        listOf("02079460000", "00442079460000", "+442079460000"),
        auto("020 7946 0000", prefix = "+44"),
    )

    @Test fun shortAndServiceNumbersUntouched() {
        assertEquals(listOf("112"), auto("112"))
        assertEquals(listOf("803116"), auto("803 116"))
        assertEquals(listOf("*21#"), auto("*21#"))
    }

    @Test fun fixedModes() {
        assertEquals(listOf("00393331234567"), DialFormats.candidates("+39 333 1234567", "+39", NumberFormatMode.INTERNATIONAL_00))
        assertEquals(listOf("3331234567"), DialFormats.candidates("+39 333 1234567", "+39", NumberFormatMode.NATIONAL))
        assertEquals(listOf("+393331234567"), DialFormats.candidates("3331234567", "+39", NumberFormatMode.INTERNATIONAL_PLUS))
        assertEquals(listOf("+393331234567"), DialFormats.candidates("+39 333 1234567", "+39", NumberFormatMode.AS_SAVED))
    }
}
