package com.cardialer.telephony.fyt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FytPhonebookEntryTest {
    @Test fun namedEntry() = assertEquals("Mario Rossi" to "3331234567", FytContactSource.parseEntry(listOf("Mario Rossi", "3331234567")))

    @Test fun numberFirstIsAccepted() = assertEquals("Officina" to "+39 030 1234", FytContactSource.parseEntry(listOf("+39 030 1234", "Officina")))

    @Test fun emptyNameHasNoName() = assertEquals(null to "3480001122", FytContactSource.parseEntry(listOf("", "3480001122")))

    @Test fun numberAsNameHasNoName() = assertEquals(null to "+393480001122", FytContactSource.parseEntry(listOf("+393480001122", "3480001122")))

    @Test fun noNumberIsIgnored() = assertNull(FytContactSource.parseEntry(listOf("Mario Rossi", "")))
}
