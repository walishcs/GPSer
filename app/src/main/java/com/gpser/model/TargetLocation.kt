package com.gpser.model

data class TargetLocation(
    val name: String,
    val latitude: Double,
    val longitude: Double,
) {
    fun isValid(): Boolean {
        return latitude in -90.0..90.0 && longitude in -180.0..180.0
    }
}

val DEFAULT_TARGET = TargetLocation(
    name = "台北 101",
    latitude = 25.033964,
    longitude = 121.564472,
)

const val UPDATE_INTERVAL_MS = 1_000L
const val STATIONARY_UPDATE_INTERVAL_MS = 2_500L
const val MOVING_UPDATE_INTERVAL_MS = 900L
const val ENHANCED_UPDATE_INTERVAL_MS = STATIONARY_UPDATE_INTERVAL_MS
const val ENHANCED_STARTUP_BURST_INTERVAL_MS = 150L
const val ENHANCED_STARTUP_BURST_COUNT = 12
const val ENHANCED_JITTER_RADIUS_METERS = 6.0
const val THIRD_PARTY_COMPATIBILITY_WARMUP_MS = 15_000L
const val THIRD_PARTY_COMPATIBILITY_INTERVAL_MS = 600L
const val THIRD_PARTY_RECOVERY_BURST_COUNT = 8
