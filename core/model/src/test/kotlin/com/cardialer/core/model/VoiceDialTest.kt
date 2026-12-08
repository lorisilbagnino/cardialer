package com.cardialer.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceDialTest {
    private val mario = Contact(
        "1", "Mario Rossi",
        listOf(
            PhoneNumber("+39 333 1234567", PhoneNumberType.MOBILE),
            PhoneNumber("02 87654321", PhoneNumberType.WORK),
            PhoneNumber("030 2345678", PhoneNumberType.HOME),
        ),
        DataSource.DEVICE,
    )
    private val maria = Contact("2", "Maria Rossi", listOf(PhoneNumber("347 1111111", PhoneNumberType.MOBILE)), DataSource.DEVICE)
    private val giulia = Contact("3", "Giulia Bianchi", listOf(PhoneNumber("347 7654321", PhoneNumberType.MOBILE)), DataSource.DEVICE)
    private val contacts = listOf(mario, maria, giulia)

    @Test fun parsePrefixAndType() {
        assertEquals("Mario Rossi" to PhoneNumberType.WORK, VoiceDial.parse("chiama Mario Rossi al lavoro"))
        assertEquals("Giulia" to PhoneNumberType.MOBILE, VoiceDial.parse("Telefona a Giulia sul cellulare"))
        assertEquals("Mario" to PhoneNumberType.HOME, VoiceDial.parse("call Mario at home"))
        val (text, type) = VoiceDial.parse("Giulia Bianchi")
        assertEquals("Giulia Bianchi", text)
        assertNull(type)
    }

    @Test fun clearMatchCallsDefaultNumber() {
        val r = VoiceDial.resolve(contacts, listOf("chiama giulia bianki"))
        assertEquals(VoiceDialResult.Call(giulia, giulia.numbers[0]), r)
    }

    @Test fun requestedTypeIsUsed() {
        val r = VoiceDial.resolve(contacts, listOf("chiama Mario Rossi al lavoro")) as VoiceDialResult.Call
        assertEquals("02 87654321", r.number.number)
    }

    @Test fun similarNamesAskWhich() {
        val r = VoiceDial.resolve(contacts, listOf("chiama Rossi"))
        assertTrue(r is VoiceDialResult.Choose)
        assertEquals(setOf(mario, maria), (r as VoiceDialResult.Choose).options.map { it.first }.toSet())
    }

    @Test fun usesSecondHypothesis() {
        val r = VoiceDial.resolve(contacts, listOf("chiama pizzeria", "chiama Giulia Bianchi"))
        assertEquals(giulia, (r as VoiceDialResult.Call).contact)
    }

    @Test fun dictatedNumber() {
        val r = VoiceDial.resolve(contacts, listOf("chiama 347 765 4321")) as VoiceDialResult.Call
        assertEquals("3477654321", r.number.number)
        assertEquals(giulia, r.contact)
    }

    @Test fun nothingFound() = assertTrue(VoiceDial.resolve(contacts, listOf("chiama pizzeria da Gino")) is VoiceDialResult.NotFound)
}
