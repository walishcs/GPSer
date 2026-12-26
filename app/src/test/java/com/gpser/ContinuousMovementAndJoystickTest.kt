package com.gpser

import com.gpser.domain.MockController
import com.gpser.location.distanceMeters
import com.gpser.model.MockState
import com.gpser.model.MovementMode
import com.gpser.model.MovementState
import com.gpser.model.TargetLocation
import com.gpser.service.JoystickInputBridge
import com.gpser.service.moveCoordinateByMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinuousMovementAndJoystickTest {

    @Test
    fun stopMovementAndFix_anchorsCurrentPositionAndSwitchesToFixed() {
        val controller = MockController()
        val stoppedPoint = TargetLocation("中途停留點", 25.0410, 121.5520)

        controller.onMovementModeChanged(MovementMode.POINT_TO_POINT_NAV)
        controller.onServiceStarted(stoppedPoint)
        controller.onStoppedMovementAndFixed(stoppedPoint)

        assertEquals(MockState.Running, controller.state.value)
        assertEquals(MovementMode.FIXED, controller.movementMode.value)
        assertEquals(MovementState.Idle, controller.movementState.value)
        assertEquals(stoppedPoint, controller.target.value)
        assertEquals(stoppedPoint, controller.movementCenter.value)
    }

    @Test
    fun moveCoordinateByMeters_movesNorthByExpectedDistance() {
        val startLat = 25.033964
        val startLng = 121.564472
        val (nextLat, nextLng) = moveCoordinateByMeters(
            latitude = startLat,
            longitude = startLng,
            bearingDegrees = 0.0,
            distanceMeters = 100.0,
        )

        val moved = distanceMeters(startLat, startLng, nextLat, nextLng)
        assertTrue(nextLat > startLat)
        assertEquals(startLng, nextLng, 0.00001)
        assertEquals(100.0, moved, 1.0)
    }

    @Test
    fun joystickBridge_filtersTinyDeadzoneAndReleasesCleanly() {
        JoystickInputBridge.updateVector(90.0, 0.03f, com.gpser.model.TravelMode.WALK)
        assertFalse(JoystickInputBridge.vector.value.isActive)

        JoystickInputBridge.updateVector(90.0, 0.8f, com.gpser.model.TravelMode.BIKE)
        assertTrue(JoystickInputBridge.vector.value.isActive)
        assertEquals(90.0, JoystickInputBridge.vector.value.bearingDegrees, 0.01)

        JoystickInputBridge.release()
        assertFalse(JoystickInputBridge.vector.value.isActive)
    }
}
