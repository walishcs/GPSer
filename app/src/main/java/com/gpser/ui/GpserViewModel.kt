package com.gpser.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gpser.R
import com.gpser.data.FavoriteLocationRepository
import com.gpser.data.MapPreferencesStore
import com.gpser.data.PlaceSearchRepository
import com.gpser.data.RouteRepository
import com.gpser.data.toPlannedRoute
import com.gpser.domain.CustomRouteBuilder
import com.gpser.domain.MockController
import com.gpser.domain.routing.RoutePlanner
import com.gpser.health.HealthConnectAvailability
import com.gpser.health.StepSyncStore
import com.gpser.health.StepWriteGateway
import com.gpser.location.distanceMeters
import com.gpser.model.FavoriteLocation
import com.gpser.model.MapCameraSnapshot
import com.gpser.model.MockState
import com.gpser.model.MovementMode
import com.gpser.model.MovementState
import com.gpser.model.PlaceSuggestion
import com.gpser.model.PlannedRoute
import com.gpser.model.PlannedRouteState
import com.gpser.model.RandomWalkConfig
import com.gpser.model.RecentSelection
import com.gpser.model.RouteInputMode
import com.gpser.model.RoutePoint
import com.gpser.model.TargetLocation
import com.gpser.model.TravelMode
import com.gpser.service.JoystickInputBridge
import com.gpser.util.AppLocaleManager
import com.gpser.util.AppSessionMetrics
import com.gpser.util.SharedLocationParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val SEARCH_DEBOUNCE_MS = 450L
private const val MAX_SEARCH_SUGGESTIONS = 5

class GpserViewModel(
    private val mapPreferencesStore: MapPreferencesStore,
    private val favoriteRepository: FavoriteLocationRepository,
    private val routeRepository: RouteRepository,
    private val placeSearchRepository: PlaceSearchRepository,
    private val routePlanner: RoutePlanner,
    private val controller: MockController,
    private val customRouteBuilder: CustomRouteBuilder = CustomRouteBuilder(),
    private val appContext: Context? = null,
) : ViewModel() {

    private fun resString(@StringRes id: Int, fallback: String, vararg args: Any): String {
        val ctx = appContext ?: return fallback
        return AppLocaleManager.wrapContext(ctx).getString(id, *args)
    }

    private val _uiState = MutableStateFlow(GpserUiState())
    val uiState: StateFlow<GpserUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var routePlanJob: Job? = null
    private var cameraCommandSeq = 0L
    private var sharedTargetApplied = false

    init {
        observeController()
        observeStorage()
        observeJoystick()
        observeStepSync()
        restoreInitialState()
    }

    fun onSearchExpandedChanged(expanded: Boolean) {
        _uiState.update {
            it.copy(
                searchExpanded = expanded,
                searchError = if (!expanded) null else it.searchError,
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                searchError = null,
            )
        }
        searchJob?.cancel()

        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(searchSuggestions = emptyList(), isSearching = false) }
            return
        }

        // Instant local coordinate match if user types "lat, lng" or geo: link
        val parsedCoord = SharedLocationParser.parse(trimmed)
        if (parsedCoord != null) {
            val coordSuggestion = PlaceSuggestion(
                id = "coord_direct",
                title = resString(R.string.label_coordinate_location, "Coordinates"),
                subtitle = "%.6f, %.6f".format(parsedCoord.latitude, parsedCoord.longitude),
                lat = parsedCoord.latitude,
                lng = parsedCoord.longitude,
            )
            _uiState.update {
                it.copy(
                    searchSuggestions = listOf(coordSuggestion),
                    isSearching = false,
                )
            }
            return
        }

        if (trimmed.length < 2) {
            _uiState.update { it.copy(searchSuggestions = emptyList(), isSearching = false) }
            return
        }

        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            _uiState.update { it.copy(isSearching = true) }
            runCatching { placeSearchRepository.autocomplete(trimmed) }
                .onSuccess { results ->
                    _uiState.update {
                        it.copy(
                            searchSuggestions = results.take(MAX_SEARCH_SUGGESTIONS),
                            isSearching = false,
                        )
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchError = error.message ?: resString(R.string.err_search_failed, "Search failed"),
                        )
                    }
                }
        }
    }

    fun onSuggestionSelected(suggestion: PlaceSuggestion) {
        val target = TargetLocation(
            name = suggestion.title.ifBlank {
                suggestion.subtitle.ifBlank { resString(R.string.label_searched_place, "Selected Place") }
            },
            latitude = suggestion.lat,
            longitude = suggestion.lng,
        )
        _uiState.update {
            it.copy(
                searchQuery = "",
                searchExpanded = false,
                searchSuggestions = emptyList(),
                searchError = null,
            )
        }
        viewModelScope.launch {
            favoriteRepository.recordRecent(target.name, target.latitude, target.longitude)
        }
        selectDestination(target, focusCamera = true)
    }

    fun onSearchHistorySelected(item: RecentSelection) {
        val target = TargetLocation(
            name = item.label.ifBlank { resString(R.string.label_searched_place, "Selected Place") },
            latitude = item.lat,
            longitude = item.lng,
        )
        _uiState.update {
            it.copy(
                searchQuery = "",
                searchExpanded = false,
                searchSuggestions = emptyList(),
                searchError = null,
                activeTool = MapToolMode.NAVIGATION,
            )
        }
        viewModelScope.launch {
            favoriteRepository.recordRecent(target.name, target.latitude, target.longitude)
        }
        selectDestination(target, focusCamera = true)
    }

    fun deleteSearchHistory(item: RecentSelection) {
        viewModelScope.launch {
            favoriteRepository.deleteRecent(item.id)
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            favoriteRepository.clearRecent()
        }
    }

    fun onMapTapped(lat: Double, lng: Double) {
        val state = _uiState.value
        if (state.isActivelyMovingOrPaused) {
            return
        }
        when (state.activeTool) {
            MapToolMode.CUSTOM_ROUTE -> {
                addCustomRoutePoint(lat, lng)
            }
            MapToolMode.NAVIGATION,
            MapToolMode.RANDOM_WALK -> {
                val tapped = TargetLocation(
                    name = resString(R.string.label_map_pin, "Dropped Pin"),
                    latitude = lat,
                    longitude = lng,
                )
                _uiState.update { it.copy(activeTool = MapToolMode.NAVIGATION) }
                selectDestination(tapped, focusCamera = false)
            }
        }
    }

    fun selectFavorite(item: FavoriteLocation) {
        val target = TargetLocation(
            name = item.name,
            latitude = item.lat,
            longitude = item.lng,
        )
        _uiState.update { it.copy(activeTool = MapToolMode.NAVIGATION) }
        selectDestination(target, focusCamera = true)
    }

    fun applySharedTarget(target: TargetLocation) {
        if (!target.isValid()) {
            return
        }
        sharedTargetApplied = true
        _uiState.update { it.copy(activeTool = MapToolMode.NAVIGATION) }
        selectDestination(target, focusCamera = true)
    }

    fun clearSelectedDestination() {
        routePlanJob?.cancel()
        _uiState.update {
            it.copy(
                selectedDestination = null,
                pointToPointRouteState = PlannedRouteState.Idle,
                routeError = null,
            )
        }
    }

    fun selectToolMode(mode: MapToolMode) {
        if (_uiState.value.isActivelyMovingOrPaused) {
            return
        }
        val current = _uiState.value
        if (mode == MapToolMode.CUSTOM_ROUTE && current.customRouteDraft.points.isEmpty()) {
            // Automatically seed custom route starting from currentPosition so movement is continuous
            val seed = RoutePoint(
                lat = current.currentPosition.latitude,
                lng = current.currentPosition.longitude,
                ts = System.currentTimeMillis(),
            )
            _uiState.update {
                it.copy(
                    activeTool = mode,
                    selectedDestination = null,
                    customRouteDraft = it.customRouteDraft.copy(
                        points = listOf(seed),
                        inputMode = RouteInputMode.PIN_POINTS,
                    ),
                    customRouteState = PlannedRouteState.Idle,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    activeTool = mode,
                    selectedDestination = if (mode == MapToolMode.NAVIGATION) it.selectedDestination else null,
                )
            }
        }
    }

    fun setTravelMode(mode: TravelMode) {
        val prevState = _uiState.value
        val sameRoutingProfile = prevState.travelMode.routingProfileKey() == mode.routingProfileKey()
        _uiState.update { state ->
            val updatedPreviewRoute = if (sameRoutingProfile && state.pointToPointRouteState is PlannedRouteState.Ready) {
                PlannedRouteState.Ready(state.pointToPointRouteState.route.copy(mode = mode))
            } else {
                state.pointToPointRouteState
            }
            state.copy(
                travelMode = mode,
                pointToPointRouteState = updatedPreviewRoute,
                customRouteDraft = state.customRouteDraft.copy(travelMode = mode),
            )
        }
        controller.onTravelModeChanged(mode)
        viewModelScope.launch {
            mapPreferencesStore.setDefaultTravelMode(mode)
        }
        if (
            !prevState.isActivelyMovingOrPaused &&
            prevState.selectedDestination != null &&
            prevState.isSimulationActive &&
            !sameRoutingProfile
        ) {
            planPointToPointFromCurrent()
        }
    }

    private fun TravelMode.routingProfileKey(): String {
        return when (this) {
            TravelMode.WALK -> "foot"
            TravelMode.BIKE -> "bike"
            TravelMode.SCOOTER,
            TravelMode.CAR,
            TravelMode.TURBO,
            TravelMode.HYPER_200,
            TravelMode.HYPER_300,
            TravelMode.HYPER_500,
            TravelMode.HYPER_800,
            TravelMode.HYPER_1000 -> "driving"
        }
    }

    fun setSnapToRoad(enabled: Boolean) {
        _uiState.update {
            it.copy(
                customRouteDraft = it.customRouteDraft.copy(snapToRoad = enabled),
                customRouteState = PlannedRouteState.Idle,
            )
        }
        viewModelScope.launch {
            mapPreferencesStore.setDefaultSnapToRoad(enabled)
        }
    }

    fun addCustomRoutePoint(lat: Double, lng: Double) {
        val next = RoutePoint(lat = lat, lng = lng, ts = System.currentTimeMillis())
        _uiState.update {
            it.copy(
                customRouteDraft = it.customRouteDraft.copy(points = it.customRouteDraft.points + next),
                customRouteState = PlannedRouteState.Idle,
                routeError = null,
            )
        }
    }

    fun undoCustomRoutePoint() {
        _uiState.update { state ->
            val pts = state.customRouteDraft.points
            if (pts.size <= 1) {
                state
            } else {
                state.copy(
                    customRouteDraft = state.customRouteDraft.copy(points = pts.dropLast(1)),
                    customRouteState = PlannedRouteState.Idle,
                )
            }
        }
    }

    fun clearCustomRoutePoints() {
        val current = _uiState.value.currentPosition
        val seed = RoutePoint(current.latitude, current.longitude, System.currentTimeMillis())
        _uiState.update {
            it.copy(
                customRouteDraft = it.customRouteDraft.copy(points = listOf(seed)),
                customRouteState = PlannedRouteState.Idle,
                routeError = null,
            )
        }
    }

    fun updateRandomWalkRadius(radiusMeters: Double) {
        val updated = _uiState.value.randomWalkConfig.copy(radiusMeters = radiusMeters).normalized()
        _uiState.update { it.copy(randomWalkConfig = updated) }
        viewModelScope.launch {
            mapPreferencesStore.saveRandomWalkConfig(updated)
        }
    }

    fun requestDirectJump(target: TargetLocation) {
        if (_uiState.value.isSimulationActive) {
            // Mandatory 2-step confirmation whenever simulation is already active
            _uiState.update { it.copy(pendingJumpTarget = target) }
        } else {
            // Initial setup before simulation starts: set directly without extra confirmation
            commitDirectJumpTarget(target)
        }
    }

    fun dismissDirectJumpDialog() {
        _uiState.update { it.copy(pendingJumpTarget = null) }
    }

    fun confirmDirectJump(): TargetLocation? {
        val target = _uiState.value.pendingJumpTarget ?: return null
        _uiState.update { it.copy(pendingJumpTarget = null) }
        commitDirectJumpTarget(target)
        return target
    }

    fun commitDirectJumpTarget(target: TargetLocation) {
        routePlanJob?.cancel()
        _uiState.update {
            it.copy(
                currentPosition = target,
                selectedDestination = null,
                pointToPointRouteState = PlannedRouteState.Idle,
                activeTool = MapToolMode.NAVIGATION,
                cameraCommand = nextCameraAnimateTo(target.latitude, target.longitude, zoom = null),
            )
        }
        controller.updateTarget(target)
        viewModelScope.launch {
            mapPreferencesStore.saveTarget(target)
            favoriteRepository.recordRecent(target.name, target.latitude, target.longitude)
        }
    }

    fun prepareNavigationStart(onReady: (PlannedRoute) -> Unit, onError: (String) -> Unit) {
        val state = _uiState.value
        val destination = state.selectedDestination ?: run {
            onError(resString(R.string.err_select_destination_first, "Please select a destination first"))
            return
        }
        val existingReady = state.pointToPointRouteState as? PlannedRouteState.Ready
        val existingStart = existingReady?.route?.points?.firstOrNull()
        val canReuseExisting = existingReady != null && existingStart != null &&
            distanceMeters(
                existingStart.lat,
                existingStart.lng,
                state.currentPosition.latitude,
                state.currentPosition.longitude,
            ) <= 50.0
        if (canReuseExisting) {
            launchPlannedNavigation(existingReady!!.route, onReady)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(pointToPointRouteState = PlannedRouteState.Loading, routeError = null) }
            val result = runCatching {
                AppSessionMetrics.increaseSearchRequests()
                routePlanner.planPointToPoint(state.currentPosition, destination, state.travelMode)
            }
            result.onSuccess { route ->
                _uiState.update { it.copy(pointToPointRouteState = PlannedRouteState.Ready(route)) }
                launchPlannedNavigation(route, onReady)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val msg = err.message ?: resString(R.string.err_no_route_found, "No feasible route found")
                _uiState.update {
                    it.copy(
                        pointToPointRouteState = PlannedRouteState.Error(msg),
                        routeError = msg,
                    )
                }
                onError(msg)
            }
        }
    }

    private fun launchPlannedNavigation(route: PlannedRoute, onReady: (PlannedRoute) -> Unit) {
        val start = _uiState.value.currentPosition
        controller.onMovementModeChanged(MovementMode.POINT_TO_POINT_NAV)
        controller.onTravelModeChanged(route.mode)
        controller.onRoutePlanned(route)
        controller.updateTarget(start)
        viewModelScope.launch {
            mapPreferencesStore.saveTarget(start)
            mapPreferencesStore.setMovementMode(MovementMode.POINT_TO_POINT_NAV)
            routeRepository.saveRoute(
                name = _uiState.value.selectedDestination?.name?.let {
                    resString(R.string.label_route_to, "To $it", it)
                } ?: resString(R.string.label_navigation_route, "Navigation Route"),
                route = route,
                inputMode = RouteInputMode.PIN_POINTS,
                snapToRoad = true,
            )
            onReady(route)
        }
    }

    fun prepareCustomRouteStart(onReady: (PlannedRoute) -> Unit, onError: (String) -> Unit) {
        val draft = _uiState.value.customRouteDraft
        if (draft.points.size < 2) {
            onError(resString(R.string.err_mark_at_least_one_point, "Please mark at least one destination"))
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(customRouteState = PlannedRouteState.Loading, routeError = null) }
            val result = runCatching {
                if (draft.snapToRoad) {
                    routePlanner.snapHandDrawn(draft.points, draft.travelMode)
                } else {
                    customRouteBuilder.buildManualRoute(draft.points, draft.travelMode)
                }
            }
            result.onSuccess { route ->
                val start = route.points.first().toTarget(resString(R.string.label_route_start, "Route Start"))
                _uiState.update { it.copy(customRouteState = PlannedRouteState.Ready(route)) }
                controller.onMovementModeChanged(MovementMode.CUSTOM_ROUTE)
                controller.onTravelModeChanged(route.mode)
                controller.onRoutePlanned(route)
                controller.updateTarget(start)
                mapPreferencesStore.saveTarget(start)
                mapPreferencesStore.setMovementMode(MovementMode.CUSTOM_ROUTE)
                val routeSuffix = (System.currentTimeMillis() % 10000).toInt()
                routeRepository.saveRoute(
                    name = resString(R.string.label_custom_route_named, "Custom Route-$routeSuffix", routeSuffix),
                    route = route,
                    inputMode = draft.inputMode,
                    snapToRoad = draft.snapToRoad,
                )
                onReady(route)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val msg = err.message ?: resString(R.string.err_route_plan_failed, "Route planning failed")
                _uiState.update {
                    it.copy(
                        customRouteState = PlannedRouteState.Error(msg),
                        routeError = msg,
                    )
                }
                onError(msg)
            }
        }
    }

    fun prepareRandomWalkStart() {
        val current = _uiState.value.currentPosition
        controller.updateTarget(current)
        controller.onMovementModeChanged(MovementMode.RANDOM_WALK)
        viewModelScope.launch {
            mapPreferencesStore.saveTarget(current)
            mapPreferencesStore.saveRandomWalkConfig(_uiState.value.randomWalkConfig)
            mapPreferencesStore.setMovementMode(MovementMode.RANDOM_WALK)
        }
    }

    fun applySavedRoute(routeId: String) {
        viewModelScope.launch {
            val loaded = routeRepository.loadRoute(routeId) ?: return@launch
            val route = loaded.toPlannedRoute()
            _uiState.update {
                it.copy(
                    activeTool = MapToolMode.CUSTOM_ROUTE,
                    customRouteDraft = it.customRouteDraft.copy(
                        points = route.points,
                        travelMode = route.mode,
                    ),
                    customRouteState = PlannedRouteState.Ready(route),
                    cameraCommand = nextCameraFit(route.points.map { p -> p.lat to p.lng }),
                )
            }
        }
    }

    fun deleteSavedRoute(routeId: String) {
        viewModelScope.launch { routeRepository.deleteRoute(routeId) }
    }

    fun addFavorite(name: String, target: TargetLocation) {
        val label = name.trim().ifEmpty { target.name }
        viewModelScope.launch {
            favoriteRepository.addFavorite(label, target.latitude, target.longitude)
        }
    }

    fun deleteFavorite(item: FavoriteLocation) {
        viewModelScope.launch { favoriteRepository.deleteFavorite(item) }
    }

    fun renameFavorite(item: FavoriteLocation, newName: String) {
        val normalized = newName.trim()
        if (normalized.isEmpty()) return
        viewModelScope.launch {
            favoriteRepository.renameFavorite(item.id, normalized, item.lat, item.lng, item.createdAt)
        }
    }

    fun centerOnCurrentPosition() {
        val pos = _uiState.value.currentPosition
        _uiState.update {
            it.copy(cameraCommand = nextCameraAnimateTo(pos.latitude, pos.longitude, zoom = 16.0))
        }
    }

    fun zoomIn() {
        _uiState.update { it.copy(cameraCommand = CameraCommand.ZoomBy(++cameraCommandSeq, +1.0)) }
    }

    fun zoomOut() {
        _uiState.update { it.copy(cameraCommand = CameraCommand.ZoomBy(++cameraCommandSeq, -1.0)) }
    }

    fun onCameraMovedByUser(lat: Double, lng: Double, zoom: Float) {
        val snapshot = MapCameraSnapshot(lat = lat, lng = lng, zoom = zoom)
        _uiState.update { it.copy(camera = snapshot) }
        viewModelScope.launch {
            mapPreferencesStore.saveCamera(snapshot)
        }
    }

    fun onMovementStoppedAndAnchored() {
        _uiState.update {
            it.copy(
                selectedDestination = null,
                pointToPointRouteState = PlannedRouteState.Idle,
                customRouteState = PlannedRouteState.Idle,
                activeTool = MapToolMode.NAVIGATION,
            )
        }
    }

    fun setStepSyncEnabled(enabled: Boolean) {
        StepSyncStore.instance.update { current ->
            current.copy(
                enabled = enabled,
                lastError = if (!enabled) null else current.lastError,
            )
        }
        viewModelScope.launch {
            mapPreferencesStore.setStepSyncEnabled(enabled)
        }
    }

    fun refreshStepSyncStatus(gateway: StepWriteGateway, readTodaySteps: Boolean = true) {
        viewModelScope.launch {
            val enabled = mapPreferencesStore.isStepSyncEnabled()
            val availability = gateway.checkAvailability()
            val granted = if (availability == HealthConnectAvailability.AVAILABLE) {
                gateway.hasPermissions()
            } else {
                false
            }
            val todaySteps = if (readTodaySteps && granted) {
                gateway.readTodayTotalSteps().getOrNull()
            } else {
                null
            }
            StepSyncStore.instance.update { current ->
                current.copy(
                    enabled = enabled,
                    availability = availability,
                    permissionsGranted = granted,
                    todayTotalSteps = todaySteps ?: if (!granted) null else current.todayTotalSteps,
                    lastError = if (granted) null else current.lastError,
                )
            }
        }
    }

    private fun selectDestination(target: TargetLocation, focusCamera: Boolean) {
        _uiState.update {
            it.copy(
                selectedDestination = target,
                pointToPointRouteState = PlannedRouteState.Idle,
                routeError = null,
                cameraCommand = if (focusCamera) {
                    nextCameraAnimateTo(target.latitude, target.longitude, zoom = null)
                } else {
                    it.cameraCommand
                },
            )
        }
        if (_uiState.value.isSimulationActive) {
            planPointToPointFromCurrent()
        }
    }

    private fun planPointToPointFromCurrent() {
        val state = _uiState.value
        val destination = state.selectedDestination ?: return
        val start = state.currentPosition

        routePlanJob?.cancel()
        routePlanJob = viewModelScope.launch {
            delay(350L)
            _uiState.update { it.copy(pointToPointRouteState = PlannedRouteState.Loading, routeError = null) }
            val result = runCatching {
                AppSessionMetrics.increaseSearchRequests()
                routePlanner.planPointToPoint(start, destination, state.travelMode)
            }
            result.onSuccess { route ->
                _uiState.update {
                    it.copy(
                        pointToPointRouteState = PlannedRouteState.Ready(route),
                        routeError = null,
                        cameraCommand = nextCameraFit(route.points.map { p -> p.lat to p.lng }),
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val msg = err.message ?: resString(R.string.err_no_route_found, "No feasible route found")
                _uiState.update {
                    it.copy(
                        pointToPointRouteState = PlannedRouteState.Error(msg),
                        routeError = msg,
                    )
                }
            }
        }
    }

    private fun nextCameraAnimateTo(lat: Double, lng: Double, zoom: Double?): CameraCommand {
        cameraCommandSeq += 1L
        return CameraCommand.AnimateTo(cameraCommandSeq, lat, lng, zoom)
    }

    private fun nextCameraFit(points: List<Pair<Double, Double>>): CameraCommand {
        cameraCommandSeq += 1L
        return CameraCommand.FitPoints(cameraCommandSeq, points)
    }

    private fun restoreInitialState() {
        viewModelScope.launch {
            val savedTarget = mapPreferencesStore.getTargetOrNull()
            val savedCamera = mapPreferencesStore.getCameraOrNull()
            val travelMode = mapPreferencesStore.getDefaultTravelMode()
            val snap = mapPreferencesStore.getDefaultSnapToRoad()
            val randomWalk = mapPreferencesStore.getRandomWalkConfig()

            if (savedTarget != null && !sharedTargetApplied) {
                controller.updateTarget(savedTarget)
            }

            _uiState.update { state ->
                val anchor = if (sharedTargetApplied) state.currentPosition else (savedTarget ?: state.currentPosition)
                state.copy(
                    currentPosition = anchor,
                    travelMode = travelMode,
                    randomWalkConfig = randomWalk,
                    customRouteDraft = state.customRouteDraft.copy(
                        travelMode = travelMode,
                        snapToRoad = snap,
                    ),
                    camera = savedCamera ?: MapCameraSnapshot(anchor.latitude, anchor.longitude, 16f),
                    cameraCommand = if (!sharedTargetApplied) {
                        val cam = savedCamera ?: MapCameraSnapshot(anchor.latitude, anchor.longitude, 16f)
                        nextCameraAnimateTo(cam.lat, cam.lng, cam.zoom.toDouble())
                    } else {
                        state.cameraCommand
                    },
                )
            }
        }
    }

    private fun observeController() {
        viewModelScope.launch {
            controller.state.collectLatest { s -> _uiState.update { it.copy(appState = s) } }
        }
        viewModelScope.launch {
            controller.statusText.collectLatest { text -> _uiState.update { it.copy(statusText = text) } }
        }
        viewModelScope.launch {
            controller.target.collectLatest { pos ->
                _uiState.update { state ->
                    state.copy(currentPosition = pos)
                }
            }
        }
        viewModelScope.launch {
            controller.movementMode.collectLatest { mode ->
                _uiState.update { it.copy(movementMode = mode) }
            }
        }
        viewModelScope.launch {
            controller.movementState.collectLatest { ms ->
                _uiState.update { state ->
                    val arrived = ms == MovementState.ReachedDestination || ms == MovementState.ReachedBoundary
                    state.copy(
                        movementState = ms,
                        selectedDestination = if (arrived) null else state.selectedDestination,
                        pointToPointRouteState = if (arrived) PlannedRouteState.Idle else state.pointToPointRouteState,
                        customRouteState = if (arrived) PlannedRouteState.Idle else state.customRouteState,
                    )
                }
            }
        }
        viewModelScope.launch {
            controller.movementTrace.collectLatest { trace -> _uiState.update { it.copy(tracePoints = trace) } }
        }
        viewModelScope.launch {
            controller.movementCurrentSpeedMps.collectLatest { spd -> _uiState.update { it.copy(currentSpeedMps = spd) } }
        }
        viewModelScope.launch {
            controller.movementDistanceFromCenterMeters.collectLatest { d ->
                _uiState.update { it.copy(distanceFromCenterMeters = d) }
            }
        }
        viewModelScope.launch {
            controller.routeProgress.collectLatest { p -> _uiState.update { it.copy(routeProgress = p) } }
        }
        viewModelScope.launch {
            controller.routeError.collectLatest { e -> _uiState.update { it.copy(routeError = e) } }
        }
    }

    private fun observeStorage() {
        viewModelScope.launch {
            favoriteRepository.observeFavorites().collectLatest { list ->
                _uiState.update { it.copy(favorites = list) }
            }
        }
        viewModelScope.launch {
            favoriteRepository.observeRecentSelections().collectLatest { history ->
                _uiState.update { it.copy(searchHistory = history) }
            }
        }
        viewModelScope.launch {
            routeRepository.observeSavedRoutes().collectLatest { list ->
                _uiState.update { it.copy(savedRoutes = list) }
            }
        }
    }

    private fun observeJoystick() {
        viewModelScope.launch {
            JoystickInputBridge.overlayRunning.collectLatest { running ->
                _uiState.update { it.copy(joystickEnabled = running) }
            }
        }
    }

    private fun observeStepSync() {
        viewModelScope.launch {
            mapPreferencesStore.stepSyncEnabledFlow.collectLatest { enabled ->
                StepSyncStore.instance.update { it.copy(enabled = enabled) }
            }
        }
        viewModelScope.launch {
            StepSyncStore.instance.status.collectLatest { status ->
                _uiState.update { it.copy(stepSyncStatus = status) }
            }
        }
    }
}

class GpserViewModelFactory(
    private val mapPreferencesStore: MapPreferencesStore,
    private val favoriteRepository: FavoriteLocationRepository,
    private val routeRepository: RouteRepository,
    private val placeSearchRepository: PlaceSearchRepository,
    private val routePlanner: RoutePlanner,
    private val controller: MockController,
    private val appContext: Context? = null,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(GpserViewModel::class.java)) {
            return GpserViewModel(
                mapPreferencesStore = mapPreferencesStore,
                favoriteRepository = favoriteRepository,
                routeRepository = routeRepository,
                placeSearchRepository = placeSearchRepository,
                routePlanner = routePlanner,
                controller = controller,
                appContext = appContext,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.simpleName}")
    }
}
