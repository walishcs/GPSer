package com.gpser

import com.gpser.model.MovementMode
import com.gpser.model.MovementPoint
import com.gpser.model.MovementState
import com.gpser.model.PlannedRoute
import com.gpser.model.RoutePoint
import com.gpser.model.RouteProgress
import com.gpser.model.RouteSource
import com.gpser.model.TargetLocation
import com.gpser.model.TravelMode
import com.gpser.service.MovementStartupPlanResult
import com.gpser.service.buildMovementStartupPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementStartupPlanTest {

    @Test
    fun routeStartWithoutPlannedRouteFailsBeforeInjectorStart() {
        val result = buildMovementStartupPlan(
            movementMode = MovementMode.POINT_TO_POINT_NAV,
            movementState = MovementState.Idle,
            movementTrace = emptyList(),
            movementCenter = CENTER,
            currentTarget = CURRENT,
            selectedTarget = SELECTED,
            plannedRoute = null,
            routeProgress = null,
        )

        assertTrue(result is MovementStartupPlanResult.Failure)
        assertEquals("請先規劃並確認路線", (result as MovementStartupPlanResult.Failure).message)
    }

    @Test
    fun routeResumeKeepsCurrentTargetUntilRouteLoopPublishesNextPoint() {
        val progress = RouteProgress(
            traveledMeters = 10.0,
            remainingMeters = 90.0,
            remainingSeconds = 60.0,
            percent = 10.0,
        )

        val result = buildMovementStartupPlan(
            movementMode = MovementMode.CUSTOM_ROUTE,
            movementState = MovementState.Paused,
            movementTrace = listOf(MovementPoint(31.0, 121.0, 1_000L)),
            movementCenter = CENTER,
            currentTarget = CURRENT,
            selectedTarget = SELECTED,
            plannedRoute = ROUTE,
            routeProgress = progress,
        )

        val plan = (result as MovementStartupPlanResult.Ready).plan
        assertTrue(plan.resumingRoute)
        assertEquals(CURRENT, plan.movementStartTarget)
        assertEquals(ROUTE, plan.plannedRoute)
    }

    private companion object {
        val CENTER = TargetLocation("center", 31.0, 121.0)
        val CURRENT = TargetLocation("current", 31.1, 121.1)
        val SELECTED = TargetLocation("selected", 31.2, 121.2)
        val ROUTE = PlannedRoute(
            id = "route",
            points = listOf(
                RoutePoint(31.0, 121.0, 1_000L),
                RoutePoint(31.1, 121.1, 2_000L),
            ),
            distanceMeters = 100.0,
            durationSeconds = 80.0,
            source = RouteSource.MANUAL,
            mode = TravelMode.WALK,
        )
    }
}
