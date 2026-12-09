package com.zeusgd.AnimeFlick.ui.theme

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zeusgd.AnimeFlick.model.AnimeSearched
import com.zeusgd.AnimeFlick.model.prettyType
import com.zeusgd.AnimeFlick.ui.visuals.AfColors
import com.zeusgd.AnimeFlick.viewmodel.AnimeViewModel

private val TYPE_TABS = listOf(
    "tv" to "Series",
    "movie" to "Películas",
    "ova" to "OVAs",
    "special" to "Especiales"
)

private val ORDERS = listOf(
    "default" to "Recientes",
    "rating" to "Mejor valorados",
    "title" to "A–Z"
)

/**
 * Explorar: el catálogo completo con los mismos filtros que la web
 * (tipo como /series, /peliculas…, género como /genero/[x] y orden).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DirectorioScreen(
    context: Context,
    viewModel: AnimeViewModel,
    onOpenAnime: (AnimeSearched) -> Unit = { viewModel.loadEpisodes(it) }
) {
    var type by rememberSaveable { mutableStateOf(TYPE_TABS.first().first) }
    var showGenres by remember { mutableStateOf(false) }
    val genre = viewModel.directoryGenre
    val order = viewModel.directoryOrder
    val items = viewModel.getAnimeList(type)
    val loading = viewModel.isDirectoryLoading(type)
    val hasMore = viewModel.directoryHasMore(type)
    val gridState = rememberLazyGridState()

    LaunchedEffect(type, genre, order) {
        if (viewModel.getAnimeList(type).isEmpty()) viewModel.loadMoreAnimes(type)
        gridState.scrollToItem(0)
    }

    // Scroll infinito
    val nearEnd by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 8
        }
    }
    LaunchedEffect(nearEnd, type, items.size) {
        if (nearEnd && hasMore && !loading) viewModel.loadMoreAnimes(type)
    }

    Column(Modifier.fillMaxSize()) {
        // Tipo
        FilterPillRow(
            options = TYPE_TABS,
            selected = type,
            onSelect = { type = it },
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(Modifier.height(10.dp))
        // Género y orden
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AfOutlineButton(
                text = genreLabel(genre) ?: "Todos los géneros",
                icon = Icons.Default.Tune,
                iconTint = AfColors.Muted,
                onClick = { showGenres = true }
            )
            if (genre != null) {
                IconButton(onClick = { viewModel.setDirectoryFilter(null) }) {
                    Icon(Icons.Default.Close, "Quitar género", tint = AfColors.Muted)
                }
            }
            Spacer(Modifier.weight(1f))
            OrderMenu(order) { viewModel.setDirectoryFilter(genre, it) }
        }
        Spacer(Modifier.height(8.dp))

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = 150.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            itemsIndexed(items, key = { _, a -> a.slug }) { _, a ->
                AnimePosterCard(
                    title = a.title,
                    coverUrl = a.cover,
                    chips = listOf(prettyType(a.type), "⭐ ${a.rating}"),
                    footer = a.synopsis?.takeIf { it.isNotBlank() },
                    footerLines = 2,
                    onClick = { onOpenAnime(a) }
                )
            }
            if (items.isEmpty() && loading) {
                items(8) { PosterPlaceholder() }
            }
            if (items.isEmpty() && !loading && !hasMore) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState("Sin resultados", "No hay animes para este filtro ahora mismo.")
                }
            }
            if (items.isEmpty() && !loading && hasMore) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ErrorState(
                        title = "No se han podido cargar los animes",
                        description = "Puede ser un fallo temporal de la API.",
                        onRetry = { viewModel.loadMoreAnimes(type) }
                    )
                }
            }
            if (items.isNotEmpty() && loading) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp), contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AfColors.Foreground, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }

    if (showGenres) {
        ModalBottomSheet(
            onDismissRequest = { showGenres = false },
            containerColor = AfColors.Background,
            dragHandle = { BottomSheetDefaults.DragHandle(color = AfColors.Border) }
        ) {
            Column(
                Modifier
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Géneros", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterPill("Todos", genre == null, onClick = {
                        viewModel.setDirectoryFilter(null); showGenres = false
                    })
                    GENRES.forEach { (key, label) ->
                        FilterPill(label, genre == key, onClick = {
                            viewModel.setDirectoryFilter(key); showGenres = false
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderMenu(current: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text(
                ORDERS.firstOrNull { it.first == current }?.second ?: "Orden",
                color = AfColors.Muted,
                style = MaterialTheme.typography.labelLarge
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = AfColors.Card) {
            ORDERS.forEach { (key, label) ->
                DropdownMenuItem(
                    text = { Text(label, color = if (key == current) AfColors.Foreground else AfColors.Muted) },
                    onClick = { open = false; onSelect(key) }
                )
            }
        }
    }
}
