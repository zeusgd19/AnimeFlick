package com.zeusgd.AnimeFlick.ui.theme

import UiState
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zeusgd.AnimeFlick.model.AnimeSearched
import com.zeusgd.AnimeFlick.model.Episode
import com.zeusgd.AnimeFlick.model.prettyType
import com.zeusgd.AnimeFlick.network.ApiConfig
import com.zeusgd.AnimeFlick.ui.auth.AuthViewModel
import com.zeusgd.AnimeFlick.ui.visuals.AfColors
import com.zeusgd.AnimeFlick.viewmodel.AnimeViewModel

/**
 * Ficha de un anime, con la misma estructura que /anime/[slug] de la web:
 * cabecera con banner y portada flotante, badges, acciones (lista y favorito),
 * y debajo Información o Episodios.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimeDetailScreen(
    context: Context,
    viewModel: AnimeViewModel,
    authViewModel: AuthViewModel,
    onBack: () -> Unit,
    onOpenGenre: (String) -> Unit,
    onRequireLogin: () -> Unit
) {
    val anime = viewModel.selectedAnime ?: return
    val info = viewModel.animeInfo ?: return
    val aniList = viewModel.aniListInfo
    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()

    val favState by viewModel.favoritesUiState(context).collectAsState(initial = UiState.Loading)
    val isFavorite = (favState as? UiState.Success)?.data?.animesList?.any { it.slug == anime.slug } == true
    val status by remember(anime.slug) { viewModel.statusFlow(context, anime.slug) }
        .collectAsState(initial = AnimeViewModel.AnimeStatus.None)
    val seen by viewModel.isEpisodeSeenFlow(context).collectAsState(initial = emptySet())

    var tab by rememberSaveable(anime.slug) { mutableIntStateOf(0) }
    var reversed by rememberSaveable(anime.slug) { mutableStateOf(false) }
    var query by rememberSaveable(anime.slug) { mutableStateOf("") }
    var synopsis by remember(anime.slug) { mutableStateOf(info.synopsis.orEmpty()) }

    LaunchedEffect(anime.slug, isLoggedIn) {
        if (isLoggedIn) authViewModel.loadWatchedEpisodesForAnime(anime.slug, context)
    }
    // Traducción de la sinopsis si la app no está en español
    val lang = context.resources.configuration.locales[0].language
    LaunchedEffect(anime.slug, lang) {
        if (lang != "es" && !info.synopsis.isNullOrBlank()) {
            synopsis = viewModel.translateSinopsis(info.synopsis, lang)
        }
    }

    val episodes = viewModel.episodeList
    val episodeSlugs = remember(episodes) { episodes.map { it.slug }.toSet() }
    val seenHere = remember(seen, episodeSlugs) { seen.intersect(episodeSlugs) }
    val nextEpisode = remember(episodes, seenHere) {
        episodes.firstOrNull { it.slug !in seenHere } ?: episodes.lastOrNull()
    }
    val visibleEpisodes = remember(episodes, reversed, query) {
        val filtered = if (query.isBlank()) episodes else episodes.filter { it.number.toString().contains(query) }
        if (reversed) filtered.reversed() else filtered
    }

    fun toggleSeen(ep: Episode, markSeen: Boolean) {
        if (markSeen) viewModel.markEpisodeSeen(context, ep.slug) else viewModel.unmarkEpisodeSeen(context, ep.slug)
        if (isLoggedIn) {
            if (markSeen) authViewModel.addWatchedEpisode(ep.slug, context)
            else authViewModel.deleteWatchedEpisode(ep.slug, context)
        }
    }

    fun toggleFavorite() {
        if (isFavorite) {
            viewModel.removeFavorite(context, anime.slug)
            if (isLoggedIn) authViewModel.deleteFavorite(anime.slug, context)
            Toast.makeText(context, "Eliminado de favoritos", Toast.LENGTH_SHORT).show()
        } else {
            viewModel.addFavorite(context, anime)
            if (isLoggedIn) authViewModel.addFavorite(anime, context)
            Toast.makeText(context, "Añadido a favoritos", Toast.LENGTH_SHORT).show()
        }
    }

    fun share() {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, anime.title)
            putExtra(Intent.EXTRA_TEXT, "${anime.title} en AnimeFlick: ${ApiConfig.animeWebUrl(anime.slug)}")
        }
        context.startActivity(Intent.createChooser(send, "Compartir"))
    }

    val listState = rememberLazyListState()

    Box(
        Modifier
            .fillMaxSize()
            .background(AfColors.Background)
    ) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            // ---------- Cabecera ----------
            item(key = "hero") {
                DetailHero(
                    anime = anime,
                    bannerUrl = aniList?.banner ?: info.cover,
                    status = info.status,
                    nextAiring = info.next_airing_episode,
                    altTitles = info.alternative_titles.orEmpty().filter { it.isNotBlank() }
                )
            }

            item(key = "actions") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProgressMenuButton(
                        current = status.toDetail(),
                        onSelect = { sel ->
                            viewModel.setStatus(context, anime, sel.toVm())
                            if (isLoggedIn) authViewModel.setProgress(anime, sel.apiValue(), context)
                            val msg = if (sel == DetailStatus.NONE) "Quitado de tu lista" else "Añadido a ${sel.label()}"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    )
                    AfOutlineButton(
                        text = if (isFavorite) "En favoritos" else "Favorito",
                        icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        iconTint = if (isFavorite) AfColors.Destructive else AfColors.Foreground,
                        onClick = ::toggleFavorite
                    )
                }
            }

            item(key = "tabs") {
                SegmentedPills(
                    options = listOf(0 to "Información", 1 to "Episodios (${episodes.size})"),
                    selected = tab,
                    onSelect = { tab = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }

            if (tab == 0) {
                item(key = "synopsis") {
                    SynopsisCard(synopsis, Modifier.padding(horizontal = 16.dp))
                }
                item(key = "stats") {
                    DetailStatsGrid(info, episodes.size, aniList, Modifier.padding(16.dp))
                }
                item(key = "genres") {
                    GenresCard(info.genres.orEmpty(), onOpenGenre, Modifier.padding(horizontal = 16.dp))
                }
                item(key = "related") {
                    RelatedSection(
                        info.related.orEmpty(),
                        onOpen = { slug -> viewModel.openAnime(slug, addToBackStack = true) },
                        modifier = Modifier.padding(16.dp)
                    )
                }
                item(key = "legal") {
                    LegalStreamingCard(anime.title, aniList, Modifier.padding(horizontal = 16.dp))
                }
            } else {
                item(key = "ep-toolbar") {
                    EpisodesToolbar(
                        total = episodes.size,
                        seenCount = seenHere.size,
                        query = query,
                        onQueryChange = { query = it },
                        reversed = reversed,
                        onToggleOrder = { reversed = !reversed },
                        allSeen = episodes.isNotEmpty() && seenHere.size == episodes.size,
                        onToggleAll = {
                            val markAll = seenHere.size != episodes.size
                            val slugs = if (markAll) episodeSlugs - seenHere else seenHere
                            viewModel.setEpisodesSeen(context, slugs, markAll)
                            if (isLoggedIn) authViewModel.setWatchedBatch(slugs.toList(), markAll)
                        },
                        nextEpisode = nextEpisode,
                        onContinue = { viewModel.onEpisodeSelected(it) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                if (visibleEpisodes.isEmpty() && episodes.isNotEmpty()) {
                    item(key = "ep-empty") {
                        EmptyState("Sin resultados", "No hay ningún episodio con ese número.", Modifier.padding(16.dp))
                    }
                }
                episodeItems(
                    episodes = visibleEpisodes,
                    seen = seen,
                    onPlay = { viewModel.onEpisodeSelected(it) },
                    onToggleSeen = ::toggleSeen
                )
            }
        }

        // Barra superior flotante sobre el banner
        val scrolled = listState.firstVisibleItemIndex > 0
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (scrolled) AfColors.Background.copy(alpha = 0.95f) else AfColors.Background.copy(alpha = 0f))
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleIconButton(Icons.Default.ArrowBack, "Volver", onBack)
            Text(
                anime.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
                    .alpha(if (scrolled) 1f else 0f)
            )
            CircleIconButton(Icons.Default.Share, "Compartir", ::share)
            Spacer(Modifier.width(8.dp))
            CircleIconButton(
                if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                "Favorito",
                ::toggleFavorite,
                tint = if (isFavorite) AfColors.Destructive else AfColors.Foreground
            )
        }
    }

    EpisodeSheetHost(
        viewModel = viewModel,
        authViewModel = authViewModel,
        animeTitle = anime.title,
        seenEpisodes = seen,
        onToggleSeen = ::toggleSeen,
        onRequireLogin = onRequireLogin
    )
}

@Composable
private fun CircleIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: androidx.compose.ui.graphics.Color = AfColors.Foreground
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(AfColors.Background.copy(alpha = 0.6f))
            .border(1.dp, AfColors.Border, CircleShape)
    ) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailHero(
    anime: AnimeSearched,
    bannerUrl: String?,
    status: String?,
    nextAiring: String?,
    altTitles: List<String>
) {
    Box(Modifier.fillMaxWidth()) {
        // Banner de fondo
        AfImage(
            bannerUrl, null,
            Modifier
                .matchParentSize()
                .blur(1.dp)
                .alpha(0.35f)
        )
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to AfColors.Background.copy(alpha = 0.3f),
                        0.6f to AfColors.Background.copy(alpha = 0.8f),
                        1f to AfColors.Background
                    )
                )
        )
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 60.dp, bottom = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                // Portada flotante con halo
                Box {
                    Box(
                        Modifier
                            .matchParentSize()
                            .padding(4.dp)
                            .blur(18.dp)
                            .background(AfColors.Foreground.copy(alpha = 0.12f), Shape3xl)
                    )
                    AfImage(
                        anime.cover, anime.title,
                        Modifier
                            .width(118.dp)
                            .aspectRatio(POSTER_RATIO)
                            .clip(Shape3xl)
                            .border(1.dp, AfColors.Border, Shape3xl)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AfBadge(prettyType(anime.type))
                        if (!status.isNullOrBlank()) AfBadge(status)
                        if (anime.rating.isNotBlank() && anime.rating != "N/A") AfBadge("⭐ ${anime.rating}")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        anime.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = AfColors.Foreground,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!nextAiring.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                AfBadge("⏭ Próximo episodio: $nextAiring")
            }
            if (altTitles.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Alternativos: " + altTitles.take(4).joinToString(" · ") + if (altTitles.size > 4) " · …" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = AfColors.Muted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
