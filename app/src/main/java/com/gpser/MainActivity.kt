package com.gpser

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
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
import com.gpser.ui.theme.GPSerTheme
import com.gpser.util.LocationDiagnosticsReader
import com.gpser.util.MockEnvironmentChecker
import com.gpser.util.SharedLocationParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val controller = MockControllerStore.instance
    private val sharedLocationRequest = MutableStateFlow<SharedLocationRequest?>(null)
    private var sharedLocationRequestId = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        acceptSharedLocationIntent(intent)

        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val hasCompletedOnboarding = prefs.getBoolean(KEY_ONBOARDING_DONE, false)

        setContent {
            val pendingSharedLocation by sharedLocationRequest.collectAsState()

            val mapPreferencesStore = remember { MapPreferencesStore(this@MainActivity) }
            val favoriteRepository = remember {
                FavoriteLocationRepository(LocationDatabase.get(this@MainActivity).locationDao())
            }
            val routeRepository = remember {
                RouteRepository(LocationDatabase.get(this@MainActivity).locationDao())
            }
            val routePlanner = remember { OsrmRoutePlanner() }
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
                ),
            )
            val uiState by gpserViewModel.uiState.collectAsState()

            var showOnboarding by rememberSaveable { mutableStateOf(!hasCompletedOnboarding) }
            var activeScreen by rememberSaveable { mutableStateOf(AppScreen.MAP) }

            var isMockAppSelected by remember { mutableStateOf(false) }
            var isSystemLocationEnabled by remember { mutableStateOf(false) }
            var missingLocationPermissions by remember { mutableStateOf(emptyList<String>()) }
            var areNotificationsEnabled by remember { mutableStateOf(false) }
            var isIgnoringBatteryOptimizations by remember { mutableStateOf(false) }
            var canDrawOverlays by remember { mutableStateOf(false) }
            var diagnosticsSnapshot by remember { mutableStateOf<DiagnosticSnapshot?>(null) }

            fun refreshEnvironmentStatus() {
                isMockAppSelected = MockEnvironmentChecker.isMockLocationAppSelected(this@MainActivity)
                isSystemLocationEnabled = MockEnvironmentChecker.isSystemLocationEnabled(this@MainActivity)
                missingLocationPermissions = MockEnvironmentChecker.missingLocationPermissions(this@MainActivity)
                areNotificationsEnabled = MockEnvironmentChecker.areNotificationsEnabled(this@MainActivity)
                isIgnoringBatteryOptimizations = MockEnvironmentChecker.isIgnoringBatteryOptimizations(this@MainActivity)
                canDrawOverlays = MockEnvironmentChecker.canDrawOverlays(this@MainActivity)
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
                    controller.onError("缺少權限，請完成授權")
                    showOnboarding = true
                    Toast.makeText(this@MainActivity, "請先授予定位權限", Toast.LENGTH_SHORT).show()
                    return false
                }
                if (!isSystemLocationEnabled) {
                    controller.onError("請先開啟系統定位服務")
                    showOnboarding = true
                    Toast.makeText(this@MainActivity, "請先開啟系統定位", Toast.LENGTH_SHORT).show()
                    return false
                }
                if (!isMockAppSelected) {
                    controller.onError("請在開發人員選項中指定 GPSer 為模擬位置 App")
                    showOnboarding = true
                    Toast.makeText(this@MainActivity, "請先指定模擬位置 App", Toast.LENGTH_SHORT).show()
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
                        if (isTeleport) "已跳躍至 ${target.name}" else "已固定於 ${target.name}",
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
                        "請先開啟「顯示在其他應用程式上層」權限",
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

            LaunchedEffect(pendingSharedLocation?.id) {
                val req = pendingSharedLocation ?: return@LaunchedEffect
                gpserViewModel.applySharedTarget(req.target)
                activeScreen = AppScreen.MAP
                Toast.makeText(this@MainActivity, "已匯入位置：${req.target.name}", Toast.LENGTH_SHORT).show()
                sharedLocationRequest.value = null
            }

            LaunchedEffect(showOnboarding) {
                refreshEnvironmentStatus()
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
                        onOpenDeveloperOptions = { openDeveloperOptions() },
                        onOpenLocationSettings = { openLocationSettings() },
                        onOpenAppSettings = { openAppDetailSettings() },
                        onOpenNotificationSettings = { openNotificationSettings() },
                        onOpenBatterySettings = { openBatteryOptimizationSettings() },
                        onOpenOverlaySettings = { openOverlayPermissionSettings() },
                        onRefreshStatus = { refreshEnvironmentStatus() },
                        onContinue = {
                            refreshEnvironmentStatus()
                            if (missingLocationPermissions.isNotEmpty()) {
                                permissionLauncher.launch(missingLocationPermissions.toTypedArray())
                            } else if (isSystemLocationEnabled && isMockAppSelected) {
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
                                        onReady = { launchServiceWithMode(MovementMode.POINT_TO_POINT_NAV, "開始導航移動") },
                                        onError = { msg -> Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show() },
                                    )
                                },
                                onStartCustomRoute = {
                                    gpserViewModel.prepareCustomRouteStart(
                                        onReady = { launchServiceWithMode(MovementMode.CUSTOM_ROUTE, "開始自訂路線移動") },
                                        onError = { msg -> Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show() },
                                    )
                                },
                                onStartRandomWalk = {
                                    gpserViewModel.prepareRandomWalkStart()
                                    launchServiceWithMode(MovementMode.RANDOM_WALK, "開始隨機步行")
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
                                    Toast.makeText(this@MainActivity, "已停止移動並固定於此處", Toast.LENGTH_SHORT).show()
                                },
                                onDisableSimulation = {
                                    startService(FloatingJoystickService.stopIntent(this@MainActivity))
                                    startService(MockLocationService.stopIntent(this@MainActivity))
                                    Toast.makeText(this@MainActivity, "正在關閉模擬定位", Toast.LENGTH_SHORT).show()
                                },
                                onToggleJoystick = { toggleFloatingJoystick() },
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
                                    Toast.makeText(this@MainActivity, "正在重新穩定定位", Toast.LENGTH_SHORT).show()
                                },
                                onBack = { activeScreen = AppScreen.MAP },
                            )
                        }
                    }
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
            Toast.makeText(this, "無法解析分享的位置", Toast.LENGTH_SHORT).show()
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
