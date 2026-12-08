package com.cardialer.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactMatchingTest {
    private fun c(name: String, number: String) =
        Contact(name, name, listOf(PhoneNumber(number, PhoneNumberType.MOBILE)), DataSource.DEVICE)

    private val contacts = listOf(
        c("Mario Rossi", "+39 333 1234567"),
        c("Giulia Bianchi", "347 7654321"),
        c("Nicolò D'Àngelo", "335 6677889"),
        c("Officina Gatti", "030 7766554"),
    )

    @Test fun t9Encode() = assertEquals("62746 76774", T9.encode("Mario Rossi"))

    @Test fun t9ByName() = assertEquals("Mario Rossi", T9.suggestions(contacts, "6274").first().first.displayName)

    @Test fun t9BySurname() = assertEquals("Mario Rossi", T9.suggestions(contacts, "7677").first().first.displayName)

    @Test fun t9AccentedName() = assertEquals("Nicolò D'Àngelo", T9.suggestions(contacts, "26435").first().first.displayName)

    @Test fun t9ByNumber() = assertEquals("Officina Gatti", T9.suggestions(contacts, "776655").single().first.displayName)

    @Test fun t9NeedsTwoDigits() = assertTrue(T9.suggestions(contacts, "6").isEmpty())

    @Test fun fuzzyVoiceErrors() {
        assertEquals("Giulia Bianchi", FuzzyMatch.rank(contacts, "giulia bianki").first().displayName)
        assertEquals("Nicolò D'Àngelo", FuzzyMatch.rank(contacts, "nicola dangelo").first().displayName)
        assertEquals("Officina Gatti", FuzzyMatch.rank(contacts, "officina gatto").first().displayName)
    }

    @Test fun fuzzyWordOrder() = assertEquals("Mario Rossi", FuzzyMatch.rank(contacts, "rossi mario").first().displayName)

    @Test fun fuzzyRejectsUnrelated() = assertTrue(FuzzyMatch.rank(contacts, "pizzeria").isEmpty())
}
