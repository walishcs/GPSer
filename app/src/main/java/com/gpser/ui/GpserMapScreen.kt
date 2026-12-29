package com.gpser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gpser.R
import com.gpser.health.HealthConnectAvailability
import com.gpser.health.StepSyncStatus
import com.gpser.location.distanceMeters
import com.gpser.model.FavoriteLocation
import com.gpser.model.MockState
import com.gpser.model.MovementMode
import com.gpser.model.MovementState
import com.gpser.model.PlaceSuggestion
import com.gpser.model.PlannedRouteState
import com.gpser.model.RecentSelection
import com.gpser.model.RouteSource
import com.gpser.model.SavedRouteSummary
import com.gpser.model.SpeedProfile
import com.gpser.model.TargetLocation
import com.gpser.model.TravelMode
import com.gpser.ui.components.FullScreenOsmMap
import com.gpser.ui.haptics.rememberGpserHaptics
import com.gpser.ui.theme.GpserColors
import com.gpser.util.AppLanguage
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GpserMapScreen(
    uiState: GpserUiState,
    selectedLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSearchExpandedChanged: (Boolean) -> Unit,
    onSuggestionSelected: (PlaceSuggestion) -> Unit,
    onSearchHistorySelected: (RecentSelection) -> Unit,
    onDeleteSearchHistory: (RecentSelection) -> Unit,
    onClearSearchHistory: () -> Unit,
    onMapTapped: (Double, Double) -> Unit,
    onClearDestination: () -> Unit,
    onSelectToolMode: (MapToolMode) -> Unit,
    onSetTravelMode: (TravelMode) -> Unit,
    onSetSnapToRoad: (Boolean) -> Unit,
    onUndoCustomPoint: () -> Unit,
    onClearCustomPoints: () -> Unit,
    onUpdateRandomWalkRadius: (Double) -> Unit,
    onStartNavigation: () -> Unit,
    onStartCustomRoute: () -> Unit,
    onStartRandomWalk: () -> Unit,
    onStartInitialFixed: (TargetLocation) -> Unit,
    onRequestDirectJump: (TargetLocation) -> Unit,
    onConfirmDirectJump: () -> Unit,
    onDismissDirectJump: () -> Unit,
    onPauseMovement: () -> Unit,
    onResumeMovement: () -> Unit,
    onStopMovementAndFix: () -> Unit,
    onDisableSimulation: () -> Unit,
    onToggleJoystick: () -> Unit,
    onToggleStepSync: (Boolean) -> Unit,
    onRefreshStepSync: () -> Unit,
    onCenterOnCurrent: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onCameraMovedByUser: (Double, Double, Float) -> Unit,
    onAddFavorite: (String, TargetLocation) -> Unit,
    onSelectFavorite: (FavoriteLocation) -> Unit,
    onDeleteFavorite: (FavoriteLocation) -> Unit,
    onApplySavedRoute: (String) -> Unit,
    onDeleteSavedRoute: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    var showMenuSheet by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showFavoritesSheet by remember { mutableStateOf(false) }
    var showSavedRoutesSheet by remember { mutableStateOf(false) }
    var favoriteDialogTarget by remember { mutableStateOf<TargetLocation?>(null) }

    // Unwind in-screen map overlays/tools before letting MainActivity show exit confirmation
    val hasInScreenBackTarget = uiState.searchExpanded ||
        uiState.selectedDestination != null ||
        uiState.activeTool != MapToolMode.NAVIGATION
    BackHandler(enabled = hasInScreenBackTarget) {
        haptics.buttonTap()
        when {
            uiState.searchExpanded -> onSearchExpandedChanged(false)
            uiState.selectedDestination != null -> onClearDestination()
            uiState.activeTool != MapToolMode.NAVIGATION -> onSelectToolMode(MapToolMode.NAVIGATION)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Layer 0: Full-bleed interactive zoomable OpenStreetMap
        FullScreenOsmMap(
            currentPosition = uiState.currentPosition,
            isSimulationActive = uiState.isSimulationActive,
            selectedDestination = uiState.selectedDestination,
            routePoints = uiState.displayedRoutePoints,
            customWaypoints = if (uiState.activeTool == MapToolMode.CUSTOM_ROUTE) {
                uiState.customRouteDraft.points
            } else {
                emptyList()
            },
            tracePoints = uiState.tracePoints,
            initialLat = uiState.camera.lat,
            initialLng = uiState.camera.lng,
            initialZoom = uiState.camera.zoom,
            cameraCommand = uiState.cameraCommand,
            onMapTapped = onMapTapped,
            onCameraMovedByUser = onCameraMovedByUser,
        )

        // Layer 1: Top Google Maps-style floating search bar & minimal tool chips
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FloatingSearchBar(
                query = uiState.searchQuery,
                expanded = uiState.searchExpanded,
                isSearching = uiState.isSearching,
                appState = uiState.appState,
                onQueryChanged = onSearchQueryChanged,
                onExpandedChanged = onSearchExpandedChanged,
                onOpenMenu = { showMenuSheet = true },
            )

            // Search suggestions or recent search history dropdown card
            val showHistoryDropdown = uiState.searchExpanded &&
                uiState.searchQuery.isBlank() &&
                uiState.searchHistory.isNotEmpty()
            val showSuggestionsDropdown = uiState.searchExpanded &&
                (uiState.searchSuggestions.isNotEmpty() || uiState.searchError != null || uiState.isSearching)

            AnimatedVisibility(
                visible = showSuggestionsDropdown || showHistoryDropdown,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                if (showHistoryDropdown) {
                    SearchHistorySurface(
                        history = uiState.searchHistory,
                        onSelect = onSearchHistorySelected,
                        onDelete = onDeleteSearchHistory,
                        onClearAll = onClearSearchHistory,
                    )
                } else {
                    SearchResultsSurface(
                        suggestions = uiState.searchSuggestions,
                        isSearching = uiState.isSearching,
                        error = uiState.searchError,
                        onSelect = onSuggestionSelected,
                    )
                }
            }

            // Minimal quick mode chips (hidden while actively moving or searching)
            AnimatedVisibility(
                visible = !uiState.searchExpanded && !uiState.isActivelyMovingOrPaused,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                QuickModeChipRow(
                    activeTool = uiState.activeTool,
                    onOpenFavorites = { showFavoritesSheet = true },
                    onSelectTool = onSelectToolMode,
                )
            }
        }

        // Layer 2: Right-side floating controls (Zoom +/-, Joystick, Recenter)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 14.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Subtle Apple-style zoom pill
            Surface(
                shape = CircleShape,
                color = GpserColors.PureWhite.copy(alpha = 0.96f),
                shadowElevation = 4.dp,
                border = BorderStroke(0.5.dp, GpserColors.DividerGray),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            haptics.buttonTap()
                            onZoomIn()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("map_zoom_in"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_zoom_in),
                            tint = GpserColors.InkBlack,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.width(24.dp),
                        color = GpserColors.DividerGray,
                    )
                    IconButton(
                        onClick = {
                            haptics.buttonTap()
                            onZoomOut()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("map_zoom_out"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = stringResource(R.string.cd_zoom_out),
                            tint = GpserColors.InkBlack,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Floating Joystick Toggle FAB
            Surface(
                onClick = {
                    haptics.toggle(!uiState.joystickEnabled)
                    onToggleJoystick()
                },
                shape = CircleShape,
                color = if (uiState.joystickEnabled) GpserColors.InkBlack else GpserColors.PureWhite.copy(alpha = 0.96f),
                shadowElevation = 4.dp,
                border = if (uiState.joystickEnabled) null else BorderStroke(0.5.dp, GpserColors.DividerGray),
                modifier = Modifier
                    .size(44.dp)
                    .testTag("toggle_joystick"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Gamepad,
                        contentDescription = stringResource(R.string.cd_floating_joystick),
                        tint = if (uiState.joystickEnabled) GpserColors.PureWhite else GpserColors.InkBlack,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Recenter on current simulated location
            Surface(
                onClick = {
                    haptics.buttonTap()
                    onCenterOnCurrent()
                },
                shape = CircleShape,
                color = GpserColors.PureWhite.copy(alpha = 0.96f),
                shadowElevation = 4.dp,
                border = BorderStroke(0.5.dp, GpserColors.DividerGray),
                modifier = Modifier
                    .size(44.dp)
                    .testTag("recenter_map"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = stringResource(R.string.cd_recenter_map),
                        tint = GpserColors.InkBlack,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Layer 3: Single minimal dynamic bottom sheet panel
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            shape = RoundedCornerShape(28.dp),
            color = GpserColors.PureWhite.copy(alpha = 0.98f),
            shadowElevation = 10.dp,
            border = BorderStroke(0.5.dp, GpserColors.DividerGray),
        ) {
            AnimatedContent(
                targetState = resolveBottomSheetMode(uiState),
                label = "bottom_panel_mode",
            ) { mode ->
                when (mode) {
                    BottomPanelMode.ACTIVE_MOVING -> {
                        ActiveMovementPanel(
                            uiState = uiState,
                            onSetTravelMode = onSetTravelMode,
                            onPause = onPauseMovement,
                            onResume = onResumeMovement,
                            onStopAndFix = onStopMovementAndFix,
                        )
                    }

                    BottomPanelMode.DESTINATION_SELECTED -> {
                        val dest = uiState.selectedDestination
                        if (dest != null) {
                            DestinationPreviewPanel(
                                uiState = uiState,
                                destination = dest,
                                onSetTravelMode = onSetTravelMode,
                                onStartNavigation = onStartNavigation,
                                onStartInitialFixed = { onStartInitialFixed(dest) },
                                onRequestJump = { onRequestDirectJump(dest) },
                                onBookmark = { favoriteDialogTarget = dest },
                                onClose = onClearDestination,
                            )
                        }
                    }

                    BottomPanelMode.CUSTOM_ROUTE -> {
                        CustomRouteBuilderPanel(
                            uiState = uiState,
                            onSetTravelMode = onSetTravelMode,
                            onSetSnapToRoad = onSetSnapToRoad,
                            onUndo = onUndoCustomPoint,
                            onClear = onClearCustomPoints,
                            onOpenSavedRoutes = { showSavedRoutesSheet = true },
                            onStart = onStartCustomRoute,
                            onClose = { onSelectToolMode(MapToolMode.NAVIGATION) },
                        )
                    }

                    BottomPanelMode.RANDOM_WALK -> {
                        RandomWalkPanel(
                            uiState = uiState,
                            onRadiusChanged = onUpdateRandomWalkRadius,
                            onStart = onStartRandomWalk,
                            onClose = { onSelectToolMode(MapToolMode.NAVIGATION) },
                        )
                    }

                    BottomPanelMode.IDLE_OR_FIXED -> {
                        AnchorStatusPanel(
                            uiState = uiState,
                            onStartFixedHere = { onStartInitialFixed(uiState.currentPosition) },
                            onDisableSimulation = onDisableSimulation,
                            onBookmarkCurrent = { favoriteDialogTarget = uiState.currentPosition },
                        )
                    }
                }
            }
        }
    }

    // Mandatory 2-step confirmation dialog before direct jump while simulation is active
    uiState.pendingJumpTarget?.let { jumpTarget ->
        val jumpDistanceMeters = distanceMeters(
            startLatitude = uiState.currentPosition.latitude,
            startLongitude = uiState.currentPosition.longitude,
            endLatitude = jumpTarget.latitude,
            endLongitude = jumpTarget.longitude,
        )
        AlertDialog(
            onDismissRequest = onDismissDirectJump,
            containerColor = GpserColors.PureWhite,
            title = {
                Text(
                    text = stringResource(R.string.dialog_jump_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.dialog_jump_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = GpserColors.SecondaryGray,
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = GpserColors.SoftSurface,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.dialog_jump_target, jumpTarget.name),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = stringResource(
                                    R.string.dialog_jump_distance,
                                    formatReadableDistance(jumpDistanceMeters),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = GpserColors.SecondaryGray,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.primaryConfirm()
                        onConfirmDirectJump()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GpserColors.StatusError,
                        contentColor = GpserColors.PureWhite,
                    ),
                    shape = CircleShape,
                    modifier = Modifier.testTag("confirm_jump_button"),
                ) {
                    Text(stringResource(R.string.action_confirm_jump))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptics.buttonTap()
                        onDismissDirectJump()
                    },
                ) {
                    Text(stringResource(R.string.action_cancel), color = GpserColors.SecondaryGray)
                }
            },
        )
    }

    // Add favorite dialog
    favoriteDialogTarget?.let { target ->
        var inputName by remember(target) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { favoriteDialogTarget = null },
            containerColor = GpserColors.PureWhite,
            title = { Text(stringResource(R.string.dialog_add_favorite_title)) },
            text = {
                OutlinedTextField(
                    value = inputName,
                    onValueChange = { inputName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.field_name)) },
                    shape = RoundedCornerShape(14.dp),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.primaryConfirm()
                        onAddFavorite(inputName, target)
                        favoriteDialogTarget = null
                    },
                    shape = CircleShape,
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptics.buttonTap()
                        favoriteDialogTarget = null
                    },
                ) {
                    Text(stringResource(R.string.action_cancel), color = GpserColors.SecondaryGray)
                }
            },
        )
    }

    // Top-right menu modal bottom sheet
    if (showMenuSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMenuSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = GpserColors.PureWhite,
        ) {
            ControlMenuSheetContent(
                uiState = uiState,
                selectedLanguage = selectedLanguage,
                onToggleJoystick = {
                    showMenuSheet = false
                    onToggleJoystick()
                },
                onToggleStepSync = onToggleStepSync,
                onRefreshStepSync = onRefreshStepSync,
                onDisableSimulation = {
                    showMenuSheet = false
                    onDisableSimulation()
                },
                onOpenLanguage = {
                    showMenuSheet = false
                    showLanguageSheet = true
                },
                onOpenSettings = {
                    showMenuSheet = false
                    onOpenSettings()
                },
                onOpenDiagnostics = {
                    showMenuSheet = false
                    onOpenDiagnostics()
                },
            )
        }
    }

    if (showLanguageSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLanguageSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = GpserColors.PureWhite,
        ) {
            LanguageSelectorSheetContent(
                selectedLanguage = selectedLanguage,
                onSelect = { language ->
                    showLanguageSheet = false
                    onSelectLanguage(language)
                },
            )
        }
    }

    // Favorites modal sheet
    if (showFavoritesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFavoritesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = GpserColors.PureWhite,
        ) {
            FavoritesSheetContent(
                favorites = uiState.favorites,
                onSelect = {
                    showFavoritesSheet = false
                    onSelectFavorite(it)
                },
                onDelete = onDeleteFavorite,
                onSaveCurrent = {
                    showFavoritesSheet = false
                    favoriteDialogTarget = uiState.currentPosition
                },
            )
        }
    }

    // Saved routes modal sheet
    if (showSavedRoutesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSavedRoutesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = GpserColors.PureWhite,
        ) {
            SavedRoutesSheetContent(
                routes = uiState.savedRoutes,
                onApply = {
                    showSavedRoutesSheet = false
                    onApplySavedRoute(it)
                },
                onDelete = onDeleteSavedRoute,
            )
        }
    }
}

private enum class BottomPanelMode {
    ACTIVE_MOVING,
    DESTINATION_SELECTED,
    CUSTOM_ROUTE,
    RANDOM_WALK,
    IDLE_OR_FIXED,
}

private fun resolveBottomSheetMode(uiState: GpserUiState): BottomPanelMode {
    return when {
        uiState.isActivelyMovingOrPaused -> BottomPanelMode.ACTIVE_MOVING
        uiState.selectedDestination != null -> BottomPanelMode.DESTINATION_SELECTED
        uiState.activeTool == MapToolMode.CUSTOM_ROUTE -> BottomPanelMode.CUSTOM_ROUTE
        uiState.activeTool == MapToolMode.RANDOM_WALK -> BottomPanelMode.RANDOM_WALK
        else -> BottomPanelMode.IDLE_OR_FIXED
    }
}

@Composable
private fun FloatingSearchBar(
    query: String,
    expanded: Boolean,
    isSearching: Boolean,
    appState: MockState,
    onQueryChanged: (String) -> Unit,
    onExpandedChanged: (Boolean) -> Unit,
    onOpenMenu: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = CircleShape,
        color = GpserColors.PureWhite.copy(alpha = 0.98f),
        shadowElevation = 6.dp,
        border = BorderStroke(0.5.dp, GpserColors.DividerGray),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = GpserColors.SecondaryGray,
                modifier = Modifier.size(20.dp),
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onExpandedChanged(true) },
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        style = MaterialTheme.typography.bodyLarge,
                        color = GpserColors.TertiaryGray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = {
                        if (!expanded) onExpandedChanged(true)
                        onQueryChanged(it)
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = GpserColors.InkBlack),
                    cursorBrush = SolidColor(GpserColors.InkBlack),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused && !expanded) {
                                onExpandedChanged(true)
                            }
                        }
                        .testTag("search_input"),
                )
            }

            if (query.isNotEmpty() || expanded) {
                IconButton(
                    onClick = {
                        haptics.buttonTap()
                        onQueryChanged("")
                        onExpandedChanged(false)
                    },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_clear_search),
                        tint = GpserColors.SecondaryGray,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Right circular menu/status button with minimal status indicator dot
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(GpserColors.SoftSurface)
                    .clickable {
                        haptics.buttonTap()
                        onOpenMenu()
                    }
                    .testTag("nav_menu"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = stringResource(R.string.cd_menu_settings),
                    tint = GpserColors.InkBlack,
                    modifier = Modifier.size(19.dp),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusDotColor(appState)),
                )
            }
        }
    }
}

@Composable
private fun SearchHistorySurface(
    history: List<RecentSelection>,
    onSelect: (RecentSelection) -> Unit,
    onDelete: (RecentSelection) -> Unit,
    onClearAll: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = GpserColors.PureWhite.copy(alpha = 0.98f),
        shadowElevation = 6.dp,
        border = BorderStroke(0.5.dp, GpserColors.DividerGray),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.search_recent_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = GpserColors.SecondaryGray,
                )
                TextButton(
                    onClick = {
                        haptics.buttonTap()
                        onClearAll()
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_clear),
                        style = MaterialTheme.typography.labelMedium,
                        color = GpserColors.SecondaryGray,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.heightIn(max = 260.dp),
            ) {
                items(history.take(8), key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.buttonTap()
                                onSelect(item)
                            }
                            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = GpserColors.SecondaryGray,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${formatCoord(item.lat)}, ${formatCoord(item.lng)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = GpserColors.SecondaryGray,
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.buttonTap()
                                onDelete(item)
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_delete_search_history),
                                tint = GpserColors.TertiaryGray,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 46.dp),
                        color = GpserColors.DividerGray,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchResultsSurface(
    suggestions: List<PlaceSuggestion>,
    isSearching: Boolean,
    error: String?,
    onSelect: (PlaceSuggestion) -> Unit,
) {
    val haptics = rememberGpserHaptics()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = GpserColors.PureWhite.copy(alpha = 0.98f),
        shadowElevation = 6.dp,
        border = BorderStroke(0.5.dp, GpserColors.DividerGray),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (isSearching) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LoadingIndicator(modifier = Modifier.size(24.dp), color = GpserColors.InkBlack)
                    Text(
                        stringResource(R.string.search_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = GpserColors.SecondaryGray,
                    )
                }
            }
            if (error != null) {
                Text(
                    text = error,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = GpserColors.StatusError,
                )
            }
            suggestions.forEachIndexed { index, suggestion ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            haptics.buttonTap()
                            onSelect(suggestion)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Place,
                        contentDescription = null,
                        tint = GpserColors.SecondaryGray,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = suggestion.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (suggestion.subtitle.isNotBlank()) {
                            Text(
                                text = suggestion.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = GpserColors.SecondaryGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (index < suggestions.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 46.dp),
                        color = GpserColors.DividerGray,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickModeChipRow(
    activeTool: MapToolMode,
    onOpenFavorites: () -> Unit,
    onSelectTool: (MapToolMode) -> Unit,
) {
    val haptics = rememberGpserHaptics()
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
    ) {
        item {
            FloatingPillChip(
                label = stringResource(R.string.chip_favorites),
                icon = Icons.Rounded.StarOutline,
                selected = false,
                onClick = {
                    haptics.buttonTap()
                    onOpenFavorites()
                },
            )
        }
        item {
            FloatingPillChip(
                label = stringResource(R.string.chip_custom_route),
                icon = Icons.Rounded.Route,
                selected = activeTool == MapToolMode.CUSTOM_ROUTE,
                onClick = {
                    val enabling = activeTool != MapToolMode.CUSTOM_ROUTE
                    haptics.toggle(enabling)
                    onSelectTool(
                        if (enabling) {
                            MapToolMode.CUSTOM_ROUTE
                        } else {
                            MapToolMode.NAVIGATION
                        },
                    )
                },
            )
        }
        item {
            FloatingPillChip(
                label = stringResource(R.string.chip_random_walk),
                icon = Icons.Rounded.Explore,
                selected = activeTool == MapToolMode.RANDOM_WALK,
                onClick = {
                    val enabling = activeTool != MapToolMode.RANDOM_WALK
                    haptics.toggle(enabling)
                    onSelectTool(
                        if (enabling) {
                            MapToolMode.RANDOM_WALK
                        } else {
                            MapToolMode.NAVIGATION
                        },
                    )
                },
            )
        }
    }
}

@Composable
private fun FloatingPillChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) GpserColors.InkBlack else GpserColors.PureWhite.copy(alpha = 0.95f),
        shadowElevation = 3.dp,
        border = if (selected) null else BorderStroke(0.5.dp, GpserColors.DividerGray),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) GpserColors.PureWhite else GpserColors.InkBlack,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) GpserColors.PureWhite else GpserColors.InkBlack,
            )
        }
    }
}

@Composable
private fun AnchorStatusPanel(
    uiState: GpserUiState,
    onStartFixedHere: () -> Unit,
    onDisableSimulation: () -> Unit,
    onBookmarkCurrent: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(statusDotColor(uiState.appState)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = uiState.currentPosition.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatCoord(uiState.currentPosition.latitude)}, ${formatCoord(uiState.currentPosition.longitude)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = GpserColors.SecondaryGray,
                )
            }
            if (uiState.stepSyncStatus.isReadyToSync) {
                StepCountBadge(status = uiState.stepSyncStatus)
            }
            IconButton(
                onClick = {
                    haptics.buttonTap()
                    onBookmarkCurrent()
                },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.StarOutline,
                    contentDescription = stringResource(R.string.cd_bookmark_current),
                    tint = GpserColors.SecondaryGray,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(
                    if (uiState.isSimulationActive) {
                        R.string.hint_select_next_destination
                    } else {
                        R.string.hint_select_start_or_fix
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = GpserColors.SecondaryGray,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            if (uiState.isSimulationActive) {
                OutlinedButton(
                    onClick = {
                        haptics.primaryConfirm()
                        onDisableSimulation()
                    },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, GpserColors.BorderGray),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("map_stop"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_disable_simulation))
                }
            } else {
                Button(
                    onClick = {
                        haptics.primaryConfirm()
                        onStartFixedHere()
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("map_start"),
                ) {
                    Text(stringResource(R.string.action_fix_here))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DestinationPreviewPanel(
    uiState: GpserUiState,
    destination: TargetLocation,
    onSetTravelMode: (TravelMode) -> Unit,
    onStartNavigation: () -> Unit,
    onStartInitialFixed: () -> Unit,
    onRequestJump: () -> Unit,
    onBookmark: () -> Unit,
    onClose: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    val straightDistance = distanceMeters(
        uiState.currentPosition.latitude,
        uiState.currentPosition.longitude,
        destination.latitude,
        destination.longitude,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = destination.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = when (val routeState = uiState.pointToPointRouteState) {
                    is PlannedRouteState.Ready -> {
                        val etaSeconds = routeState.route.distanceMeters /
                            SpeedProfile.from(routeState.route.mode).avgSpeedMps.coerceAtLeast(0.5)
                        val labelRes = if (routeState.route.source == RouteSource.DIRECT_FALLBACK) {
                            R.string.route_distance_eta_direct
                        } else {
                            R.string.route_distance_eta
                        }
                        stringResource(
                            labelRes,
                            formatReadableDistance(routeState.route.distanceMeters),
                            formatReadableMinutes(etaSeconds),
                        )
                    }
                    PlannedRouteState.Loading -> stringResource(R.string.route_planning)
                    is PlannedRouteState.Error -> routeState.message
                    PlannedRouteState.Idle -> {
                        stringResource(
                            R.string.route_straight_distance,
                            formatCoord(destination.latitude),
                            formatCoord(destination.longitude),
                            formatReadableDistance(straightDistance),
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.pointToPointRouteState is PlannedRouteState.Error) {
                        GpserColors.StatusError
                    } else {
                        GpserColors.SecondaryGray
                    },
                )
            }
            IconButton(
                onClick = {
                    haptics.buttonTap()
                    onBookmark()
                },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.StarOutline,
                    contentDescription = stringResource(R.string.cd_bookmark_target),
                    tint = GpserColors.SecondaryGray,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = {
                    haptics.buttonTap()
                    onClose()
                },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_clear_destination),
                    tint = GpserColors.SecondaryGray,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (uiState.isSimulationActive) {
            TravelModeSpeedSlider(
                selected = uiState.travelMode,
                onSelect = onSetTravelMode,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        haptics.primaryConfirm()
                        onStartNavigation()
                    },
                    enabled = uiState.pointToPointRouteState !is PlannedRouteState.Loading,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(46.dp)
                        .testTag("start_navigation"),
                ) {
                    if (uiState.pointToPointRouteState is PlannedRouteState.Loading) {
                        LoadingIndicator(modifier = Modifier.size(20.dp), color = GpserColors.PureWhite)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Navigation,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_start_navigation))
                    }
                }
                OutlinedButton(
                    onClick = {
                        haptics.buttonTap()
                        onRequestJump()
                    },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, GpserColors.BorderGray),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("direct_jump_button"),
                ) {
                    Text(stringResource(R.string.action_direct_jump))
                }
            }
        } else {
            // First-time selection before simulation starts: set initial fixed point directly (no 2nd confirm)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        haptics.primaryConfirm()
                        onStartInitialFixed()
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(46.dp)
                        .testTag("set_initial_point"),
                ) {
                    Text(stringResource(R.string.action_set_initial_point))
                }
                FilledTonalButton(
                    onClick = {
                        haptics.buttonTap()
                        onStartNavigation()
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                ) {
                    Text(stringResource(R.string.action_plan_route))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActiveMovementPanel(
    uiState: GpserUiState,
    onSetTravelMode: (TravelMode) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStopAndFix: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    val isPaused = uiState.appState == MockState.Paused || uiState.movementState == MovementState.Paused
    val supportsLiveSpeedChange = uiState.movementMode == MovementMode.POINT_TO_POINT_NAV ||
        uiState.movementMode == MovementMode.CUSTOM_ROUTE
    var speedPanelExpanded by remember(uiState.movementMode) { mutableStateOf(false) }

    BackHandler(enabled = speedPanelExpanded) {
        haptics.toggle(false)
        speedPanelExpanded = false
    }

    val modeTitle = stringResource(
        when (uiState.movementMode) {
            MovementMode.POINT_TO_POINT_NAV -> R.string.movement_navigating
            MovementMode.CUSTOM_ROUTE -> R.string.movement_custom_route
            MovementMode.RANDOM_WALK -> R.string.movement_random_walk
            MovementMode.FIXED -> R.string.movement_fixed
        },
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .let { base ->
                if (!supportsLiveSpeedChange) {
                    base
                } else {
                    base.pointerInput(Unit) {
                        var cumulativeDragY = 0f
                        detectVerticalDragGestures(
                            onDragStart = { cumulativeDragY = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                cumulativeDragY += dragAmount
                                if (cumulativeDragY < -44f && !speedPanelExpanded) {
                                    speedPanelExpanded = true
                                    cumulativeDragY = 0f
                                    haptics.toggle(true)
                                } else if (cumulativeDragY > 44f && speedPanelExpanded) {
                                    speedPanelExpanded = false
                                    cumulativeDragY = 0f
                                    haptics.toggle(false)
                                }
                            },
                        )
                    }
                }
            }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (supportsLiveSpeedChange) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        val next = !speedPanelExpanded
                        speedPanelExpanded = next
                        haptics.toggle(next)
                    }
                    .padding(top = 2.dp, bottom = 4.dp)
                    .testTag("nav_speed_drag_bar"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(GpserColors.BorderGray),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = if (speedPanelExpanded) {
                            Icons.Rounded.KeyboardArrowDown
                        } else {
                            Icons.Rounded.KeyboardArrowUp
                        },
                        contentDescription = null,
                        tint = GpserColors.TertiaryGray,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(
                            if (speedPanelExpanded) {
                                R.string.nav_pull_down_speed_hint
                            } else {
                                R.string.nav_pull_up_speed_hint
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = GpserColors.TertiaryGray,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = if (isPaused) stringResource(R.string.movement_paused) else modeTitle,
                    style = MaterialTheme.typography.titleMedium,
                )
                val detail = uiState.routeProgress?.let { p ->
                    stringResource(
                        R.string.movement_remaining,
                        formatReadableDistance(p.remainingMeters),
                        formatReadableMinutes(p.remainingSeconds),
                    )
                } ?: stringResource(
                    R.string.movement_distance_from_center,
                    formatReadableDistance(uiState.distanceFromCenterMeters),
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = GpserColors.SecondaryGray,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (uiState.stepSyncStatus.isReadyToSync) {
                    StepCountBadge(status = uiState.stepSyncStatus)
                }
                Surface(
                    shape = CircleShape,
                    color = if (uiState.travelMode.isHyper) GpserColors.InkBlack else GpserColors.SoftSurface,
                ) {
                    Text(
                        text = "%.1f km/h".format(uiState.currentSpeedMps * 3.6),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (uiState.travelMode.isHyper) GpserColors.PureWhite else GpserColors.InkBlack,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }

        if (supportsLiveSpeedChange) {
            AnimatedVisibility(
                visible = speedPanelExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = GpserColors.DividerGray)
                    TravelModeSpeedSlider(
                        selected = uiState.travelMode,
                        onSelect = onSetTravelMode,
                    )
                }
            }
        }

        uiState.routeProgress?.let { progress ->
            LinearWavyProgressIndicator(
                progress = { (progress.percent / 100.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = GpserColors.InkBlack,
                trackColor = GpserColors.DividerGray,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = {
                    haptics.toggle(isPaused)
                    if (isPaused) onResume() else onPause()
                },
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .testTag("map_pause"),
            ) {
                Icon(
                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(if (isPaused) R.string.action_resume else R.string.action_pause))
            }
            Button(
                onClick = {
                    haptics.primaryConfirm()
                    onStopAndFix()
                },
                shape = CircleShape,
                modifier = Modifier
                    .weight(1.2f)
                    .height(46.dp)
                    .testTag("stop_and_fix"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_stop_and_fix))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CustomRouteBuilderPanel(
    uiState: GpserUiState,
    onSetTravelMode: (TravelMode) -> Unit,
    onSetSnapToRoad: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onOpenSavedRoutes: () -> Unit,
    onStart: () -> Unit,
    onClose: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    val pointCount = uiState.customRouteDraft.points.size
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(stringResource(R.string.custom_route_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(R.string.custom_route_hint, pointCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = GpserColors.SecondaryGray,
                )
            }
            IconButton(
                onClick = {
                    haptics.buttonTap()
                    onClose()
                },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_close_custom_route),
                    tint = GpserColors.SecondaryGray,
                )
            }
        }

        TravelModeSpeedSlider(
            selected = uiState.travelMode,
            onSelect = onSetTravelMode,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.custom_route_snap_to_road), style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = uiState.customRouteDraft.snapToRoad,
                    onCheckedChange = { checked ->
                        haptics.toggle(checked)
                        onSetSnapToRoad(checked)
                    },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (uiState.savedRoutes.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            haptics.buttonTap()
                            onOpenSavedRoutes()
                        },
                    ) {
                        Text(stringResource(R.string.action_saved_routes))
                    }
                }
                FilledTonalIconButton(
                    onClick = {
                        haptics.buttonTap()
                        onUndo()
                    },
                    enabled = pointCount > 1,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = GpserColors.SoftSurface,
                    ),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.cd_undo_point),
                        modifier = Modifier.size(18.dp),
                    )
                }
                FilledTonalIconButton(
                    onClick = {
                        haptics.buttonTap()
                        onClear()
                    },
                    enabled = pointCount > 1,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = GpserColors.SoftSurface,
                    ),
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_clear_route),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Button(
            onClick = {
                haptics.primaryConfirm()
                onStart()
            },
            enabled = pointCount >= 2 && uiState.customRouteState !is PlannedRouteState.Loading,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
        ) {
            if (uiState.customRouteState is PlannedRouteState.Loading) {
                LoadingIndicator(modifier = Modifier.size(20.dp), color = GpserColors.PureWhite)
            } else {
                Text(stringResource(R.string.action_start_route))
            }
        }
    }
}

@Composable
private fun RandomWalkPanel(
    uiState: GpserUiState,
    onRadiusChanged: (Double) -> Unit,
    onStart: () -> Unit,
    onClose: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    val currentRadius = uiState.randomWalkConfig.radiusMeters.toFloat().coerceIn(50f, 1000f)
    var lastRadiusStep by remember {
        mutableStateOf(((currentRadius - 50f) / 50f).roundToInt())
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(stringResource(R.string.random_walk_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(
                        R.string.random_walk_radius_hint,
                        uiState.randomWalkConfig.radiusMeters.toInt(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = GpserColors.SecondaryGray,
                )
            }
            IconButton(
                onClick = {
                    haptics.buttonTap()
                    onClose()
                },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_close),
                    tint = GpserColors.SecondaryGray,
                )
            }
        }

        Slider(
            value = currentRadius,
            onValueChange = { raw ->
                val snappedStep = ((raw - 50f) / 50f).roundToInt().coerceIn(0, 19)
                if (snappedStep != lastRadiusStep) {
                    lastRadiusStep = snappedStep
                    haptics.sliderFrequentStep()
                }
                onRadiusChanged((50 + snappedStep * 50).toDouble())
            },
            valueRange = 50f..1000f,
            steps = 18,
            colors = SliderDefaults.colors(
                thumbColor = GpserColors.InkBlack,
                activeTrackColor = GpserColors.InkBlack,
                inactiveTrackColor = GpserColors.DividerGray,
                activeTickColor = GpserColors.PureWhite.copy(alpha = 0.7f),
                inactiveTickColor = GpserColors.BorderGray,
            ),
        )

        Button(
            onClick = {
                haptics.primaryConfirm()
                onStart()
            },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
        ) {
            Text(stringResource(R.string.action_start_random_walk))
        }
    }
}

@Composable
private fun TravelModeSpeedSlider(
    selected: TravelMode,
    onSelect: (TravelMode) -> Unit,
) {
    AnimatedContent(
        targetState = selected.isHyper,
        label = "speed_slider_tier_mode",
    ) { isHyper ->
        if (isHyper) {
            HyperSpeedSliderCard(
                selected = selected,
                onSelect = onSelect,
                onExitHyper = { onSelect(TravelMode.TURBO) },
            )
        } else {
            StandardSpeedSlider(
                selected = selected,
                onSelect = onSelect,
                onUnlockHyper = { onSelect(TravelMode.HYPER_200) },
            )
        }
    }
}

@Composable
private fun StandardSpeedSlider(
    selected: TravelMode,
    onSelect: (TravelMode) -> Unit,
    onUnlockHyper: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    val modes = remember { TravelMode.standardModes }
    val selectedIndex = modes.indexOf(selected).coerceAtLeast(0)
    var turboTapCount by remember { mutableIntStateOf(0) }
    var lastTurboTapAtMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(selected) {
        if (selected != TravelMode.TURBO) {
            turboTapCount = 0
        }
    }

    fun registerTurboTap() {
        if (selected != TravelMode.TURBO) return
        val now = System.currentTimeMillis()
        if (now - lastTurboTapAtMs > 2_000L) {
            turboTapCount = 0
        }
        lastTurboTapAtMs = now
        val nextCount = turboTapCount + 1
        if (nextCount >= 10) {
            turboTapCount = 0
            haptics.hyperUnlockExplosion()
            onUnlockHyper()
        } else {
            turboTapCount = nextCount
            haptics.hyperUnlockTap(tapNumber = nextCount, totalTaps = 10)
        }
    }

    val (modeLabelRes, speedKmh, modeIcon) = when (selected) {
        TravelMode.WALK -> Triple(R.string.mode_walk, 6, Icons.AutoMirrored.Rounded.DirectionsWalk)
        TravelMode.BIKE -> Triple(R.string.mode_bike, 20, Icons.AutoMirrored.Rounded.DirectionsBike)
        TravelMode.SCOOTER -> Triple(R.string.mode_scooter, 50, Icons.Rounded.TwoWheeler)
        TravelMode.CAR -> Triple(R.string.mode_car, 80, Icons.Rounded.DirectionsCar)
        else -> Triple(R.string.mode_turbo, 150, Icons.Rounded.Bolt)
    }
    val modeLabel = stringResource(modeLabelRes)
    val modeSpeedText = stringResource(R.string.speed_approx_kmh, speedKmh)
    val chargeRatio = (turboTapCount / 10f).coerceIn(0f, 1f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = modeIcon,
                    contentDescription = null,
                    tint = GpserColors.InkBlack,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer {
                            val scale = 1f + chargeRatio * 0.22f
                            scaleX = scale
                            scaleY = scale
                        },
                )
                Text(
                    text = modeLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = GpserColors.InkBlack,
                )
            }
            Surface(
                shape = CircleShape,
                color = if (turboTapCount > 0) {
                    GpserColors.InkBlack.copy(alpha = 0.08f + chargeRatio * 0.85f)
                } else {
                    GpserColors.SoftSurface
                },
            ) {
                Text(
                    text = modeSpeedText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (turboTapCount >= 6) GpserColors.PureWhite else GpserColors.Graphite,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(selected) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        val downPos = down.position
                        val downTime = System.currentTimeMillis()
                        var maxDrift = 0f
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val drift = (change.position - downPos).getDistance()
                            if (drift > maxDrift) maxDrift = drift
                            if (!change.pressed) {
                                val elapsed = System.currentTimeMillis() - downTime
                                if (selected == TravelMode.TURBO && maxDrift < 30f && elapsed < 450L) {
                                    registerTurboTap()
                                }
                                break
                            }
                        }
                    }
                },
        ) {
            Slider(
                value = selectedIndex.toFloat(),
                onValueChange = { raw ->
                    val nextIdx = raw.roundToInt().coerceIn(0, modes.lastIndex)
                    val nextMode = modes[nextIdx]
                    if (nextMode != selected) {
                        haptics.sliderStep()
                        onSelect(nextMode)
                    }
                },
                valueRange = 0f..4f,
                steps = 3,
                colors = SliderDefaults.colors(
                    thumbColor = GpserColors.InkBlack,
                    activeTrackColor = GpserColors.InkBlack,
                    inactiveTrackColor = GpserColors.DividerGray,
                    activeTickColor = GpserColors.PureWhite.copy(alpha = 0.7f),
                    inactiveTickColor = GpserColors.BorderGray,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("travel_mode_slider"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val labelResIds = listOf(
                R.string.mode_walk,
                R.string.mode_bike,
                R.string.mode_scooter,
                R.string.mode_car,
                R.string.mode_turbo,
            )
            labelResIds.forEachIndexed { idx, labelRes ->
                val isSelected = idx == selectedIndex
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) GpserColors.InkBlack else GpserColors.TertiaryGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            if (modes[idx] != selected) {
                                haptics.sliderStep()
                                onSelect(modes[idx])
                            } else if (modes[idx] == TravelMode.TURBO) {
                                registerTurboTap()
                            } else {
                                haptics.buttonTap()
                            }
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun HyperSpeedSliderCard(
    selected: TravelMode,
    onSelect: (TravelMode) -> Unit,
    onExitHyper: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    val hyperModes = remember { TravelMode.hyperModes }
    val selectedIndex = hyperModes.indexOf(selected).coerceAtLeast(0)
    val intensity = (selectedIndex + 1) / hyperModes.size.toFloat()

    // Kinetic warp streak animation scaled by current hyper tier (200 -> 1000 km/h)
    val warpDurationMs = remember(selectedIndex) {
        when (selectedIndex) {
            0 -> 1300
            1 -> 950
            2 -> 680
            3 -> 460
            else -> 320
        }
    }
    val infiniteTransition = rememberInfiniteTransition(label = "hyper_speed_warp")
    val warpPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = warpDurationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "warp_phase",
    )
    val pulseGlow by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (warpDurationMs * 1.1f).toInt(), easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_glow",
    )
    val microShake by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 55, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "micro_shake",
    )

    val shakeAmplitudePx = if (selectedIndex >= 3) (selectedIndex - 2) * 1.1f else 0f

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = microShake * shakeAmplitudePx
            }
            .testTag("hyper_speed_card"),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF141416),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.14f),
                    Color.White.copy(alpha = 0.35f + intensity * 0.45f * pulseGlow),
                    Color.White.copy(alpha = 0.14f),
                ),
            ),
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Animated high-speed horizontal wind/warp streaks
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(20.dp)),
            ) {
                val streakCount = 6 + selectedIndex * 3
                val w = size.width
                val h = size.height
                for (i in 0 until streakCount) {
                    val laneY = ((i + 0.5f) / streakCount) * h
                    val phaseOffset = (warpPhase + i * 0.27f) % 1f
                    val length = w * (0.14f + intensity * 0.28f) * (0.65f + (i % 3) * 0.22f)
                    val startX = (phaseOffset * (w + length)) - length
                    val endX = startX + length
                    val alpha = (0.06f + intensity * 0.16f) * (0.6f + (i % 2) * 0.4f)
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = alpha),
                                Color.Transparent,
                            ),
                            startX = startX,
                            endX = endX,
                        ),
                        start = Offset(startX, laneY),
                        end = Offset(endX, laneY),
                        strokeWidth = (1.2f + intensity * 1.5f),
                        cap = StrokeCap.Round,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.78f + 0.22f * pulseGlow),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.hyper_mode_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f + intensity * 0.14f),
                        ) {
                            Text(
                                text = "${selected.approxKmh} km/h",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            haptics.toggle(false)
                            onExitHyper()
                        },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.testTag("hyper_mode_exit"),
                    ) {
                        Text(
                            text = stringResource(R.string.hyper_mode_exit),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFD1D1D6),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }

                Slider(
                    value = selectedIndex.toFloat(),
                    onValueChange = { raw ->
                        val nextIdx = raw.roundToInt().coerceIn(0, hyperModes.lastIndex)
                        val nextMode = hyperModes[nextIdx]
                        if (nextMode != selected) {
                            haptics.hyperSliderStep(nextIdx)
                            onSelect(nextMode)
                        }
                    },
                    valueRange = 0f..4f,
                    steps = 3,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                        activeTickColor = Color(0xFF141416),
                        inactiveTickColor = Color.White.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hyper_mode_slider"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    hyperModes.forEachIndexed { idx, mode ->
                        val isSelected = idx == selectedIndex
                        Text(
                            text = "${mode.approxKmh}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) Color.White else Color(0xFF8E8E93),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (mode != selected) {
                                        haptics.hyperSliderStep(idx)
                                        onSelect(mode)
                                    } else {
                                        haptics.hyperSliderStep(idx)
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlMenuSheetContent(
    uiState: GpserUiState,
    selectedLanguage: AppLanguage,
    onToggleJoystick: () -> Unit,
    onToggleStepSync: (Boolean) -> Unit,
    onRefreshStepSync: () -> Unit,
    onDisableSimulation: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    val currentLanguageLabel = if (selectedLanguage == AppLanguage.SYSTEM) {
        stringResource(R.string.lang_follow_system)
    } else {
        selectedLanguage.nativeLabel
    }
    val localizedStatusText = localizedStatusSummary(uiState)
    val stepSync = uiState.stepSyncStatus

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
        Text(
            text = localizedStatusText,
            style = MaterialTheme.typography.bodySmall,
            color = GpserColors.SecondaryGray,
        )
        Spacer(modifier = Modifier.height(4.dp))

        MenuRowItem(
            icon = Icons.Rounded.Gamepad,
            title = stringResource(
                if (uiState.joystickEnabled) R.string.menu_joystick_disable else R.string.menu_joystick_enable,
            ),
            subtitle = stringResource(R.string.menu_joystick_subtitle),
            onClick = {
                haptics.toggle(!uiState.joystickEnabled)
                onToggleJoystick()
            },
        )

        StepSyncMenuRow(
            status = stepSync,
            onToggle = { enabled ->
                haptics.toggle(enabled)
                onToggleStepSync(enabled)
            },
            onRefresh = {
                haptics.buttonTap()
                onRefreshStepSync()
            },
        )

        if (uiState.isSimulationActive) {
            MenuRowItem(
                icon = Icons.Rounded.PowerSettingsNew,
                title = stringResource(R.string.menu_disable_sim_title),
                subtitle = stringResource(R.string.menu_disable_sim_subtitle),
                tint = GpserColors.StatusError,
                onClick = {
                    haptics.primaryConfirm()
                    onDisableSimulation()
                },
            )
        }

        HorizontalDivider(color = GpserColors.DividerGray)

        MenuRowItem(
            icon = Icons.Rounded.Language,
            title = stringResource(R.string.menu_language_title),
            subtitle = stringResource(R.string.menu_language_subtitle, currentLanguageLabel),
            onClick = {
                haptics.buttonTap()
                onOpenLanguage()
            },
            testTag = "nav_language",
        )

        MenuRowItem(
            icon = Icons.Rounded.Settings,
            title = stringResource(R.string.menu_settings_title),
            subtitle = stringResource(R.string.menu_settings_subtitle),
            onClick = {
                haptics.buttonTap()
                onOpenSettings()
            },
            testTag = "nav_onboarding",
        )

        MenuRowItem(
            icon = Icons.Rounded.Tune,
            title = stringResource(R.string.menu_diagnostics_title),
            subtitle = stringResource(R.string.menu_diagnostics_subtitle),
            onClick = {
                haptics.buttonTap()
                onOpenDiagnostics()
            },
            testTag = "nav_diagnostic",
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun LanguageSelectorSheetContent(
    selectedLanguage: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
) {
    val haptics = rememberGpserHaptics()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.sheet_language_title),
            style = MaterialTheme.typography.titleLarge,
        )
        LazyColumn(
            modifier = Modifier.heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(AppLanguage.entries, key = { it.name }) { language ->
                val isSelected = language == selectedLanguage
                val label = if (language == AppLanguage.SYSTEM) {
                    stringResource(R.string.lang_follow_system)
                } else {
                    language.nativeLabel
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) GpserColors.InkBlack else GpserColors.SoftSurface)
                        .clickable {
                            if (language != selectedLanguage) {
                                haptics.primaryConfirm()
                                onSelect(language)
                            } else {
                                haptics.buttonTap()
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isSelected) GpserColors.PureWhite else GpserColors.InkBlack,
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = GpserColors.PureWhite,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun localizedStatusSummary(uiState: GpserUiState): String {
    return when (uiState.appState) {
        MockState.Idle -> stringResource(R.string.status_idle)
        MockState.Paused -> stringResource(R.string.status_paused)
        is MockState.Error -> stringResource(R.string.status_error)
        MockState.Running -> when (uiState.movementMode) {
            MovementMode.FIXED -> stringResource(R.string.status_simulating_at, uiState.currentPosition.name)
            MovementMode.RANDOM_WALK -> stringResource(R.string.status_random_walk)
            MovementMode.POINT_TO_POINT_NAV,
            MovementMode.CUSTOM_ROUTE -> stringResource(R.string.status_route_moving)
        }
    }
}

@Composable
private fun StepCountBadge(status: StepSyncStatus) {
    val label = when {
        status.todayTotalSteps != null && status.sessionWrittenSteps > 0L -> {
            stringResource(
                R.string.step_badge_today_with_session,
                status.todayTotalSteps,
                status.sessionWrittenSteps,
            )
        }
        status.todayTotalSteps != null -> {
            stringResource(R.string.step_badge_today, status.todayTotalSteps)
        }
        else -> {
            stringResource(R.string.step_badge_session_only, status.sessionWrittenSteps)
        }
    }
    Surface(
        shape = CircleShape,
        color = GpserColors.SoftSurface,
        border = BorderStroke(0.5.dp, GpserColors.DividerGray),
        modifier = Modifier.testTag("step_count_badge"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.DirectionsWalk,
                contentDescription = null,
                tint = GpserColors.InkBlack,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = GpserColors.InkBlack,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StepSyncMenuRow(
    status: StepSyncStatus,
    onToggle: (Boolean) -> Unit,
    onRefresh: () -> Unit,
) {
    val subtitle = when {
        status.availability == HealthConnectAvailability.NOT_SUPPORTED -> {
            stringResource(R.string.menu_step_sync_subtitle_unsupported)
        }
        status.availability == HealthConnectAvailability.UPDATE_REQUIRED -> {
            stringResource(R.string.menu_step_sync_subtitle_install)
        }
        status.enabled && !status.permissionsGranted -> {
            stringResource(R.string.menu_step_sync_subtitle_need_permission)
        }
        status.isReadyToSync && status.todayTotalSteps != null -> {
            stringResource(
                R.string.menu_step_sync_subtitle_active,
                status.todayTotalSteps,
                status.sessionWrittenSteps,
            )
        }
        status.isReadyToSync -> {
            stringResource(
                R.string.menu_step_sync_subtitle_active_unknown_today,
                status.sessionWrittenSteps,
            )
        }
        status.permissionsGranted && status.todayTotalSteps != null -> {
            stringResource(R.string.menu_step_sync_subtitle_idle) +
                " · " + stringResource(R.string.step_badge_today, status.todayTotalSteps)
        }
        else -> {
            stringResource(R.string.menu_step_sync_subtitle_idle)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                if (status.isReadyToSync) {
                    onRefresh()
                } else {
                    onToggle(!status.enabled)
                }
            }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (status.isReadyToSync) GpserColors.InkBlack else GpserColors.SoftSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.DirectionsWalk,
                contentDescription = null,
                tint = if (status.isReadyToSync) GpserColors.PureWhite else GpserColors.InkBlack,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.menu_step_sync_title),
                style = MaterialTheme.typography.titleSmall,
                color = GpserColors.InkBlack,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (status.lastError != null && status.enabled) {
                    GpserColors.StatusError
                } else {
                    GpserColors.SecondaryGray
                },
            )
        }
        Switch(
            checked = status.enabled && status.permissionsGranted,
            onCheckedChange = onToggle,
            modifier = Modifier.testTag("toggle_step_sync"),
        )
    }
}

@Composable
private fun MenuRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color = GpserColors.InkBlack,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .let { if (testTag != null) it.testTag(testTag) else it }
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(GpserColors.SoftSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = tint)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = GpserColors.SecondaryGray)
        }
    }
}

@Composable
private fun FavoritesSheetContent(
    favorites: List<FavoriteLocation>,
    onSelect: (FavoriteLocation) -> Unit,
    onDelete: (FavoriteLocation) -> Unit,
    onSaveCurrent: () -> Unit,
) {
    val haptics = rememberGpserHaptics()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.sheet_favorites_title), style = MaterialTheme.typography.titleLarge)
            FilledTonalButton(
                onClick = {
                    haptics.buttonTap()
                    onSaveCurrent()
                },
                shape = CircleShape,
            ) {
                Text(stringResource(R.string.action_save_current_location))
            }
        }
        if (favorites.isEmpty()) {
            Text(
                text = stringResource(R.string.favorites_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = GpserColors.SecondaryGray,
                modifier = Modifier.padding(vertical = 20.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(favorites, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(GpserColors.SoftSurface)
                            .clickable {
                                haptics.buttonTap()
                                onSelect(item)
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = GpserColors.InkBlack,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${formatCoord(item.lat)}, ${formatCoord(item.lng)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = GpserColors.SecondaryGray,
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.buttonTap()
                                onDelete(item)
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_favorite),
                                tint = GpserColors.SecondaryGray,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun SavedRoutesSheetContent(
    routes: List<SavedRouteSummary>,
    onApply: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val haptics = rememberGpserHaptics()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.sheet_saved_routes_title), style = MaterialTheme.typography.titleLarge)
        LazyColumn(
            modifier = Modifier.heightIn(max = 340.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(routes, key = { it.id }) { route ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(GpserColors.SoftSurface)
                        .clickable {
                            haptics.buttonTap()
                            onApply(route.id)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(route.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = stringResource(
                                R.string.route_distance_eta,
                                formatReadableDistance(route.distanceMeters),
                                formatReadableMinutes(route.durationSeconds),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = GpserColors.SecondaryGray,
                        )
                    }
                    IconButton(
                        onClick = {
                            haptics.buttonTap()
                            onDelete(route.id)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_route),
                            tint = GpserColors.SecondaryGray,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

private fun statusDotColor(state: MockState): Color {
    return when (state) {
        MockState.Running -> GpserColors.StatusActive
        MockState.Paused -> GpserColors.StatusPaused
        is MockState.Error -> GpserColors.StatusError
        MockState.Idle -> GpserColors.StatusIdle
    }
}

private fun formatCoord(value: Double): String = "%.5f".format(value)

@Composable
private fun formatReadableDistance(meters: Double): String {
    return if (meters >= 1_000.0) {
        stringResource(R.string.distance_km, meters / 1_000.0)
    } else {
        stringResource(R.string.distance_m, meters.toInt())
    }
}

@Composable
private fun formatReadableMinutes(seconds: Double): String {
    if (seconds < 60.0) {
        return stringResource(R.string.duration_sec, seconds.toInt().coerceAtLeast(1))
    }
    val mins = (seconds / 60.0).coerceAtLeast(1.0)
    return if (mins >= 60.0) {
        val h = (mins / 60.0).toInt()
        val m = (mins % 60.0).toInt()
        stringResource(R.string.duration_hour_min, h, m)
    } else {
        stringResource(R.string.duration_min, mins.toInt())
    }
}
