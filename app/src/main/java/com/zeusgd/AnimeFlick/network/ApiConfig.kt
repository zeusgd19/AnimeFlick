package com.zeusgd.AnimeFlick.network

/**
 * Direcciones únicas de los servicios que usa la app.
 *
 * - WEB_BASE: la web Next.js (Cloudflare). Expone las mismas APIs de catálogo
 *   que usa la propia web (/api/latest-episodes, /api/anime/{slug}, ...).
 *   El dominio canónico es www.animeflick.es (animeflick.es redirige con 301).
 * - USER_API_BASE: backend Flask de cuentas (favoritos, progreso, vistos, comentarios).
 *   Es el mismo que la web tiene en EXTERNAL_USER_API_BASE.
 */
object ApiConfig {
    const val WEB_BASE = "https://www.animeflick.es/"
    const val USER_API_BASE = "https://zeusgd19.pythonanywhere.com/"

    /** Página pública de un anime en la web (para compartir). */
    fun animeWebUrl(slug: String) = "${WEB_BASE}anime/$slug"

    const val RELEASES_URL = "https://github.com/zeusgd19/AnimeFlick/releases/latest"
}
