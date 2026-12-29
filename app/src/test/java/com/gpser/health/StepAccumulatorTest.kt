package com.gpser.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StepAccumulatorTest {

    @Test
    fun emitsBatchAfterIntervalAtWalkingSpeed() {
        val accumulator = StepAccumulator(
            strideMeters = 0.72,
            batchIntervalMs = 30_000L,
            strideJitterRatio = 0.0,
        )

        val t0 = 1_700_000_000_000L
        assertNull(accumulator.recordMovement(distanceMeters = 14.4, speedMps = 1.6, nowMillis = t0))
        assertEquals(20L, accumulator.pendingWholeSteps())

        assertNull(accumulator.recordMovement(distanceMeters = 14.4, speedMps = 1.6, nowMillis = t0 + 15_000L))
        assertEquals(40L, accumulator.pendingWholeSteps())

        val batch = accumulator.recordMovement(distanceMeters = 7.2, speedMps = 1.6, nowMillis = t0 + 30_000L)
        assertNotNull(batch)
        assertEquals(t0, batch!!.startTimeMillis)
        assertEquals(t0 + 30_000L, batch.endTimeMillis)
        assertEquals(50L, batch.steps)
        assertEquals(0L, accumulator.pendingWholeSteps())
    }

    @Test
    fun countsAtExact10KmhAndIgnoresAbove10Kmh() {
        val accumulator = StepAccumulator(
            strideMeters = 0.72,
            batchIntervalMs = 30_000L,
            strideJitterRatio = 0.0,
        )
        val t0 = 1_700_000_000_000L

        // Exactly 10 km/h should be counted
        assertNull(
            accumulator.recordMovement(
                distanceMeters = 7.2,
                speedMps = 10.0 / 3.6,
                nowMillis = t0,
            ),
        )
        assertEquals(10L, accumulator.pendingWholeSteps())

        // Accelerating to 11 km/h flushes the prior walking window and ignores the high-speed distance
        val flushed = accumulator.recordMovement(
            distanceMeters = 30.0,
            speedMps = 11.0 / 3.6,
            nowMillis = t0 + 5_000L,
        )
        assertNotNull(flushed)
        assertEquals(10L, flushed!!.steps)
        assertEquals(t0, flushed.startTimeMillis)
        assertEquals(t0 + 5_000L, flushed.endTimeMillis)
        assertEquals(0L, accumulator.pendingWholeSteps())

        // Subsequent high-speed movement produces no steps
        assertNull(accumulator.recordMovement(distanceMeters = 100.0, speedMps = 20.0 / 3.6, nowMillis = t0 + 10_000L))
        assertEquals(0L, accumulator.pendingWholeSteps())
        assertNull(accumulator.flush(t0 + 15_000L))
    }

    @Test
    fun shortFlushGuaranteesNonZeroDurationWithoutFutureTimestamp() {
        val accumulator = StepAccumulator(
            strideMeters = 0.72,
            batchIntervalMs = 30_000L,
            minWindowDurationMs = 1_000L,
            strideJitterRatio = 0.0,
        )
        val t0 = 1_700_000_000_000L

        assertNull(accumulator.recordMovement(distanceMeters = 3.6, speedMps = 1.5, nowMillis = t0))
        val flushed = accumulator.flush(nowMillis = t0 + 250L)
        assertNotNull(flushed)
        assertEquals(5L, flushed!!.steps)
        assertEquals(t0 + 250L, flushed.endTimeMillis)
        assertTrue(flushed.startTimeMillis < flushed.endTimeMillis)
        assertEquals(1_000L, flushed.endTimeMillis - flushed.startTimeMillis)
    }

    @Test
    fun consecutiveBatchesNeverOverlap() {
        val accumulator = StepAccumulator(
            strideMeters = 1.0,
            batchIntervalMs = 10_000L,
            strideJitterRatio = 0.0,
        )
        val t0 = 1_700_000_000_000L

        assertNull(accumulator.recordMovement(5.5, 1.5, t0))
        val first = accumulator.recordMovement(5.0, 1.5, t0 + 10_000L)
        assertNotNull(first)
        assertEquals(10L, first!!.steps)
        assertEquals(t0, first.startTimeMillis)
        assertEquals(t0 + 10_000L, first.endTimeMillis)

        // Remainder 0.5 + 9.5 = 10 steps in next batch
        val second = accumulator.recordMovement(9.5, 1.5, t0 + 20_000L)
        assertNotNull(second)
        assertEquals(10L, second!!.steps)
        assertTrue(second.startTimeMillis >= first.endTimeMillis)
        assertEquals(t0 + 10_000L, second.startTimeMillis)
        assertEquals(t0 + 20_000L, second.endTimeMillis)
    }

    @Test
    fun ignoresInvalidOrNonPositiveInputs() {
        val accumulator = StepAccumulator(strideJitterRatio = 0.0)
        val t0 = 1_700_000_000_000L

        assertNull(accumulator.recordMovement(0.0, 1.5, t0))
        assertNull(accumulator.recordMovement(-5.0, 1.5, t0))
        assertNull(accumulator.recordMovement(5.0, 0.0, t0))
        assertNull(accumulator.recordMovement(Double.NaN, 1.5, t0))
        assertNull(accumulator.recordMovement(5.0, Double.POSITIVE_INFINITY, t0))
        assertEquals(0L, accumulator.pendingWholeSteps())
    }
}
