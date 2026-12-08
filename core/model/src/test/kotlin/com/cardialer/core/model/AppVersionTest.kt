package com.cardialer.core.model

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    private fun v(s: String) = AppVersion.parse(s)!!

    @Test fun newer() {
        assertTrue(v("v0.3.0") > v("0.2.0"))
        assertTrue(v("0.10.0") > v("0.9.9"))
        assertTrue(v("1.0") > v("0.9.9"))
        assertTrue(v("0.2.1") > v("0.2"))
    }

    @Test fun suffixIsOlder() {
        assertTrue(v("0.3.0") > v("0.3.0-beta"))
        assertTrue(v("0.3.0-beta2") > v("0.3.0-beta1"))
    }

    @Test fun equal() = assertTrue(v("v0.2.0").compareTo(v("0.2")) == 0)

    @Test fun invalid() {
        assertNull(AppVersion.parse("latest"))
        assertNull(AppVersion.parse(""))
    }
}
