package com.gpser.domain.routing

import com.gpser.model.PlannedRoute
import com.gpser.model.RoutePoint
import com.gpser.model.TargetLocation
import com.gpser.model.TravelMode

interface RoutePlanner {
    suspend fun planPointToPoint(
        start: TargetLocation,
        end: TargetLocation,
        mode: TravelMode,
    ): PlannedRoute

    suspend fun planViaWaypoints(
        points: List<RoutePoint>,
        mode: TravelMode,
    ): PlannedRoute

    suspend fun snapHandDrawn(
        points: List<RoutePoint>,
        mode: TravelMode,
    ): PlannedRoute
}

