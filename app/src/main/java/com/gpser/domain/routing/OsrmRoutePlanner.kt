package com.gpser.domain.routing

import com.gpser.location.distanceMeters
import com.gpser.model.PlannedRoute
import com.gpser.model.RoutePoint
import com.gpser.model.RouteSource
import com.gpser.model.SpeedProfile
import com.gpser.model.TargetLocation
import com.gpser.model.TravelMode
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class OsrmHttpException(
    val statusCode: Int,
    val osrmCode: String? = null,
    message: String,
) : IllegalStateException(message) {
    val isRetryable: Boolean
        get() = statusCode == 429 || statusCode in 500..599
}

class OsrmRoutePlanner(
    private val remote: OsrmRemote = createDefaultOsrmRemote(),
    private val routeIdProvider: () -> String = { UUID.randomUUID().toString() },
    private val allowDirectFallback: Boolean = false,
    private val retryDelayMs: Long = 450L,
    private val cacheTtlMillis: Long = 5 * 60 * 1000L,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) : RoutePlanner {

    private data class CachedRoute(
        val storedAtMillis: Long,
        val points: List<RoutePoint>,
        val distanceMeters: Double,
        val durationSeconds: Double,
    )

    private val routeCache = LinkedHashMap<String, CachedRoute>()

    override suspend fun planPointToPoint(
        start: TargetLocation,
        end: TargetLocation,
        mode: TravelMode,
    ): PlannedRoute {
        val now = clockMillis()
        val points = listOf(
            RoutePoint(start.latitude, start.longitude, now),
            RoutePoint(end.latitude, end.longitude, now),
        )
        return plan(points = points, mode = mode)
    }

    override suspend fun planViaWaypoints(points: List<RoutePoint>, mode: TravelMode): PlannedRoute {
        return plan(points = points, mode = mode)
    }

    override suspend fun snapHandDrawn(points: List<RoutePoint>, mode: TravelMode): PlannedRoute {
        return plan(points = points, mode = mode)
    }

    private suspend fun plan(points: List<RoutePoint>, mode: TravelMode): PlannedRoute {
        if (points.size < 2) {
            throw IllegalStateException("路線點不足，請至少選擇兩個點")
        }
        val profile = mode.toOsrmProfile()
        val cacheKey = buildCacheKey(profile = profile, points = points)
        val now = clockMillis()

        val cached = synchronized(routeCache) {
            routeCache[cacheKey]?.takeIf { now - it.storedAtMillis <= cacheTtlMillis }
        }
        if (cached != null) {
            return PlannedRoute(
                id = routeIdProvider(),
                points = cached.points.map { it.copy(ts = now) },
                distanceMeters = cached.distanceMeters,
                durationSeconds = cached.durationSeconds,
                source = RouteSource.OSRM,
                mode = mode,
            )
        }

        val response = runCatching {
            fetchWithRetry(profile = profile, points = points)
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            if (allowDirectFallback) {
                return buildDirectFallbackRoute(points = points, mode = mode, now = now)
            }
            throw IllegalStateException(error.toFriendlyMessage())
        }

        if (response.code != "Ok") {
            if (allowDirectFallback) {
                return buildDirectFallbackRoute(points = points, mode = mode, now = now)
            }
            val message = response.message.orEmpty().ifBlank { "找不到可行路線" }
            throw IllegalStateException(message)
        }
        val firstRoute = response.routes.firstOrNull() ?: run {
            if (allowDirectFallback) {
                return buildDirectFallbackRoute(points = points, mode = mode, now = now)
            }
            throw IllegalStateException("找不到可行路線")
        }
        val distance = firstRoute.distanceMeters
        val duration = firstRoute.durationSeconds

        val parsedPoints = firstRoute.points.map { point ->
            point.copy(ts = now)
        }

        if (parsedPoints.size < 2) {
            if (allowDirectFallback) {
                return buildDirectFallbackRoute(points = points, mode = mode, now = now)
            }
            throw IllegalStateException("路線解析失敗，請稍後重試")
        }

        synchronized(routeCache) {
            routeCache[cacheKey] = CachedRoute(
                storedAtMillis = now,
                points = parsedPoints,
                distanceMeters = distance,
                durationSeconds = duration,
            )
            if (routeCache.size > MAX_CACHE_ENTRIES) {
                val oldestKey = routeCache.entries.minByOrNull { it.value.storedAtMillis }?.key
                if (oldestKey != null) {
                    routeCache.remove(oldestKey)
                }
            }
        }

        return PlannedRoute(
            id = routeIdProvider(),
            points = parsedPoints,
            distanceMeters = distance,
            durationSeconds = duration,
            source = RouteSource.OSRM,
            mode = mode,
        )
    }

    private suspend fun fetchWithRetry(profile: String, points: List<RoutePoint>): OsrmRouteResponse {
        return runCatching {
            remote.route(profile = profile, points = points)
        }.recoverCatching { err ->
            if (err is CancellationException) throw err
            if (err.isRetryableRoutingFailure()) {
                if (retryDelayMs > 0L) {
                    delay(retryDelayMs)
                }
                remote.route(profile = profile, points = points)
            } else {
                throw err
            }
        }.getOrThrow()
    }

    private fun buildDirectFallbackRoute(
        points: List<RoutePoint>,
        mode: TravelMode,
        now: Long,
    ): PlannedRoute {
        val interpolated = mutableListOf<RoutePoint>()
        var totalDistance = 0.0
        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            val segDist = distanceMeters(a.lat, a.lng, b.lat, b.lng)
            totalDistance += segDist
            val segments = (segDist / DIRECT_SEGMENT_STEP_METERS).toInt().coerceIn(1, MAX_DIRECT_SUBSEGMENTS)
            if (i == 0) {
                interpolated += RoutePoint(a.lat, a.lng, now)
            }
            for (step in 1..segments) {
                val t = step.toDouble() / segments.toDouble()
                interpolated += RoutePoint(
                    lat = a.lat + (b.lat - a.lat) * t,
                    lng = a.lng + (b.lng - a.lng) * t,
                    ts = now,
                )
            }
        }
        val avgSpeed = SpeedProfile.from(mode).avgSpeedMps.coerceAtLeast(0.5)
        return PlannedRoute(
            id = routeIdProvider(),
            points = interpolated,
            distanceMeters = totalDistance,
            durationSeconds = totalDistance / avgSpeed,
            source = RouteSource.DIRECT_FALLBACK,
            mode = mode,
        )
    }

    private fun buildCacheKey(profile: String, points: List<RoutePoint>): String {
        val coords = points.joinToString("|") { p ->
            String.format(Locale.US, "%.5f,%.5f", p.lat, p.lng)
        }
        return "$profile:$coords"
    }

    companion object {
        private const val MAX_CACHE_ENTRIES = 32
        private const val DIRECT_SEGMENT_STEP_METERS = 80.0
        private const val MAX_DIRECT_SUBSEGMENTS = 64

        fun createDefaultOsrmRemote(): OsrmRemote {
            return FallbackOsrmRemote(
                remotes = listOf(
                    OsmDeOsrmRemote(),
                    HttpOsrmRemote(baseUrl = "https://router.project-osrm.org"),
                ),
            )
        }
    }
}

interface OsrmRemote {
    suspend fun route(profile: String, points: List<RoutePoint>): OsrmRouteResponse
}

data class OsrmRouteResponse(
    val code: String,
    val message: String? = null,
    val routes: List<OsrmRouteData> = emptyList(),
)

data class OsrmRouteData(
    val distanceMeters: Double,
    val durationSeconds: Double,
    val points: List<RoutePoint>,
)

class FallbackOsrmRemote(
    private val remotes: List<OsrmRemote>,
) : OsrmRemote {
    override suspend fun route(profile: String, points: List<RoutePoint>): OsrmRouteResponse {
        var lastError: Throwable? = null
        for (remote in remotes) {
            val result = runCatching { remote.route(profile = profile, points = points) }
            val response = result.getOrNull()
            if (response != null) {
                if (response.code == "Ok" && response.routes.isNotEmpty()) {
                    return response
                }
                lastError = IllegalStateException(response.message.orEmpty().ifBlank { "找不到可行路線" })
                continue
            }
            val err = result.exceptionOrNull()
            if (err is CancellationException) throw err
            lastError = err
        }
        throw lastError ?: IllegalStateException("找不到可行路線")
    }
}

class OsmDeOsrmRemote(
    private val baseHost: String = "https://routing.openstreetmap.de",
) : OsrmRemote {
    override suspend fun route(profile: String, points: List<RoutePoint>): OsrmRouteResponse {
        val routedSegment = when (profile) {
            "foot" -> "routed-foot"
            "bike" -> "routed-bike"
            else -> "routed-car"
        }
        val delegate = HttpOsrmRemote(baseUrl = "$baseHost/$routedSegment")
        return delegate.route(profile = profile, points = points)
    }
}

class HttpOsrmRemote(
    private val baseUrl: String = "https://router.project-osrm.org",
) : OsrmRemote {

    override suspend fun route(profile: String, points: List<RoutePoint>): OsrmRouteResponse = withContext(Dispatchers.IO) {
        val coordinatePairs = points.joinToString(";") { point ->
            "${point.lng},${point.lat}"
        }
        val url = "$baseUrl/route/v1/$profile/$coordinatePairs?overview=full&geometries=geojson&steps=false"
        val connection = (java.net.URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "GPSer/1.0 (Android)")
        }

        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                val errBody = runCatching {
                    connection.errorStream?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                val parsedErr = errBody?.let { parseErrorBody(it) }
                val osrmCode = parsedErr?.first
                val friendly = when {
                    osrmCode == "NoRoute" || osrmCode == "NoSegment" -> "兩點間沒有可行道路"
                    code == 429 -> "路線服務目前忙碌中，請稍後重試"
                    code in 500..599 -> "路線服務暫時異常（HTTP $code），請稍後重試"
                    else -> "OSRM 服務異常：HTTP $code"
                }
                throw OsrmHttpException(
                    statusCode = code,
                    osrmCode = osrmCode,
                    message = friendly,
                )
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            parseResponse(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseErrorBody(body: String): Pair<String?, String?>? {
        return runCatching {
            val root = JSONObject(body)
            root.optString("code").takeIf { it.isNotBlank() } to
                root.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun parseResponse(body: String): OsrmRouteResponse {
        val root = JSONObject(body)
        val routesArray = root.optJSONArray("routes") ?: JSONArray()
        val routes = buildList {
            for (index in 0 until routesArray.length()) {
                val item = routesArray.optJSONObject(index) ?: continue
                val distance = item.optDouble("distance", 0.0)
                val duration = item.optDouble("duration", 0.0)
                val geometry = item.optJSONObject("geometry")
                val coordinates = geometry?.optJSONArray("coordinates") ?: JSONArray()
                val points = buildList {
                    for (i in 0 until coordinates.length()) {
                        val pair = coordinates.optJSONArray(i) ?: continue
                        if (pair.length() < 2) {
                            continue
                        }
                        val lng = pair.optDouble(0, Double.NaN)
                        val lat = pair.optDouble(1, Double.NaN)
                        if (!lat.isNaN() && !lng.isNaN()) {
                            add(RoutePoint(lat = lat, lng = lng, ts = 0L))
                        }
                    }
                }
                add(
                    OsrmRouteData(
                        distanceMeters = distance,
                        durationSeconds = duration,
                        points = points,
                    ),
                )
            }
        }
        return OsrmRouteResponse(
            code = root.optString("code"),
            message = root.optString("message"),
            routes = routes,
        )
    }
}

private fun Throwable.isRetryableRoutingFailure(): Boolean {
    return this is SocketTimeoutException ||
        this is UnknownHostException ||
        (this is OsrmHttpException && this.isRetryable)
}

private fun TravelMode.toOsrmProfile(): String {
    return when (this) {
        TravelMode.WALK -> "foot"
        TravelMode.BIKE -> "bike"
        TravelMode.SCOOTER,
        TravelMode.CAR,
        TravelMode.TURBO,
        TravelMode.HYPER_200,
        TravelMode.HYPER_300,
        TravelMode.HYPER_500,
        TravelMode.HYPER_800,
        TravelMode.HYPER_1000 -> "driving"
    }
}

private fun Throwable.toFriendlyMessage(): String {
    return when (this) {
        is SocketTimeoutException -> "路線服務逾時，請稍後重試"
        is UnknownHostException -> "網路無法連線，請檢查網路後重試"
        is OsrmHttpException -> message ?: "路線服務暫時異常，請稍後重試"
        is IllegalStateException -> message ?: "找不到可行路線"
        else -> message ?: "路線規劃失敗，請稍後重試"
    }
}
