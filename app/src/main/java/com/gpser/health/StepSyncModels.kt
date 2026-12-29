package com.gpser.health

enum class HealthConnectAvailability {
    AVAILABLE,
    UPDATE_REQUIRED,
    NOT_SUPPORTED,
}

data class StepBatchRecord(
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val steps: Long,
)

data class StepSyncStatus(
    val enabled: Boolean = false,
    val availability: HealthConnectAvailability = HealthConnectAvailability.NOT_SUPPORTED,
    val permissionsGranted: Boolean = false,
    val todayTotalSteps: Long? = null,
    val sessionWrittenSteps: Long = 0L,
    val pendingSteps: Long = 0L,
    val lastSyncAtMillis: Long? = null,
    val lastError: String? = null,
) {
    val isReadyToSync: Boolean
        get() = enabled && availability == HealthConnectAvailability.AVAILABLE && permissionsGranted
}
