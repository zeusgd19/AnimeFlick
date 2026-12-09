package com.zeusgd.AnimeFlick.ui.theme

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Login
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zeusgd.AnimeFlick.model.AnimeOnAir
import com.zeusgd.AnimeFlick.model.AnimeSearched
import com.zeusgd.AnimeFlick.model.Episode
import com.zeusgd.AnimeFlick.model.RecentEpisode
import com.zeusgd.AnimeFlick.model.prettyType
import com.zeusgd.AnimeFlick.ui.auth.AuthViewModel
import com.zeusgd.AnimeFlick.ui.visuals.AfColors
import com.zeusgd.AnimeFlick.viewmodel.AnimeViewModel
import kotlinx.coroutines.delay

/**
 * Portada: misma estructura que la home de la web
 * (Hero destacado → Episodios recientes → En emisión → Explorar por géneros).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecientesScreen(
    viewModel: AnimeViewModel,
    authViewModel: AuthViewModel,
    onOpenAnime: (slug: String, hint: AnimeSearched?) -> Unit,
    onOpenExplore: (genre: String?) -> Unit,
    onOpenLogin: () -> Unit
) {
    val context = LocalContext.current
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()
    val seen by viewModel.isEpisodeSeenFlow(context).collectAsState(initial = emptySet())
    val episodes = viewModel.recentEpisodes
    val onAir = viewModel.animesOnAir

    // Para la hoja de episodio: de qué anime es el episodio abierto
    var openedFrom by remember { mutableStateOf<RecentEpisode?>(null) }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { viewModel.refreshRecentEpisodes() },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            fullWidth("hero") {
                HomeHero(
                    animes = onAir,
                    isLoggedIn = isLoggedIn,
                    onExplore = { onOpenExplore(null) },
                    onLogin = onOpenLogin,
                    onOpen = { a -> onOpenAnime(a.slug.orEmpty(), a.toHint()) }
                )
            }

            fullWidth("recent-header") {
                SectionHeader(
                    title = "Episodios recientes",
                    subtitle = "Actualizado con lo último disponible",
                    modifier = Modifier.padding(top = 12.dp)
                )
            }

            when {
                episodes.isEmpty() && viewModel.isLoadingHome -> {
                    items(6, key = { "ph$it" }) {
                        PosterPlaceholder(Modifier.aspectRatio(300f / 175f))
                    }
                }

                episodes.isEmpty() && viewModel.homeError != null -> fullWidth("recent-error") {
                    ErrorState(
                        title = "No se han podido cargar los episodios recientes",
                        onRetry = { viewModel.refreshRecentEpisodes() }
                    )
                }

                episodes.isEmpty() -> fullWidth("recent-empty") {
                    EmptyState("Sin episodios", "No hay episodios recientes disponibles.")
                }

                else -> items(episodes, key = { it.slug ?: (it.title + it.number) }) { ep ->
                    RecentEpisodeItem(
                        episode = ep,
                        isLoading = viewModel.isLoadingEpisode,
                        isSeen = ep.episodeSlug in seen,
                        onClick = {
                            val epSlug = ep.episodeSlug ?: return@RecentEpisodeItem
                            openedFrom = ep
                            viewModel.onEpisodeSelected(Episode(number = ep.number, url = epSlug, slug = epSlug))
                        },
                        onInfoClick = {
                            ep.animeSlug?.let { onOpenAnime(it, null) }
                        }
                    )
                }
            }

            if (onAir.isNotEmpty()) {
                fullWidth("onair-header") {
                    SectionHeader(
                        title = "En emisión",
                        subtitle = "Los animes que se están emitiendo ahora",
                        modifier = Modifier.padding(top = 16.dp)
                    )
                }
                fullWidth("onair-row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(onAir, key = { it.slug.orEmpty() }) { a ->
                            AnimePosterCard(
                                title = a.title.orEmpty(),
                                coverUrl = a.cover,
                                chips = listOf("En emisión"),
                                onClick = { onOpenAnime(a.slug.orEmpty(), a.toHint()) },
                                modifier = Modifier.width(132.dp)
                            )
                        }
                    }
                }
            }

            fullWidth("genres-header") {
                SectionHeader(
                    title = "Explorar por géneros",
                    actionLabel = "Ver todo",
                    onAction = { onOpenExplore(null) },
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
            items(HOME_GENRES, key = { "g-" + it.first }) { (key, label) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = AfColors.Foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(Shape2xl)
                        .background(AfColors.Card)
                        .border(1.dp, AfColors.Border, Shape2xl)
                        .clickable { onOpenExplore(key) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }

            fullWidth("footer") {
                Text(
                    "AnimeFlick · www.animeflick.es",
                    style = MaterialTheme.typography.bodySmall,
                    color = AfColors.MutedDim,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                )
            }
        }
    }

    EpisodeSheetHost(
        viewModel = viewModel,
        authViewModel = authViewModel,
        animeTitle = openedFrom?.animeTitle,
        animeSlugOf = { openedFrom?.animeSlug },
        onOpenAnime = { slug -> onOpenAnime(slug, null) },
        seenEpisodes = seen,
        onToggleSeen = { ep, isSeen ->
            if (isSeen) viewModel.markEpisodeSeen(context, ep.slug) else viewModel.unmarkEpisodeSeen(context, ep.slug)
            if (isLoggedIn) {
                if (isSeen) authViewModel.addWatchedEpisode(ep.slug, context)
                else authViewModel.deleteWatchedEpisode(ep.slug, context)
            }
        },
        onRequireLogin = onOpenLogin
    )
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}

private fun AnimeOnAir.toHint() = AnimeSearched(
    title = title.orEmpty(),
    cover = cover.orEmpty(),
    slug = slug.orEmpty(),
    rating = "N/A",
    type = prettyType(type)
)

/** Hero de la web: fondo con la portada difuminada y un anime destacado que rota cada 5 s. */
@Composable
private fun HomeHero(
    animes: List<AnimeOnAir>,
    isLoggedIn: Boolean,
    onExplore: () -> Unit,
    onLogin: () -> Unit,
    onOpen: (AnimeOnAir) -> Unit
) {
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(animes.size) {
        if (animes.size <= 1) return@LaunchedEffect
        while (true) {
            delay(5000)
            index = (index + 1) % animes.size
        }
    }
    val current = animes.getOrNull(index % animes.size.coerceAtLeast(1))

    Box(
        Modifier
            .fillMaxWidth()
            .clip(Shape3xl)
            .background(AfColors.Card)
            .border(1.dp, AfColors.Border, Shape3xl)
    ) {
        Crossfade(targetState = current?.cover, animationSpec = tween(600), label = "hero-bg", modifier = Modifier.matchParentSize()) { cover ->
            AfImage(
                cover, null,
                Modifier
                    .fillMaxSize()
                    .blur(2.dp)
            )
        }
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        0f to AfColors.Background,
                        0.55f to AfColors.Background.copy(alpha = 0.85f),
                        1f to AfColors.Background.copy(alpha = 0.45f)
                    )
                )
        )
        Row(
            Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AfSolidBadge("Destacado")
                    AfBadge("En emisión")
                }
                Spacer(Modifier.height(12.dp))
                Text("AnimeFlick", style = MaterialTheme.typography.headlineMedium, color = AfColors.Foreground)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Descubre lo más visto, sigue tu progreso y guarda tus animes en listas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AfColors.Muted
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AfPrimaryButton("Explorar", onExplore, icon = Icons.Default.Explore)
                    if (!isLoggedIn) AfOutlineButton("Entrar", onLogin)
                }
            }
            if (current != null) {
                Spacer(Modifier.width(14.dp))
                Crossfade(targetState = current, animationSpec = tween(500), label = "hero-card") { a ->
                    AnimePosterCard(
                        title = a.title.orEmpty(),
                        coverUrl = a.cover,
                        chips = listOf(prettyType(a.type)),
                        onClick = { onOpen(a) },
                        modifier = Modifier.width(112.dp)
                    )
                }
            }
        }
    }
}
