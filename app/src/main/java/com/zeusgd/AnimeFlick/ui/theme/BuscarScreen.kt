package com.zeusgd.AnimeFlick.ui.theme

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zeusgd.AnimeFlick.model.prettyType
import com.zeusgd.AnimeFlick.viewmodel.AnimeViewModel

/** Resultados de búsqueda (misma API que /search de la web). */
@Composable
fun BuscarScreen(
    context: Context,
    viewModel: AnimeViewModel,
    query: String = ""
) {
    val results = viewModel.animeList
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionHeader(
                title = if (query.isBlank()) "Buscar" else "Resultados para “${query.trim()}”",
                subtitle = when {
                    viewModel.isSearchingRemote -> "Buscando…"
                    query.trim().length < 2 -> "Escribe al menos 2 letras"
                    else -> "${results.size} encontrados"
                }
            )
        }
        when {
            viewModel.isSearchingRemote && results.isEmpty() -> items(6) { PosterPlaceholder() }
            results.isEmpty() && query.trim().length >= 2 -> item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState("Sin resultados", "Prueba con otro nombre o revisa cómo está escrito.")
            }
            else -> items(results, key = { it.slug }) { a ->
                AnimePosterCard(
                    title = a.title,
                    coverUrl = a.cover,
                    chips = listOfNotNull(prettyType(a.type), a.rating.takeIf { it.isNotBlank() && it != "N/A" }?.let { "⭐ $it" }),
                    onClick = { viewModel.loadEpisodes(a) }
                )
            }
        }
    }
}
