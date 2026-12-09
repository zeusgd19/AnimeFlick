package com.zeusgd.AnimeFlick.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveDone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.zeusgd.AnimeFlick.model.Episode
import com.zeusgd.AnimeFlick.ui.visuals.AfColors

/*
 * Lista de episodios de la ficha (EpisodeList.tsx + episode-pill.tsx de la web).
 * Tocar un episodio abre los servidores; el ojo marca o desmarca "visto".
 */

@Composable
fun EpisodesToolbar(
    total: Int,
    seenCount: Int,
    query: String,
    onQueryChange: (String) -> Unit,
    reversed: Boolean,
    onToggleOrder: () -> Unit,
    allSeen: Boolean,
    onToggleAll: () -> Unit,
    nextEpisode: Episode?,
    onContinue: (Episode) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("Episodios", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (total == 0) "Sin episodios disponibles" else "$seenCount de $total vistos",
                    style = MaterialTheme.typography.bodySmall,
                    color = AfColors.Muted
                )
            }
            if (total > 0) {
                IconButton(onClick = onToggleAll) {
                    Icon(
                        if (allSeen) Icons.Default.RemoveDone else Icons.Default.DoneAll,
                        contentDescription = if (allSeen) "Desmarcar todos" else "Marcar todos como vistos",
                        tint = AfColors.Muted
                    )
                }
                IconButton(onClick = onToggleOrder) {
                    Icon(
                        Icons.Default.SwapVert,
                        contentDescription = if (reversed) "Orden ascendente" else "Orden descendente",
                        tint = if (reversed) AfColors.Foreground else AfColors.Muted
                    )
                }
            }
        }
        if (total > 0) {
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else seenCount.toFloat() / total },
                color = AfColors.Foreground,
                trackColor = AfColors.Accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
            )
        }
        if (nextEpisode != null) {
            AfPrimaryButton(
                text = if (seenCount == 0) "Empezar: Episodio ${nextEpisode.number}" else "Continuar: Episodio ${nextEpisode.number}",
                icon = Icons.Default.PlayArrow,
                onClick = { onContinue(nextEpisode) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (total > 24) {
            AfTextField(
                value = query,
                onValueChange = { v -> onQueryChange(v.filter { it.isDigit() }.take(5)) },
                label = "Buscar episodio",
                placeholder = "Número de episodio",
                keyboardType = KeyboardType.Number,
                leadingIcon = Icons.Default.Search
            )
        }
    }
}

fun LazyListScope.episodeItems(
    episodes: List<Episode>,
    seen: Set<String>,
    onPlay: (Episode) -> Unit,
    onToggleSeen: (Episode, Boolean) -> Unit
) {
    items(episodes, key = { "ep-" + it.slug }) { ep ->
        EpisodePill(
            episode = ep,
            isSeen = ep.slug in seen,
            onPlay = { onPlay(ep) },
            onToggleSeen = { onToggleSeen(ep, ep.slug !in seen) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun EpisodePill(
    episode: Episode,
    isSeen: Boolean,
    onPlay: () -> Unit,
    onToggleSeen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(Shape2xl)
            .background(if (isSeen) AfColors.Card.copy(alpha = 0.6f) else AfColors.Card)
            .border(1.dp, AfColors.Border, Shape2xl)
            .clickable(onClick = onPlay)
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "Episodio ${episode.number}",
                style = MaterialTheme.typography.titleSmall,
                color = if (isSeen) AfColors.Muted else AfColors.Foreground
            )
            Text(
                if (isSeen) "Visto" else "Sin ver",
                style = MaterialTheme.typography.bodySmall,
                color = if (isSeen) AfColors.Success.copy(alpha = 0.8f) else AfColors.MutedDim
            )
        }
        IconButton(onClick = onToggleSeen) {
            Icon(
                if (isSeen) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                contentDescription = if (isSeen) "Marcar como no visto" else "Marcar como visto",
                tint = if (isSeen) AfColors.Success else AfColors.MutedDim
            )
        }
        Box(
            Modifier
                .size(40.dp)
                .clip(ShapeXl)
                .background(AfColors.Foreground)
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.PlayArrow, "Ver", tint = AfColors.Background)
        }
    }
}
