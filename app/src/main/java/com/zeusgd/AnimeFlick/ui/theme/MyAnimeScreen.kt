package com.zeusgd.AnimeFlick.ui.theme

import UiState
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zeusgd.AnimeFlick.CompletedAnime
import com.zeusgd.AnimeFlick.FollowedAnime
import com.zeusgd.AnimeFlick.PausedAnime
import com.zeusgd.AnimeFlick.model.AnimeSearched
import com.zeusgd.AnimeFlick.model.prettyType
import com.zeusgd.AnimeFlick.ui.auth.AuthViewModel
import com.zeusgd.AnimeFlick.ui.visuals.AfColors
import com.zeusgd.AnimeFlick.viewmodel.AnimeViewModel

/** Pestañas de "Mi lista" (igual que /me/all, /me/following, /me/paused… en la web). */
enum class MyListTab(val label: String, val empty: String) {
    All("Todos", "Aún no tienes animes en tus listas."),
    Watching("Siguiendo", "No estás siguiendo ningún anime."),
    Paused("En pausa", "No tienes animes en pausa."),
    Completed("Completado", "Aún no has completado ningún anime."),
    Favorites("Favoritos", "No tienes favoritos todavía.")
}

private data class ListedAnime(val anime: AnimeSearched, val badge: String?)

@Composable
fun MyAnimeScreen(
    context: Context,
    viewModel: AnimeViewModel,
    authViewModel: AuthViewModel,
    initialTab: MyListTab = MyListTab.All,
    onOpenLogin: () -> Unit = {},
    onExplore: () -> Unit = {}
) {
    var tab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()

    val followed by viewModel.followedUiState(context).collectAsState(initial = UiState.Loading)
    val completed by viewModel.completedUiState(context).collectAsState(initial = UiState.Loading)
    val paused by viewModel.pausedUiState(context).collectAsState(initial = UiState.Loading)
    val favorites by viewModel.favoritesUiState(context).collectAsState(initial = UiState.Loading)

    val loading = listOf(followed, completed, paused, favorites).any { it is UiState.Loading }

    val watchingList = (followed as? UiState.Success)?.data?.animesList.orEmpty().map { it.toAnimeSearchedFollowed() }
    val completedList = (completed as? UiState.Success)?.data?.animesList.orEmpty().map { it.toAnimeSearchedCompleted() }
    val pausedList = (paused as? UiState.Success)?.data?.animesList.orEmpty().map { it.toAnimeSearchedPaused() }
    val favoritesList = (favorites as? UiState.Success)?.data?.animesList.orEmpty().map { it.toAnimeSearched() }

    val items: List<ListedAnime> = when (tab) {
        MyListTab.All -> (
            watchingList.map { ListedAnime(it, "Siguiendo") } +
                pausedList.map { ListedAnime(it, "En pausa") } +
                completedList.map { ListedAnime(it, "Completado") }
            ).distinctBy { it.anime.slug }
        MyListTab.Watching -> watchingList.map { ListedAnime(it, null) }
        MyListTab.Paused -> pausedList.map { ListedAnime(it, null) }
        MyListTab.Completed -> completedList.map { ListedAnime(it, null) }
        MyListTab.Favorites -> favoritesList.map { ListedAnime(it, "Favorito") }
    }

    val counts = mapOf(
        MyListTab.All to (watchingList + pausedList + completedList).distinctBy { it.slug }.size,
        MyListTab.Watching to watchingList.size,
        MyListTab.Paused to pausedList.size,
        MyListTab.Completed to completedList.size,
        MyListTab.Favorites to favoritesList.size
    )

    Column(Modifier.fillMaxSize()) {
        FilterPillRow(
            options = MyListTab.entries.map { it to "${it.label} · ${counts[it] ?: 0}" },
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
        )

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (!isLoggedIn) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    AfCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CloudSync, null, tint = AfColors.Muted)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Sincroniza con la web", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Inicia sesión para tener tus listas en el móvil y en www.animeflick.es.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AfColors.Muted
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        AfPrimaryButton("Entrar", onOpenLogin)
                    }
                }
            }

            when {
                loading -> items(6) { PosterPlaceholder() }
                items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        title = "Nada por aquí",
                        description = tab.empty,
                        actionLabel = "Explorar animes",
                        onAction = onExplore
                    )
                }
                else -> items(items, key = { it.anime.slug }) { (anime, badge) ->
                    AnimePosterCard(
                        title = anime.title,
                        coverUrl = anime.cover,
                        chips = listOfNotNull(badge ?: prettyType(anime.type), anime.rating.takeIf { it.isNotBlank() && it != "N/A" }?.let { "⭐ $it" }),
                        onClick = { viewModel.loadEpisodes(anime) }
                    )
                }
            }
        }
    }
}

fun FollowedAnime.toAnimeSearchedFollowed() = AnimeSearched(title, cover, slug, rating, type)
fun CompletedAnime.toAnimeSearchedCompleted() = AnimeSearched(title, cover, slug, rating, type)
fun PausedAnime.toAnimeSearchedPaused() = AnimeSearched(title, cover, slug, rating, type)
