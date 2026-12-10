package com.cardialer.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InitialsTest {
    @Test fun names() {
        assertEquals("MR", initialsOf("Mario Rossi"))
        assertEquals("MR", initialsOf("  mario   de rossi "))
        assertEquals("O", initialsOf("Officina"))
        assertEquals("MR", initialsOf("Mario Rossi (lavoro)"))
        assertEquals("LA", initialsOf("\"Luca\" 2 Amici"))
        assertEquals("ÈL", initialsOf("Èlia Lù"))
    }

    @Test fun numbersHaveNoInitials() {
        assertNull(initialsOf("0301234567"))
        assertNull(initialsOf("+39 333 1234567"))
        assertNull(initialsOf(""))
    }
}
