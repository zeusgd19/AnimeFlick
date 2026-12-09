package com.zeusgd.AnimeFlick.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Banner, nota y plataformas legales de un anime desde AniList, igual que
 * fetchBannerFromAniListByTitle de la web (src/lib/providers/anime.ts).
 */
object AniListApi {

    data class LegalLink(val site: String, val url: String, val language: String?)

    data class Info(
        val banner: String?,
        val cover: String?,
        val siteUrl: String?,
        val averageScore: Int?,
        val year: Int?,
        val streaming: List<LegalLink>
    )

    private const val URL = "https://graphql.anilist.co"
    private val cache = ConcurrentHashMap<String, Info>()

    private val client by lazy {
        OkHttpClient.Builder()
            .callTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private val QUERY = """
        query (${'$'}search: String) {
          Media(search: ${'$'}search, type: ANIME) {
            bannerImage
            coverImage { extraLarge large }
            siteUrl
            averageScore
            startDate { year }
            externalLinks { site url type language isDisabled }
          }
        }
    """.trimIndent()

    suspend fun fetchByTitle(title: String): Info? = withContext(Dispatchers.IO) {
        cache[title]?.let { return@withContext it }
        try {
            val payload = JSONObject()
                .put("query", QUERY)
                .put("variables", JSONObject().put("search", title))
                .toString()
                .toRequestBody("application/json".toMediaType())

            val request = Request.Builder()
                .url(URL)
                .post(payload)
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                val media = JSONObject(res.body?.string() ?: return@withContext null)
                    .optJSONObject("data")?.optJSONObject("Media") ?: return@withContext null

                val links = mutableListOf<LegalLink>()
                val seen = HashSet<String>()
                media.optJSONArray("externalLinks")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val l = arr.optJSONObject(i) ?: continue
                        if (l.optString("type") != "STREAMING" || l.optBoolean("isDisabled")) continue
                        val site = l.optString("site").takeIf { it.isNotBlank() } ?: continue
                        val url = l.optString("url").takeIf { it.isNotBlank() } ?: continue
                        val lang = l.optString("language").takeIf { it.isNotBlank() && it != "null" }
                        if (seen.add("$site|${lang.orEmpty()}")) links += LegalLink(site, url, lang)
                    }
                }

                val cover = media.optJSONObject("coverImage")
                Info(
                    banner = media.optString("bannerImage").takeIf { it.isNotBlank() && it != "null" },
                    cover = cover?.optString("extraLarge")?.takeIf { it.isNotBlank() && it != "null" }
                        ?: cover?.optString("large")?.takeIf { it.isNotBlank() && it != "null" },
                    siteUrl = media.optString("siteUrl").takeIf { it.isNotBlank() && it != "null" },
                    averageScore = media.optInt("averageScore", -1).takeIf { it >= 0 },
                    year = media.optJSONObject("startDate")?.optInt("year", -1)?.takeIf { it > 0 },
                    streaming = links
                ).also { cache[title] = it }
            }
        } catch (e: Exception) {
            null
        }
    }
}
