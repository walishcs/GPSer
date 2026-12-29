package com.gpser.health

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class StepSyncStore {
    private val _status = MutableStateFlow(StepSyncStatus())
    val status: StateFlow<StepSyncStatus> = _status.asStateFlow()

    fun update(transform: (StepSyncStatus) -> StepSyncStatus) {
        _status.update(transform)
    }

    fun resetSessionCounters() {
        _status.update {
            it.copy(
                sessionWrittenSteps = 0L,
                pendingSteps = 0L,
                lastError = null,
            )
        }
    }

    companion object {
        val instance: StepSyncStore by lazy { StepSyncStore() }
    }
}

class StepSyncCoordinator(
    private val gateway: StepWriteGateway,
    private val accumulator: StepAccumulator = StepAccumulator(),
    private val store: StepSyncStore = StepSyncStore.instance,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val writeMutex = Mutex()

    @Volatile
    private var enabled: Boolean = false

    fun isEnabled(): Boolean = enabled

    suspend fun setEnabled(isEnabled: Boolean) {
        if (!isEnabled && enabled) {
            flush()
        }
        enabled = isEnabled
        val availability = gateway.checkAvailability()
        val granted = if (availability == HealthConnectAvailability.AVAILABLE) {
            gateway.hasPermissions()
        } else {
            false
        }
        store.update {
            it.copy(
                enabled = isEnabled,
                availability = availability,
                permissionsGranted = granted,
                pendingSteps = accumulator.pendingWholeSteps(),
                lastError = if (!isEnabled) null else it.lastError,
            )
        }
        if (!isEnabled) {
            accumulator.reset()
            store.update { it.copy(pendingSteps = 0L) }
        }
    }

    suspend fun refreshStatus(readTodaySteps: Boolean = true) {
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
        store.update { current ->
            current.copy(
                availability = availability,
                permissionsGranted = granted,
                todayTotalSteps = todaySteps ?: if (!granted) null else current.todayTotalSteps,
                lastError = if (granted) null else current.lastError,
            )
        }
    }

    suspend fun onMovement(
        distanceMeters: Double,
        speedMps: Double,
        nowMillis: Long = nowProvider(),
    ) {
        if (!enabled) {
            return
        }
        val batch = accumulator.recordMovement(
            distanceMeters = distanceMeters,
            speedMps = speedMps,
            nowMillis = nowMillis,
        )
        store.update { it.copy(pendingSteps = accumulator.pendingWholeSteps()) }
        if (batch != null) {
            writeBatch(batch)
        }
    }

    suspend fun flush(nowMillis: Long = nowProvider()) {
        val batch = accumulator.flush(nowMillis)
        store.update { it.copy(pendingSteps = accumulator.pendingWholeSteps()) }
        if (batch != null && enabled) {
            writeBatch(batch)
        }
    }

    fun resetSession() {
        accumulator.reset()
        store.resetSessionCounters()
    }

    private suspend fun writeBatch(batch: StepBatchRecord) {
        writeMutex.withLock {
            if (!enabled || batch.steps <= 0L) {
                return
            }
            val result = gateway.writeSteps(batch)
            result.onSuccess {
                store.update { current ->
                    current.copy(
                        availability = HealthConnectAvailability.AVAILABLE,
                        permissionsGranted = true,
                        sessionWrittenSteps = current.sessionWrittenSteps + batch.steps,
                        todayTotalSteps = current.todayTotalSteps?.plus(batch.steps),
                        pendingSteps = accumulator.pendingWholeSteps(),
                        lastSyncAtMillis = batch.endTimeMillis,
                        lastError = null,
                    )
                }
            }.onFailure { error ->
                val permissionLost = error is SecurityException
                store.update { current ->
                    current.copy(
                        permissionsGranted = if (permissionLost) false else current.permissionsGranted,
                        pendingSteps = accumulator.pendingWholeSteps(),
                        lastError = error.message ?: error::class.java.simpleName,
                    )
                }
            }
        }
    }
}
