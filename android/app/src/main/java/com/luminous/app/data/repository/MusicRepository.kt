package com.luminous.app.data.repository

import com.luminous.app.data.remote.ExploreDto
import com.luminous.app.data.remote.HealthDto
import com.luminous.app.data.remote.LuminousApi
import com.luminous.app.data.remote.toDomain
import com.luminous.app.domain.model.ExploreItem
import com.luminous.app.domain.model.SearchResult

class MusicRepository(private val api: LuminousApi) {
    suspend fun search(query: String, limit: Int = 20): SearchResult =
        api.search(query, limit).toDomain()

    suspend fun explore(country: String = "ZZ"): Pair<List<ExploreItem>, String?> {
        val dto: ExploreDto = api.explore(country)
        return dto.items.orEmpty().map { it.toDomain() } to dto.error
    }

    suspend fun health(): HealthDto = api.health()

    suspend fun providerStatus(probe: Boolean = false): com.luminous.app.data.remote.ProvidersStatusDto =
        api.providerStatus(probe)
}
