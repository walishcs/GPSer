package com.gpser.data

import com.gpser.model.PlaceSuggestion

interface PlaceSearchRepository {
    suspend fun autocomplete(query: String): List<PlaceSuggestion>
}
