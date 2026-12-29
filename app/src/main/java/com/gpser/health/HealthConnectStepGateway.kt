package com.gpser.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

interface StepWriteGateway {
    fun checkAvailability(): HealthConnectAvailability
    suspend fun hasPermissions(): Boolean
    suspend fun writeSteps(record: StepBatchRecord): Result<Unit>
    suspend fun readTodayTotalSteps(): Result<Long>
}

class HealthConnectStepGateway(
    private val context: Context,
) : StepWriteGateway {

    private val client: HealthConnectClient by lazy {
        HealthConnectClient.getOrCreate(context.applicationContext)
    }

    override fun checkAvailability(): HealthConnectAvailability {
        return when (runCatching { HealthConnectClient.getSdkStatus(context) }.getOrDefault(HealthConnectClient.SDK_UNAVAILABLE)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.UPDATE_REQUIRED
            else -> HealthConnectAvailability.NOT_SUPPORTED
        }
    }

    override suspend fun hasPermissions(): Boolean {
        if (checkAvailability() != HealthConnectAvailability.AVAILABLE) {
            return false
        }
        return runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(REQUIRED_PERMISSIONS)
        }.getOrDefault(false)
    }

    override suspend fun writeSteps(record: StepBatchRecord): Result<Unit> {
        if (record.steps <= 0L) {
            return Result.success(Unit)
        }
        if (checkAvailability() != HealthConnectAvailability.AVAILABLE) {
            return Result.failure(IllegalStateException("Health Connect unavailable"))
        }
        return runCatching {
            val endInstant = Instant.ofEpochMilli(record.endTimeMillis)
            val rawStartInstant = Instant.ofEpochMilli(record.startTimeMillis)
            val startInstant = if (rawStartInstant.isBefore(endInstant)) {
                rawStartInstant
            } else {
                endInstant.minusSeconds(1)
            }
            val zoneRules = ZoneId.systemDefault().rules
            val stepsRecord = StepsRecord(
                startTime = startInstant,
                startZoneOffset = zoneRules.getOffset(startInstant),
                endTime = endInstant,
                endZoneOffset = zoneRules.getOffset(endInstant),
                count = record.steps,
                metadata = Metadata.manualEntry(),
            )
            client.insertRecords(listOf(stepsRecord))
            Unit
        }
    }

    override suspend fun readTodayTotalSteps(): Result<Long> {
        if (checkAvailability() != HealthConnectAvailability.AVAILABLE) {
            return Result.failure(IllegalStateException("Health Connect unavailable"))
        }
        return runCatching {
            val zoneId = ZoneId.systemDefault()
            val startOfDay = LocalDate.now(zoneId).atStartOfDay(zoneId).toInstant()
            val now = Instant.now()
            val response = client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startOfDay, now),
                ),
            )
            response[StepsRecord.COUNT_TOTAL] ?: 0L
        }
    }

    companion object {
        const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"

        val REQUIRED_PERMISSIONS: Set<String> = setOf(
            HealthPermission.getWritePermission(StepsRecord::class),
            HealthPermission.getReadPermission(StepsRecord::class),
        )

        fun createPermissionRequestContract() =
            PermissionController.createRequestPermissionResultContract()

        fun createInstallIntent(): Intent {
            val uri = Uri.parse(
                "market://details?id=$HEALTH_CONNECT_PACKAGE&url=healthconnect%3A%2F%2Fonboarding",
            )
            return Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.android.vending")
                putExtra("overlay", true)
                putExtra("callerId", "com.gpser")
            }
        }

        fun createSettingsIntent(): Intent {
            return Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
        }
    }
}
