package com.gpser.ui

import com.gpser.health.StepSyncStatus
import com.gpser.model.CustomRouteDraft
import com.gpser.model.DEFAULT_TARGET
import com.gpser.model.FavoriteLocation
import com.gpser.model.MapCameraSnapshot
import com.gpser.model.MockState
import com.gpser.model.MovementMode
import com.gpser.model.MovementPoint
import com.gpser.model.MovementState
import com.gpser.model.PlaceSuggestion
import com.gpser.model.PlannedRouteState
import com.gpser.model.RandomWalkConfig
import com.gpser.model.RecentSelection
import com.gpser.model.RoutePoint
import com.gpser.model.RouteProgress
import com.gpser.model.SavedRouteSummary
import com.gpser.model.TargetLocation
import com.gpser.model.TravelMode

enum class MapToolMode {
    NAVIGATION,
    CUSTOM_ROUTE,
    RANDOM_WALK,
}

sealed interface CameraCommand {
    val id: Long

    data class AnimateTo(
        override val id: Long,
        val latitude: Double,
        val longitude: Double,
        val zoom: Double? = null,
    ) : CameraCommand

    data class ZoomBy(
        override val id: Long,
        val delta: Double,
    ) : CameraCommand

    data class FitPoints(
        override val id: Long,
        val points: List<Pair<Double, Double>>,
    ) : CameraCommand
}

data class GpserUiState(
    val appState: MockState = MockState.Idle,
    val statusText: String = "尚未啟動",
    val movementMode: MovementMode = MovementMode.FIXED,
    val movementState: MovementState = MovementState.Idle,
    val activeTool: MapToolMode = MapToolMode.NAVIGATION,
    val currentPosition: TargetLocation = DEFAULT_TARGET,
    val selectedDestination: TargetLocation? = null,
    val travelMode: TravelMode = TravelMode.WALK,
    val pointToPointRouteState: PlannedRouteState = PlannedRouteState.Idle,
    val customRouteDraft: CustomRouteDraft = CustomRouteDraft(),
    val customRouteState: PlannedRouteState = PlannedRouteState.Idle,
    val randomWalkConfig: RandomWalkConfig = RandomWalkConfig(),
    val tracePoints: List<MovementPoint> = emptyList(),
    val currentSpeedMps: Double = 0.0,
    val distanceFromCenterMeters: Double = 0.0,
    val routeProgress: RouteProgress? = null,
    val routeError: String? = null,
    val searchQuery: String = "",
    val searchExpanded: Boolean = false,
    val searchSuggestions: List<PlaceSuggestion> = emptyList(),
    val searchHistory: List<RecentSelection> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val favorites: List<FavoriteLocation> = emptyList(),
    val savedRoutes: List<SavedRouteSummary> = emptyList(),
    val camera: MapCameraSnapshot = MapCameraSnapshot(
        lat = DEFAULT_TARGET.latitude,
        lng = DEFAULT_TARGET.longitude,
        zoom = 16f,
    ),
    val cameraCommand: CameraCommand? = null,
    val pendingJumpTarget: TargetLocation? = null,
    val joystickEnabled: Boolean = false,
    val stepSyncStatus: StepSyncStatus = StepSyncStatus(),
) {
    val isSimulationActive: Boolean
        get() = appState == MockState.Running || appState == MockState.Paused

    val isActivelyMovingOrPaused: Boolean
        get() = isSimulationActive &&
            movementMode != MovementMode.FIXED &&
            (movementState == MovementState.Walking || movementState == MovementState.Paused)

    val displayedRoutePoints: List<RoutePoint>
        get() = when {
            isActivelyMovingOrPaused && movementMode == MovementMode.POINT_TO_POINT_NAV -> {
                (pointToPointRouteState as? PlannedRouteState.Ready)?.route?.points.orEmpty()
            }
            isActivelyMovingOrPaused && movementMode == MovementMode.CUSTOM_ROUTE -> {
                (customRouteState as? PlannedRouteState.Ready)?.route?.points.orEmpty()
            }
            activeTool == MapToolMode.CUSTOM_ROUTE -> {
                (customRouteState as? PlannedRouteState.Ready)?.route?.points
                    ?: customRouteDraft.points
            }
            selectedDestination != null -> {
                (pointToPointRouteState as? PlannedRouteState.Ready)?.route?.points.orEmpty()
            }
            else -> emptyList()
        }
}
