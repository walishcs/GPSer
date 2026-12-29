package com.gpser.health

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StepSyncCoordinatorTest {

    private class FakeStepWriteGateway(
        var availability: HealthConnectAvailability = HealthConnectAvailability.AVAILABLE,
        var granted: Boolean = true,
        var todaySteps: Long = 1_000L,
        var writeError: Throwable? = null,
    ) : StepWriteGateway {
        val writtenBatches = mutableListOf<StepBatchRecord>()

        override fun checkAvailability(): HealthConnectAvailability = availability

        override suspend fun hasPermissions(): Boolean = granted

        override suspend fun writeSteps(record: StepBatchRecord): Result<Unit> {
            writeError?.let { return Result.failure(it) }
            writtenBatches.add(record)
            todaySteps += record.steps
            return Result.success(Unit)
        }

        override suspend fun readTodayTotalSteps(): Result<Long> = Result.success(todaySteps)
    }

    @Test
    fun writesBatchesWhenEnabledAndUpdatesStatus() = runTest {
        val gateway = FakeStepWriteGateway(todaySteps = 500L)
        val store = StepSyncStore()
        var now = 1_700_000_000_000L
        val coordinator = StepSyncCoordinator(
            gateway = gateway,
            accumulator = StepAccumulator(
                strideMeters = 0.72,
                batchIntervalMs = 30_000L,
                strideJitterRatio = 0.0,
            ),
            store = store,
            nowProvider = { now },
        )

        coordinator.setEnabled(true)
        coordinator.refreshStatus(readTodaySteps = true)
        assertEquals(500L, store.status.value.todayTotalSteps)

        coordinator.onMovement(distanceMeters = 14.4, speedMps = 1.6, nowMillis = now)
        assertEquals(20L, store.status.value.pendingSteps)
        assertEquals(0, gateway.writtenBatches.size)

        now += 30_000L
        coordinator.onMovement(distanceMeters = 7.2, speedMps = 1.6, nowMillis = now)
        assertEquals(1, gateway.writtenBatches.size)
        assertEquals(30L, gateway.writtenBatches.first().steps)
        assertEquals(30L, store.status.value.sessionWrittenSteps)
        assertEquals(530L, store.status.value.todayTotalSteps)
        assertEquals(0L, store.status.value.pendingSteps)
        assertNull(store.status.value.lastError)
    }

    @Test
    fun flushesPendingStepsWhenDisabled() = runTest {
        val gateway = FakeStepWriteGateway(todaySteps = 200L)
        val store = StepSyncStore()
        var now = 1_700_000_000_000L
        val coordinator = StepSyncCoordinator(
            gateway = gateway,
            accumulator = StepAccumulator(
                strideMeters = 1.0,
                batchIntervalMs = 30_000L,
                strideJitterRatio = 0.0,
            ),
            store = store,
            nowProvider = { now },
        )

        coordinator.setEnabled(true)
        coordinator.onMovement(distanceMeters = 12.0, speedMps = 1.5, nowMillis = now)
        assertEquals(0, gateway.writtenBatches.size)

        now += 5_000L
        coordinator.setEnabled(false)
        assertEquals(1, gateway.writtenBatches.size)
        assertEquals(12L, gateway.writtenBatches.first().steps)
        assertFalse(store.status.value.enabled)
        assertEquals(0L, store.status.value.pendingSteps)
    }

    @Test
    fun ignoresMovementWhenDisabled() = runTest {
        val gateway = FakeStepWriteGateway()
        val store = StepSyncStore()
        val coordinator = StepSyncCoordinator(
            gateway = gateway,
            accumulator = StepAccumulator(strideMeters = 1.0, batchIntervalMs = 1_000L, strideJitterRatio = 0.0),
            store = store,
        )

        coordinator.onMovement(distanceMeters = 50.0, speedMps = 1.5, nowMillis = 1_000L)
        coordinator.flush(nowMillis = 5_000L)
        assertTrue(gateway.writtenBatches.isEmpty())
        assertEquals(0L, store.status.value.sessionWrittenSteps)
    }

    @Test
    fun handlesSecurityExceptionWithoutCrashing() = runTest {
        val gateway = FakeStepWriteGateway(
            writeError = SecurityException("Permission revoked"),
        )
        val store = StepSyncStore()
        val coordinator = StepSyncCoordinator(
            gateway = gateway,
            accumulator = StepAccumulator(strideMeters = 1.0, batchIntervalMs = 5_000L, strideJitterRatio = 0.0),
            store = store,
        )

        coordinator.setEnabled(true)
        coordinator.onMovement(distanceMeters = 10.0, speedMps = 1.5, nowMillis = 1_000L)
        coordinator.flush(nowMillis = 6_000L)

        assertFalse(store.status.value.permissionsGranted)
        assertNotNull(store.status.value.lastError)
        assertEquals(0L, store.status.value.sessionWrittenSteps)
    }
}
