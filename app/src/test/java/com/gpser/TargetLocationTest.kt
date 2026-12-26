package com.gpser

import com.gpser.model.DEFAULT_TARGET
import com.gpser.model.TargetLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetLocationTest {

    @Test
    fun defaultTarget_isTaipei101() {
        assertEquals("台北 101", DEFAULT_TARGET.name)
        assertEquals(25.033964, DEFAULT_TARGET.latitude, 0.0001)
        assertEquals(121.564472, DEFAULT_TARGET.longitude, 0.0001)
    }

    @Test
    fun locationValidation_returnsTrueForValidCoordinates() {
        val location = TargetLocation("Demo", 34.0522, -118.2437)
        assertTrue(location.isValid())
    }

    @Test
    fun locationValidation_returnsFalseForOutOfRangeCoordinates() {
        val location = TargetLocation("Invalid", 99.0, -190.0)
        assertFalse(location.isValid())
    }
}
