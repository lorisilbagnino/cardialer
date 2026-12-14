package com.cardialer.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneNumbersTest {
    @Test fun doubleZeroBecomesPlus() {
        assertEquals("+393331234567", PhoneNumbers.international("00393331234567"))
        assertEquals("+39 333 1234567", PhoneNumbers.international(" 0039 333 1234567"))
    }

    @Test fun otherNumbersUnchanged() {
        assertEquals("+393331234567", PhoneNumbers.international("+393331234567"))
        assertEquals("3331234567", PhoneNumbers.international("3331234567"))
        assertEquals("0302345678", PhoneNumbers.international("0302345678"))
        assertEquals("00", PhoneNumbers.international("00"))
    }
}
