package com.cardialer.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactTest {
    private val home = PhoneNumber("0301234567", PhoneNumberType.HOME)
    private val mobile = PhoneNumber("3331234567", PhoneNumberType.MOBILE)
    private val work = PhoneNumber("0307654321", PhoneNumberType.WORK, isPrimary = true)

    private fun contact(numbers: List<PhoneNumber>, preferred: String? = null) =
        Contact("1", "Mario", numbers, DataSource.DEVICE, preferredNumber = preferred)

    @Test fun userChoiceWins() =
        assertEquals(home, contact(listOf(home, mobile, work), preferred = home.number).defaultNumber)

    @Test fun primaryBeatsMobile() =
        assertEquals(work, contact(listOf(home, mobile, work)).defaultNumber)

    @Test fun mobileBeatsOthers() =
        assertEquals(mobile, contact(listOf(home, mobile)).defaultNumber)

    @Test fun firstAsLastResort() =
        assertEquals(home, contact(listOf(home)).defaultNumber)

    @Test fun staleUserChoiceIsIgnored() =
        assertEquals(mobile, contact(listOf(home, mobile), preferred = "999").defaultNumber)

    @Test fun noNumbers() = assertNull(contact(emptyList()).defaultNumber)
}
