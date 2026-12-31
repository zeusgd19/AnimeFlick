package com.zeusgd.AnimeFlick.network

import com.zeusgd.AnimeFlick.BuildConfig
import com.zeusgd.AnimeFlick.LibreTranslateApi
import com.zeusgd.AnimeFlick.data.remote.SupabaseApiService
import android.content.Context
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

object RetrofitInstance {

    private val userAgent = "AnimeFlick-Android/${BuildConfig.VERSION_NAME}"

    private val cacheDir: File by lazy {
        File(System.getProperty("java.io.tmpdir") ?: "/tmp", "animeflick_http_cache")
    }
    private val cache: Cache by lazy { Cache(cacheDir, 20L * 1024 * 1024) } // 20 MB

    private val userAgentInterceptor = Interceptor { chain ->
        chain.proceed(
            chain.request().newBuilder()
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .build()
        )
    }

    /**
     * La web ya manda Cache-Control en cada endpoint de catálogo (5–60 min).
     * Solo si una respuesta GET correcta llega sin cabecera le damos 5 minutos.
     */
    private val catalogCacheInterceptor = Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)
        if (request.header("Authorization") != null) {
            // Respuestas con sesión (pueden incluir series retiradas): nunca a la caché compartida
            response.newBuilder().header("Cache-Control", "no-store").build()
        } else if (request.method == "GET" && response.isSuccessful &&
            response.header("Cache-Control").isNullOrEmpty()
        ) {
            response.newBuilder()
                .header("Cache-Control", "public, max-age=300")
                .removeHeader("Pragma")
                .build()
        } else {
            response
        }
    }

    @Volatile private var appContext: Context? = null

    /** Se llama al arrancar la app para poder leer la sesión guardada. */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun accessToken(): String? =
        appContext?.getSharedPreferences("auth_prefs", Context.MODE_PRIVATE)
            ?.getString("access_token", null)
            ?.takeIf { it.isNotBlank() }

    /**
     * Las portadas de AnimeAV1 (también las guardadas en el móvil) se piden a través de la
     * web, que no sirve las imágenes de series retiradas (DMCA).
     */
    fun imageUrl(url: String?): String? =
        if (url != null && url.startsWith("https://cdn.animeav1.com/")) {
            ApiConfig.WEB_BASE.trimEnd('/') + "/api/image?url=" + java.net.URLEncoder.encode(url, "UTF-8")
        } else url

    /** Sesión para las imágenes de nuestra web; nunca se envía a otros servidores. */
    fun imageAuthorization(url: String?): String? =
        if (url != null && url.startsWith(ApiConfig.WEB_BASE.trimEnd('/') + "/api/")) {
            accessToken()?.let { "Bearer $it" }
        } else null

    /**
     * Envía la sesión a la búsqueda y a las fichas para que la web sepa quién
     * pide los datos: las series retiradas (DMCA) solo se muestran a las
     * cuentas con acceso. Con sesión, búsqueda y fichas van siempre a la red y
     * no se guardan en caché (ver catalogCacheInterceptor), para no mezclar
     * respuestas de con y sin sesión.
     */
    private val sessionInterceptor = Interceptor { chain ->
        val request = chain.request()
        val path = request.url.encodedPath
        val isSearch = path == "/api/search"
        val token = if (isSearch || path.startsWith("/api/anime/")) accessToken() else null
        if (token == null) {
            chain.proceed(request)
        } else {
            chain.proceed(
                request.newBuilder()
                    .header("Authorization", "Bearer $token")
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .build()
            )
        }
    }

    /** Cliente del catálogo (web): con caché en disco. */
    private val catalogClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cache(cache)
            .addInterceptor(userAgentInterceptor)
            .addInterceptor(sessionInterceptor)
            .addNetworkInterceptor(catalogCacheInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    /** Cliente del backend de usuarios: sin caché (datos personales y siempre frescos). */
    private val userClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(userAgentInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    val api: AnimeApiService by lazy {
        Retrofit.Builder()
            .baseUrl(ApiConfig.WEB_BASE)
            .client(catalogClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AnimeApiService::class.java)
    }

    val pyhtonApiSupabase: SupabaseApiService by lazy {
        Retrofit.Builder()
            .baseUrl(ApiConfig.USER_API_BASE)
            .client(userClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SupabaseApiService::class.java)
    }

    val translateApi: LibreTranslateApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://webapi.laratranslate.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(LibreTranslateApi::class.java)
    }
}
