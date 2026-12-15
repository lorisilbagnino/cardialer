package com.cardialer.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallerLookupTest {
    private val json = """
        {"places": [
          {"displayName": {"text": "Bar Sport"}, "internationalPhoneNumber": "+39 030 765 4321"},
          {"displayName": {"text": "Officina Rossi"}, "formattedAddress": "Via Roma 1, Brescia", "internationalPhoneNumber": "+39 030 123 4567"}
        ]}
    """.trimIndent()

    @Test fun picksThePlaceWithTheSameNumber() =
        assertEquals(OnlineMatch("Officina Rossi", "Via Roma 1, Brescia"), CallerLookup.parse(json, "0301234567"))

    @Test fun similarNumbersAreNotAMatch() = assertNull(CallerLookup.parse(json, "0301234568"))

    @Test fun emptyResponse() = assertNull(CallerLookup.parse("{}", "0301234567"))

    @Test fun cacheRoundTrip() {
        val m = OnlineMatch("Officina Rossi", null)
        assertEquals(m to 42L, CallerLookup.deserialize(CallerLookup.serialize(m, 42)))
        assertEquals(null to 7L, CallerLookup.deserialize(CallerLookup.serialize(null, 7)))
    }
}
