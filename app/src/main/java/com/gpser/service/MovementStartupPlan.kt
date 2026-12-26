package com.gpser.service

import com.gpser.model.MovementMode
import com.gpser.model.MovementPoint
import com.gpser.model.MovementState
import com.gpser.model.PlannedRoute
import com.gpser.model.RouteProgress
import com.gpser.model.TargetLocation

internal sealed class MovementStartupPlanResult {
    data class Ready(val plan: MovementStartupPlan) : MovementStartupPlanResult()
    data class Failure(val message: String) : MovementStartupPlanResult()
}

internal data class MovementStartupPlan(
    val movementMode: MovementMode,
    val plannedRoute: PlannedRoute?,
    val resumingRandomWalk: Boolean,
    val resumingRoute: Boolean,
    val movementCenterTarget: TargetLocation,
    val movementStartTarget: TargetLocation,
)

internal fun buildMovementStartupPlan(
    movementMode: MovementMode,
    movementState: MovementState,
    movementTrace: List<MovementPoint>,
    movementCenter: TargetLocation,
    currentTarget: TargetLocation,
    selectedTarget: TargetLocation,
    plannedRoute: PlannedRoute?,
    routeProgress: RouteProgress?,
): MovementStartupPlanResult {
    val routeMode = movementMode == MovementMode.POINT_TO_POINT_NAV ||
        movementMode == MovementMode.CUSTOM_ROUTE
    val resumingRandomWalk = movementMode == MovementMode.RANDOM_WALK &&
        movementState == MovementState.Paused &&
        movementTrace.isNotEmpty()
    val resumingRoute = routeMode &&
        movementState == MovementState.Paused &&
        routeProgress != null &&
        plannedRoute != null

    if (routeMode && (plannedRoute == null || plannedRoute.points.size < 2)) {
        return MovementStartupPlanResult.Failure("請先規劃並確認路線")
    }

    return MovementStartupPlanResult.Ready(
        MovementStartupPlan(
            movementMode = movementMode,
            plannedRoute = plannedRoute,
            resumingRandomWalk = resumingRandomWalk,
            resumingRoute = resumingRoute,
            movementCenterTarget = if (resumingRandomWalk) movementCenter else selectedTarget,
            movementStartTarget = if (resumingRandomWalk || resumingRoute) currentTarget else selectedTarget,
        ),
    )
}
