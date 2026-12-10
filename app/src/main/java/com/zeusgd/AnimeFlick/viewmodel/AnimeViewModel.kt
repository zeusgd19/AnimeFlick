package com.zeusgd.AnimeFlick.viewmodel

import UiState
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.animeflick.datastore.completedDataStore
import com.example.animeflick.datastore.favoritesDataStore
import com.example.animeflick.datastore.followedDataStore
import com.example.animeflick.datastore.pausedDataStore
import com.example.animeflick.datastore.seenEpisodesDataStore
import com.zeusgd.AnimeFlick.*
import com.zeusgd.AnimeFlick.model.*
import com.zeusgd.AnimeFlick.network.AnimeApiService
import com.zeusgd.AnimeFlick.network.RetrofitInstance.api
import com.zeusgd.AnimeFlick.network.RetrofitInstance.translateApi
import com.zeusgd.AnimeFlick.ui.auth.AuthViewModel
import com.zeusgd.AnimeFlick.ui.theme.toAnimeSearched
import com.zeusgd.AnimeFlick.ui.theme.toAnimeSearchedCompleted
import com.zeusgd.AnimeFlick.ui.theme.toAnimeSearchedFollowed
import com.zeusgd.AnimeFlick.ui.theme.toAnimeSearchedPaused
import getAiringAnimesGroupedByWeekday
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@OptIn(FlowPreview::class)
class AnimeViewModel(
    private val savedState: SavedStateHandle
) : ViewModel() {

    // ------------------------------------------------------------------
    // Estado de navegación
    // ------------------------------------------------------------------

    var currentScreen by mutableStateOf(
        savedState.get<String>("screen")
            ?.let { name -> Screen.entries.firstOrNull { it.name == name } }
            ?: Screen.Recientes
    )

    var selectedDay by mutableStateOf(savedState["day"] ?: todayName())

    // ------------------------------------------------------------------
    // Ficha de anime
    // ------------------------------------------------------------------

    var animeList by mutableStateOf<List<AnimeSearched>>(emptyList())
    var episodeList by mutableStateOf<List<Episode>>(emptyList())
    var animeInfo by mutableStateOf<Anime?>(null)
    var selectedAnime by mutableStateOf<AnimeSearched?>(null)
    var isLoadingAnime by mutableStateOf(false)
        private set

    /** Banner, nota y plataformas legales de AniList (como la ficha de la web). */
    var aniListInfo by mutableStateOf<com.zeusgd.AnimeFlick.network.AniListApi.Info?>(null)
        private set
    private var aniListJob: Job? = null

    /** Pila de fichas abiertas (para volver desde "Relacionados"). */
    private val animeBackStack = ArrayDeque<String>()

    // ------------------------------------------------------------------
    // Episodios y servidores
    // ------------------------------------------------------------------

    var selectedEpisode by mutableStateOf<Episode?>(null)
        private set
    var availableServers by mutableStateOf<List<Server>?>(null)
        private set
    var isLoadingServers by mutableStateOf(false)
        private set

    /** Variante preferida (SUB/DUB); se recuerda entre episodios como en la web. */
    var preferredVariant by mutableStateOf("SUB")

    /**
     * Orden de prueba para la reproducción automática (siguiente episodio o servidor caído):
     * primero los que se extraen sin WebView y son más estables.
     */
    private val preferredServers = listOf(
        "HLS", "YourUpload", "StreamTape", "Stape", "Voe", "MP4Upload", "Byse",
        "UPNShare", "SW", "StreamWish", "Okru"
    )

    private val _videoOptions = mutableStateOf<List<VideoExtractor.Option>?>(null)
    val videoOptions: State<List<VideoExtractor.Option>?> = _videoOptions

    var isLoadingEpisode by mutableStateOf(false)
        private set
    var isLoading by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)

    // ------------------------------------------------------------------
    // Inicio
    // ------------------------------------------------------------------

    var recentEpisodes = mutableStateListOf<RecentEpisode>()
    var animesOnAir by mutableStateOf<List<AnimeOnAir>>(emptyList())
        private set
    var homeError by mutableStateOf<String?>(null)
        private set
    var isLoadingHome by mutableStateOf(false)
        private set

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    // ------------------------------------------------------------------
    // Emisión (por día)
    // ------------------------------------------------------------------

    var airingAnimeByDay by mutableStateOf<Map<String, List<AiringAnime>>>(emptyMap())
    var isLoadingTemporada by mutableStateOf(false)
        private set

    // ------------------------------------------------------------------
    // Explorar (catálogo con filtros, como /search de la web)
    // ------------------------------------------------------------------

    private val _animeMap = mutableStateMapOf<String, SnapshotStateList<AnimeSearched>>()
    val animeMap: Map<String, SnapshotStateList<AnimeSearched>> = _animeMap
    private val pageMap = mutableMapOf<String, Int>()
    private val hasMoreMap = mutableMapOf<String, Boolean>()
    private val isLoadingMap = mutableStateMapOf<String, Boolean>()

    /** Género activo (clave de la web: "accion", "ciencia-ficcion"…), o null = todos. */
    var directoryGenre by mutableStateOf<String?>(null)
        private set

    /** Orden: "default" (recientes), "title", "rating". */
    var directoryOrder by mutableStateOf("default")
        private set

    // ------------------------------------------------------------------
    // Búsqueda
    // ------------------------------------------------------------------

    private val searchQuery = MutableStateFlow("")
    var isSearchingRemote by mutableStateOf(false)
        private set

    enum class AnimeStatus { None, Watching, Completed, Paused }

    data class Playable(
        val url: String,
        val headers: Map<String, String>,
        val slug: String,
        val server: String,
        /** "Nombre|SUB" o "Nombre|DUB", para no volver a probarlo si falla. */
        val key: String = server
    )

    init {
        DIRECTORY_TYPES.forEach { resetDirectory(it) }

        viewModelScope.launch {
            searchQuery
                .debounce(350)
                .map { it.trim() }
                .distinctUntilChanged()
                .collectLatest { q ->
                    if (q.length < 2) {
                        animeList = emptyList()
                        isSearchingRemote = false
                        return@collectLatest
                    }
                    isSearchingRemote = true
                    animeList = try {
                        api.searchAnime(q).data?.media.orEmpty()
                            .map { it.sanitized().let { a -> a.copy(title = a.title.applyRenames()) } }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("AnimeSearch", "Búsqueda fallida", e)
                        emptyList()
                    }
                    isSearchingRemote = false
                }
        }
    }

    // ------------------------------------------------------------------
    // Carga de la portada (llamar desde la UI principal, no al crear el VM:
    // el reproductor también crea un AnimeViewModel y no necesita esto)
    // ------------------------------------------------------------------

    private var homeRequested = false

    fun ensureHomeLoaded() {
        if (homeRequested) return
        homeRequested = true
        viewModelScope.launch {
            loadHome()
            loadAiring()
        }
    }

    private suspend fun loadHome(force: Boolean = false) = coroutineScope {
        if (!force && recentEpisodes.isNotEmpty() && animesOnAir.isNotEmpty()) return@coroutineScope
        isLoadingHome = recentEpisodes.isEmpty()
        homeError = null

        val recent = async {
            runCatching { api.getRecentEpisodes().data.orEmpty() }
        }
        val onAir = async {
            runCatching { api.getAnimesOnAir().data.orEmpty() }
        }

        recent.await()
            .onSuccess { list ->
                recentEpisodes.clear()
                recentEpisodes.addAll(
                    list.filter { (it.title as String?) != null }
                        .map { it.copy(title = it.title.applyRenames()) }
                )
            }
            .onFailure {
                Log.w("Home", "Error en episodios recientes", it)
                homeError = "No se han podido cargar los episodios recientes"
            }

        onAir.await()
            .onSuccess { list ->
                animesOnAir = list.filter { !it.slug.isNullOrBlank() && !it.title.isNullOrBlank() }
                    .map { it.copy(title = it.title?.applyRenames()) }
            }
            .onFailure { Log.w("Home", "Error en animes en emisión", it) }

        isLoadingHome = false
    }

    private suspend fun loadAiring(force: Boolean = false) {
        if (!force && airingAnimeByDay.isNotEmpty()) return
        isLoadingTemporada = true
        try {
            val result = getAiringAnimesGroupedByWeekday()
            airingAnimeByDay = result
                .mapValues { entry -> entry.value.map { it.copy(title = it.title.applyRenames()) } }
                .mapKeys { it.key.replaceFirstChar(Char::uppercase) }
        } finally {
            isLoadingTemporada = false
        }
    }

    fun refreshRecentEpisodes() {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                loadHome(force = true)
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun refreshAiring() {
        viewModelScope.launch { loadAiring(force = true) }
    }

    // ------------------------------------------------------------------
    // Navegación
    // ------------------------------------------------------------------

    fun clearError() {
        errorMessage = null
    }

    fun navigateTo(screen: Screen) = viewModelScope.launch {
        currentScreen = screen
        savedState["screen"] = screen.name
        when (screen) {
            Screen.Recientes -> loadHome()
            Screen.Temporada -> loadAiring()
            Screen.Explorar -> ensureDirectory(DIRECTORY_TYPES.first())
            else -> Unit
        }
    }

    fun selectDay(day: String) {
        selectedDay = day
        savedState["day"] = day
    }

    // ------------------------------------------------------------------
    // Ficha
    // ------------------------------------------------------------------

    /**
     * Abre la ficha de un anime por su slug, igual que /anime/[slug] en la web.
     * `hint` (si lo hay) se usa para mostrar algo mientras llega la respuesta.
     */
    fun openAnime(
        slug: String,
        hint: AnimeSearched? = null,
        addToBackStack: Boolean = false,
        resetBackStack: Boolean = !addToBackStack
    ) {
        if (slug.isBlank()) return
        if (addToBackStack) selectedAnime?.slug?.let { animeBackStack.addLast(it) }
        if (resetBackStack) animeBackStack.clear()

        viewModelScope.launch {
            isLoadingAnime = true
            try {
                val info = api.getAnimeInfo(slug).data
                    ?: throw IllegalStateException("Anime no encontrado")
                val fixed = info.copy(
                    title = info.title.applyRenames(),
                    episodes = info.episodes.orEmpty().sortedBy { it.number }
                )
                val base = AnimeSearched(
                    title = fixed.title,
                    cover = fixed.cover ?: hint?.cover.orEmpty(),
                    slug = slug,
                    rating = fixed.rating ?: hint?.rating ?: "N/A",
                    type = fixed.type ?: hint?.type ?: "Anime",
                    synopsis = fixed.synopsis
                )
                episodeList = fixed.episodes.orEmpty()
                animeInfo = fixed
                selectedAnime = base

                aniListInfo = null
                aniListJob?.cancel()
                aniListJob = viewModelScope.launch {
                    aniListInfo = com.zeusgd.AnimeFlick.network.AniListApi.fetchByTitle(info.title)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AnimeDetail", "No se pudo abrir $slug", e)
                errorMessage = "No se ha podido cargar el anime. Prueba de nuevo."
            } finally {
                isLoadingAnime = false
            }
        }
    }

    /** Compatibilidad con las pantallas antiguas. */
    fun loadEpisodes(anime: AnimeSearched) = openAnime(anime.slug, anime)

    /** Cierra la ficha actual. Devuelve true si se ha vuelto a una ficha anterior. */
    fun closeAnime(): Boolean {
        val previous = animeBackStack.removeLastOrNull()
        if (previous != null) {
            openAnime(previous, addToBackStack = false, resetBackStack = false)
            return true
        }
        selectedAnime = null
        animeInfo = null
        aniListInfo = null
        episodeList = emptyList()
        return false
    }

    // ------------------------------------------------------------------
    // Explorar
    // ------------------------------------------------------------------

    private fun directoryKey(type: String) = type

    private fun resetDirectory(type: String) {
        _animeMap[type] = mutableStateListOf()
        pageMap[type] = 1
        hasMoreMap[type] = true
        isLoadingMap[type] = false
    }

    fun setDirectoryFilter(genre: String?, order: String = directoryOrder) {
        if (genre == directoryGenre && order == directoryOrder) return
        directoryGenre = genre
        directoryOrder = order
        DIRECTORY_TYPES.forEach { resetDirectory(it) }
    }

    fun isDirectoryLoading(type: String) = isLoadingMap[type] == true
    fun directoryHasMore(type: String) = hasMoreMap[type] != false

    private fun ensureDirectory(type: String) {
        if (_animeMap[type]?.isEmpty() == true) loadMoreAnimes(type)
    }

    fun loadMoreAnimes(type: String) {
        val key = directoryKey(type)
        if (isLoadingMap[key] == true || hasMoreMap[key] == false) return

        isLoadingMap[key] = true
        val page = pageMap[key] ?: 1
        val genre = directoryGenre
        val order = directoryOrder

        viewModelScope.launch {
            try {
                val result = api.getAnimesFiltering(
                    order = order,
                    page = page,
                    filter = AnimeApiService.AnimeFilterRequest(
                        types = listOf(type),
                        genres = listOfNotNull(genre)
                    )
                )
                // Si el filtro ha cambiado mientras cargaba, descartamos
                if (genre != directoryGenre || order != directoryOrder) return@launch

                val media = result.data?.media.orEmpty()
                    .map { it.sanitized().let { a -> a.copy(title = a.title.applyRenames()) } }
                val existing = _animeMap[key]?.map { it.slug }?.toHashSet() ?: hashSetOf()
                _animeMap[key]?.addAll(media.filter { it.slug !in existing })
                pageMap[key] = page + 1
                hasMoreMap[key] = (result.data?.hasNextPage ?: media.isNotEmpty()) && media.isNotEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Directory", "Error al cargar $type página $page", e)
            } finally {
                isLoadingMap[key] = false
            }
        }
    }

    fun getAnimeList(type: String): List<AnimeSearched> = animeMap[directoryKey(type)] ?: emptyList()

    // ------------------------------------------------------------------
    // Búsqueda
    // ------------------------------------------------------------------

    fun search(query: String) {
        searchQuery.value = query
    }

    suspend fun searchDirect(query: String): List<AnimeSearched> = try {
        api.searchAnime(query).data?.media.orEmpty()
            .map { it.sanitized().let { a -> a.copy(title = a.title.applyRenames()) } }
    } catch (e: Exception) {
        Log.w("AnimeSearch", "Búsqueda fallida", e)
        emptyList()
    }

    // ------------------------------------------------------------------
    // Listas locales (DataStore)
    // ------------------------------------------------------------------

    private fun hasSlugFollowed(u: UiState<FollowedAnimes>, slug: String): Boolean =
        (u as? UiState.Success<FollowedAnimes>)?.data?.animesList?.any { it.slug == slug } == true

    private fun hasSlugCompleted(u: UiState<CompletedAnimes>, slug: String): Boolean =
        (u as? UiState.Success<CompletedAnimes>)?.data?.animesList?.any { it.slug == slug } == true

    private fun hasSlugPaused(u: UiState<PausedAnimes>, slug: String): Boolean =
        (u as? UiState.Success<PausedAnimes>)?.data?.animesList?.any { it.slug == slug } == true

    fun statusFlow(context: Context, slug: String): Flow<AnimeStatus> =
        combine(
            followedUiState(context),
            completedUiState(context),
            pausedUiState(context)
        ) { followed, completed, paused ->
            when {
                hasSlugCompleted(completed, slug) -> AnimeStatus.Completed
                hasSlugPaused(paused, slug) -> AnimeStatus.Paused
                hasSlugFollowed(followed, slug) -> AnimeStatus.Watching
                else -> AnimeStatus.None
            }
        }.catch { emit(AnimeStatus.None) }

    fun setStatus(context: Context, anime: AnimeSearched, status: AnimeStatus) {
        viewModelScope.launch {
            removeFollowedNow(context, anime.slug)
            removeCompletedNow(context, anime.slug)
            removePausedNow(context, anime.slug)
            when (status) {
                AnimeStatus.Watching -> addFollowed(context, anime)
                AnimeStatus.Completed -> addCompleted(context, anime)
                AnimeStatus.Paused -> addPaused(context, anime)
                AnimeStatus.None -> Unit
            }
        }
    }

    fun favoritesUiState(context: Context): Flow<UiState<FavoriteAnimes>> = flow {
        emit(UiState.Loading)
        emitAll(context.favoritesDataStore.data.map { UiState.Success(it) })
    }

    fun followedUiState(context: Context): Flow<UiState<FollowedAnimes>> = flow {
        emit(UiState.Loading)
        emitAll(context.followedDataStore.data.map { UiState.Success(it) })
    }

    fun completedUiState(context: Context): Flow<UiState<CompletedAnimes>> = flow {
        emit(UiState.Loading)
        emitAll(context.completedDataStore.data.map { UiState.Success(it) })
    }

    fun pausedUiState(context: Context): Flow<UiState<PausedAnimes>> = flow {
        emit(UiState.Loading)
        emitAll(context.pausedDataStore.data.map { UiState.Success(it) })
    }

    fun addFavorite(context: Context, anime: AnimeSearched) {
        viewModelScope.launch {
            context.favoritesDataStore.updateData { current ->
                if (current.animesList.any { it.slug == anime.slug }) current
                else current.toBuilder().addAnimes(anime.sanitized().toProto()).build()
            }
        }
    }

    fun removeFavorite(context: Context, slug: String) {
        viewModelScope.launch {
            context.favoritesDataStore.updateData { current ->
                FavoriteAnimes.newBuilder().addAllAnimes(current.animesList.filterNot { it.slug == slug }).build()
            }
        }
    }

    fun addFollowed(context: Context, anime: AnimeSearched) {
        viewModelScope.launch {
            context.followedDataStore.updateData { current ->
                if (current.animesList.any { it.slug == anime.slug }) current
                else current.toBuilder().addAnimes(anime.sanitized().toProtoFollowed()).build()
            }
        }
    }

    private suspend fun removeFollowedNow(context: Context, slug: String) {
        context.followedDataStore.updateData { current ->
            FollowedAnimes.newBuilder().addAllAnimes(current.animesList.filterNot { it.slug == slug }).build()
        }
    }

    fun removeFollowed(context: Context, slug: String) {
        viewModelScope.launch { removeFollowedNow(context, slug) }
    }

    fun addCompleted(context: Context, anime: AnimeSearched) {
        viewModelScope.launch {
            context.completedDataStore.updateData { current ->
                if (current.animesList.any { it.slug == anime.slug }) current
                else current.toBuilder().addAnimes(anime.sanitized().toProtoCompleted()).build()
            }
        }
    }

    private suspend fun removeCompletedNow(context: Context, slug: String) {
        context.completedDataStore.updateData { current ->
            CompletedAnimes.newBuilder().addAllAnimes(current.animesList.filterNot { it.slug == slug }).build()
        }
    }

    fun removeCompleted(context: Context, slug: String) {
        viewModelScope.launch { removeCompletedNow(context, slug) }
    }

    fun addPaused(context: Context, anime: AnimeSearched) {
        viewModelScope.launch {
            context.pausedDataStore.updateData { current ->
                if (current.animesList.any { it.slug == anime.slug }) current
                else current.toBuilder().addAnimes(anime.sanitized().toProtoPaused()).build()
            }
        }
    }

    private suspend fun removePausedNow(context: Context, slug: String) {
        context.pausedDataStore.updateData { current ->
            PausedAnimes.newBuilder().addAllAnimes(current.animesList.filterNot { it.slug == slug }).build()
        }
    }

    fun removePaused(context: Context, slug: String) {
        viewModelScope.launch { removePausedNow(context, slug) }
    }

    fun markEpisodeSeen(context: Context, slug: String) {
        viewModelScope.launch {
            context.seenEpisodesDataStore.updateData { current ->
                if (!current.episodeSlugsList.contains(slug)) current.toBuilder().addEpisodeSlugs(slug).build()
                else current
            }
        }
    }

    fun unmarkEpisodeSeen(context: Context, slug: String) {
        viewModelScope.launch {
            context.seenEpisodesDataStore.updateData { current ->
                SeenEpisodes.newBuilder().addAllEpisodeSlugs(current.episodeSlugsList.filterNot { it == slug }).build()
            }
        }
    }

    /** Marca/desmarca varios episodios de golpe en local. */
    fun setEpisodesSeen(context: Context, slugs: Collection<String>, seen: Boolean) {
        if (slugs.isEmpty()) return
        viewModelScope.launch {
            context.seenEpisodesDataStore.updateData { current ->
                val set = current.episodeSlugsList.toMutableSet()
                if (seen) set.addAll(slugs) else set.removeAll(slugs.toSet())
                SeenEpisodes.newBuilder().addAllEpisodeSlugs(set).build()
            }
        }
    }

    fun isEpisodeSeenFlow(context: Context): Flow<Set<String>> =
        context.seenEpisodesDataStore.data.map { it.episodeSlugsList.toSet() }

    suspend fun translateSinopsis(texto: String, destino: String): String = try {
        translateApi.translate(TranslateRequest(q = texto, source = "", target = destino)).content.translation
    } catch (e: Exception) {
        Log.w("Translate", "Traducción fallida", e)
        texto
    }

    // ------------------------------------------------------------------
    // Servidores y reproducción
    // ------------------------------------------------------------------

    fun onEpisodeSelected(episode: Episode) {
        selectedEpisode = episode
        availableServers = null
        isLoadingServers = true
        viewModelScope.launch {
            try {
                availableServers = getEmbedPlayerEpisode(episode.slug)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Servers", "Error al cargar servidores", e)
                availableServers = emptyList()
            } finally {
                isLoadingServers = false
            }
        }
    }

    fun clearSelectedEpisode() {
        selectedEpisode = null
        availableServers = null
        isLoadingServers = false
        clearVideoOptions()
    }

    fun clearVideoOptions() {
        _videoOptions.value = null
    }

    /** Servidores reproducibles del episodio (descarta los que solo tienen enlace de descarga). */
    suspend fun getEmbedPlayerEpisode(slug: String): List<Server> = try {
        api.getEmbedPlayer(slug).data?.servers.orEmpty()
            .filter { (it.name as String?) != null && it.playableUrl != null }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("Servers", "Error al pedir servidores de $slug", e)
        emptyList()
    }

    /**
     * Busca el primer servidor del episodio que dé un vídeo reproducible en el reproductor nativo.
     * Prueba primero la variante preferida (SUB/DUB) y salta los servidores de [exclude].
     */
    suspend fun findPlayableForSlug(
        episodeSlug: String,
        serverOrder: List<String> = preferredServers,
        context: Context,
        variant: String = preferredVariant,
        exclude: Set<String> = emptySet()
    ): Playable? {
        val all = getEmbedPlayerEpisode(episodeSlug).filter { it.key !in exclude }
        val rank = { srv: Server ->
            serverOrder.indexOfFirst { it.equals(srv.name, ignoreCase = true) }.let { if (it < 0) serverOrder.size else it }
        }
        // Variante preferida primero; dentro de cada una, el orden de servidores
        val ordered = all.sortedWith(compareBy<Server>({ if (it.variantLabel == variant) 0 else 1 }, rank))

        for (server in ordered) {
            val url = server.playableUrl ?: continue
            if (server.name.equals("okru", ignoreCase = true)) {
                val candidate = VideoExtractor.extractOkruVideo(url).firstOrNull() ?: continue
                if (isVideoPlayable(candidate.url, candidate.headers)) {
                    return Playable(candidate.url, candidate.headers, episodeSlug, server.name, server.key)
                }
                continue
            }
            val video = VideoExtractor.extract(server.name, url, context) ?: continue
            if (video.first.startsWith("file://") || isVideoPlayable(video.first, video.second)) {
                return Playable(video.first, video.second, episodeSlug, server.name, server.key)
            }
        }
        return null
    }

    private fun nextEpisodeSlug(current: String): String? {
        val m = Regex("""^(.*?)(\d+)$""").find(current) ?: return null
        val prefix = m.groupValues[1]
        val numStr = m.groupValues[2]
        val nextNum = (numStr.toLong() + 1).toString().padStart(numStr.length, '0')
        return prefix + nextNum
    }

    suspend fun findPlayableForNext(
        currentSlug: String,
        serverOrder: List<String> = preferredServers,
        context: Context
    ): Playable? {
        val next = nextEpisodeSlug(currentSlug) ?: return null
        return findPlayableForSlug(next, serverOrder, context)
    }

    /** Reproduce un servidor concreto (nombre + variante). */
    fun playServer(context: Context, episodeSlug: String, server: Server) {
        preferredVariant = server.variantLabel
        playEmbed(context, episodeSlug, server.name, server.playableUrl)
    }

    /**
     * Compatibilidad: reproduce por nombre de servidor (usa la variante preferida si hay dos).
     * Con isNext=true busca el siguiente episodio y lo abre con el primer servidor que funcione.
     */
    fun onEpisodeClick(context: Context, episodeSlug: String, server: String, isNext: Boolean) {
        viewModelScope.launch {
            if (isNext) {
                isLoadingEpisode = true
                try {
                    val next = nextEpisodeSlug(episodeSlug) ?: return@launch
                    val playable = findPlayableForSlug(next, preferredServers, context)
                    if (playable != null) startPlayer(context, playable.url, playable.headers, next, playable.server, setOf(playable.key))
                    else Toast.makeText(context, "No se puede reproducir el siguiente episodio", Toast.LENGTH_SHORT).show()
                } finally {
                    isLoadingEpisode = false
                }
                return@launch
            }
            val servers = getEmbedPlayerEpisode(episodeSlug)
                .filter { it.name.equals(server, ignoreCase = true) }
                .sortedBy { if (it.variantLabel == preferredVariant) 0 else 1 }
            playEmbed(context, episodeSlug, server, servers.firstOrNull()?.playableUrl)
        }
    }

    private fun playEmbed(context: Context, episodeSlug: String, server: String, embedUrl: String?) {
        viewModelScope.launch {
            isLoadingEpisode = true
            errorMessage = null
            try {
                if (server.equals("okru", ignoreCase = true) && !embedUrl.isNullOrEmpty()) {
                    val options = VideoExtractor.extractOkruVideo(embedUrl)
                    if (options.isNotEmpty()) {
                        _videoOptions.value = options
                        return@launch
                    }
                }

                // 1. El servidor elegido
                val chosenKey = "$server|$preferredVariant"
                val extracted = embedUrl?.let { VideoExtractor.extract(server, it, context) }
                if (extracted != null) {
                    startPlayer(context, extracted.first, extracted.second, episodeSlug, server, setOf(chosenKey))
                    return@launch
                }

                // 2. No arranca solo (p. ej. pide pulsar "play" o verificar que eres una persona):
                //    abrimos su reproductor para que el usuario pulse play; el vídeo pasa a ExoPlayer.
                if (!embedUrl.isNullOrEmpty() && embedUrl.startsWith("http")) {
                    startPlayer(context, "", emptyMap(), episodeSlug, server, setOf(chosenKey), embedUrl = embedUrl)
                    return@launch
                }
                throw Exception("No se pudo abrir $server")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("EPISODE_CLICK", "Error al abrir el episodio", e)
                Toast.makeText(context, e.message ?: "Error al cargar el episodio", Toast.LENGTH_LONG).show()
                errorMessage = e.message ?: "Error al reproducir el episodio"
            } finally {
                isLoadingEpisode = false
            }
        }
    }

    private fun startPlayer(
        context: Context,
        url: String,
        headers: Map<String, String>,
        episodeSlug: String,
        server: String,
        triedServers: Set<String> = emptySet(),
        embedUrl: String? = null
    ) {
        val intent = Intent(context, VideoPlayerActivity::class.java).apply {
            if (embedUrl != null) putExtra("embedUrl", embedUrl) else putExtra("videoUrl", url)
            putExtra("headers", HashMap(headers))
            putExtra("currentSlug", episodeSlug)
            putExtra("currentServer", server)
            putExtra("variant", preferredVariant)
            putStringArrayListExtra("triedServers", ArrayList(triedServers))
        }
        context.startActivity(intent)
    }

    suspend fun isVideoPlayable(videoUrl: String, headers: Map<String, String>): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(videoUrl).apply {
                    headers.forEach { (k, v) -> addHeader(k, v) }
                }.build()
                probeClient.newCall(request).execute().use { it.isSuccessful }
            } catch (e: Exception) {
                false
            }
        }

    // ------------------------------------------------------------------
    // Sincronización local <-> remoto
    // ------------------------------------------------------------------

    fun syncAllRemoteAnimesToLocal(authViewModel: AuthViewModel, context: Context) {
        authViewModel.favorites.value.forEach { addFavorite(context, it) }
        authViewModel.watching.value.forEach { addFollowed(context, it) }
        authViewModel.completed.value.forEach { addCompleted(context, it) }
        authViewModel.paused.value.forEach { addPaused(context, it) }
        authViewModel.watchedEpisodes.value.forEach { markEpisodeSeen(context, it) }
    }

    suspend fun syncAllLocalAnimesToRemote(authViewModel: AuthViewModel, context: Context) {
        if (authViewModel.getAccessToken().isBlank() || authViewModel.getRefreshToken().isBlank()) return

        context.favoritesDataStore.data.first().animesList.forEach {
            authViewModel.addFavorite(it.toAnimeSearched(), context)
        }
        context.followedDataStore.data.first().animesList.forEach {
            authViewModel.setProgress(it.toAnimeSearchedFollowed(), "watching", context)
        }
        context.completedDataStore.data.first().animesList.forEach {
            authViewModel.setProgress(it.toAnimeSearchedCompleted(), "completed", context)
        }
        context.pausedDataStore.data.first().animesList.forEach {
            authViewModel.setProgress(it.toAnimeSearchedPaused(), "paused", context)
        }
        val seen = context.seenEpisodesDataStore.data.first().episodeSlugsList
        authViewModel.setWatchedBatch(seen, watched = true)
    }

    companion object {
        /** Tipos del catálogo, en el orden de las pestañas de Explorar. */
        val DIRECTORY_TYPES = listOf("tv", "movie", "ova", "special")

        private val probeClient: OkHttpClient by lazy {
            OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).build()
        }

        val WEEK_DAYS = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")

        fun todayName(): String {
            val dow = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)
            // Calendar: domingo = 1 … sábado = 7
            return WEEK_DAYS[(dow + 5) % 7]
        }
    }
}
