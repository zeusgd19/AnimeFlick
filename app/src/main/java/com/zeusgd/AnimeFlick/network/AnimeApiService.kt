package com.zeusgd.AnimeFlick.network

import com.zeusgd.AnimeFlick.model.AiringAnime
import com.zeusgd.AnimeFlick.model.AnimeEmbedPlayerReponse
import com.zeusgd.AnimeFlick.model.AnimeInfoResponse
import com.zeusgd.AnimeFlick.model.AnimeRecentEpisodesResponse
import com.zeusgd.AnimeFlick.model.AnimeSearchResponse
import com.zeusgd.AnimeFlick.model.AnimesOnAirResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * APIs de catálogo de la web (src/app/api/... en animeflick-web).
 * Base: ApiConfig.WEB_BASE
 */
interface AnimeApiService {
    /** GET /api/search?query=&page= */
    @GET("api/search")
    suspend fun searchAnime(
        @Query("query") query: String,
        @Query("page") page: Int = 1
    ): AnimeSearchResponse

    /** GET /api/anime/{slug} — ficha con episodios, relacionados y títulos alternativos. */
    @GET("api/anime/{slug}")
    suspend fun getAnimeInfo(@Path("slug") slug: String): AnimeInfoResponse

    /** GET /api/latest-episodes */
    @GET("api/latest-episodes")
    suspend fun getRecentEpisodes(): AnimeRecentEpisodesResponse

    /** GET /api/anime-on-air — lo que usa la portada de la web (hero y "En emisión"). */
    @GET("api/anime-on-air")
    suspend fun getAnimesOnAir(): AnimesOnAirResponse

    /** GET /api/anime/episode/{animeSlug-numero} — servidores SUB y DUB. */
    @GET("api/anime/episode/{slug}")
    suspend fun getEmbedPlayer(@Path("slug") slug: String): AnimeEmbedPlayerReponse

    /** GET /api/airing-animes — emisión agrupada por día ("Lunes"…"Domingo"). */
    @GET("api/airing-animes")
    suspend fun getGroupedAiringAnimes(): Map<String, List<AiringAnime>>

    @GET("api/airing-animes")
    suspend fun getAiringAnimesByDay(@Query("day") day: String): List<AiringAnime>

    /** POST /api/search/by-filter?order=&page= con { types, genres, statuses } */
    @POST("api/search/by-filter")
    suspend fun getAnimesFiltering(
        @Query("order") order: String,
        @Query("page") page: Int,
        @Body filter: AnimeFilterRequest
    ): AnimeSearchResponse

    data class AnimeFilterRequest(
        val types: List<String> = emptyList(),
        val genres: List<String> = emptyList(),
        val statuses: List<Int> = emptyList()
    )
}
