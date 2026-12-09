package com.zeusgd.AnimeFlick.ui.theme

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zeusgd.AnimeFlick.model.AiringAnime
import com.zeusgd.AnimeFlick.model.AnimeSearched
import com.zeusgd.AnimeFlick.viewmodel.AnimeViewModel

/**
 * Animes en emisión agrupados por el día real de estreno (/api/airing-animes).
 * Al tocar uno se abre su ficha directamente por slug.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemporadaTab(
    context: Context,
    viewModel: AnimeViewModel,
    onAnimeClick: (AnimeSearched) -> Unit
) {
    val days = AnimeViewModel.WEEK_DAYS
    val today = AnimeViewModel.todayName()
    val selected = viewModel.selectedDay.takeIf { it in days } ?: today
    val airing = viewModel.airingAnimeByDay
    val list: List<AiringAnime> = airing[selected].orEmpty()

    Column(Modifier.fillMaxSize()) {
        FilterPillRow(
            options = days.map { d ->
                val count = airing[d]?.size
                d to buildString {
                    append(if (d == today) "Hoy" else d)
                    if (count != null && count > 0) append(" · $count")
                }
            },
            selected = selected,
            onSelect = { viewModel.selectDay(it) },
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
        )

        PullToRefreshBox(
            isRefreshing = viewModel.isLoadingTemporada && airing.isNotEmpty(),
            onRefresh = { viewModel.refreshAiring() },
            modifier = Modifier.weight(1f)
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    SectionHeader(
                        title = if (selected == today) "Hoy, $selected" else selected,
                        subtitle = "Se estrenan nuevos episodios este día"
                    )
                }
                when {
                    viewModel.isLoadingTemporada && airing.isEmpty() -> items(6) { PosterPlaceholder() }
                    airing.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                        ErrorState(
                            title = "No se ha podido cargar la emisión",
                            onRetry = { viewModel.refreshAiring() }
                        )
                    }
                    list.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState("Sin estrenos", "No hay animes en emisión este día.")
                    }
                    else -> items(list, key = { it.slug }) { a ->
                        AnimePosterCard(
                            title = a.title,
                            coverUrl = a.cover,
                            chips = listOf("En emisión"),
                            footer = a.airingData?.takeIf { it.isNotBlank() && it != "On Air" }?.let { "Próximo: ${formatIsoDate(it)}" },
                            onClick = {
                                onAnimeClick(AnimeSearched(a.title, a.cover.orEmpty(), a.slug, "N/A", "Anime"))
                            }
                        )
                    }
                }
            }
        }
    }
}
