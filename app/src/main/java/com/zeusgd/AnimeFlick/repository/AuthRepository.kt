package com.zeusgd.AnimeFlick.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.zeusgd.AnimeFlick.data.remote.SupabaseApiService
import com.zeusgd.AnimeFlick.data.remote.SupabaseApiService.AuthBody
import com.zeusgd.AnimeFlick.data.remote.SupabaseApiService.DeleteFavoriteBody
import com.zeusgd.AnimeFlick.data.remote.SupabaseApiService.FavoriteBody
import com.zeusgd.AnimeFlick.model.AnimeSearched
import com.zeusgd.AnimeFlick.network.RetrofitInstance.pyhtonApiSupabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import retrofit2.Response

/**
 * Acceso al backend de usuarios (Flask en PythonAnywhere), el mismo que usa la web.
 *
 * Todas las llamadas autenticadas pasan por [authed]: si el backend dice que el token
 * ha caducado (401 o "bad_jwt"/"token is invalid"), se renueva con el refresh token
 * una sola vez y se reintenta, igual que hace la web en lib/auth/proxy.ts.
 */
class AuthRepository(private val prefs: SharedPreferences) {

    private val api = pyhtonApiSupabase
    private val refreshMutex = Mutex()

    /** Se lanza cuando la sesión no se puede renovar: hay que volver a iniciar sesión. */
    class SessionExpiredException : Exception("Tu sesión ha caducado. Vuelve a iniciar sesión.")

    // ------------------------------------------------------------------
    // Núcleo: llamada autenticada con renovación automática del token
    // ------------------------------------------------------------------

    private fun isAuthError(code: Int, body: String?): Boolean =
        code == 401 ||
            body?.contains("token is invalid", ignoreCase = true) == true ||
            body?.contains("bad_jwt", ignoreCase = true) == true ||
            body?.contains("expired", ignoreCase = true) == true

    /** Mensaje legible a partir del cuerpo de error ({"message": "..."} o {"error": "..."}). */
    private fun readError(body: String?, fallback: String): String {
        if (body.isNullOrBlank()) return fallback
        return try {
            val json = JSONObject(body)
            json.optString("message").takeIf { it.isNotBlank() }
                ?: json.optString("error").takeIf { it.isNotBlank() }
                ?: fallback
        } catch (_: Exception) {
            body.take(160)
        }
    }

    private suspend fun <T> authed(
        fallbackError: String,
        call: suspend (bearer: String) -> Response<T>
    ): Result<T?> = withContext(Dispatchers.IO) {
        try {
            val access = getAccessToken() ?: return@withContext Result.failure(SessionExpiredException())
            val first = call("Bearer $access")
            if (first.isSuccessful) return@withContext Result.success(first.body())

            val errorBody = first.errorBody()?.string()
            if (!isAuthError(first.code(), errorBody)) {
                return@withContext Result.failure(Exception(readError(errorBody, fallbackError)))
            }

            val newAccess = renewAccessToken(usedAccess = access)
                ?: return@withContext Result.failure(SessionExpiredException())

            val retry = call("Bearer $newAccess")
            if (retry.isSuccessful) Result.success(retry.body())
            else Result.failure(Exception(readError(retry.errorBody()?.string(), fallbackError)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Renueva el token. Si varias llamadas fallan a la vez solo se renueva una vez:
     * las demás reutilizan el token nuevo.
     */
    private suspend fun renewAccessToken(usedAccess: String): String? = refreshMutex.withLock {
        val current = getAccessToken()
        if (current != null && current != usedAccess) return@withLock current

        val refresh = getRefreshToken() ?: return@withLock null
        val result = refreshToken(refresh)
        val tokens = result.getOrNull() ?: return@withLock null
        saveSession(
            accessToken = tokens.access_token,
            refreshToken = tokens.refresh_token,
            userId = tokens.user?.id,
            username = displayNameOf(tokens.user),
            email = tokens.user?.email
        )
        tokens.access_token
    }

    // ------------------------------------------------------------------
    // Sesión
    // ------------------------------------------------------------------

    suspend fun signUp(email: String, password: String, displayName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val response = api.signUp(AuthBody(email, password, displayName))
                if (response.isSuccessful) Result.success(Unit)
                else Result.failure(Exception(readError(response.errorBody()?.string(), "Error al registrarse")))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun signIn(email: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = api.signIn(AuthBody(email, password))
            if (!response.isSuccessful) {
                return@withContext Result.failure(
                    Exception(readError(response.errorBody()?.string(), "Correo o contraseña incorrectos"))
                )
            }
            val body = response.body()
            val access = body?.access_token
            if (access == null) {
                Result.failure(Exception("No se recibieron tokens"))
            } else {
                saveSession(
                    accessToken = access,
                    refreshToken = body.refresh_token,
                    userId = body.user?.id,
                    username = displayNameOf(body.user) ?: email.substringBefore('@'),
                    email = body.user?.email ?: email
                )
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun displayNameOf(user: SupabaseApiService.SupabaseUser?): String? =
        user?.display_name?.takeIf { it.isNotBlank() }
            ?: user?.user_metadata?.display_name?.takeIf { it.isNotBlank() }

    /** Guarda la sesión sin pisar con vacío lo que ya teníamos (p. ej. el nombre al renovar). */
    private fun saveSession(
        accessToken: String,
        refreshToken: String?,
        userId: String?,
        username: String?,
        email: String?
    ) {
        prefs.edit().apply {
            putString("access_token", accessToken)
            if (!refreshToken.isNullOrBlank()) putString("refresh_token", refreshToken)
            if (!userId.isNullOrBlank()) putString("user_id", userId)
            if (!username.isNullOrBlank()) putString("username", username)
            if (!email.isNullOrBlank()) putString("email", email)
        }.apply()
    }

    suspend fun refreshToken(refreshToken: String): Result<SupabaseApiService.Refresh> =
        withContext(Dispatchers.IO) {
            try {
                val response = api.refreshToken(SupabaseApiService.RefreshBody(refreshToken))
                val body = response.body()
                if (response.isSuccessful && body != null) Result.success(body)
                else {
                    Log.w("AuthRepository", "No se pudo renovar el token (HTTP ${response.code()})")
                    Result.failure(Exception("No se pudo renovar la sesión"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun resetPassword(email: String): Result<SupabaseApiService.ResetPasswordResponse?> =
        withContext(Dispatchers.IO) {
            try {
                val response = api.resetPassword(SupabaseApiService.ResetPasswordBody(email))
                if (response.isSuccessful) Result.success(response.body())
                else Result.failure(Exception("Ha habido un error al enviar el mail de reseteo de contraseña"))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun getAccessToken(): String? = prefs.getString("access_token", null)
    fun getUserId(): String? = prefs.getString("user_id", null)
    fun getRefreshToken(): String? = prefs.getString("refresh_token", null)
    fun getUsername(): String? = prefs.getString("username", null)
    fun getEmail(): String? = prefs.getString("email", null)

    fun logout() {
        prefs.edit().clear().apply()
    }

    // ------------------------------------------------------------------
    // Favoritos
    // ------------------------------------------------------------------

    // Los parámetros de token se mantienen por compatibilidad; el token se lee de la sesión.
    @Suppress("UNUSED_PARAMETER")
    suspend fun addFavorite(anime: AnimeSearched, accessToken: String, refreshToken: String, context: Context): Result<Unit> =
        authed("Error al añadir favorito") { bearer ->
            api.addFavorite(FavoriteBody(anime.slug, anime.title, anime.cover, anime.rating, anime.type), bearer)
        }.map { }

    @Suppress("UNUSED_PARAMETER")
    suspend fun deleteFavorite(animeSlug: String, accessToken: String, refreshToken: String, context: Context): Result<Unit> =
        authed("Error al eliminar un favorito") { bearer ->
            api.deleteFavorite(DeleteFavoriteBody(animeSlug), bearer)
        }.map { }

    @Suppress("UNUSED_PARAMETER")
    suspend fun getFavorites(accessToken: String, refreshToken: String, context: Context): Result<List<AnimeSearched>> =
        authed("Error al obtener favoritos") { bearer -> api.getFavorites(bearer) }
            .map { body -> body?.favorites.orEmpty().map { it.sanitized() } }

    // ------------------------------------------------------------------
    // Progreso (viendo / completado / en pausa)
    // ------------------------------------------------------------------

    /**
     * @param status valor que espera el backend al GUARDAR: "watching", "completed", "paused" o "none"
     * (lo mismo que envía la web desde AddToProgressMenu).
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun setAnimeProgress(
        anime: AnimeSearched,
        status: String,
        accessToken: String,
        refreshToken: String,
        context: Context
    ): Result<Unit> = authed("Error al actualizar progreso") { bearer ->
        api.setAnimeProgress(
            SupabaseApiService.ProgressBody(
                anime_slug = anime.slug,
                title = anime.title,
                cover = anime.cover,
                rating = anime.rating,
                type = anime.type,
                status = status
            ),
            bearer
        )
    }.map { }

    /**
     * @param status valor que espera el backend al LEER: "viendo", "completado" o "en pausa"
     * (lo mismo que consulta la web en /me/all).
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun getProgressAnimes(status: String, accessToken: String, refreshToken: String): Result<List<AnimeSearched>> =
        authed("Error al obtener progreso") { bearer -> api.getAnimeProgress(status, bearer) }
            .map { body -> body?.animes.orEmpty().map { it.sanitized() } }

    // ------------------------------------------------------------------
    // Episodios vistos
    // ------------------------------------------------------------------

    @Suppress("UNUSED_PARAMETER")
    suspend fun addWatchedEpisode(episodeSlug: String, accessToken: String, refreshToken: String): Result<Unit> =
        authed("Error al marcar el episodio") { bearer ->
            api.addWatchedEpisode(SupabaseApiService.WatchedEpisodeBody(episodeSlug), bearer)
        }.map { }

    @Suppress("UNUSED_PARAMETER")
    suspend fun deleteWatchedEpisode(episodeSlug: String, accessToken: String, refreshToken: String): Result<Unit> =
        authed("Error al desmarcar el episodio") { bearer ->
            api.deleteWatchedEpisode(SupabaseApiService.WatchedEpisodeDeleteBody(episodeSlug), bearer)
        }.map { }

    suspend fun addWatchedBatch(episodeSlugs: List<String>): Result<Unit> =
        if (episodeSlugs.isEmpty()) Result.success(Unit)
        else authed("Error al marcar los episodios") { bearer ->
            api.addWatchedBatch(SupabaseApiService.EpisodesBatchBody(episodeSlugs), bearer)
        }.map { }

    suspend fun deleteWatchedBatch(episodeSlugs: List<String>): Result<Unit> =
        if (episodeSlugs.isEmpty()) Result.success(Unit)
        else authed("Error al desmarcar los episodios") { bearer ->
            api.deleteWatchedBatch(SupabaseApiService.EpisodesBatchBody(episodeSlugs), bearer)
        }.map { }

    @Suppress("UNUSED_PARAMETER")
    suspend fun getWatchedEpisodes(accessToken: String, refreshToken: String): Result<List<String>> =
        authed("Error al obtener episodios vistos") { bearer -> api.getWatchedEpisodes(bearer) }
            .map { it?.episodes.orEmpty() }

    @Suppress("UNUSED_PARAMETER")
    suspend fun getWatchedEpisodesByAnime(animeSlug: String, accessToken: String, refreshToken: String): Result<List<String>> =
        authed("Error al obtener episodios vistos") { bearer -> api.getWatchedEpisodesByAnime(animeSlug, bearer) }
            .map { it?.episodes.orEmpty() }

    // ------------------------------------------------------------------
    // Comentarios
    // ------------------------------------------------------------------

    suspend fun getComments(episodeSlug: String): Result<List<SupabaseApiService.Comment>> =
        withContext(Dispatchers.IO) {
            try {
                val token = getAccessToken()
                val response = api.getComments(episodeSlug, token?.let { "Bearer $it" })
                if (response.isSuccessful) Result.success(response.body()?.comments.orEmpty())
                else Result.failure(Exception(readError(response.errorBody()?.string(), "No se pudieron cargar los comentarios")))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun addComment(episodeSlug: String, content: String): Result<Unit> =
        authed("No se pudo publicar el comentario") { bearer ->
            api.addComment(SupabaseApiService.CommentBody(episodeSlug, content), bearer)
        }.map { }

    suspend fun deleteComment(id: Long): Result<Unit> =
        authed("No se pudo borrar el comentario") { bearer -> api.deleteComment(id, bearer) }.map { }

    // ------------------------------------------------------------------
    // Perfil y cuenta
    // ------------------------------------------------------------------

    suspend fun getStats(): Result<SupabaseApiService.StatsResponse?> =
        authed("No se pudieron cargar las estadísticas") { bearer -> api.getStats(bearer) }

    suspend fun updateUsername(username: String): Result<Unit> =
        authed("No se pudo cambiar el nombre") { bearer ->
            api.updateUsername(SupabaseApiService.UsernameBody(username), bearer)
        }.map { prefs.edit().putString("username", username).apply() }

    /** El cambio de correo se confirma desde el email que envía el backend. */
    suspend fun updateEmail(email: String): Result<Unit> =
        authed("No se pudo cambiar el correo") { bearer ->
            api.updateEmail(SupabaseApiService.EmailBody(email), bearer)
        }.map { }

    suspend fun updatePassword(password: String): Result<Unit> =
        authed("No se pudo cambiar la contraseña") { bearer ->
            api.updatePassword(SupabaseApiService.PasswordBody(password), bearer)
        }.map { }

    suspend fun deleteAccount(): Result<Unit> =
        authed("No se pudo eliminar la cuenta") { bearer -> api.deleteAccount(bearer) }.map { }
}
