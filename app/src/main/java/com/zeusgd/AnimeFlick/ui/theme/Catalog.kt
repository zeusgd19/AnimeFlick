package com.zeusgd.AnimeFlick.ui.theme

/**
 * Géneros con la misma clave que la web (src/lib/seo/catalog.ts): la clave es lo que
 * espera /api/search/by-filter en "genres".
 */
val GENRES: List<Pair<String, String>> = listOf(
    "accion" to "Acción",
    "artes-marciales" to "Artes marciales",
    "aventura" to "Aventura",
    "carreras" to "Carreras",
    "ciencia-ficcion" to "Ciencia ficción",
    "comedia" to "Comedia",
    "demencia" to "Demencia",
    "demonios" to "Demonios",
    "deportes" to "Deportes",
    "drama" to "Drama",
    "ecchi" to "Ecchi",
    "escolares" to "Escolares",
    "espacial" to "Espacial",
    "fantasia" to "Fantasía",
    "harem" to "Harem",
    "historico" to "Histórico",
    "infantil" to "Infantil",
    "josei" to "Josei",
    "juegos" to "Juegos",
    "magia" to "Magia",
    "mecha" to "Mecha",
    "militar" to "Militar",
    "misterio" to "Misterio",
    "musica" to "Música",
    "parodia" to "Parodia",
    "policia" to "Policía",
    "psicologico" to "Psicológico",
    "recuentos-de-la-vida" to "Recuentos de la vida",
    "romance" to "Romance",
    "samurai" to "Samurái",
    "seinen" to "Seinen",
    "shoujo" to "Shoujo",
    "shounen" to "Shounen",
    "sobrenatural" to "Sobrenatural",
    "superpoderes" to "Superpoderes",
    "suspenso" to "Suspenso",
    "terror" to "Terror",
    "vampiros" to "Vampiros",
    "yaoi" to "Yaoi",
    "yuri" to "Yuri",
)

/** Los 10 que la portada de la web muestra en "Explorar por géneros". */
val HOME_GENRES = GENRES.take(10)

/** "Acción" -> "accion" (si existe), para enlazar los géneros de una ficha a Explorar. */
fun genreKeyForLabel(label: String): String? {
    val norm = java.text.Normalizer.normalize(label, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()
        .trim()
        .replace(Regex("\\s+"), "-")
    return GENRES.firstOrNull { it.first == norm }?.first
}

fun genreLabel(key: String?): String? = GENRES.firstOrNull { it.first == key }?.second
