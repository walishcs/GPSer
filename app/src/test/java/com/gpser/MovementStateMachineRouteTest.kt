package com.gpser

import com.gpser.domain.MockController
import com.gpser.model.MovementMode
import com.gpser.model.MovementPoint
import com.gpser.model.MovementState
import com.gpser.model.PlannedRoute
import com.gpser.model.RoutePoint
import com.gpser.model.RouteProgress
import com.gpser.model.RouteSource
import com.gpser.model.TravelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementStateMachineRouteTest {

    @Test
    fun routeMovement_transitionsStartPauseReachStop() {
        val controller = MockController()
        val route = PlannedRoute(
            id = "r1",
            points = listOf(
                RoutePoint(31.2304, 121.4737, 1_000L),
                RoutePoint(31.2314, 121.4747, 2_000L),
            ),
            distanceMeters = 100.0,
            durationSeconds = 80.0,
            source = RouteSource.OSRM,
            mode = TravelMode.WALK,
        )
        val start = MovementPoint(31.2304, 121.4737, 1_000L)
        val progress = RouteProgress(10.0, 90.0, 70.0, 10.0)

        controller.onMovementModeChanged(MovementMode.POINT_TO_POINT_NAV)
        controller.onRouteSimulationStarted(route, start, progress)
        assertEquals(MovementState.Walking, controller.movementState.value)
        assertEquals(route, controller.plannedRoute.value)

        controller.onMovementPaused()
        assertEquals(MovementState.Paused, controller.movementState.value)

        controller.onMovementResumed()
        assertEquals(MovementState.Walking, controller.movementState.value)

        controller.onRouteSimulationReachedDestination(
            point = MovementPoint(31.2314, 121.4747, 2_000L),
            progress = RouteProgress(100.0, 0.0, 0.0, 100.0),
        )
        assertEquals(MovementState.ReachedDestination, controller.movementState.value)
        assertTrue(controller.routeProgress.value?.remainingMeters == 0.0)

        controller.onServiceStopped()
        assertEquals(MovementState.Idle, controller.movementState.value)
    }

    @Test
    fun planningNewRoute_afterReachOrPause_clearsPreviousProgressAndResetsIdle() {
        val controller = MockController()
        val firstRoute = PlannedRoute(
            id = "r1",
            points = listOf(
                RoutePoint(25.0330, 121.5640, 1_000L),
                RoutePoint(25.0400, 121.5640, 2_000L),
            ),
            distanceMeters = 780.0,
            durationSeconds = 500.0,
            source = RouteSource.OSRM,
            mode = TravelMode.WALK,
        )
        val secondRoute = PlannedRoute(
            id = "r2",
            points = listOf(
                RoutePoint(25.0400, 121.5640, 3_000L),
                RoutePoint(25.0500, 121.5640, 4_000L),
            ),
            distanceMeters = 1_100.0,
            durationSeconds = 700.0,
            source = RouteSource.OSRM,
            mode = TravelMode.WALK,
        )

        controller.onMovementModeChanged(MovementMode.POINT_TO_POINT_NAV)
        controller.onRouteSimulationStarted(
            firstRoute,
            MovementPoint(25.0330, 121.5640, 1_000L),
            RouteProgress(0.0, 780.0, 500.0, 0.0),
        )
        controller.onRouteSimulationReachedDestination(
            point = MovementPoint(25.0400, 121.5640, 2_000L),
            progress = RouteProgress(780.0, 0.0, 0.0, 100.0),
        )

        // Planning a new route must clear stale progress so it starts from 0m
        controller.onRoutePlanned(secondRoute)
        assertEquals(null, controller.routeProgress.value)
        assertEquals(MovementState.Idle, controller.movementState.value)
        assertTrue(controller.movementTrace.value.isEmpty())
    }
}

