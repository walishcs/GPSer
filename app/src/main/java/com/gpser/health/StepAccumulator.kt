package com.gpser.health

import kotlin.math.floor
import kotlin.random.Random

/**
 * Accumulates simulated walking distance into periodic non-overlapping step batches.
 * Only movement with speed <= [maxSpeedMps] (default 10 km/h) generates steps.
 */
class StepAccumulator(
    private val strideMeters: Double = DEFAULT_STRIDE_METERS,
    private val maxSpeedMps: Double = MAX_WALKING_SPEED_MPS,
    private val batchIntervalMs: Long = DEFAULT_BATCH_INTERVAL_MS,
    private val minWindowDurationMs: Long = MIN_WINDOW_DURATION_MS,
    private val strideJitterRatio: Double = DEFAULT_STRIDE_JITTER_RATIO,
    private val random: Random = Random.Default,
) {
    private var fractionalSteps: Double = 0.0
    private var windowStartMillis: Long? = null
    private var lastEmittedEndMillis: Long = 0L

    @Synchronized
    fun recordMovement(
        distanceMeters: Double,
        speedMps: Double,
        nowMillis: Long,
    ): StepBatchRecord? {
        if (distanceMeters <= 0.0 || speedMps <= 0.0 || !distanceMeters.isFinite() || !speedMps.isFinite()) {
            return null
        }

        // Above the walking threshold (10 km/h): do not count steps, but flush any prior walking window.
        if (speedMps > maxSpeedMps + SPEED_EPSILON_MPS) {
            return flush(nowMillis)
        }

        if (windowStartMillis == null) {
            windowStartMillis = maxOf(lastEmittedEndMillis, nowMillis)
        }

        val jitterMultiplier = if (strideJitterRatio > 0.0) {
            1.0 + (random.nextDouble() * 2.0 - 1.0) * strideJitterRatio
        } else {
            1.0
        }
        val effectiveStride = (strideMeters * jitterMultiplier).coerceAtLeast(MIN_STRIDE_METERS)
        fractionalSteps += distanceMeters / effectiveStride

        val start = windowStartMillis ?: nowMillis
        val elapsedMs = nowMillis - start
        val wholeSteps = floor(fractionalSteps).toLong()
        if (elapsedMs >= batchIntervalMs && wholeSteps >= 1L) {
            return emitBatch(wholeSteps = wholeSteps, nowMillis = nowMillis, keepRemainder = true)
        }
        return null
    }

    @Synchronized
    fun flush(nowMillis: Long): StepBatchRecord? {
        val wholeSteps = floor(fractionalSteps).toLong()
        if (wholeSteps < 1L) {
            windowStartMillis = null
            fractionalSteps = 0.0
            return null
        }
        return emitBatch(wholeSteps = wholeSteps, nowMillis = nowMillis, keepRemainder = false)
    }

    @Synchronized
    fun pendingWholeSteps(): Long {
        return floor(fractionalSteps).toLong().coerceAtLeast(0L)
    }

    @Synchronized
    fun reset() {
        fractionalSteps = 0.0
        windowStartMillis = null
    }

    private fun emitBatch(
        wholeSteps: Long,
        nowMillis: Long,
        keepRemainder: Boolean,
    ): StepBatchRecord {
        val rawStart = windowStartMillis ?: (nowMillis - minWindowDurationMs)
        val safeEnd = nowMillis
        val safeStart = minOf(rawStart, safeEnd - minWindowDurationMs)

        if (keepRemainder) {
            fractionalSteps = (fractionalSteps - wholeSteps).coerceAtLeast(0.0)
            windowStartMillis = safeEnd
        } else {
            fractionalSteps = 0.0
            windowStartMillis = null
        }
        lastEmittedEndMillis = maxOf(lastEmittedEndMillis, safeEnd)

        return StepBatchRecord(
            startTimeMillis = safeStart,
            endTimeMillis = safeEnd,
            steps = wholeSteps,
        )
    }

    companion object {
        const val MAX_WALKING_SPEED_KMH = 10.0
        const val MAX_WALKING_SPEED_MPS = MAX_WALKING_SPEED_KMH / 3.6
        const val DEFAULT_STRIDE_METERS = 0.72
        const val DEFAULT_BATCH_INTERVAL_MS = 30_000L
        const val MIN_WINDOW_DURATION_MS = 1_000L
        const val DEFAULT_STRIDE_JITTER_RATIO = 0.05
        private const val MIN_STRIDE_METERS = 0.35
        private const val SPEED_EPSILON_MPS = 1e-6
    }
}
