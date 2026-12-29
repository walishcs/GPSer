package com.gpser.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.gpser.MainActivity
import com.gpser.R
import com.gpser.data.MapPreferencesStore
import com.gpser.domain.MockControllerStore
import com.gpser.domain.RandomWalkEngine
import com.gpser.domain.RouteSimulationEngine
import com.gpser.domain.SimulationTick
import com.gpser.domain.StepResult
import com.gpser.fixed.FixedPointSessionStore
import com.gpser.health.HealthConnectStepGateway
import com.gpser.health.StepSyncCoordinator
import com.gpser.location.AndroidLocationInjector
import com.gpser.location.CompositeLocationInjector
import com.gpser.location.FusedLocationDiagnosticsStore
import com.gpser.location.FusedLocationInjector
import com.gpser.location.distanceMeters
import com.gpser.model.DEFAULT_TARGET
import com.gpser.model.ENHANCED_STARTUP_BURST_COUNT
import com.gpser.model.ENHANCED_STARTUP_BURST_INTERVAL_MS
import com.gpser.model.ENHANCED_UPDATE_INTERVAL_MS
import com.gpser.model.MOVING_UPDATE_INTERVAL_MS
import com.gpser.model.MockState
import com.gpser.model.MovementMode
import com.gpser.model.MovementPoint
import com.gpser.model.MovementState
import com.gpser.model.PlannedRoute
import com.gpser.model.RandomWalkConfig
import com.gpser.model.RestorationState
import com.gpser.model.RouteProgress
import com.gpser.model.STATIONARY_UPDATE_INTERVAL_MS
import com.gpser.model.SpeedProfile
import com.gpser.model.THIRD_PARTY_COMPATIBILITY_INTERVAL_MS
import com.gpser.model.THIRD_PARTY_COMPATIBILITY_WARMUP_MS
import com.gpser.model.THIRD_PARTY_RECOVERY_BURST_COUNT
import com.gpser.model.TargetLocation
import com.gpser.model.TravelMode
import com.gpser.model.evaluateRestorationState
import com.gpser.simulation.EnvironmentProfile
import com.gpser.simulation.LocationSimulationEngine
import com.gpser.util.AppLocaleManager
import com.gpser.util.MockEnvironmentChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class MockLocationService : Service() {

    private lateinit var injector: CompositeLocationInjector
    private val controller = MockControllerStore.instance
    private lateinit var mapPreferencesStore: MapPreferencesStore
    private lateinit var stepSyncCoordinator: StepSyncCoordinator
    private val randomWalkEngine = RandomWalkEngine()
    private val routeSimulationEngine = RouteSimulationEngine()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lifecycleGate = ServiceLifecycleGenerationGate()
    private val recoveryBurstPolicy = RecoveryBurstPolicy(THIRD_PARTY_RECOVERY_BURST_COUNT)

    private var randomWalkJob: Job? = null
    private var routeMovementJob: Job? = null
    private var travelModeObserverJob: Job? = null
    private var stepSyncPreferenceJob: Job? = null
    @Volatile
    private var activeRouteSession: RouteSimulationEngine.Session? = null
    private var lastRouteTraveledMeters = 0.0
    private var joystickMovementJob: Job? = null
    private var injectionLoopJob: Job? = null
    private var restorationJob: Job? = null
    private var simulationEngine: LocationSimulationEngine? = null
    private var currentRawFixedTarget: TargetLocation? = null
    private var currentInjectedTarget: TargetLocation? = null
    private var thirdPartyCompatibilityUntilMillis = 0L
    private var explicitStop = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotificationContent: String? = null
    private var lastNotificationAtMillis = 0L
    private var joystickActiveMoving = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    private fun locString(@StringRes id: Int, vararg args: Any): String {
        return AppLocaleManager.wrapContext(this).getString(id, *args)
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel(this)
        mapPreferencesStore = MapPreferencesStore(this)
        stepSyncCoordinator = StepSyncCoordinator(
            gateway = HealthConnectStepGateway(this),
        )
        val onInjectionError: (String) -> Unit = { error ->
            handleInjectorError(error)
        }
        injector = CompositeLocationInjector(
            injectors = listOf(
                AndroidLocationInjector(
                    context = this,
                    updateIntervalMs = ENHANCED_UPDATE_INTERVAL_MS,
                    onError = onInjectionError,
                    onInjected = { report ->
                        handleInjectionReport(report)
                    },
                ),
                FusedLocationInjector(
                    context = this,
                    updateIntervalMs = ENHANCED_UPDATE_INTERVAL_MS,
                    onError = onInjectionError,
                ),
            ),
            onError = onInjectionError,
        )
        observeJoystickInput()
        observeLiveTravelModeChanges()
        observeStepSyncPreference()
    }

    private fun observeStepSyncPreference() {
        stepSyncPreferenceJob?.cancel()
        stepSyncPreferenceJob = serviceScope.launch {
            mapPreferencesStore.stepSyncEnabledFlow.collectLatest { enabled ->
                stepSyncCoordinator.setEnabled(enabled)
            }
        }
    }

    private fun observeLiveTravelModeChanges() {
        travelModeObserverJob?.cancel()
        travelModeObserverJob = serviceScope.launch {
            controller.travelMode.collectLatest { mode ->
                activeRouteSession?.updateMode(mode)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> beginServiceStart()
            ACTION_PAUSE -> handlePause()
            ACTION_STOP_MOVEMENT_AND_FIX -> handleStopMovementAndFix()
            ACTION_TELEPORT -> handleTeleport()
            ACTION_RESTABILIZE_FIXED -> {
                val persistedMovementMode = runBlocking { mapPreferencesStore.getMovementMode() }
                when (
                    resolveRestabilizeDispatch(
                        movementMode = controller.movementMode.value,
                        persistedMovementMode = persistedMovementMode,
                        state = controller.state.value,
                        hasSimulationSession = simulationEngine != null,
                    )
                ) {
                    RestabilizeDispatch.START -> beginServiceStart()
                    RestabilizeDispatch.RESTABILIZE -> restabilizeFixedTarget()
                    RestabilizeDispatch.IGNORE -> Unit
                }
            }
            ACTION_STOP -> {
                explicitStop = true
                setKeepRunning(false)
                handleStop(startId)
            }

            else -> {
                if (shouldKeepRunning()) {
                    lifecycleGate.beginStart()
                    handleStart()
                }
            }
        }
        return START_REDELIVER_INTENT
    }

    private fun beginServiceStart() {
        lifecycleGate.beginStart()
        explicitStop = false
        setKeepRunning(true)
        restorationJob?.cancel()
        restorationJob = null
        handleStart()
    }

    private fun handleStart() {
        controller.resetRestorationState()
        val initialContent = getRunningContentText()
        startForeground(NOTIFICATION_ID, buildNotification(initialContent))
        lastNotificationContent = initialContent
        lastNotificationAtMillis = SystemClock.elapsedRealtime()

        val missingPermissions = MockEnvironmentChecker.missingLocationPermissions(this)
        if (missingPermissions.isNotEmpty()) {
            failStartup(
                message = locString(R.string.err_missing_permissions_list, missingPermissions.joinToString()),
                cleanupStartedComponents = true,
                stopService = true,
            )
            return
        }

        if (!MockEnvironmentChecker.isSystemLocationEnabled(this)) {
            failStartup(
                message = locString(R.string.err_enable_system_location),
                cleanupStartedComponents = true,
                stopService = true,
            )
            return
        }

        if (!MockEnvironmentChecker.isMockLocationAppSelected(this)) {
            failStartup(
                message = locString(R.string.err_select_mock_app),
                cleanupStartedComponents = true,
                stopService = true,
            )
            return
        }

        val selectedTarget = runBlocking { mapPreferencesStore.getTargetOrNull() } ?: DEFAULT_TARGET
        val movementMode = runBlocking { mapPreferencesStore.getMovementMode() }
        val startupPlanResult = buildMovementStartupPlan(
            movementMode = movementMode,
            movementState = controller.movementState.value,
            movementTrace = controller.movementTrace.value,
            movementCenter = controller.movementCenter.value,
            currentTarget = controller.target.value,
            selectedTarget = selectedTarget,
            plannedRoute = controller.plannedRoute.value,
            routeProgress = controller.routeProgress.value,
        )
        val startupPlan = when (startupPlanResult) {
            is MovementStartupPlanResult.Ready -> startupPlanResult.plan
            is MovementStartupPlanResult.Failure -> {
                failStartup(
                    message = startupPlanResult.message,
                    cleanupStartedComponents = true,
                    stopService = true,
                )
                return
            }
        }

        stopRandomWalkLoop()
        stopRouteMovementLoop()
        stopInjectionLoop()

        val initialInjectTarget = startupPlan.movementStartTarget
        if (startupPlan.movementMode == MovementMode.FIXED) {
            currentRawFixedTarget = initialInjectTarget
            currentInjectedTarget = initialInjectTarget
            FixedPointSessionStore.start(
                rawTarget = initialInjectTarget,
                injectedTarget = initialInjectTarget,
                nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
            )
        } else {
            currentRawFixedTarget = null
            currentInjectedTarget = null
            FixedPointSessionStore.resetToIdle()
        }

        simulationEngine = LocationSimulationEngine(
            initialTarget = initialInjectTarget,
            initialMovementMode = startupPlan.movementMode,
            initialEnvironment = environmentFor(startupPlan.movementMode),
        )
        injector.start(initialInjectTarget)
        controller.onServiceStarted(initialInjectTarget)
        publishInjectorHealth()

        thirdPartyCompatibilityUntilMillis = System.currentTimeMillis() + THIRD_PARTY_COMPATIBILITY_WARMUP_MS
        recoveryBurstPolicy.reset()
        startInjectionLoop(startupPlan.movementMode)

        when (startupPlan.movementMode) {
            MovementMode.RANDOM_WALK -> {
                acquireBoundedWakeLock()
                val config = runBlocking { mapPreferencesStore.getRandomWalkConfig() }
                controller.onMovementModeChanged(MovementMode.RANDOM_WALK)
                if (startupPlan.resumingRandomWalk) {
                    controller.onMovementResumed()
                } else {
                    controller.onMovementStarted(
                        centerTarget = startupPlan.movementCenterTarget,
                        startPoint = MovementPoint(
                            lat = startupPlan.movementStartTarget.latitude,
                            lng = startupPlan.movementStartTarget.longitude,
                            timestampMs = System.currentTimeMillis(),
                        ),
                    )
                }
                startRandomWalkLoop(
                    centerTarget = startupPlan.movementCenterTarget,
                    currentTarget = startupPlan.movementStartTarget,
                    config = config,
                )
            }

            MovementMode.POINT_TO_POINT_NAV,
            MovementMode.CUSTOM_ROUTE -> {
                val plannedRoute = startupPlan.plannedRoute ?: run {
                    failStartup(
                        message = locString(R.string.err_plan_route_first),
                        cleanupStartedComponents = true,
                        stopService = true,
                    )
                    return
                }
                acquireBoundedWakeLock()
                controller.onMovementModeChanged(startupPlan.movementMode)
                if (startupPlan.resumingRoute) {
                    controller.onMovementResumed()
                }
                startRouteMovementLoop(
                    plannedRoute = plannedRoute,
                    initialProgress = if (startupPlan.resumingRoute) controller.routeProgress.value else null,
                )
            }

            MovementMode.FIXED -> {
                releaseWakeLock()
                controller.onMovementModeChanged(MovementMode.FIXED)
            }
        }

        refreshNotification(force = true)
    }

    private fun handleStopMovementAndFix() {
        val state = controller.state.value
        if (state != MockState.Running && state != MockState.Paused) {
            return
        }
        stopRandomWalkLoop()
        stopRouteMovementLoop()
        joystickActiveMoving = false
        serviceScope.launch { stepSyncCoordinator.flush() }

        val anchoredPoint = controller.target.value
        val genericNames = setOf(
            "",
            locString(R.string.label_route_moving),
            locString(R.string.label_random_walk_moving),
            locString(R.string.label_joystick_moving),
            locString(R.string.label_route_start),
            "路線移動中",
            "隨機步行",
            "搖桿移動中",
            "路線起點",
        )
        val anchoredName = if (anchoredPoint.name.trim() in genericNames) {
            locString(R.string.label_current_anchor)
        } else {
            anchoredPoint.name
        }
        val anchoredTarget = TargetLocation(
            name = anchoredName,
            latitude = anchoredPoint.latitude,
            longitude = anchoredPoint.longitude,
        )
        anchorFixedAt(anchoredTarget)
        controller.onStoppedMovementAndFixed(anchoredTarget)
        releaseWakeLock()
        refreshNotification(force = true)
    }

    private fun handleTeleport() {
        val state = controller.state.value
        if ((state != MockState.Running && state != MockState.Paused) || simulationEngine == null) {
            beginServiceStart()
            return
        }
        stopRandomWalkLoop()
        stopRouteMovementLoop()
        joystickActiveMoving = false
        serviceScope.launch { stepSyncCoordinator.flush() }

        val nextTarget = runBlocking { mapPreferencesStore.getTargetOrNull() } ?: DEFAULT_TARGET
        val largeJump = isLargeFixedTargetJump(currentInjectedTarget, nextTarget)
        anchorFixedAt(nextTarget)
        controller.onStoppedMovementAndFixed(nextTarget)
        thirdPartyCompatibilityUntilMillis = System.currentTimeMillis() + THIRD_PARTY_COMPATIBILITY_WARMUP_MS
        recoveryBurstPolicy.force(
            if (largeJump) ENHANCED_STARTUP_BURST_COUNT else THIRD_PARTY_RECOVERY_BURST_COUNT,
        )
        releaseWakeLock()
        refreshNotification(force = true)
    }

    private fun anchorFixedAt(target: TargetLocation) {
        currentRawFixedTarget = target
        currentInjectedTarget = target
        injector.updateTarget(target)
        simulationEngine?.reset(
            target = target,
            movementMode = MovementMode.FIXED,
            environment = EnvironmentProfile.OUTDOOR_OPEN,
        )
        FixedPointSessionStore.restart(
            rawTarget = target,
            injectedTarget = target,
            nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
        )
        serviceScope.launch {
            mapPreferencesStore.saveTarget(target)
            mapPreferencesStore.setMovementMode(MovementMode.FIXED)
        }
    }

    private fun observeJoystickInput() {
        joystickMovementJob?.cancel()
        joystickMovementJob = serviceScope.launch {
            JoystickInputBridge.vector.collectLatest { vector ->
                if (!vector.isActive) {
                    if (joystickActiveMoving) {
                        joystickActiveMoving = false
                        stepSyncCoordinator.flush()
                        val stopped = controller.target.value.copy(name = locString(R.string.label_joystick_anchor))
                        anchorFixedAt(stopped)
                        controller.onStoppedMovementAndFixed(stopped)
                        releaseWakeLock()
                        refreshNotification(force = true)
                    }
                    return@collectLatest
                }

                if (simulationEngine == null) {
                    return@collectLatest
                }

                stopRandomWalkLoop()
                stopRouteMovementLoop()
                joystickActiveMoving = true
                acquireBoundedWakeLock()

                val baseSpeedMps = SpeedProfile.from(vector.travelMode).avgSpeedMps
                var lastTickMs = SystemClock.elapsedRealtime()
                while (isActive && vector.isActive) {
                    delay(JOYSTICK_STEP_INTERVAL_MS)
                    val nowMs = SystemClock.elapsedRealtime()
                    val dtSeconds = ((nowMs - lastTickMs).coerceIn(50L, 1_000L)) / 1000.0
                    lastTickMs = nowMs

                    val speedMps = baseSpeedMps * vector.magnitude.toDouble()
                    val stepDistanceMeters = speedMps * dtSeconds
                    val current = controller.target.value
                    val (nextLat, nextLng) = moveCoordinateByMeters(
                        latitude = current.latitude,
                        longitude = current.longitude,
                        bearingDegrees = vector.bearingDegrees,
                        distanceMeters = stepDistanceMeters,
                    )
                    stepSyncCoordinator.onMovement(
                        distanceMeters = stepDistanceMeters,
                        speedMps = speedMps,
                    )
                    val nextTarget = TargetLocation(
                        name = locString(R.string.label_joystick_moving),
                        latitude = nextLat,
                        longitude = nextLng,
                    )
                    injector.updateTarget(nextTarget)
                    simulationEngine?.updateTarget(
                        target = nextTarget,
                        movementMode = MovementMode.RANDOM_WALK,
                        environment = when (vector.travelMode) {
                            TravelMode.SCOOTER,
                            TravelMode.CAR,
                            TravelMode.TURBO,
                            TravelMode.HYPER_200,
                            TravelMode.HYPER_300,
                            TravelMode.HYPER_500,
                            TravelMode.HYPER_800,
                            TravelMode.HYPER_1000 -> EnvironmentProfile.MOVING_VEHICLE

                            TravelMode.WALK,
                            TravelMode.BIKE -> EnvironmentProfile.OUTDOOR_OPEN
                        },
                        speedMps = speedMps,
                        bearingDegrees = vector.bearingDegrees,
                    )
                    controller.updateTarget(nextTarget)
                    refreshNotification(force = false)
                }
            }
        }
    }

    private fun failStartup(
        message: String,
        cleanupStartedComponents: Boolean,
        stopService: Boolean,
    ) {
        if (cleanupStartedComponents) {
            if (controller.movementMode.value == MovementMode.FIXED) {
                FixedPointSessionStore.stop()
            }
            stopRandomWalkLoop()
            stopRouteMovementLoop()
            stopInjectionLoop()
            if (::injector.isInitialized) {
                injector.stop()
            }
            releaseWakeLock()
            setKeepRunning(false)
        }
        controller.onError(message)
        refreshNotification(force = true)
        if (stopService) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startRandomWalkLoop(
        centerTarget: TargetLocation,
        currentTarget: TargetLocation,
        config: RandomWalkConfig,
    ) {
        val normalized = config.normalized()
        val center = MovementPoint(
            lat = centerTarget.latitude,
            lng = centerTarget.longitude,
            timestampMs = System.currentTimeMillis(),
        )
        randomWalkJob = serviceScope.launch {
            var current = MovementPoint(
                lat = currentTarget.latitude,
                lng = currentTarget.longitude,
                timestampMs = System.currentTimeMillis(),
            )
            var heading: Double? = null

            while (isActive) {
                delay(normalized.stepIntervalMs)
                val step = randomWalkEngine.nextStep(
                    center = center,
                    current = current,
                    previousHeadingDeg = heading,
                    config = normalized,
                    nowMs = System.currentTimeMillis(),
                )

                when (step) {
                    is StepResult.Moved -> {
                        val previousPoint = current
                        current = step.point
                        heading = step.headingDeg
                        val stepDistanceMeters = distanceMeters(
                            startLatitude = previousPoint.lat,
                            startLongitude = previousPoint.lng,
                            endLatitude = step.point.lat,
                            endLongitude = step.point.lng,
                        )
                        stepSyncCoordinator.onMovement(
                            distanceMeters = stepDistanceMeters,
                            speedMps = step.speedMps,
                        )
                        val displayTarget = TargetLocation(
                            name = locString(R.string.label_random_walk_moving),
                            latitude = step.point.lat,
                            longitude = step.point.lng,
                        )
                        injector.updateTarget(displayTarget)
                        simulationEngine?.updateTarget(
                            target = displayTarget,
                            movementMode = MovementMode.RANDOM_WALK,
                            environment = environmentFor(MovementMode.RANDOM_WALK),
                            speedMps = step.speedMps,
                            bearingDegrees = step.headingDeg,
                        )
                        controller.updateTarget(displayTarget)
                        controller.onMovementProgress(
                            point = step.point,
                            speedMps = step.speedMps,
                            distanceFromCenterMeters = step.distanceFromCenterMeters,
                        )
                        refreshNotification(force = false)
                    }

                    is StepResult.ReachedBoundary -> {
                        stepSyncCoordinator.flush()
                        val reachedTarget = TargetLocation(
                            name = locString(R.string.label_walk_anchor),
                            latitude = step.point.lat,
                            longitude = step.point.lng,
                        )
                        anchorFixedAt(reachedTarget)
                        controller.updateTarget(reachedTarget)
                        controller.onMovementProgress(
                            point = step.point,
                            speedMps = 0.0,
                            distanceFromCenterMeters = step.distanceFromCenterMeters,
                        )
                        controller.onMovementReachedBoundary(step.distanceFromCenterMeters)
                        controller.onMovementModeChanged(MovementMode.FIXED)
                        releaseWakeLock()
                        refreshNotification(force = true)
                        break
                    }
                }
            }
        }
    }

    private fun startRouteMovementLoop(
        plannedRoute: PlannedRoute,
        initialProgress: RouteProgress?,
    ) {
        val now = System.currentTimeMillis()
        val startDistance = initialProgress?.traveledMeters ?: 0.0
        val activeMode = controller.travelMode.value
        val session = routeSimulationEngine.createSession(
            route = plannedRoute,
            mode = activeMode,
            startTimeMs = now,
            initialTraveledMeters = startDistance,
        )
        activeRouteSession = session
        val startTick = session.currentProgress(now)
        lastRouteTraveledMeters = startTick.progress.traveledMeters
        val startPoint = startTick.point
        val startTarget = TargetLocation(
            name = locString(R.string.label_route_start),
            latitude = startPoint.lat,
            longitude = startPoint.lng,
        )
        injector.updateTarget(startTarget)
        simulationEngine?.updateTarget(
            target = startTarget,
            movementMode = plannedRoute.mode.toMovementMode(),
            environment = EnvironmentProfile.MOVING_VEHICLE,
        )
        controller.updateTarget(startTarget)
        controller.onRouteSimulationStarted(
            route = plannedRoute,
            startPoint = MovementPoint(startPoint.lat, startPoint.lng, startPoint.ts),
            initialProgress = startTick.progress,
        )

        routeMovementJob = serviceScope.launch {
            while (isActive) {
                delay(MOVING_UPDATE_INTERVAL_MS)
                val tick = session.advance(System.currentTimeMillis())
                val deltaMeters = (tick.progress.traveledMeters - lastRouteTraveledMeters).coerceAtLeast(0.0)
                lastRouteTraveledMeters = tick.progress.traveledMeters
                stepSyncCoordinator.onMovement(
                    distanceMeters = deltaMeters,
                    speedMps = tick.speedMps,
                )
                publishRouteTick(tick = tick)
                if (tick.reachedDestination) {
                    stepSyncCoordinator.flush()
                    val arrivedTarget = TargetLocation(
                        name = locString(R.string.label_arrived_location),
                        latitude = tick.point.lat,
                        longitude = tick.point.lng,
                    )
                    anchorFixedAt(arrivedTarget)
                    controller.updateTarget(arrivedTarget)
                    controller.onRouteSimulationReachedDestination(
                        point = MovementPoint(
                            lat = tick.point.lat,
                            lng = tick.point.lng,
                            timestampMs = tick.point.ts,
                        ),
                        progress = tick.progress,
                    )
                    releaseWakeLock()
                    refreshNotification(force = true)
                    break
                }
            }
        }
    }

    private fun publishRouteTick(tick: SimulationTick) {
        val displayTarget = TargetLocation(
            name = locString(R.string.label_route_moving),
            latitude = tick.point.lat,
            longitude = tick.point.lng,
        )
        injector.updateTarget(displayTarget)
        simulationEngine?.updateTarget(
            target = displayTarget,
            movementMode = controller.movementMode.value,
            environment = EnvironmentProfile.MOVING_VEHICLE,
            speedMps = tick.speedMps,
            bearingDegrees = tick.bearingDegrees,
        )
        controller.updateTarget(displayTarget)
        controller.onRouteSimulationProgress(
            point = MovementPoint(
                lat = tick.point.lat,
                lng = tick.point.lng,
                timestampMs = tick.point.ts,
            ),
            speedMps = tick.speedMps,
            progress = tick.progress,
        )
        refreshNotification(force = false)
    }

    private fun stopRandomWalkLoop() {
        randomWalkJob?.cancel()
        randomWalkJob = null
    }

    private fun stopRouteMovementLoop() {
        routeMovementJob?.cancel()
        routeMovementJob = null
        activeRouteSession = null
    }

    private fun startInjectionLoop(mode: MovementMode) {
        injectionLoopJob?.cancel()
        injectionLoopJob = serviceScope.launch {
            if (mode == MovementMode.FIXED) {
                FixedPointSessionStore.onBursting()
            }
            repeat(ENHANCED_STARTUP_BURST_COUNT) {
                if (!isActive) {
                    return@launch
                }
                injectNextSample()
                delay(ENHANCED_STARTUP_BURST_INTERVAL_MS)
            }
            if (mode == MovementMode.FIXED) {
                FixedPointSessionStore.onSettling()
            }
            while (isActive) {
                injectNextSample()
                delay(nextSteadyInjectionDelayMillis())
            }
        }
    }

    private fun injectNextSample() {
        val sample = simulationEngine?.nextSample() ?: run {
            controller.onError(locString(R.string.err_missing_sim_engine))
            return
        }
        injector.inject(sample)
        publishInjectorHealth()
    }

    private fun handleInjectorError(error: String) {
        if (::injector.isInitialized) {
            publishInjectorHealth()
        } else {
            controller.onError(error)
        }
        refreshNotification(force = true)
    }

    private fun publishInjectorHealth() {
        controller.onInjectorStatus(injector.aggregateStatus())
    }

    private fun nextSteadyInjectionDelayMillis(): Long {
        if (recoveryBurstPolicy.consumeFastInterval()) {
            return ENHANCED_STARTUP_BURST_INTERVAL_MS
        }
        if (joystickActiveMoving) {
            return MOVING_UPDATE_INTERVAL_MS
        }
        if (System.currentTimeMillis() < thirdPartyCompatibilityUntilMillis) {
            return THIRD_PARTY_COMPATIBILITY_INTERVAL_MS
        }
        return when (controller.movementMode.value) {
            MovementMode.FIXED -> STATIONARY_UPDATE_INTERVAL_MS
            MovementMode.RANDOM_WALK,
            MovementMode.POINT_TO_POINT_NAV,
            MovementMode.CUSTOM_ROUTE -> MOVING_UPDATE_INTERVAL_MS
        }
    }

    private fun stopInjectionLoop() {
        injectionLoopJob?.cancel()
        injectionLoopJob = null
        simulationEngine = null
        thirdPartyCompatibilityUntilMillis = 0L
        recoveryBurstPolicy.reset()
    }

    private fun handleInjectionReport(report: com.gpser.model.InjectionReport) {
        controller.onInjected(report)
        recoveryBurstPolicy.onReport(report.recoveryStatus != null)
    }

    private fun restabilizeFixedTarget() {
        if (
            controller.movementMode.value != MovementMode.FIXED ||
            (controller.state.value != MockState.Running && controller.state.value != MockState.Paused) ||
            simulationEngine == null
        ) {
            return
        }
        val rawTarget = runBlocking { mapPreferencesStore.getTargetOrNull() } ?: currentRawFixedTarget ?: DEFAULT_TARGET
        val largeJump = isLargeFixedTargetJump(currentInjectedTarget, rawTarget)

        anchorFixedAt(rawTarget)
        controller.onServiceStarted(rawTarget)
        thirdPartyCompatibilityUntilMillis = System.currentTimeMillis() + THIRD_PARTY_COMPATIBILITY_WARMUP_MS
        recoveryBurstPolicy.force(
            if (largeJump) THIRD_PARTY_RECOVERY_BURST_COUNT else (THIRD_PARTY_RECOVERY_BURST_COUNT / 2).coerceAtLeast(1),
        )
        refreshNotification(force = true)
    }

    private fun handlePause() {
        if (controller.state.value == MockState.Idle) {
            return
        }
        stopRandomWalkLoop()
        stopRouteMovementLoop()
        simulationEngine?.stopMotion()
        serviceScope.launch { stepSyncCoordinator.flush() }
        if (controller.movementMode.value != MovementMode.FIXED) {
            controller.onMovementPaused()
        }
        controller.onServicePaused()
        releaseWakeLock()
        refreshNotification(force = true)
    }

    private fun handleStop(startId: Int) {
        val stopToken = lifecycleGate.beginStop()
        restorationJob?.cancel()
        restorationJob = serviceScope.launch {
            val cleanupStarted = lifecycleGate.runIfCurrent(stopToken) {
                controller.onRestorationStarted()
                if (controller.movementMode.value == MovementMode.FIXED) {
                    FixedPointSessionStore.stop()
                }
                joystickActiveMoving = false
                stopRandomWalkLoop()
                stopRouteMovementLoop()
                stopInjectionLoop()
                injector.stop()
            }
            if (!cleanupStarted) {
                return@launch
            }

            stepSyncCoordinator.flush()
            val restorationState = awaitRestorationState()
            lifecycleGate.runIfCurrent(stopToken) {
                publishInjectorHealth()
                releaseWakeLock()
                controller.onServiceStopped(restorationState)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelfResult(startId)
            }
        }
    }

    private suspend fun awaitRestorationState(): RestorationState {
        val deadlineMillis = System.currentTimeMillis() + RESTORATION_TIMEOUT_MS
        while (true) {
            injector.aggregateStatus()
            val fused = FusedLocationDiagnosticsStore.state.value
            val state = evaluateRestorationState(
                fusedMockModeEnabled = fused.mockModeEnabled,
                fusedMockModePending = fused.mockModePending,
                timedOut = System.currentTimeMillis() >= deadlineMillis,
            )
            if (state != RestorationState.CLEANING) {
                return state
            }
            delay(RESTORATION_POLL_INTERVAL_MS)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (shouldKeepRunning()) {
            ContextCompat.startForegroundService(this, startIntent(this))
        }
    }

    override fun onDestroy() {
        stepSyncPreferenceJob?.cancel()
        joystickMovementJob?.cancel()
        stopRandomWalkLoop()
        stopRouteMovementLoop()
        stopInjectionLoop()
        if (!explicitStop) {
            injector.cleanup()
        }
        releaseWakeLock()
        serviceScope.cancel()
        if (!explicitStop && shouldKeepRunning()) {
            ContextCompat.startForegroundService(this, startIntent(this))
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun refreshNotification(force: Boolean = false) {
        val content = resolveContentText()
        val now = SystemClock.elapsedRealtime()
        if (!force) {
            if (content == lastNotificationContent) {
                return
            }
            if (now - lastNotificationAtMillis < NOTIFICATION_THROTTLE_MS) {
                return
            }
        }
        lastNotificationContent = content
        lastNotificationAtMillis = now
        NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildNotification(content))
    }

    private fun acquireBoundedWakeLock() {
        val powerManager = getSystemService(PowerManager::class.java) ?: return
        val lock = wakeLock ?: powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "gpser:mock-move",
        ).apply {
            setReferenceCounted(false)
            wakeLock = this
        }
        if (!lock.isHeld) {
            lock.acquire(MOVEMENT_WAKELOCK_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun shouldKeepRunning(): Boolean {
        return getSharedPreferences(SERVICE_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_KEEP_RUNNING, false)
    }

    private fun setKeepRunning(keepRunning: Boolean) {
        getSharedPreferences(SERVICE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_KEEP_RUNNING, keepRunning)
            .apply()
    }

    private fun resolveContentText(): String {
        return when (val state = controller.state.value) {
            MockState.Running -> {
                if (joystickActiveMoving) {
                    return locString(R.string.notification_joystick_moving)
                }
                when (controller.movementMode.value) {
                    MovementMode.RANDOM_WALK -> {
                        when (controller.movementState.value) {
                            MovementState.Walking -> getRunningContentText()
                            MovementState.ReachedBoundary -> locString(
                                R.string.notification_reached_boundary,
                                getRunningContentText(),
                            )
                            MovementState.Paused -> getPausedContentText()
                            else -> getRunningContentText()
                        }
                    }

                    MovementMode.POINT_TO_POINT_NAV,
                    MovementMode.CUSTOM_ROUTE -> {
                        when (controller.movementState.value) {
                            MovementState.ReachedDestination -> locString(R.string.notification_reached_destination)
                            MovementState.Paused -> getPausedContentText()
                            else -> getRunningContentText()
                        }
                    }

                    MovementMode.FIXED -> getRunningContentText()
                }
            }

            MockState.Paused -> getPausedContentText()
            MockState.Idle -> locString(R.string.notification_service_idle)
            is MockState.Error -> "${locString(R.string.notification_content_error)}: ${state.message}"
        }
    }

    private fun getRunningContentText(): String {
        val modeLabel = when (controller.movementMode.value) {
            MovementMode.FIXED -> locString(R.string.diag_mode_fixed)
            MovementMode.RANDOM_WALK -> locString(R.string.diag_mode_random_walk)
            MovementMode.POINT_TO_POINT_NAV -> locString(R.string.diag_mode_point_to_point)
            MovementMode.CUSTOM_ROUTE -> locString(R.string.diag_mode_custom_route)
        }
        return locString(
            R.string.notification_content_running,
            modeLabel,
            controller.target.value.name,
        )
    }

    private fun getPausedContentText(): String {
        return locString(R.string.notification_paused_holding)
    }

    private fun environmentFor(mode: MovementMode): EnvironmentProfile {
        return when (mode) {
            MovementMode.FIXED -> EnvironmentProfile.OUTDOOR_OPEN
            MovementMode.RANDOM_WALK -> EnvironmentProfile.OUTDOOR_OPEN
            MovementMode.POINT_TO_POINT_NAV,
            MovementMode.CUSTOM_ROUTE -> EnvironmentProfile.MOVING_VEHICLE
        }
    }

    private fun TravelMode.toMovementMode(): MovementMode {
        return when (this) {
            TravelMode.WALK,
            TravelMode.BIKE,
            TravelMode.SCOOTER,
            TravelMode.CAR,
            TravelMode.TURBO,
            TravelMode.HYPER_200,
            TravelMode.HYPER_300,
            TravelMode.HYPER_500,
            TravelMode.HYPER_800,
            TravelMode.HYPER_1000 -> MovementMode.POINT_TO_POINT_NAV
        }
    }

    private fun buildNotification(content: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(this, 0, openAppIntent, flags)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_location_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(content)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "mock_location_channel"
        const val NOTIFICATION_ID = 10001

        private const val ACTION_PREFIX = "com.gpser.action"
        const val ACTION_START = "$ACTION_PREFIX.START"
        const val ACTION_PAUSE = "$ACTION_PREFIX.PAUSE"
        const val ACTION_STOP = "$ACTION_PREFIX.STOP"
        const val ACTION_STOP_MOVEMENT_AND_FIX = "$ACTION_PREFIX.STOP_MOVEMENT_AND_FIX"
        const val ACTION_TELEPORT = "$ACTION_PREFIX.TELEPORT"
        const val ACTION_RESTABILIZE_FIXED = "$ACTION_PREFIX.RESTABILIZE_FIXED"
        private const val SERVICE_PREFS = "service_prefs"
        private const val KEY_KEEP_RUNNING = "keep_running"
        private const val RESTORATION_TIMEOUT_MS = 3_000L
        private const val RESTORATION_POLL_INTERVAL_MS = 100L
        private const val NOTIFICATION_THROTTLE_MS = 15_000L
        private const val MOVEMENT_WAKELOCK_TIMEOUT_MS = 5 * 60 * 1_000L
        private const val JOYSTICK_STEP_INTERVAL_MS = 250L

        fun startIntent(context: Context): Intent {
            return Intent(context, MockLocationService::class.java).setAction(ACTION_START)
        }

        fun pauseIntent(context: Context): Intent {
            return Intent(context, MockLocationService::class.java).setAction(ACTION_PAUSE)
        }

        fun stopIntent(context: Context): Intent {
            return Intent(context, MockLocationService::class.java).setAction(ACTION_STOP)
        }

        fun stopMovementAndFixIntent(context: Context): Intent {
            return Intent(context, MockLocationService::class.java).setAction(ACTION_STOP_MOVEMENT_AND_FIX)
        }

        fun teleportIntent(context: Context): Intent {
            return Intent(context, MockLocationService::class.java).setAction(ACTION_TELEPORT)
        }

        fun restabilizeFixedIntent(context: Context): Intent {
            return Intent(context, MockLocationService::class.java).setAction(ACTION_RESTABILIZE_FIXED)
        }

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                return
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }
}

internal enum class RestabilizeDispatch {
    START,
    RESTABILIZE,
    IGNORE,
}

internal fun resolveRestabilizeDispatch(
    movementMode: MovementMode,
    persistedMovementMode: MovementMode,
    state: MockState,
    hasSimulationSession: Boolean,
): RestabilizeDispatch {
    val active = state == MockState.Running || state == MockState.Paused
    return when {
        active && movementMode != MovementMode.FIXED -> RestabilizeDispatch.IGNORE
        !hasSimulationSession && persistedMovementMode != MovementMode.FIXED -> RestabilizeDispatch.IGNORE
        !hasSimulationSession -> RestabilizeDispatch.START
        active -> RestabilizeDispatch.RESTABILIZE
        else -> RestabilizeDispatch.START
    }
}

internal class ServiceLifecycleGenerationGate {
    private var generation = 0L

    @Synchronized
    fun beginStart(): Long {
        generation += 1L
        return generation
    }

    @Synchronized
    fun beginStop(): Long {
        generation += 1L
        return generation
    }

    @Synchronized
    fun runIfCurrent(token: Long, action: () -> Unit): Boolean {
        if (token != generation) {
            return false
        }
        action()
        return true
    }
}

internal class RecoveryBurstPolicy(
    private val burstCount: Int,
) {
    private var recoveryActive = false
    private var remaining = 0

    @Synchronized
    fun onReport(isRecovery: Boolean) {
        if (isRecovery && !recoveryActive) {
            remaining = burstCount
        }
        recoveryActive = isRecovery
    }

    @Synchronized
    fun consumeFastInterval(): Boolean {
        if (remaining <= 0) {
            return false
        }
        remaining -= 1
        return true
    }

    @Synchronized
    fun force(count: Int = burstCount) {
        remaining = count.coerceAtLeast(0)
        recoveryActive = true
    }

    @Synchronized
    fun reset() {
        recoveryActive = false
        remaining = 0
    }
}

internal fun isLargeFixedTargetJump(
    previous: TargetLocation?,
    next: TargetLocation,
    thresholdMeters: Double = 2_000.0,
): Boolean {
    if (previous == null) {
        return false
    }
    return distanceMeters(
        startLatitude = previous.latitude,
        startLongitude = previous.longitude,
        endLatitude = next.latitude,
        endLongitude = next.longitude,
    ) >= thresholdMeters
}
