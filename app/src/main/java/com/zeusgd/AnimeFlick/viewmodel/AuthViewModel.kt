package com.zeusgd.AnimeFlick.ui.auth

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.animeflick.datastore.completedDataStore
import com.example.animeflick.datastore.favoritesDataStore
import com.example.animeflick.datastore.followedDataStore
import com.example.animeflick.datastore.pausedDataStore
import com.example.animeflick.datastore.seenEpisodesDataStore
import com.zeusgd.AnimeFlick.CompletedAnimes
import com.zeusgd.AnimeFlick.FavoriteAnimes
import com.zeusgd.AnimeFlick.FollowedAnimes
import com.zeusgd.AnimeFlick.PausedAnimes
import com.zeusgd.AnimeFlick.SeenEpisodes
import com.zeusgd.AnimeFlick.data.remote.SupabaseApiService
import com.zeusgd.AnimeFlick.data.repository.AuthRepository
import com.zeusgd.AnimeFlick.model.AnimeSearched
import com.zeusgd.AnimeFlick.model.toProto
import com.zeusgd.AnimeFlick.model.toProtoCompleted
import com.zeusgd.AnimeFlick.model.toProtoFollowed
import com.zeusgd.AnimeFlick.model.toProtoPaused
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AuthViewModel(app: Application) : AndroidViewModel(app) {

    private val repo: AuthRepository
    val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState

    private val _isLoggedIn = MutableStateFlow(false)
    val isLoggedIn = _isLoggedIn.asStateFlow()

    private val _favorites = MutableStateFlow<List<AnimeSearched>>(emptyList())
    val favorites: StateFlow<List<AnimeSearched>> = _favorites.asStateFlow()

    private val _watching = MutableStateFlow<List<AnimeSearched>>(emptyList())
    val watching: StateFlow<List<AnimeSearched>> = _watching.asStateFlow()

    private val _completed = MutableStateFlow<List<AnimeSearched>>(emptyList())
    val completed: StateFlow<List<AnimeSearched>> = _completed.asStateFlow()

    private val _paused = MutableStateFlow<List<AnimeSearched>>(emptyList())
    val paused: StateFlow<List<AnimeSearched>> = _paused.asStateFlow()

    private val _watchedEpisodes = MutableStateFlow<List<String>>(emptyList())
    val watchedEpisodes: StateFlow<List<String>> = _watchedEpisodes.asStateFlow()

    val forgotPasswordState = MutableStateFlow(ForgotPasswordUiState())
    val _forgotPasswordState = forgotPasswordState

    private val _showForgotPasswordScreen = MutableStateFlow(false)
    val showForgotPasswordScreen: StateFlow<Boolean> = _showForgotPasswordScreen

    private val _showLoginScreen = mutableStateOf(false)
    val showLoginScreen: State<Boolean> get() = _showLoginScreen

    // ---- Sync timing ----
    private var lastSyncedAt: Long = 0L
    private val syncIntervalMs: Long = 5 * 60 * 1000L // 5 minutos
    private var isSyncing = false

    fun setShowLoginScreen(visible: Boolean) {
        _showLoginScreen.value = visible
    }

    fun setShowForgotPasswordScreen(show: Boolean) {
        _showForgotPasswordScreen.value = show
    }

    fun checkLoginStatus(sharedPreferences: SharedPreferences) {
        val token = sharedPreferences.getString("access_token", null)
        _isLoggedIn.value = token != null
        _username.value = sharedPreferences.getString("username", null).orEmpty()
    }

    fun setLoggedIn(value: Boolean) {
        _isLoggedIn.value = value
    }

    var showVerifyEmailScreen = MutableStateFlow(false)
        private set

    var showEmailChangePasswordScreen = MutableStateFlow(false)
        private set

    init {
        val prefs = app.getSharedPreferences("auth_prefs", Context.MODE_PRIVATE)
        repo = AuthRepository(prefs)
    }

    fun getUsername(): String {
        return repo.getUsername().toString()
    }

    fun getEmail(): String = repo.getEmail().orEmpty()

    fun getUserId(): String {
        return repo.getUserId().toString()
    }

    fun getAccessToken(): String {
        return repo.getAccessToken().toString()
    }

    fun getRefreshToken(): String {
        return repo.getRefreshToken().toString()
    }

    // ---- Sync periódico ----

    /**
     * Refresca los datos del servidor si han pasado más de 5 minutos
     * desde la última sincronización. Llamar al volver al foreground.
     */
    fun refreshIfStale(context: Context) {
        if (!_isLoggedIn.value) return
        if (isSyncing) return

        val now = System.currentTimeMillis()
        if (now - lastSyncedAt < syncIntervalMs && lastSyncedAt != 0L) return

        isSyncing = true
        viewModelScope.launch {
            try {
                loadAllFromServer(context)
                lastSyncedAt = System.currentTimeMillis()
            } catch (e: Exception) {
                Log.e("AuthVM", "Error en refreshIfStale", e)
            } finally {
                isSyncing = false
            }
        }
    }

    /**
     * Fuerza una sincronización completa sin importar el tiempo.
     * Se usa tras el primer login.
     */
    fun forceSync(context: Context) {
        if (!_isLoggedIn.value) return
        if (isSyncing) return

        isSyncing = true
        viewModelScope.launch {
            try {
                loadAllFromServer(context)
                lastSyncedAt = System.currentTimeMillis()
            } catch (e: Exception) {
                Log.e("AuthVM", "Error en forceSync", e)
            } finally {
                isSyncing = false
            }
        }
    }

    /**
     * Carga todos los datos del servidor y los escribe al DataStore local.
     */
    private suspend fun loadAllFromServer(context: Context) {
        kotlinx.coroutines.coroutineScope {
            // Cargar todo en paralelo usando coroutines
            launch { loadFavoritesAndSync(context) }
            launch { loadWatchingAndSync(context) }
            launch { loadCompletedAndSync(context) }
            launch { loadPausedAndSync(context) }
            launch { loadWatchedEpisodesAndSync(context) }
        }
    }

    // ---- Load + Sync to DataStore ----

    private suspend fun loadFavoritesAndSync(context: Context) {
        val accessToken = getAccessToken()
        val refreshToken = getRefreshToken()

        val result = repo.getFavorites(accessToken, refreshToken, context)
        result.onSuccess { animes ->
            _favorites.value = animes
            // Merge al DataStore local
            context.favoritesDataStore.updateData { current ->
                current.toBuilder()
                    .clearAnimes()
                    .addAllAnimes(animes.map { it.toProto() })
                    .build()
            }
        }.onFailure {
            Log.e("Favorites", "Error al obtener favoritos", it)
        }
    }

    private suspend fun loadWatchingAndSync(context: Context) {
        val accessToken = getAccessToken()
        val refreshToken = getRefreshToken()

        val result = repo.getProgressAnimes("viendo", accessToken, refreshToken)
        result.onSuccess { animes ->
            _watching.value = animes
            context.followedDataStore.updateData { current ->
                current.toBuilder()
                    .clearAnimes()
                    .addAllAnimes(animes.map { it.toProtoFollowed() })
                    .build()
            }
        }.onFailure {
            Log.e("Watching", "Error al obtener animes viendo", it)
        }
    }

    private suspend fun loadCompletedAndSync(context: Context) {
        val accessToken = getAccessToken()
        val refreshToken = getRefreshToken()

        val result = repo.getProgressAnimes("completado", accessToken, refreshToken)
        result.onSuccess { animes ->
            _completed.value = animes
            context.completedDataStore.updateData { current ->
                current.toBuilder()
                    .clearAnimes()
                    .addAllAnimes(animes.map { it.toProtoCompleted() })
                    .build()
            }
        }.onFailure {
            Log.e("Completed", "Error al obtener animes completados", it)
        }
    }

    private suspend fun loadPausedAndSync(context: Context) {
        val accessToken = getAccessToken()
        val refreshToken = getRefreshToken()

        val result = repo.getProgressAnimes("en pausa", accessToken, refreshToken)
        result.onSuccess { animes ->
            _paused.value = animes
            context.pausedDataStore.updateData { current ->
                current.toBuilder()
                    .clearAnimes()
                    .addAllAnimes(animes.map { it.toProtoPaused() })
                    .build()
            }
        }.onFailure {
            Log.e("Paused", "Error al obtener animes en pausa", it)
        }
    }

    private suspend fun loadWatchedEpisodesAndSync(context: Context) {
        val accessToken = getAccessToken()
        val refreshToken = getRefreshToken()

        val result = repo.getWatchedEpisodes(accessToken, refreshToken)
        result.onSuccess { list ->
            _watchedEpisodes.value = list
            context.seenEpisodesDataStore.updateData { current ->
                current.toBuilder()
                    .clearEpisodeSlugs()
                    .addAllEpisodeSlugs(list)
                    .build()
            }
        }.onFailure {
            Log.e("Watched", "Error al obtener episodios vistos", it)
        }
    }

    suspend fun loadWatchedEpisodesForAnime(animeSlug: String, context: Context) {
        val accessToken = getAccessToken()
        val refreshToken = getRefreshToken()

        val result = repo.getWatchedEpisodesByAnime(animeSlug, accessToken, refreshToken)
        result.onSuccess { list ->
            context.seenEpisodesDataStore.updateData { current ->
                // Mantenemos todos los episodios que NO son de este anime, 
                // y agregamos la lista fresca del servidor para ESTE anime.
                // Generalmente los slugs de episodios son "animeSlug-episodio-X"
                val updatedSlugs = current.episodeSlugsList.filterNot { it.startsWith("$animeSlug-") }.toMutableList()
                updatedSlugs.addAll(list)

                current.toBuilder()
                    .clearEpisodeSlugs()
                    .addAllEpisodeSlugs(updatedSlugs)
                    .build()
            }
        }.onFailure {
            Log.e("Watched", "Error al obtener episodios vistos para $animeSlug", it)
        }
    }

    // ---- Auth actions ----

    fun signUp(email: String, password: String, displayName: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            val res = repo.signUp(email, password, displayName)
            if (res.isSuccess) {
                showVerifyEmailScreen.value = true
                _uiState.value = _uiState.value.copy(isLoading = false)
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = res.exceptionOrNull()?.message
                )
            }
        }
    }

    fun signIn(email: String, password: String, onSuccess: () -> Unit, username: String = "") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            val res = repo.signIn(email.trim(), password)
            if (res.isSuccess) {
                _uiState.value = _uiState.value.copy(isLoading = false)
                onSuccess()
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = res.exceptionOrNull()?.message
                )
            }
        }
    }

    // ---- Favorites (remote) ----

    fun loadFavorites(context: Context) {
        viewModelScope.launch {
            loadFavoritesAndSync(context)
        }
    }

    fun addFavorite(anime: AnimeSearched, context: Context) {
        viewModelScope.launch {
            val accessToken = getAccessToken()
            val refreshToken = getRefreshToken()

            val result = repo.addFavorite(anime, accessToken, refreshToken, context)
            result.onSuccess {
                Log.d("Favorites", "Favorito añadido correctamente")
            }.onFailure {
                Log.e("Favorites", "Error al añadir favorito", it)
            }
        }
    }

    fun deleteFavorite(animeSlug: String, context: Context) {
        viewModelScope.launch {
            val accessToken = getAccessToken()
            val refreshToken = getRefreshToken()

            val result = repo.deleteFavorite(animeSlug, accessToken, refreshToken, context)
            result.onSuccess {
                Log.d("Delete Favorites", "Favorito eliminado correctamente")
            }.onFailure {
                Log.e("Delete Favorites", "Error al eliminar favorito", it)
            }
        }
    }

    // ---- Progress (remote) ----

    fun setProgress(anime: AnimeSearched, status: String, context: Context) {
        viewModelScope.launch {
            val accessToken = getAccessToken()
            val refreshToken = getRefreshToken()

            val result = repo.setAnimeProgress(anime, normalizeProgressStatus(status), accessToken, refreshToken, context)
            result.onSuccess {
                Log.d("Progress", "Anime añadido correctamente")
            }.onFailure {
                Log.e("Progress", "Error al añadir progreso", it)
            }
        }
    }

    // ---- Watched episodes (remote) ----

    fun addWatchedEpisode(episodeSlug: String, context: Context) {
        viewModelScope.launch {
            val accessToken = getAccessToken()
            val refreshToken = getRefreshToken()

            val result = repo.addWatchedEpisode(episodeSlug, accessToken, refreshToken)
            result.onSuccess {
                Log.d("Watched", "Episodio visto añadido correctamente")
            }.onFailure {
                Log.e("Watched", "Error al añadir episodio visto", it)
            }
        }
    }

    fun deleteWatchedEpisode(episodeSlug: String, context: Context) {
        viewModelScope.launch {
            val accessToken = getAccessToken()
            val refreshToken = getRefreshToken()

            val result = repo.deleteWatchedEpisode(episodeSlug, accessToken, refreshToken)
            result.onSuccess {
                Log.d("Watched", "Episodio visto eliminado correctamente")
            }.onFailure {
                Log.e("Watched", "Error al eliminar episodio visto", it)
            }
        }
    }

    /**
     * Tras iniciar sesión: sube a la cuenta lo que el usuario guardó sin sesión
     * (favoritos, listas y vistos) y después descarga todo del servidor.
     * Sin esto, la descarga sustituía las listas locales y se perdían.
     */
    fun mergeLocalIntoAccount(context: Context) {
        if (!_isLoggedIn.value || isSyncing) return
        isSyncing = true
        viewModelScope.launch {
            try {
                val access = getAccessToken()
                val refresh = getRefreshToken()
                val favs = context.favoritesDataStore.data.first().animesList
                val remoteFavs = repo.getFavorites(access, refresh, context).getOrNull().orEmpty().map { it.slug }.toSet()
                favs.filter { it.slug !in remoteFavs }.forEach { f ->
                    repo.addFavorite(AnimeSearched(f.title, f.cover, f.slug, f.rating, f.type), access, refresh, context)
                }
                context.followedDataStore.data.first().animesList.forEach { a ->
                    repo.setAnimeProgress(AnimeSearched(a.title, a.cover, a.slug, a.rating, a.type), "watching", access, refresh, context)
                }
                context.pausedDataStore.data.first().animesList.forEach { a ->
                    repo.setAnimeProgress(AnimeSearched(a.title, a.cover, a.slug, a.rating, a.type), "paused", access, refresh, context)
                }
                context.completedDataStore.data.first().animesList.forEach { a ->
                    repo.setAnimeProgress(AnimeSearched(a.title, a.cover, a.slug, a.rating, a.type), "completed", access, refresh, context)
                }
                val seen = context.seenEpisodesDataStore.data.first().episodeSlugsList
                if (seen.isNotEmpty()) {
                    val remoteSeen = repo.getWatchedEpisodes(access, refresh).getOrNull().orEmpty().toSet()
                    seen.filter { it !in remoteSeen }.chunked(200).forEach { repo.addWatchedBatch(it) }
                }
            } catch (e: Exception) {
                Log.e("AuthVM", "Error subiendo datos locales", e)
            }
            try {
                loadAllFromServer(context)
                lastSyncedAt = System.currentTimeMillis()
            } finally {
                isSyncing = false
            }
        }
    }

    /** Marca o desmarca varios episodios de una vez (como "marcar todos" en la web). */
    fun setWatchedBatch(episodeSlugs: List<String>, watched: Boolean) {
        if (!_isLoggedIn.value || episodeSlugs.isEmpty()) return
        viewModelScope.launch {
            val result = if (watched) repo.addWatchedBatch(episodeSlugs) else repo.deleteWatchedBatch(episodeSlugs)
            result.onFailure { Log.e("Watched", "Error en batch de vistos", it) }
        }
    }

    // ---- Comentarios (igual que la sección de comentarios de /watch en la web) ----

    data class CommentsUiState(
        val episodeSlug: String? = null,
        val isLoading: Boolean = false,
        val isSending: Boolean = false,
        val comments: List<SupabaseApiService.Comment> = emptyList(),
        val error: String? = null
    )

    private val _comments = MutableStateFlow(CommentsUiState())
    val comments: StateFlow<CommentsUiState> = _comments.asStateFlow()

    fun loadComments(episodeSlug: String) {
        _comments.value = CommentsUiState(episodeSlug = episodeSlug, isLoading = true)
        viewModelScope.launch {
            repo.getComments(episodeSlug)
                .onSuccess { list ->
                    if (_comments.value.episodeSlug == episodeSlug) {
                        _comments.value = _comments.value.copy(
                            isLoading = false,
                            comments = list.sortedByDescending { it.created_at.orEmpty() }
                        )
                    }
                }
                .onFailure {
                    _comments.value = _comments.value.copy(isLoading = false, error = it.message)
                }
        }
    }

    fun postComment(content: String, onDone: (Boolean, String?) -> Unit) {
        val slug = _comments.value.episodeSlug ?: return
        val text = content.trim()
        if (text.isEmpty()) return
        _comments.value = _comments.value.copy(isSending = true)
        viewModelScope.launch {
            val res = repo.addComment(slug, text)
            _comments.value = _comments.value.copy(isSending = false)
            if (res.isSuccess) {
                onDone(true, null)
                loadComments(slug)
            } else {
                onDone(false, res.exceptionOrNull()?.message)
            }
        }
    }

    fun deleteComment(id: Long) {
        val before = _comments.value
        _comments.value = before.copy(comments = before.comments.filterNot { it.id == id })
        viewModelScope.launch {
            repo.deleteComment(id).onFailure {
                _comments.value = before.copy(error = it.message)
            }
        }
    }

    fun clearComments() {
        _comments.value = CommentsUiState()
    }

    // ---- Perfil: estadísticas y ajustes de cuenta (UserSettings de la web) ----

    private val _stats = MutableStateFlow<SupabaseApiService.StatsResponse?>(null)
    val stats: StateFlow<SupabaseApiService.StatsResponse?> = _stats.asStateFlow()

    private val _statsLoading = MutableStateFlow(false)
    val statsLoading: StateFlow<Boolean> = _statsLoading.asStateFlow()

    private val _username = MutableStateFlow(repo.getUsername().orEmpty())
    val username: StateFlow<String> = _username.asStateFlow()

    fun loadStats() {
        if (!_isLoggedIn.value) return
        _statsLoading.value = true
        viewModelScope.launch {
            repo.getStats()
                .onSuccess { _stats.value = it }
                .onFailure { Log.e("Stats", "Error al cargar estadísticas", it) }
            _statsLoading.value = false
        }
    }

    fun updateUsername(newName: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            repo.updateUsername(newName.trim())
                .onSuccess {
                    _username.value = newName.trim()
                    onResult(true, "Nombre actualizado")
                }
                .onFailure { onResult(false, it.message ?: "No se pudo cambiar el nombre") }
        }
    }

    fun updateEmail(newEmail: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            repo.updateEmail(newEmail.trim())
                .onSuccess { onResult(true, "Te hemos enviado un correo a la nueva dirección para confirmar el cambio") }
                .onFailure { onResult(false, it.message ?: "No se pudo cambiar el correo") }
        }
    }

    fun updatePassword(newPassword: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            repo.updatePassword(newPassword)
                .onSuccess { onResult(true, "Contraseña actualizada") }
                .onFailure { onResult(false, it.message ?: "No se pudo cambiar la contraseña") }
        }
    }

    fun deleteAccount(context: Context, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            repo.deleteAccount()
                .onSuccess {
                    logout(context)
                    _isLoggedIn.value = false
                    onResult(true, "Cuenta eliminada")
                }
                .onFailure { onResult(false, it.message ?: "No se pudo eliminar la cuenta") }
        }
    }

    // ---- Password reset ----

    fun resetPassword(
        email: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        viewModelScope.launch {
            _forgotPasswordState.value = _forgotPasswordState.value.copy(isLoading = true, error = null)

            val result = repo.resetPassword(email)

            result.onSuccess {
                _forgotPasswordState.value = _forgotPasswordState.value.copy(isLoading = false)
                onSuccess()
            }.onFailure {
                _forgotPasswordState.value = _forgotPasswordState.value.copy(
                    isLoading = false,
                    error = "Correo no encontrado o error del servidor"
                )
                onFailure(it.message ?: "Error desconocido")
            }
        }
    }

    // ---- Logout ----

    fun logout(context: Context) {
        repo.logout()

        viewModelScope.launch {
            // Borra todos los dataStore locales
            context.favoritesDataStore.updateData { it.toBuilder().clearAnimes().build() }
            context.followedDataStore.updateData { it.toBuilder().clearAnimes().build() }
            context.pausedDataStore.updateData { it.toBuilder().clearAnimes().build() }
            context.completedDataStore.updateData { it.toBuilder().clearAnimes().build() }
            context.seenEpisodesDataStore.updateData { it.toBuilder().clearEpisodeSlugs().build() }
        }

        // Reset sync state
        lastSyncedAt = 0L
        _favorites.value = emptyList()
        _watching.value = emptyList()
        _completed.value = emptyList()
        _paused.value = emptyList()
        _watchedEpisodes.value = emptyList()
        _stats.value = null
        _username.value = ""
        _isLoggedIn.value = false
    }

    fun setShowVerifyEmailScreen(value: Boolean) {
        showVerifyEmailScreen.value = value
    }

    fun setShowEmailChangePasswordScreen(value: Boolean) {
        showEmailChangePasswordScreen.value = value
    }
}

/**
 * El backend guarda el progreso con los valores que envía la web:
 * "watching", "completed", "paused" o "none".
 */
fun normalizeProgressStatus(status: String): String = when (status.trim().lowercase()) {
    "watching", "viendo", "siguiendo" -> "watching"
    "completed", "completado" -> "completed"
    "paused", "en pausa", "pausa" -> "paused"
    else -> "none"
}
