package com.gpser

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gpser.data.FallbackPlaceSearchRemote
import com.gpser.data.FavoriteLocationRepository
import com.gpser.data.MapPreferencesStore
import com.gpser.data.NominatimPlaceSearchRepository
import com.gpser.data.NominatimRemoteClient
import com.gpser.data.PhotonPlaceSearchRemoteClient
import com.gpser.data.RouteRepository
import com.gpser.data.local.LocationDatabase
import com.gpser.domain.MockControllerStore
import com.gpser.domain.routing.OsrmRoutePlanner
import com.gpser.health.HealthConnectAvailability
import com.gpser.health.HealthConnectStepGateway
import com.gpser.model.DiagnosticSnapshot
import com.gpser.model.MovementMode
import com.gpser.model.TargetLocation
import com.gpser.service.FloatingJoystickService
import com.gpser.service.MockLocationService
import com.gpser.ui.DiagnosticScreen
import com.gpser.ui.GpserMapScreen
import com.gpser.ui.GpserViewModel
import com.gpser.ui.GpserViewModelFactory
import com.gpser.ui.OnboardingScreen
import com.gpser.ui.haptics.rememberGpserHaptics
import com.gpser.ui.theme.GPSerTheme
import com.gpser.ui.theme.GpserColors
import com.gpser.util.AppLanguage
import com.gpser.util.AppLocaleManager
import com.gpser.util.LocationDiagnosticsReader
import com.gpser.util.MockEnvironmentChecker
import com.gpser.util.SharedLocationParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val controller = MockControllerStore.instance
    private val sharedLocationRequest = MutableStateFlow<SharedLocationRequest?>(null)
    private val windowFocusTick = MutableStateFlow(0L)
    private var sharedLocationRequestId = 0L

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            windowFocusTick.value += 1L
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        acceptSharedLocationIntent(intent)

        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val initialOnboardingDone = prefs.getBoolean(KEY_ONBOARDING_DONE, false)

        setContent {
            val pendingSharedLocation by sharedLocationRequest.collectAsState()
            val focusTick by windowFocusTick.collectAsState()
            val lifecycleOwner = LocalLifecycleOwner.current
            val haptics = rememberGpserHaptics()

            val mapPreferencesStore = remember { MapPreferencesStore(this@MainActivity) }
            val healthGateway = remember { HealthConnectStepGateway(this@MainActivity) }
            val favoriteRepository = remember {
                FavoriteLocationRepository(LocationDatabase.get(this@MainActivity).locationDao())
            }
            val routeRepository = remember {
                RouteRepository(LocationDatabase.get(this@MainActivity).locationDao())
            }
            val routePlanner = remember { OsrmRoutePlanner(allowDirectFallback = true) }
            val placeSearchRepository = remember {
                NominatimPlaceSearchRepository(
                    remote = FallbackPlaceSearchRemote(
                        remotes = listOf(
                            NominatimRemoteClient(),
                            PhotonPlaceSearchRemoteClient(),
                        ),
                    ),
                )
            }

            val gpserViewModel: GpserViewModel = viewModel(
                factory = GpserViewModelFactory(
                    mapPreferencesStore = mapPreferencesStore,
                    favoriteRepository = favoriteRepository,
                    routeRepository = routeRepository,
                    placeSearchRepository = placeSearchRepository,
                    routePlanner = routePlanner,
                    controller = controller,
                    appContext = applicationContext,
                ),
            )
            val uiState by gpserViewModel.uiState.collectAsState()
            val selectedLanguage = remember { AppLocaleManager.getSelectedLanguage(this@MainActivity) }

            var hasCompletedOnboarding by rememberSaveable { mutableStateOf(initialOnboardingDone) }
            var showOnboarding by rememberSaveable { mutableStateOf(!initialOnboardingDone) }
            var activeScreen by rememberSaveable { mutableStateOf(AppScreen.MAP) }
            var showExitConfirmDialog by remember { mutableStateOf(false) }

            var isMockAppSelected by remember { mutableStateOf(false) }
            var isSystemLocationEnabled by remember { mutableStateOf(false) }
            var missingLocationPermissions by remember { mutableStateOf(emptyList<String>()) }
            var areNotificationsEnabled by remember { mutableStateOf(false) }
            var isIgnoringBatteryOptimizations by remember { mutableStateOf(false) }
            var canDrawOverlays by remember { mutableStateOf(false) }
            var pendingEnableStepSync by remember { mutableStateOf(false) }
            var diagnosticsSnapshot by remember { mutableStateOf<DiagnosticSnapshot?>(null) }

            fun refreshEnvironmentStatus() {
                isMockAppSelected = MockEnvironmentChecker.isMockLocationAppSelected(this@MainActivity)
                isSystemLocationEnabled = MockEnvironmentChecker.isSystemLocationEnabled(this@MainActivity)
                missingLocationPermissions = MockEnvironmentChecker.missingLocationPermissions(this@MainActivity)
                areNotificationsEnabled = MockEnvironmentChecker.areNotificationsEnabled(this@MainActivity)
                isIgnoringBatteryOptimizations = MockEnvironmentChecker.isIgnoringBatteryOptimizations(this@MainActivity)
                canDrawOverlays = MockEnvironmentChecker.canDrawOverlays(this@MainActivity)
                gpserViewModel.refreshStepSyncStatus(healthGateway, readTodaySteps = true)
            }

            fun readDiagnosticsOnDemand() {
                diagnosticsSnapshot = LocationDiagnosticsReader.read(
                    context = this@MainActivity,
                    state = controller.state.value,
                    lastInjection = controller.lastInjection.value,
                    movementMode = controller.movementMode.value,
                    movementState = controller.movementState.value,
                    movementCurrentSpeedMps = controller.movementCurrentSpeedMps.value,
                    movementDistanceFromCenterMeters = controller.movementDistanceFromCenterMeters.value,
                    movementTrace = controller.movementTrace.value,
                    plannedRoute = controller.plannedRoute.value,
                    travelMode = controller.travelMode.value,
                    routeProgress = controller.routeProgress.value,
                    mapPreferencesStore = mapPreferencesStore,
                    injectorStatus = controller.injectorStatus.value,
                    injectorWarning = controller.injectorWarning.value,
                    restorationState = controller.restorationState.value,
                )
            }

            fun verifyPrerequisitesOrPrompt(): Boolean {
                refreshEnvironmentStatus()
                if (missingLocationPermissions.isNotEmpty()) {
                    controller.onError(getString(R.string.err_missing_permissions))
                    showOnboarding = true
                    Toast.makeText(this@MainActivity, getString(R.string.toast_grant_location_permission), Toast.LENGTH_SHORT).show()
                    return false
                }
                if (!isSystemLocationEnabled) {
                    controller.onError(getString(R.string.err_enable_system_location))
                    showOnboarding = true
                    Toast.makeText(this@MainActivity, getString(R.string.toast_enable_system_location), Toast.LENGTH_SHORT).show()
                    return false
                }
                if (!isMockAppSelected) {
                    controller.onError(getString(R.string.err_select_mock_app))
                    showOnboarding = true
                    Toast.makeText(this@MainActivity, getString(R.string.toast_select_mock_app), Toast.LENGTH_SHORT).show()
                    return false
                }
                return true
            }

            fun launchServiceWithMode(mode: MovementMode, toastText: String) {
                if (!verifyPrerequisitesOrPrompt()) return
                controller.onMovementModeChanged(mode)
                lifecycleScope.launch {
                    mapPreferencesStore.setMovementMode(mode)
                    ContextCompat.startForegroundService(
                        this@MainActivity,
                        MockLocationService.startIntent(this@MainActivity),
                    )
                    Toast.makeText(this@MainActivity, toastText, Toast.LENGTH_SHORT).show()
                }
            }

            fun startFixedOrTeleport(target: TargetLocation, isTeleport: Boolean) {
                if (!verifyPrerequisitesOrPrompt()) return
                gpserViewModel.commitDirectJumpTarget(target)
                lifecycleScope.launch {
                    mapPreferencesStore.saveTarget(target)
                    mapPreferencesStore.setMovementMode(MovementMode.FIXED)
                    val intent = if (isTeleport && uiState.isSimulationActive) {
                        MockLocationService.teleportIntent(this@MainActivity)
                    } else {
                        MockLocationService.startIntent(this@MainActivity)
                    }
                    ContextCompat.startForegroundService(this@MainActivity, intent)
                    Toast.makeText(
                        this@MainActivity,
                        if (isTeleport) {
                            getString(R.string.toast_jumped_to, target.name)
                        } else {
                            getString(R.string.toast_fixed_at, target.name)
                        },
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }

            fun toggleFloatingJoystick() {
                if (uiState.joystickEnabled) {
                    startService(FloatingJoystickService.stopIntent(this@MainActivity))
                    return
                }
                if (!MockEnvironmentChecker.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.toast_enable_overlay_permission),
                        Toast.LENGTH_SHORT,
                    ).show()
                    openOverlayPermissionSettings()
                    return
                }
                startService(FloatingJoystickService.startIntent(this@MainActivity))
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions(),
            ) {
                refreshEnvironmentStatus()
            }

            val healthPermissionLauncher = rememberLauncherForActivityResult(
                contract = HealthConnectStepGateway.createPermissionRequestContract(),
            ) { granted ->
                val hasAll = granted.containsAll(HealthConnectStepGateway.REQUIRED_PERMISSIONS)
                if (hasAll) {
                    if (pendingEnableStepSync) {
                        gpserViewModel.setStepSyncEnabled(true)
                        Toast.makeText(
                            this@MainActivity,
                            getString(R.string.toast_step_sync_enabled),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                } else {
                    if (pendingEnableStepSync) {
                        gpserViewModel.setStepSyncEnabled(false)
                    }
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.toast_health_permission_required),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                pendingEnableStepSync = false
                gpserViewModel.refreshStepSyncStatus(healthGateway, readTodaySteps = true)
            }

            fun requestHealthConnectAccess(enableAfterGrant: Boolean) {
                when (healthGateway.checkAvailability()) {
                    HealthConnectAvailability.NOT_SUPPORTED -> {
                        Toast.makeText(
                            this@MainActivity,
                            getString(R.string.toast_health_unavailable),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }

                    HealthConnectAvailability.UPDATE_REQUIRED -> {
                        Toast.makeText(
                            this@MainActivity,
                            getString(R.string.toast_health_install_required),
                            Toast.LENGTH_SHORT,
                        ).show()
                        openHealthConnectInstall()
                    }

                    HealthConnectAvailability.AVAILABLE -> {
                        lifecycleScope.launch {
                            if (healthGateway.hasPermissions()) {
                                if (enableAfterGrant) {
                                    gpserViewModel.setStepSyncEnabled(true)
                                    Toast.makeText(
                                        this@MainActivity,
                                        getString(R.string.toast_step_sync_enabled),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                gpserViewModel.refreshStepSyncStatus(healthGateway, readTodaySteps = true)
                            } else {
                                pendingEnableStepSync = enableAfterGrant
                                runCatching {
                                    healthPermissionLauncher.launch(HealthConnectStepGateway.REQUIRED_PERMISSIONS)
                                }.onFailure {
                                    pendingEnableStepSync = false
                                    openHealthConnectSettings()
                                }
                            }
                        }
                    }
                }
            }

            fun handleToggleStepSync(enabled: Boolean) {
                if (enabled) {
                    requestHealthConnectAccess(enableAfterGrant = true)
                } else {
                    gpserViewModel.setStepSyncEnabled(false)
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.toast_step_sync_disabled),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }

            LaunchedEffect(uiState.stepSyncStatus.lastSyncAtMillis) {
                if (uiState.stepSyncStatus.lastSyncAtMillis != null &&
                    lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                ) {
                    gpserViewModel.refreshStepSyncStatus(healthGateway, readTodaySteps = true)
                }
            }

            LaunchedEffect(pendingSharedLocation?.id) {
                val req = pendingSharedLocation ?: return@LaunchedEffect
                gpserViewModel.applySharedTarget(req.target)
                activeScreen = AppScreen.MAP
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.toast_imported_location, req.target.name),
                    Toast.LENGTH_SHORT,
                ).show()
                sharedLocationRequest.value = null
            }

            LaunchedEffect(showOnboarding, focusTick) {
                refreshEnvironmentStatus()
            }

            // Automatically re-check permissions & system status when returning from System Settings
            DisposableEffect(lifecycleOwner, activeScreen, showOnboarding) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        refreshEnvironmentStatus()
                        if (activeScreen == AppScreen.DIAGNOSTIC) {
                            readDiagnosticsOnDemand()
                        }
                        lifecycleScope.launch {
                            delay(300L)
                            refreshEnvironmentStatus()
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            // Back button navigation: navigate back to previous screen instead of exiting directly,
            // and ask for confirmation when pressing back on the home screen.
            BackHandler(enabled = !showExitConfirmDialog) {
                haptics.buttonTap()
                when {
                    showOnboarding && hasCompletedOnboarding -> {
                        showOnboarding = false
                    }
                    activeScreen == AppScreen.DIAGNOSTIC -> {
                        activeScreen = AppScreen.MAP
                    }
                    else -> {
                        showExitConfirmDialog = true
                    }
                }
            }

            GPSerTheme {
                if (showOnboarding) {
                    OnboardingScreen(
                        isMockAppSelected = isMockAppSelected,
                        isSystemLocationEnabled = isSystemLocationEnabled,
                        missingLocationPermissions = missingLocationPermissions,
                        areNotificationsEnabled = areNotificationsEnabled,
                        isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                        canDrawOverlays = canDrawOverlays,
                        healthConnectAvailability = uiState.stepSyncStatus.availability,
                        isHealthConnectGranted = uiState.stepSyncStatus.permissionsGranted,
                        onOpenDeveloperOptions = { openDeveloperOptions() },
                        onOpenLocationSettings = { openLocationSettings() },
                        onOpenAppSettings = { openAppDetailSettings() },
                        onOpenNotificationSettings = { openNotificationSettings() },
                        onOpenBatterySettings = { openBatteryOptimizationSettings() },
                        onOpenOverlaySettings = { openOverlayPermissionSettings() },
                        onOpenHealthConnectPermissions = { requestHealthConnectAccess(enableAfterGrant = false) },
                        onRefreshStatus = { refreshEnvironmentStatus() },
                        onContinue = {
                            refreshEnvironmentStatus()
                            if (missingLocationPermissions.isNotEmpty()) {
                                permissionLauncher.launch(missingLocationPermissions.toTypedArray())
                            } else if (isSystemLocationEnabled && isMockAppSelected) {
                                hasCompletedOnboarding = true
                                showOnboarding = false
                                prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
                            }
                        },
                    )
                } else {
                    when (activeScreen) {
                        AppScreen.MAP -> {
                            GpserMapScreen(
                                uiState = uiState,
                                selectedLanguage = selectedLanguage,
                                onSelectLanguage = { language ->
                                    AppLocaleManager.setSelectedLanguage(this@MainActivity, language)
                                    if (uiState.joystickEnabled) {
                                        startService(FloatingJoystickService.refreshLocaleIntent(this@MainActivity))
                                    }
                                    recreate()
                                },
                                onSearchQueryChanged = { gpserViewModel.onSearchQueryChanged(it) },
                                onSearchExpandedChanged = { gpserViewModel.onSearchExpandedChanged(it) },
                                onSuggestionSelected = { gpserViewModel.onSuggestionSelected(it) },
                                onSearchHistorySelected = { gpserViewModel.onSearchHistorySelected(it) },
                                onDeleteSearchHistory = { gpserViewModel.deleteSearchHistory(it) },
                                onClearSearchHistory = { gpserViewModel.clearSearchHistory() },
                                onMapTapped = { lat, lng -> gpserViewModel.onMapTapped(lat, lng) },
                                onClearDestination = { gpserViewModel.clearSelectedDestination() },
                                onSelectToolMode = { gpserViewModel.selectToolMode(it) },
                                onSetTravelMode = { gpserViewModel.setTravelMode(it) },
                                onSetSnapToRoad = { gpserViewModel.setSnapToRoad(it) },
                                onUndoCustomPoint = { gpserViewModel.undoCustomRoutePoint() },
                                onClearCustomPoints = { gpserViewModel.clearCustomRoutePoints() },
                                onUpdateRandomWalkRadius = { gpserViewModel.updateRandomWalkRadius(it) },
                                onStartNavigation = {
                                    gpserViewModel.prepareNavigationStart(
                                        onReady = {
                                            launchServiceWithMode(
                                                MovementMode.POINT_TO_POINT_NAV,
                                                getString(R.string.toast_nav_started),
                                            )
                                        },
                                        onError = { msg -> Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show() },
                                    )
                                },
                                onStartCustomRoute = {
                                    gpserViewModel.prepareCustomRouteStart(
                                        onReady = {
                                            launchServiceWithMode(
                                                MovementMode.CUSTOM_ROUTE,
                                                getString(R.string.toast_custom_route_started),
                                            )
                                        },
                                        onError = { msg -> Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show() },
                                    )
                                },
                                onStartRandomWalk = {
                                    gpserViewModel.prepareRandomWalkStart()
                                    launchServiceWithMode(
                                        MovementMode.RANDOM_WALK,
                                        getString(R.string.toast_random_walk_started),
                                    )
                                },
                                onStartInitialFixed = { target ->
                                    startFixedOrTeleport(target, isTeleport = false)
                                },
                                onRequestDirectJump = { target ->
                                    if (uiState.isSimulationActive) {
                                        gpserViewModel.requestDirectJump(target)
                                    } else {
                                        startFixedOrTeleport(target, isTeleport = false)
                                    }
                                },
                                onConfirmDirectJump = {
                                    val target = gpserViewModel.confirmDirectJump()
                                    if (target != null) {
                                        startFixedOrTeleport(target, isTeleport = true)
                                    }
                                },
                                onDismissDirectJump = { gpserViewModel.dismissDirectJumpDialog() },
                                onPauseMovement = {
                                    startService(MockLocationService.pauseIntent(this@MainActivity))
                                },
                                onResumeMovement = {
                                    ContextCompat.startForegroundService(
                                        this@MainActivity,
                                        MockLocationService.startIntent(this@MainActivity),
                                    )
                                },
                                onStopMovementAndFix = {
                                    startService(MockLocationService.stopMovementAndFixIntent(this@MainActivity))
                                    gpserViewModel.onMovementStoppedAndAnchored()
                                    Toast.makeText(
                                        this@MainActivity,
                                        getString(R.string.toast_stopped_and_fixed),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                                onDisableSimulation = {
                                    startService(FloatingJoystickService.stopIntent(this@MainActivity))
                                    startService(MockLocationService.stopIntent(this@MainActivity))
                                    Toast.makeText(
                                        this@MainActivity,
                                        getString(R.string.toast_disabling_simulation),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                                onToggleJoystick = { toggleFloatingJoystick() },
                                onToggleStepSync = { enabled -> handleToggleStepSync(enabled) },
                                onRefreshStepSync = {
                                    gpserViewModel.refreshStepSyncStatus(healthGateway, readTodaySteps = true)
                                },
                                onCenterOnCurrent = { gpserViewModel.centerOnCurrentPosition() },
                                onZoomIn = { gpserViewModel.zoomIn() },
                                onZoomOut = { gpserViewModel.zoomOut() },
                                onCameraMovedByUser = { lat, lng, zoom ->
                                    gpserViewModel.onCameraMovedByUser(lat, lng, zoom)
                                },
                                onAddFavorite = { name, target -> gpserViewModel.addFavorite(name, target) },
                                onSelectFavorite = { gpserViewModel.selectFavorite(it) },
                                onDeleteFavorite = { gpserViewModel.deleteFavorite(it) },
                                onApplySavedRoute = { gpserViewModel.applySavedRoute(it) },
                                onDeleteSavedRoute = { gpserViewModel.deleteSavedRoute(it) },
                                onOpenSettings = {
                                    refreshEnvironmentStatus()
                                    showOnboarding = true
                                },
                                onOpenDiagnostics = {
                                    readDiagnosticsOnDemand()
                                    activeScreen = AppScreen.DIAGNOSTIC
                                },
                            )
                        }

                        AppScreen.DIAGNOSTIC -> {
                            val snap = diagnosticsSnapshot ?: run {
                                readDiagnosticsOnDemand()
                                diagnosticsSnapshot!!
                            }
                            DiagnosticScreen(
                                snapshot = snap,
                                onRefresh = { readDiagnosticsOnDemand() },
                                onRestabilize = {
                                    startService(MockLocationService.restabilizeFixedIntent(this@MainActivity))
                                    Toast.makeText(
                                        this@MainActivity,
                                        getString(R.string.toast_restabilizing),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                                onBack = { activeScreen = AppScreen.MAP },
                            )
                        }
                    }
                }

                if (showExitConfirmDialog) {
                    AlertDialog(
                        onDismissRequest = { showExitConfirmDialog = false },
                        containerColor = GpserColors.PureWhite,
                        title = {
                            Text(
                                text = stringResource(R.string.dialog_exit_title),
                                style = MaterialTheme.typography.titleLarge,
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(
                                    if (uiState.isSimulationActive) {
                                        R.string.dialog_exit_body_active
                                    } else {
                                        R.string.dialog_exit_body_idle
                                    },
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = GpserColors.SecondaryGray,
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    haptics.primaryConfirm()
                                    showExitConfirmDialog = false
                                    finish()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GpserColors.InkBlack,
                                    contentColor = GpserColors.PureWhite,
                                ),
                                shape = CircleShape,
                            ) {
                                Text(stringResource(R.string.action_exit_app))
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    haptics.buttonTap()
                                    showExitConfirmDialog = false
                                },
                            ) {
                                Text(
                                    text = stringResource(R.string.action_cancel),
                                    color = GpserColors.SecondaryGray,
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptSharedLocationIntent(intent)
    }

    private fun acceptSharedLocationIntent(intent: Intent?) {
        val sharedText = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString.takeIf {
                intent.data?.scheme.equals("geo", ignoreCase = true)
            }
            Intent.ACTION_SEND -> {
                if (intent.type != "text/plain") return
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            }
            else -> return
        }
        val target = sharedText?.let(SharedLocationParser::parse)
        if (target == null) {
            Toast.makeText(this, getString(R.string.toast_invalid_shared_location), Toast.LENGTH_SHORT).show()
            return
        }
        sharedLocationRequestId += 1L
        sharedLocationRequest.value = SharedLocationRequest(sharedLocationRequestId, target)
    }

    private fun openDeveloperOptions() {
        runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
            .onFailure { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun openLocationSettings() {
        startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    }

    private fun openAppDetailSettings() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            },
        )
    }

    private fun openNotificationSettings() {
        startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            },
        )
    }

    private fun openBatteryOptimizationSettings() {
        val req = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        runCatching { startActivity(req) }
            .onFailure { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }

    private fun openOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        runCatching { startActivity(intent) }
            .onFailure { openAppDetailSettings() }
    }

    private fun openHealthConnectInstall() {
        runCatching { startActivity(HealthConnectStepGateway.createInstallIntent()) }
            .onFailure {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=${HealthConnectStepGateway.HEALTH_CONNECT_PACKAGE}"),
                )
                runCatching { startActivity(webIntent) }
            }
    }

    private fun openHealthConnectSettings() {
        runCatching { startActivity(HealthConnectStepGateway.createSettingsIntent()) }
            .onFailure { openAppDetailSettings() }
    }

    companion object {
        private const val PREFS_NAME = "app_prefs"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
    }
}

private data class SharedLocationRequest(
    val id: Long,
    val target: TargetLocation,
)

private enum class AppScreen {
    MAP,
    DIAGNOSTIC,
}
