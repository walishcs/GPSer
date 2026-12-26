package com.gpser.service

import com.gpser.model.TravelMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class JoystickVector(
    val bearingDegrees: Double = 0.0,
    val magnitude: Float = 0f,
    val travelMode: TravelMode = TravelMode.WALK,
) {
    val isActive: Boolean
        get() = magnitude > ACTIVE_THRESHOLD

    companion object {
        const val ACTIVE_THRESHOLD = 0.06f
    }
}

object JoystickInputBridge {
    private val _vector = MutableStateFlow(JoystickVector())
    val vector: StateFlow<JoystickVector> = _vector.asStateFlow()

    private val _overlayRunning = MutableStateFlow(false)
    val overlayRunning: StateFlow<Boolean> = _overlayRunning.asStateFlow()

    fun updateVector(bearingDegrees: Double, magnitude: Float, travelMode: TravelMode) {
        val clampedMag = magnitude.coerceIn(0f, 1f)
        val normalizedBearing = ((bearingDegrees % 360.0) + 360.0) % 360.0
        _vector.value = JoystickVector(
            bearingDegrees = normalizedBearing,
            magnitude = if (clampedMag <= JoystickVector.ACTIVE_THRESHOLD) 0f else clampedMag,
            travelMode = travelMode,
        )
    }

    fun updateTravelMode(travelMode: TravelMode) {
        _vector.value = _vector.value.copy(travelMode = travelMode)
    }

    fun release() {
        _vector.value = _vector.value.copy(magnitude = 0f)
    }

    fun setOverlayRunning(running: Boolean) {
        _overlayRunning.value = running
        if (!running) {
            release()
        }
    }
}

internal fun moveCoordinateByMeters(
    latitude: Double,
    longitude: Double,
    bearingDegrees: Double,
    distanceMeters: Double,
): Pair<Double, Double> {
    if (distanceMeters <= 0.0) {
        return latitude to longitude
    }
    val earthRadiusMeters = 6_371_000.0
    val angularDistance = distanceMeters / earthRadiusMeters
    val bearingRad = Math.toRadians(bearingDegrees)
    val lat1 = Math.toRadians(latitude)
    val lon1 = Math.toRadians(longitude)

    val sinLat1 = sin(lat1)
    val cosLat1 = cos(lat1)
    val sinAd = sin(angularDistance)
    val cosAd = cos(angularDistance)

    val lat2 = asin((sinLat1 * cosAd + cosLat1 * sinAd * cos(bearingRad)).coerceIn(-1.0, 1.0))
    val lon2 = lon1 + atan2(
        sin(bearingRad) * sinAd * cosLat1,
        cosAd - sinLat1 * sin(lat2),
    )

    val nextLat = Math.toDegrees(lat2).coerceIn(-89.999, 89.999)
    var nextLon = Math.toDegrees(lon2)
    while (nextLon > 180.0) nextLon -= 360.0
    while (nextLon < -180.0) nextLon += 360.0
    return nextLat to nextLon
}
