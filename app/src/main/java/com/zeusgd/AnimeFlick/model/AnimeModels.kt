package com.zeusgd.AnimeFlick.model

/*
 * Modelos de las APIs de catálogo de la web (www.animeflick.es/api/...).
 * Siguen los tipos de la web (src/types/anime.ts).
 *
 * Gson no respeta la nulabilidad de Kotlin: si un campo falta en el JSON lo deja a null
 * aunque el tipo diga que no puede serlo. Por eso todo lo que la API puede omitir es
 * nullable y se lee con los accesores "seguros" de abajo.
 */

// ---------- Respuestas ----------

data class AnimeSearchResponse(val data: Media?)

data class AnimeRecentEpisodesResponse(val data: List<RecentEpisode>?)

data class AnimesOnAirResponse(val data: List<AnimeOnAir>?)

data class AnimeInfoResponse(val data: Anime?)

data class AnimeEmbedPlayerReponse(val data: Servers?)

// ---------- Catálogo ----------

/** Anime en emisión (/api/anime-on-air). */
data class AnimeOnAir(
    val title: String?,
    val slug: String?,
    val cover: String?,
    val type: String?
)

/** Anime agrupado por día (/api/airing-animes). */
data class AiringAnime(
    val title: String,
    val slug: String,
    val airingData: String?,
    val cover: String?,
)

data class Servers(
    val title: String? = null,
    val number: Int? = null,
    val servers: List<Server>?
)

/**
 * Servidor de un episodio. La web devuelve la versión subtitulada y la doblada con el
 * mismo nombre ("HLS" SUB y "HLS" DUB), así que un servidor se identifica por nombre + variante.
 * Algunos (Mega, 1Fichier) solo traen enlace de descarga.
 */
data class Server(
    val name: String,
    val download: String? = null,
    val embed: String? = null,
    val variant: String? = null
) {
    val isDub: Boolean get() = variant.equals("DUB", ignoreCase = true)
    val variantLabel: String get() = if (isDub) "DUB" else "SUB"

    /**
     * Enlace que sabemos reproducir en el reproductor nativo: el embed.
     * (Mega, 1Fichier o TransferIt solo dan descarga y no se pueden ver en streaming.)
     */
    val playableUrl: String?
        get() = embed?.takeIf { it.isNotBlank() && !it.contains("mega.nz", ignoreCase = true) }

    val key: String get() = "$name|$variantLabel"
}

data class Anime(
    val title: String,
    val cover: String?,
    val synopsis: String?,
    val status: String?,
    val type: String? = null,
    val rating: String?,
    val genres: List<String>?,
    val alternative_titles: List<String>? = null,
    val next_airing_episode: String?,
    val episodes: List<Episode>?,
    val related: List<RelatedAnime>? = null,
    val url: String? = null
)

data class RelatedAnime(
    val title: String?,
    val relation: String?,
    val slug: String?
)

data class Media(
    val media: List<AnimeSearched>?,
    val currentPage: Int? = null,
    val hasNextPage: Boolean? = null,
    val foundPages: Int? = null
)

/**
 * Anime en listas (búsqueda, filtros, favoritos, progreso).
 * Los cinco primeros campos son los que guarda el backend de usuarios.
 */
data class AnimeSearched(
    val title: String,
    val cover: String,
    val slug: String,
    val rating: String,
    val type: String,
    val synopsis: String? = null
) {
    /** Copia sin nulls (Gson puede dejarlos aunque el tipo no lo permita). */
    fun sanitized(): AnimeSearched = AnimeSearched(
        title = (title as String?).orEmpty(),
        cover = (cover as String?).orEmpty(),
        slug = (slug as String?).orEmpty(),
        rating = (rating as String?) ?: "N/A",
        type = (type as String?) ?: "Anime",
        synopsis = synopsis
    )
}

data class Episode(
    val number: Int,
    val url: String?,
    val slug: String
)

/**
 * Episodio reciente. `slug` es el del EPISODIO (p. ej. "frieren-12") y el título
 * incluye el número al final ("Frieren 12").
 */
data class RecentEpisode(
    val title: String,
    val cover: String?,
    val number: Int,
    val slug: String? = null
) {
    /** Slug del anime: el del episodio sin el "-número" final. */
    val animeSlug: String?
        get() = slug?.let { animeSlugFromEpisodeSlug(it) }

    /** Título sin el número de episodio que la API añade al final. */
    val animeTitle: String
        get() = title.replace(Regex("""\s+$number$"""), "").trim()

    val episodeSlug: String?
        get() = slug ?: animeSlug?.let { "$it-$number" }
}

/** "frieren-12" -> "frieren". Devuelve null si no acaba en número. */
fun animeSlugFromEpisodeSlug(episodeSlug: String): String? =
    Regex("""^(.*)-(\d+)$""").find(episodeSlug)?.groupValues?.get(1)

/** "frieren-12" -> 12 */
fun episodeNumberFromSlug(episodeSlug: String): Int? =
    Regex("""-(\d+)$""").find(episodeSlug)?.groupValues?.get(1)?.toIntOrNull()

/** "sousou-no-frieren" -> "Sousou No Frieren" (para cuando solo tenemos el slug). */
fun slugToTitle(slug: String): String =
    slug.split('-').filter { it.isNotBlank() }
        .joinToString(" ") { w ->
            // Números romanos de temporada (II, III, IV…) en mayúsculas
            if (w.matches(Regex("(?i)[ivx]{2,4}"))) w.uppercase() else w.replaceFirstChar { it.uppercase() }
        }

/** Tipo legible como en la web. */
fun prettyType(type: String?): String = when (type?.lowercase()) {
    null, "" -> "Anime"
    "tv", "anime" -> "Anime"
    "movie", "película", "pelicula" -> "Película"
    "ova" -> "OVA"
    "special", "especial" -> "Especial"
    "ona" -> "ONA"
    else -> type
}

fun String.applyRenames(): String {
    return this.replace("Kakkou no Iinazuke", "La gayola a mi cuco")
}
