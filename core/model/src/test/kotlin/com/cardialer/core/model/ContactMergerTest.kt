package com.cardialer.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactMergerTest {
    private fun c(id: String, name: String, src: DataSource, vararg numbers: String) =
        Contact(id, name, numbers.map { PhoneNumber(it, PhoneNumberType.MOBILE) }, src)

    @Test fun sameNumberDifferentFormats() {
        assertTrue(PhoneNumbers.sameNumber("+39 333 123 4567", "3331234567"))
        assertTrue(PhoneNumbers.sameNumber("0039 333-1234567", "333 1234567"))
        assertFalse(PhoneNumbers.sameNumber("3331234567", "3331234568"))
        assertFalse(PhoneNumbers.sameNumber("", ""))
    }

    @Test fun mergesSamePersonFromBluetoothAndGoogle() {
        val merged = ContactMerger.merge(
            listOf(
                c("g1", "Mario Rossi", DataSource.GOOGLE, "+39 333 1234567", "030 123456"),
                c("b1", "mario rossi", DataSource.BLUETOOTH_PHONE, "3331234567"),
            ),
        )
        assertEquals(1, merged.size)
        assertEquals(DataSource.BLUETOOTH_PHONE, merged[0].source)
        assertEquals(2, merged[0].numbers.size)
    }

    @Test fun keepsHomonymsWithDifferentNumbersApart() {
        val merged = ContactMerger.merge(
            listOf(
                c("1", "Luca", DataSource.DEVICE, "3331111111"),
                c("2", "Luca", DataSource.DEVICE, "3332222222"),
            ),
        )
        assertEquals(2, merged.size)
    }

    @Test fun removesDuplicateNumbersInsideOneContact() {
        val merged = ContactMerger.merge(listOf(c("1", "Anna", DataSource.DEVICE, "3331234567", "+393331234567")))
        assertEquals(1, merged.single().numbers.size)
    }
}

class ContactSearchTest {
    private val mario = Contact(
        "1", "Mario D'Àngelo Rossi",
        listOf(PhoneNumber("+39 333 123 4567", PhoneNumberType.MOBILE)),
        DataSource.DEVICE,
    )

    @Test fun prefixOfWords() = assertTrue(ContactSearch.matches(mario, "mar ros"))
    @Test fun accentInsensitive() = assertTrue(ContactSearch.matches(mario, "angelo"))
    @Test fun wordOrderFree() = assertTrue(ContactSearch.matches(mario, "rossi mario"))
    @Test fun notInTheMiddleOfWords() = assertFalse(ContactSearch.matches(mario, "ario"))
    @Test fun byNumber() = assertTrue(ContactSearch.matches(mario, "1234"))
    @Test fun byNumberWithPrefix() = assertTrue(ContactSearch.matches(mario, "+39 333"))
    @Test fun emptyQueryMatchesAll() = assertTrue(ContactSearch.matches(mario, "  "))
    @Test fun section() {
        assertEquals('E', ContactText.sectionOf("Èlena"))
        assertEquals('#', ContactText.sectionOf("+39 333"))
    }
}
