package com.zeusgd.AnimeFlick.ui.theme

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zeusgd.AnimeFlick.model.Anime
import com.zeusgd.AnimeFlick.model.RelatedAnime
import com.zeusgd.AnimeFlick.model.prettyType
import com.zeusgd.AnimeFlick.network.AniListApi
import com.zeusgd.AnimeFlick.ui.visuals.AfColors
import com.zeusgd.AnimeFlick.viewmodel.AnimeViewModel

/*
 * Secciones de la pestaña "Información" de la ficha (anime/[slug]/page.tsx de la web).
 */

enum class DetailStatus { NONE, WATCHING, COMPLETED, PAUSED }

fun AnimeViewModel.AnimeStatus.toDetail() = when (this) {
    AnimeViewModel.AnimeStatus.None -> DetailStatus.NONE
    AnimeViewModel.AnimeStatus.Watching -> DetailStatus.WATCHING
    AnimeViewModel.AnimeStatus.Completed -> DetailStatus.COMPLETED
    AnimeViewModel.AnimeStatus.Paused -> DetailStatus.PAUSED
}

fun DetailStatus.toVm() = when (this) {
    DetailStatus.NONE -> AnimeViewModel.AnimeStatus.None
    DetailStatus.WATCHING -> AnimeViewModel.AnimeStatus.Watching
    DetailStatus.COMPLETED -> AnimeViewModel.AnimeStatus.Completed
    DetailStatus.PAUSED -> AnimeViewModel.AnimeStatus.Paused
}

/** Valor que el backend espera al guardar (igual que AddToProgressMenu de la web). */
fun DetailStatus.apiValue() = when (this) {
    DetailStatus.NONE -> "none"
    DetailStatus.WATCHING -> "watching"
    DetailStatus.COMPLETED -> "completed"
    DetailStatus.PAUSED -> "paused"
}

fun DetailStatus.label() = when (this) {
    DetailStatus.NONE -> "Añadir a lista"
    DetailStatus.WATCHING -> "Siguiendo"
    DetailStatus.COMPLETED -> "Completado"
    DetailStatus.PAUSED -> "En pausa"
}

private data class StatusOption(val status: DetailStatus, val label: String, val desc: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val STATUS_OPTIONS = listOf(
    StatusOption(DetailStatus.WATCHING, "Siguiendo", "Lo estás viendo ahora", Icons.Default.PlayArrow),
    StatusOption(DetailStatus.PAUSED, "En pausa", "Lo retomas más tarde", Icons.Default.Pause),
    StatusOption(DetailStatus.COMPLETED, "Completado", "Ya lo terminaste", Icons.Default.Check),
    StatusOption(DetailStatus.NONE, "Quitar", "Eliminar de tu lista", Icons.Default.Close),
)

/** Botón principal "+ Lista" con su menú, como el de la web. */
@Composable
fun ProgressMenuButton(
    current: DetailStatus,
    onSelect: (DetailStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        AfPrimaryButton(
            text = current.label(),
            icon = if (current == DetailStatus.NONE) Icons.Default.BookmarkAdd else Icons.Default.Check,
            onClick = { expanded = true }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = AfColors.Card,
            shape = Shape2xl
        ) {
            STATUS_OPTIONS
                .filter { it.status != DetailStatus.NONE || current != DetailStatus.NONE }
                .forEach { opt ->
                    val selected = opt.status == current
                    DropdownMenuItem(
                        leadingIcon = { Icon(opt.icon, null, tint = if (opt.status == DetailStatus.NONE) AfColors.Destructive else AfColors.Muted) },
                        text = {
                            Column {
                                Text(opt.label, style = MaterialTheme.typography.labelLarge, color = AfColors.Foreground)
                                Text(opt.desc, style = MaterialTheme.typography.bodySmall, color = AfColors.Muted)
                            }
                        },
                        trailingIcon = if (selected) ({ Icon(Icons.Default.Check, null, tint = AfColors.Foreground) }) else null,
                        onClick = {
                            expanded = false
                            if (!selected) onSelect(opt.status)
                        }
                    )
                }
        }
    }
}

@Composable
fun SynopsisCard(synopsis: String, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    AfCard(modifier.fillMaxWidth()) {
        Text("Sinopsis", style = MaterialTheme.typography.titleMedium)
        Text("Información del anime", style = MaterialTheme.typography.bodySmall, color = AfColors.Muted)
        Spacer(Modifier.height(10.dp))
        Text(
            synopsis.ifBlank { "Sin sinopsis disponible." },
            style = MaterialTheme.typography.bodyMedium,
            color = AfColors.Foreground.copy(alpha = 0.9f),
            maxLines = if (expanded) Int.MAX_VALUE else 6,
            overflow = TextOverflow.Ellipsis
        )
        if (synopsis.length > 320) {
            Text(
                if (expanded) "Ver menos" else "Leer más",
                style = MaterialTheme.typography.labelLarge,
                color = AfColors.Muted,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clip(ShapeXl)
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenresCard(genres: List<String>, onGenreClick: (String) -> Unit, modifier: Modifier = Modifier) {
    if (genres.isEmpty()) return
    AfCard(modifier.fillMaxWidth()) {
        Text("Géneros", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            genres.forEach { g ->
                val key = genreKeyForLabel(g)
                Text(
                    g,
                    style = MaterialTheme.typography.labelMedium,
                    color = AfColors.Foreground,
                    modifier = Modifier
                        .clip(Shape2xl)
                        .background(AfColors.Accent)
                        .border(1.dp, AfColors.Border, Shape2xl)
                        .then(if (key != null) Modifier.clickable { onGenreClick(key) } else Modifier)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun DetailStatsGrid(anime: Anime, episodes: Int, aniList: AniListApi.Info?, modifier: Modifier = Modifier) {
    val stats = buildList {
        add("Tipo" to prettyType(anime.type))
        add("Estado" to (anime.status ?: "—"))
        add("Valoración" to (anime.rating?.let { "⭐ $it" } ?: "—"))
        add("Episodios" to if (episodes > 0) "$episodes" else "—")
        aniList?.year?.let { add("Año" to "$it") }
        aniList?.averageScore?.let { add("Nota AniList" to "$it%") }
        anime.next_airing_episode?.let { add("Próximo episodio" to it) }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        stats.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (k, v) -> StatTile(k, v, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun RelatedSection(related: List<RelatedAnime>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val items = related.filter { !it.slug.isNullOrBlank() && !it.title.isNullOrBlank() }
    if (items.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("Relacionados", "Precuelas, secuelas y más")
        items.forEach { r ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(Shape2xl)
                    .background(AfColors.Card)
                    .border(1.dp, AfColors.Border, Shape2xl)
                    .clickable { onOpen(r.slug!!) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(r.title!!, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!r.relation.isNullOrBlank()) {
                        Text(r.relation, style = MaterialTheme.typography.bodySmall, color = AfColors.Muted)
                    }
                }
                Text("→", color = AfColors.Muted)
            }
        }
    }
}

/** "Dónde ver X legalmente" (plataformas oficiales según AniList). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LegalStreamingCard(title: String, aniList: AniListApi.Info?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val links = aniList?.streaming.orEmpty()
    AfCard(modifier.fillMaxWidth()) {
        Text("Dónde ver $title legalmente", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        if (links.isEmpty()) {
            Text(
                "No conocemos plataformas oficiales para este anime.",
                style = MaterialTheme.typography.bodySmall,
                color = AfColors.Muted
            )
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                links.forEach { l ->
                    AfOutlineButton(
                        text = l.site + (l.language?.let { " · $it" } ?: ""),
                        icon = Icons.Default.OpenInNew,
                        iconTint = AfColors.Muted,
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(l.url)))
                            }
                        }
                    )
                }
            }
        }
    }
}
