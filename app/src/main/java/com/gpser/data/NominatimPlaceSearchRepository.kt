package com.gpser.data

import com.gpser.model.PlaceSuggestion
import com.gpser.util.AppSessionMetrics
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class NominatimPlaceSearchRepository(
    private val remote: PlaceSearchRemote = NominatimRemoteClient(),
    private val cacheTtlMillis: Long = 5 * 60 * 1000L,
) : PlaceSearchRepository {

    private val cache = LinkedHashMap<String, CacheEntry>()

    override suspend fun autocomplete(query: String): List<PlaceSuggestion> {
        val normalized = query.trim().lowercase()
        if (normalized.length < 2) {
            return emptyList()
        }

        val now = System.currentTimeMillis()
        val cached = synchronized(cache) { cache[normalized] }
        if (cached != null && now - cached.timestamp <= cacheTtlMillis) {
            return cached.suggestions
        }

        AppSessionMetrics.increaseSearchRequests()
        val suggestions = runCatching {
            withContext(Dispatchers.IO) {
                remote.search(query)
            }.take(5)
        }.getOrElse { throwable ->
            if (throwable is CancellationException) throw throwable
            throw IllegalStateException(resolveFriendlyMessage(throwable))
        }

        synchronized(cache) {
            cache[normalized] = CacheEntry(now, suggestions)
            if (cache.size > 30) {
                val oldestKey = cache.entries.minByOrNull { it.value.timestamp }?.key
                if (oldestKey != null) {
                    cache.remove(oldestKey)
                }
            }
        }

        return suggestions
    }

    interface PlaceSearchRemote {
        suspend fun search(query: String): List<PlaceSuggestion>
    }

    private data class CacheEntry(
        val timestamp: Long,
        val suggestions: List<PlaceSuggestion>,
    )

    private fun resolveFriendlyMessage(throwable: Throwable): String {
        return when (throwable) {
            is SocketTimeoutException -> "搜尋逾時，請檢查網路後重試"
            is UnknownHostException -> "網路無法連線，請檢查連線後重試"
            is IllegalStateException -> {
                val message = throwable.message.orEmpty()
                if (message.contains("HTTP 400")) {
                    "請求參數異常，請換個關鍵字再試"
                } else if (message.contains("HTTP 403") || message.contains("HTTP 429")) {
                    "搜尋服務目前忙碌中，請稍後重試"
                } else {
                    message.ifBlank { "搜尋失敗，請稍後再試" }
                }
            }
            else -> throwable.message ?: "搜尋失敗，請稍後再試"
        }
    }
}

class NominatimRemoteClient(
    private val endpoint: String = "https://nominatim.openstreetmap.org/search",
    private val userAgent: String = "GPSer/1.0 (Android)",
) : NominatimPlaceSearchRepository.PlaceSearchRemote {

    override suspend fun search(query: String): List<PlaceSuggestion> {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        val url = "$endpoint?format=jsonv2&limit=5&q=$encoded"

        val connection = (java.net.URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "application/json")
            val activeLang = java.util.Locale.getDefault().toLanguageTag().ifBlank { "en" }
            setRequestProperty("Accept-Language", "$activeLang,en;q=0.7")
        }

        return try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("搜尋服務異常：HTTP $responseCode")
            }
            val response = connection.inputStream.bufferedReader().use { it.readText() }
            parseResponse(response)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseResponse(response: String): List<PlaceSuggestion> {
        val array = JSONArray(response)
        val suggestions = mutableListOf<PlaceSuggestion>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val lat = item.optString("lat").toDoubleOrNull() ?: continue
            val lng = item.optString("lon").toDoubleOrNull() ?: continue
            val displayName = item.optString("display_name").trim()
            val title = displayName.substringBefore(',').ifBlank { "搜尋結果" }
            val subtitle = displayName.substringAfter(',', "").trim()
            val id = item.optString("place_id").ifBlank { "result_$index" }
            suggestions += PlaceSuggestion(
                id = id,
                title = title,
                subtitle = subtitle,
                lat = lat,
                lng = lng,
            )
        }
        return suggestions
    }
}

class FallbackPlaceSearchRemote(
    private val remotes: List<NominatimPlaceSearchRepository.PlaceSearchRemote>,
) : NominatimPlaceSearchRepository.PlaceSearchRemote {

    override suspend fun search(query: String): List<PlaceSuggestion> {
        var lastError: Throwable? = null
        var hasSuccessfulResponse = false
        for (remote in remotes) {
            runCatching { remote.search(query) }
                .onSuccess { suggestions ->
                    hasSuccessfulResponse = true
                    if (suggestions.isNotEmpty()) {
                        return suggestions
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    lastError = error
                }
        }
        if (hasSuccessfulResponse) {
            return emptyList()
        }
        throw lastError ?: IllegalStateException("目前沒有可用的搜尋結果")
    }
}

class PhotonPlaceSearchRemoteClient(
    private val endpoint: String = "https://photon.komoot.io/api/",
) : NominatimPlaceSearchRepository.PlaceSearchRemote {

    override suspend fun search(query: String): List<PlaceSuggestion> {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        val url = "$endpoint?q=$encoded&limit=5"
        val connection = (java.net.URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("Accept", "application/json")
            val activeLang = java.util.Locale.getDefault().toLanguageTag().ifBlank { "en" }
            setRequestProperty("Accept-Language", "$activeLang,en;q=0.7")
        }

        return try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("搜尋服務異常：HTTP $responseCode")
            }
            val response = connection.inputStream.bufferedReader().use { it.readText() }
            parseResponse(response)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseResponse(response: String): List<PlaceSuggestion> {
        val root = JSONObject(response)
        val features = root.optJSONArray("features") ?: JSONArray()
        val result = mutableListOf<PlaceSuggestion>()
        for (index in 0 until features.length()) {
            val item = features.optJSONObject(index) ?: continue
            val geometry = item.optJSONObject("geometry")
            val coordinates = geometry?.optJSONArray("coordinates") ?: continue
            if (coordinates.length() < 2) {
                continue
            }
            val lng = coordinates.optDouble(0, Double.NaN)
            val lat = coordinates.optDouble(1, Double.NaN)
            if (lat.isNaN() || lng.isNaN()) {
                continue
            }

            val properties = item.optJSONObject("properties")
            val name = properties?.optString("name").orEmpty().ifBlank { "搜尋結果" }
            val city = properties?.optString("city").orEmpty()
            val state = properties?.optString("state").orEmpty()
            val country = properties?.optString("country").orEmpty()
            val subtitle = listOf(city, state, country)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            val id = properties?.optString("osm_id").orEmpty().ifBlank { "photon_$index" }

            result += PlaceSuggestion(
                id = id,
                title = name,
                subtitle = subtitle,
                lat = lat,
                lng = lng,
            )
        }
        return result
    }
}
