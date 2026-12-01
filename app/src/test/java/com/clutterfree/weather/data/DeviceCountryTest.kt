package com.clutterfree.weather.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCountryTest {
    @Test
    fun networkCountryDecidesBeforeTheSimAndRegion() {
        assertFalse(coversUnitedStates("de", "us", "US"))
        assertTrue(coversUnitedStates("us", "de", "DE"))
        assertTrue(coversUnitedStates("pr", null, "DE"))
    }

    @Test
    fun anUnknownCountryStaysEnabled() {
        assertTrue(coversUnitedStates(null, "", null))
        assertFalse(coversUnitedStates(null, null, "gb"))
    }
}
