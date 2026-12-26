package com.gpser.fixed

import com.gpser.location.CompositeInjectorStatus
import com.gpser.location.InjectorState
import com.gpser.location.distanceMeters
import com.gpser.model.DiagnosticLocation
import com.gpser.model.FixedPointChannelReadiness
import com.gpser.model.FixedPointCheck
import com.gpser.model.FixedPointCheckSeverity
import com.gpser.model.FixedPointReadinessSnapshot
import com.gpser.model.FixedPointReadinessState
import com.gpser.model.InjectionReport
import com.gpser.model.MockState
import com.gpser.model.MovementMode
import com.gpser.model.TargetLocation
import kotlin.math.max

data class FixedPointReadinessInput(
    val nowElapsedRealtimeMillis: Long,
    val appState: MockState,
    val movementMode: MovementMode,
    val rawTarget: TargetLocation,
    val injectedTarget: TargetLocation,
    val session: FixedPointSessionSnapshot,
    val isMockAppSelected: Boolean,
    val missingPermissions: List<String>,
    val systemLocationEnabled: Boolean,
    val batteryIgnoringOptimizations: Boolean,
    val gpsEnabled: Boolean,
    val networkEnabled: Boolean,
    val gpsLastKnown: DiagnosticLocation?,
    val networkLastKnown: DiagnosticLocation?,
    val fusedAvailable: Boolean,
    val fusedMockModeEnabled: Boolean,
    val fusedMockModePending: Boolean,
    val fusedLastInjectionPending: Boolean,
    val fusedLastInjectionElapsedRealtimeMillis: Long?,
    val fusedLastSuccessfulLatitude: Double?,
    val fusedLastSuccessfulLongitude: Double?,
    val fusedLastSuccessfulAccuracyMeters: Float?,
    val injectorStatus: CompositeInjectorStatus,
    val lastInjection: InjectionReport?,
)

object FixedPointReadinessEvaluator {
    private const val GPS_MAX_AGE_MILLIS = 4_000L
    private const val NETWORK_MAX_AGE_MILLIS = 5_000L
    private const val FUSED_MAX_AGE_MILLIS = 4_500L
    private const val GPS_DISTANCE_LIMIT_METERS = 35.0
    private const val NETWORK_DISTANCE_LIMIT_METERS = 120.0
    private const val FUSED_DISTANCE_LIMIT_METERS = 50.0
    private const val MIN_STABLE_DURATION_MILLIS = 10_000L
    private const val MIN_WARMUP_DURATION_MILLIS = 15_000L
    private const val NO_RESULT_BLOCK_AFTER_MILLIS = 5_000L

    fun evaluate(input: FixedPointReadinessInput): FixedPointReadinessSnapshot? {
        if (input.movementMode != MovementMode.FIXED) {
            return null
        }

        val gps = providerChannel(
            provider = "GPS",
            enabled = input.gpsEnabled,
            location = input.gpsLastKnown,
            target = input.injectedTarget,
            nowElapsedRealtimeMillis = input.nowElapsedRealtimeMillis,
            maxAgeMillis = GPS_MAX_AGE_MILLIS,
            distanceLimitMeters = GPS_DISTANCE_LIMIT_METERS,
            accuracyMarginMeters = 10.0,
        )
        val network = providerChannel(
            provider = "Network",
            enabled = input.networkEnabled,
            location = input.networkLastKnown,
            target = input.injectedTarget,
            nowElapsedRealtimeMillis = input.nowElapsedRealtimeMillis,
            maxAgeMillis = NETWORK_MAX_AGE_MILLIS,
            distanceLimitMeters = NETWORK_DISTANCE_LIMIT_METERS,
            accuracyMarginMeters = 30.0,
        )
        val fused = fusedChannel(input)
        val serviceActive = input.appState == MockState.Running || input.appState == MockState.Paused
        val startedAt = input.session.startedAtElapsedRealtimeMillis
        val warmupDurationMillis = startedAt
            ?.let { (input.nowElapsedRealtimeMillis - it).coerceAtLeast(0L) }
            ?: 0L
        val gpsReady = gps.fresh && gps.nearTarget && gps.isMock == true
        val networkReady = network.fresh && network.nearTarget && network.isMock == true
        val fusedReady = fused.fresh && fused.nearTarget && fused.stable
        val nonMockOverwrite = listOf(gps, network).any { it.fresh && it.isMock == false }
        val stableCandidate = gpsReady && (fusedReady || networkReady) && !nonMockOverwrite
        val stableSince = if (stableCandidate) {
            input.session.stableSinceElapsedRealtimeMillis ?: input.nowElapsedRealtimeMillis
        } else {
            null
        }
        val stableDurationMillis = stableSince
            ?.let { (input.nowElapsedRealtimeMillis - it).coerceAtLeast(0L) }
            ?: 0L
        val stableLongEnough = stableDurationMillis >= MIN_STABLE_DURATION_MILLIS
        val warmupComplete = warmupDurationMillis >= MIN_WARMUP_DURATION_MILLIS
        val anyFreshNear = listOf(gps, network, fused).any { it.fresh && it.nearTarget }
        val hardBlock = when {
            !input.isMockAppSelected -> "尚未將 GPSer 設為模擬位置應用程式"
            input.missingPermissions.isNotEmpty() -> "定位權限不完整"
            !input.systemLocationEnabled -> "系統定位服務未開啟"
            input.injectorStatus.overallState == InjectorState.FAILED -> "所有定位注入通道皆失敗"
            serviceActive && warmupDurationMillis >= NO_RESULT_BLOCK_AFTER_MILLIS &&
                input.lastInjection == null && input.fusedLastInjectionElapsedRealtimeMillis == null -> {
                "服務啟動後尚未取得任何定位注入結果"
            }
            serviceActive && warmupDurationMillis >= NO_RESULT_BLOCK_AFTER_MILLIS &&
                !anyFreshNear -> "GPS、Network 與 Fused 皆沒有接近目標的最新結果"
            else -> null
        }

        val state = when {
            input.appState == MockState.Idle -> {
                if (input.session.phase == FixedPointReadinessState.STOPPED) {
                    FixedPointReadinessState.STOPPED
                } else {
                    FixedPointReadinessState.IDLE
                }
            }
            hardBlock != null -> FixedPointReadinessState.BLOCKED
            input.session.phase == FixedPointReadinessState.STARTING -> FixedPointReadinessState.STARTING
            input.session.phase == FixedPointReadinessState.BURSTING -> FixedPointReadinessState.BURSTING
            !serviceActive -> FixedPointReadinessState.BLOCKED
            stableLongEnough && warmupComplete && fusedReady -> FixedPointReadinessState.READY
            stableLongEnough && warmupComplete -> FixedPointReadinessState.DEGRADED
            stableCandidate -> FixedPointReadinessState.SETTLING
            warmupDurationMillis < MIN_WARMUP_DURATION_MILLIS -> FixedPointReadinessState.SETTLING
            anyFreshNear -> FixedPointReadinessState.DEGRADED
            else -> FixedPointReadinessState.DEGRADED
        }
        val recommendedWaitMillis = if (state == FixedPointReadinessState.READY) {
            0L
        } else {
            max(
                (MIN_WARMUP_DURATION_MILLIS - warmupDurationMillis).coerceAtLeast(0L),
                (MIN_STABLE_DURATION_MILLIS - stableDurationMillis).coerceAtLeast(0L),
            )
        }
        val checks = buildChecks(
            input = input,
            gps = gps,
            network = network,
            fused = fused,
            serviceActive = serviceActive,
            nonMockOverwrite = nonMockOverwrite,
            stableLongEnough = stableLongEnough,
            warmupComplete = warmupComplete,
        )
        val score = readinessScore(
            input = input,
            serviceActive = serviceActive,
            gpsReady = gpsReady,
            networkReady = networkReady,
            fusedReady = fusedReady,
            stableLongEnough = stableLongEnough,
            nonMockOverwrite = nonMockOverwrite,
        )

        return FixedPointReadinessSnapshot(
            state = state,
            score = score,
            generatedAtElapsedRealtimeMillis = input.nowElapsedRealtimeMillis,
            rawTarget = input.rawTarget,
            injectedTarget = input.injectedTarget,
            stableSinceElapsedRealtimeMillis = stableSince,
            recommendedWaitMillis = recommendedWaitMillis,
            gps = gps,
            network = network,
            fused = fused,
            checks = checks,
            summary = readinessSummary(state, hardBlock, recommendedWaitMillis, fusedReady),
        )
    }

    private fun providerChannel(
        provider: String,
        enabled: Boolean,
        location: DiagnosticLocation?,
        target: TargetLocation,
        nowElapsedRealtimeMillis: Long,
        maxAgeMillis: Long,
        distanceLimitMeters: Double,
        accuracyMarginMeters: Double,
    ): FixedPointChannelReadiness {
        val elapsedRealtimeMillis = location?.elapsedRealtimeNanos
            ?.takeIf { it > 0L }
            ?.div(1_000_000L)
        val ageMillis = elapsedRealtimeMillis
            ?.let { (nowElapsedRealtimeMillis - it).coerceAtLeast(0L) }
        val distanceMeters = location?.let {
            distanceMeters(
                startLatitude = it.latitude,
                startLongitude = it.longitude,
                endLatitude = target.latitude,
                endLongitude = target.longitude,
            )
        }
        val fresh = enabled && ageMillis != null && ageMillis <= maxAgeMillis
        val allowedDistance = location?.let {
            max(distanceLimitMeters, it.accuracyMeters.toDouble() + accuracyMarginMeters)
        } ?: distanceLimitMeters
        val near = enabled && distanceMeters != null && distanceMeters <= allowedDistance
        val stable = fresh && near && location?.isMock == true
        val message = when {
            !enabled -> "$provider provider 未開啟"
            location == null -> "$provider 尚無最近位置"
            ageMillis == null -> "$provider 缺少 monotonic 時間戳記"
            !fresh -> "$provider 最近位置已過期"
            location.isMock.not() -> "$provider 最近位置 mock=false，可能被真實定位覆蓋"
            !near -> "$provider 最近位置距目標過遠"
            else -> "$provider 最新位置已接近目標"
        }
        return FixedPointChannelReadiness(
            provider = provider,
            available = enabled && location != null,
            fresh = fresh,
            nearTarget = near,
            stable = stable,
            isMock = location?.isMock,
            distanceToTargetMeters = distanceMeters,
            ageMillis = ageMillis,
            accuracyMeters = location?.accuracyMeters,
            message = message,
        )
    }

    private fun fusedChannel(input: FixedPointReadinessInput): FixedPointChannelReadiness {
        val ageMillis = input.fusedLastInjectionElapsedRealtimeMillis
            ?.let { (input.nowElapsedRealtimeMillis - it).coerceAtLeast(0L) }
        val distance = if (
            input.fusedLastSuccessfulLatitude != null && input.fusedLastSuccessfulLongitude != null
        ) {
            distanceMeters(
                startLatitude = input.fusedLastSuccessfulLatitude,
                startLongitude = input.fusedLastSuccessfulLongitude,
                endLatitude = input.injectedTarget.latitude,
                endLongitude = input.injectedTarget.longitude,
            )
        } else {
            null
        }
        val fresh = input.fusedAvailable && ageMillis != null && ageMillis <= FUSED_MAX_AGE_MILLIS
        val near = input.fusedAvailable && distance != null && distance <= FUSED_DISTANCE_LIMIT_METERS
        val stable = fresh && near && input.fusedMockModeEnabled &&
            !input.fusedMockModePending && !input.fusedLastInjectionPending
        val message = when {
            !input.fusedAvailable -> "Fused 不可用，固定點僅能以降級狀態執行"
            input.fusedMockModePending -> "Fused mock mode 等待中"
            input.fusedLastInjectionPending -> "Fused setMockLocation 等待中"
            !input.fusedMockModeEnabled -> "Fused mock mode 未開啟"
            ageMillis == null -> "Fused 尚無成功位置"
            !fresh -> "Fused 最近成功位置已過期"
            !near -> "Fused 最近成功位置距目標過遠"
            else -> "Fused 最新位置已接近目標"
        }
        return FixedPointChannelReadiness(
            provider = "Fused",
            available = input.fusedAvailable,
            fresh = fresh,
            nearTarget = near,
            stable = stable,
            isMock = null,
            distanceToTargetMeters = distance,
            ageMillis = ageMillis,
            accuracyMeters = input.fusedLastSuccessfulAccuracyMeters,
            message = message,
        )
    }

    private fun buildChecks(
        input: FixedPointReadinessInput,
        gps: FixedPointChannelReadiness,
        network: FixedPointChannelReadiness,
        fused: FixedPointChannelReadiness,
        serviceActive: Boolean,
        nonMockOverwrite: Boolean,
        stableLongEnough: Boolean,
        warmupComplete: Boolean,
    ): List<FixedPointCheck> {
        return listOf(
            check("mock_app", "模擬位置 App", input.isMockAppSelected, "已選取 GPSer", "尚未選取 GPSer"),
            check("permissions", "定位權限", input.missingPermissions.isEmpty(), "權限完整", "缺少定位權限"),
            check("system_location", "系統定位", input.systemLocationEnabled, "系統定位已開啟", "系統定位未開啟"),
            check("service", "前景服務", serviceActive, "固定點服務執行中", "固定點服務未執行"),
            channelCheck("gps", gps, required = true),
            channelCheck("network", network, required = false),
            channelCheck("fused", fused, required = false),
            check("overwrite", "真實定位覆蓋", !nonMockOverwrite, "未發現最新 non-mock 覆蓋", "發現最新 mock=false 位置"),
            check("stable", "連續穩定", stableLongEnough, "已連續穩定至少 10 秒", "連續穩定不足 10 秒"),
            check("warmup", "預熱時間", warmupComplete, "已預熱至少 15 秒", "預熱不足 15 秒"),
            FixedPointCheck(
                id = "battery",
                title = "電池最佳化",
                message = if (input.batteryIgnoringOptimizations) {
                    "背景執行不受系統電池最佳化限制"
                } else {
                    "電池最佳化可能限制長時間背景執行"
                },
                severity = if (input.batteryIgnoringOptimizations) {
                    FixedPointCheckSeverity.OK
                } else {
                    FixedPointCheckSeverity.WARNING
                },
                passed = input.batteryIgnoringOptimizations,
            ),
        )
    }

    private fun check(
        id: String,
        title: String,
        passed: Boolean,
        passedMessage: String,
        failedMessage: String,
    ): FixedPointCheck {
        return FixedPointCheck(
            id = id,
            title = title,
            message = if (passed) passedMessage else failedMessage,
            severity = if (passed) FixedPointCheckSeverity.OK else FixedPointCheckSeverity.BLOCKER,
            passed = passed,
        )
    }

    private fun channelCheck(
        id: String,
        channel: FixedPointChannelReadiness,
        required: Boolean,
    ): FixedPointCheck {
        val passed = channel.stable
        return FixedPointCheck(
            id = id,
            title = channel.provider,
            message = channel.message,
            severity = when {
                passed -> FixedPointCheckSeverity.OK
                required -> FixedPointCheckSeverity.BLOCKER
                else -> FixedPointCheckSeverity.WARNING
            },
            passed = passed,
        )
    }

    private fun readinessScore(
        input: FixedPointReadinessInput,
        serviceActive: Boolean,
        gpsReady: Boolean,
        networkReady: Boolean,
        fusedReady: Boolean,
        stableLongEnough: Boolean,
        nonMockOverwrite: Boolean,
    ): Int {
        var score = 0
        if (input.isMockAppSelected) score += 10
        if (input.missingPermissions.isEmpty()) score += 10
        if (input.systemLocationEnabled) score += 10
        if (serviceActive) score += 5
        if (gpsReady) score += 20
        if (networkReady) score += 10
        if (fusedReady) score += 15
        if (stableLongEnough) score += 10
        if (!nonMockOverwrite) score += 5
        if (input.batteryIgnoringOptimizations) score += 5
        return score.coerceIn(0, 100)
    }

    private fun readinessSummary(
        state: FixedPointReadinessState,
        hardBlock: String?,
        recommendedWaitMillis: Long,
        fusedReady: Boolean,
    ): String {
        return when (state) {
            FixedPointReadinessState.IDLE -> "固定點服務尚未啟動"
            FixedPointReadinessState.STARTING -> "正在初始化固定點定位通道"
            FixedPointReadinessState.BURSTING -> "正在快速寫入固定點樣本"
            FixedPointReadinessState.SETTLING -> "請繼續等待約 ${(recommendedWaitMillis + 999L) / 1_000L} 秒"
            FixedPointReadinessState.READY -> "Android 標準定位鏈路已持續穩定在目標附近"
            FixedPointReadinessState.DEGRADED -> if (fusedReady) {
                "部分標準定位通道不穩定，請查看檢查項目"
            } else {
                "Fused 尚未達到穩定條件，目前為部分可用"
            }
            FixedPointReadinessState.BLOCKED -> hardBlock ?: "固定點準備受阻"
            FixedPointReadinessState.STOPPED -> "固定點服務已停止"
        }
    }
}
