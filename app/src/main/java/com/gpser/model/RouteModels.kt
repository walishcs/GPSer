package com.gpser.model

import java.util.UUID

enum class TravelMode {
    WALK,
    BIKE,
    SCOOTER,
    CAR,
    TURBO,
    HYPER_200,
    HYPER_300,
    HYPER_500,
    HYPER_800,
    HYPER_1000,
    ;

    val isHyper: Boolean
        get() = when (this) {
            HYPER_200,
            HYPER_300,
            HYPER_500,
            HYPER_800,
            HYPER_1000 -> true

            WALK,
            BIKE,
            SCOOTER,
            CAR,
            TURBO -> false
        }

    val approxKmh: Int
        get() = when (this) {
            WALK -> 6
            BIKE -> 20
            SCOOTER -> 50
            CAR -> 80
            TURBO -> 150
            HYPER_200 -> 200
            HYPER_300 -> 300
            HYPER_500 -> 500
            HYPER_800 -> 800
            HYPER_1000 -> 1000
        }

    companion object {
        val standardModes: List<TravelMode> = listOf(WALK, BIKE, SCOOTER, CAR, TURBO)
        val hyperModes: List<TravelMode> = listOf(HYPER_200, HYPER_300, HYPER_500, HYPER_800, HYPER_1000)
    }
}

enum class RouteInputMode {
    HAND_DRAW,
    PIN_POINTS,
}

enum class RouteSource {
    OSRM,
    MANUAL,
    DIRECT_FALLBACK,
}

data class RoutePoint(
    val lat: Double,
    val lng: Double,
    val ts: Long,
) {
    fun toTarget(name: String): TargetLocation {
        return TargetLocation(
            name = name,
            latitude = lat,
            longitude = lng,
        )
    }
}

data class PlannedRoute(
    val id: String = UUID.randomUUID().toString(),
    val points: List<RoutePoint>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val source: RouteSource,
    val mode: TravelMode,
)

data class RouteProgress(
    val traveledMeters: Double,
    val remainingMeters: Double,
    val remainingSeconds: Double,
    val percent: Double,
)

data class SpeedProfile(
    val minSpeedMps: Double,
    val maxSpeedMps: Double,
    val avgSpeedMps: Double,
    val minPauseIntervalSeconds: Int,
    val maxPauseIntervalSeconds: Int,
    val minPauseDurationSeconds: Int,
    val maxPauseDurationSeconds: Int,
) {
    companion object {
        fun from(mode: TravelMode): SpeedProfile {
            return when (mode) {
                TravelMode.WALK -> SpeedProfile(
                    minSpeedMps = 1.3,
                    maxSpeedMps = 2.0,
                    avgSpeedMps = 1.67,
                    minPauseIntervalSeconds = 45,
                    maxPauseIntervalSeconds = 120,
                    minPauseDurationSeconds = 2,
                    maxPauseDurationSeconds = 6,
                )

                TravelMode.BIKE -> SpeedProfile(
                    minSpeedMps = 4.5,
                    maxSpeedMps = 6.7,
                    avgSpeedMps = 5.56,
                    minPauseIntervalSeconds = 80,
                    maxPauseIntervalSeconds = 200,
                    minPauseDurationSeconds = 1,
                    maxPauseDurationSeconds = 3,
                )

                TravelMode.SCOOTER -> SpeedProfile(
                    minSpeedMps = 11.5,
                    maxSpeedMps = 16.5,
                    avgSpeedMps = 13.89,
                    minPauseIntervalSeconds = 85,
                    maxPauseIntervalSeconds = 210,
                    minPauseDurationSeconds = 1,
                    maxPauseDurationSeconds = 3,
                )

                TravelMode.CAR -> SpeedProfile(
                    minSpeedMps = 18.0,
                    maxSpeedMps = 26.5,
                    avgSpeedMps = 22.22,
                    minPauseIntervalSeconds = 100,
                    maxPauseIntervalSeconds = 240,
                    minPauseDurationSeconds = 1,
                    maxPauseDurationSeconds = 4,
                )

                TravelMode.TURBO -> SpeedProfile(
                    minSpeedMps = 36.0,
                    maxSpeedMps = 47.0,
                    avgSpeedMps = 41.67,
                    minPauseIntervalSeconds = 180,
                    maxPauseIntervalSeconds = 360,
                    minPauseDurationSeconds = 0,
                    maxPauseDurationSeconds = 1,
                )

                TravelMode.HYPER_200 -> SpeedProfile(
                    minSpeedMps = 50.0,
                    maxSpeedMps = 61.1,
                    avgSpeedMps = 55.56,
                    minPauseIntervalSeconds = 240,
                    maxPauseIntervalSeconds = 480,
                    minPauseDurationSeconds = 0,
                    maxPauseDurationSeconds = 0,
                )

                TravelMode.HYPER_300 -> SpeedProfile(
                    minSpeedMps = 76.0,
                    maxSpeedMps = 90.5,
                    avgSpeedMps = 83.33,
                    minPauseIntervalSeconds = 240,
                    maxPauseIntervalSeconds = 480,
                    minPauseDurationSeconds = 0,
                    maxPauseDurationSeconds = 0,
                )

                TravelMode.HYPER_500 -> SpeedProfile(
                    minSpeedMps = 128.0,
                    maxSpeedMps = 150.0,
                    avgSpeedMps = 138.89,
                    minPauseIntervalSeconds = 300,
                    maxPauseIntervalSeconds = 600,
                    minPauseDurationSeconds = 0,
                    maxPauseDurationSeconds = 0,
                )

                TravelMode.HYPER_800 -> SpeedProfile(
                    minSpeedMps = 206.0,
                    maxSpeedMps = 238.0,
                    avgSpeedMps = 222.22,
                    minPauseIntervalSeconds = 300,
                    maxPauseIntervalSeconds = 600,
                    minPauseDurationSeconds = 0,
                    maxPauseDurationSeconds = 0,
                )

                TravelMode.HYPER_1000 -> SpeedProfile(
                    minSpeedMps = 260.0,
                    maxSpeedMps = 296.0,
                    avgSpeedMps = 277.78,
                    minPauseIntervalSeconds = 300,
                    maxPauseIntervalSeconds = 600,
                    minPauseDurationSeconds = 0,
                    maxPauseDurationSeconds = 0,
                )
            }
        }
    }
}

sealed class PlannedRouteState {
    data object Idle : PlannedRouteState()
    data object Loading : PlannedRouteState()
    data class Ready(val route: PlannedRoute) : PlannedRouteState()
    data class Error(val message: String) : PlannedRouteState()
}

data class SavedRouteSummary(
    val id: String,
    val name: String,
    val travelMode: TravelMode,
    val inputMode: RouteInputMode,
    val snapToRoad: Boolean,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val updatedAt: Long,
)

data class SavedRouteDetail(
    val summary: SavedRouteSummary,
    val points: List<RoutePoint>,
)

data class RecentRouteSelection(
    val routeId: String,
    val routeName: String,
    val selectedAt: Long,
)

