package com.zeusgd.AnimeFlick.ui.theme

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zeusgd.AnimeFlick.VideoPlayerActivity
import com.zeusgd.AnimeFlick.data.remote.SupabaseApiService
import com.zeusgd.AnimeFlick.model.Episode
import com.zeusgd.AnimeFlick.model.Server
import com.zeusgd.AnimeFlick.ui.auth.AuthViewModel
import com.zeusgd.AnimeFlick.ui.visuals.AfColors
import com.zeusgd.AnimeFlick.viewmodel.AnimeViewModel
import java.text.SimpleDateFormat
import java.util.Locale

/*
 * Hoja de episodio: lo que en la web es la página /watch (servidores SUB/DUB,
 * ver ficha y comentarios), adaptado a móvil.
 */

/**
 * Muestra la hoja del episodio seleccionado en el ViewModel (viewModel.selectedEpisode)
 * y el diálogo de calidades de Okru cuando hace falta.
 */
@Composable
fun EpisodeSheetHost(
    viewModel: AnimeViewModel,
    authViewModel: AuthViewModel,
    animeTitle: String?,
    onOpenAnime: ((slug: String) -> Unit)? = null,
    animeSlugOf: (Episode) -> String? = { null },
    seenEpisodes: Set<String> = emptySet(),
    onToggleSeen: ((Episode, Boolean) -> Unit)? = null,
    onRequireLogin: () -> Unit = {}
) {
    val context = LocalContext.current
    val episode = viewModel.selectedEpisode
    var showComments by remember { mutableStateOf<Episode?>(null) }

    if (episode != null) {
        EpisodeSheet(
            title = animeTitle,
            episode = episode,
            servers = viewModel.availableServers,
            isLoading = viewModel.isLoadingServers,
            preferredVariant = viewModel.preferredVariant,
            onVariantChange = { viewModel.preferredVariant = it },
            isSeen = episode.slug in seenEpisodes,
            onToggleSeen = onToggleSeen?.let { cb -> { seen: Boolean -> cb(episode, seen) } },
            onPlay = { server ->
                viewModel.clearSelectedEpisode()
                onToggleSeen?.invoke(episode, true)
                viewModel.playServer(context, episode.slug, server)
            },
            onOpenAnime = animeSlugOf(episode)?.let { slug ->
                onOpenAnime?.let { open -> { viewModel.clearSelectedEpisode(); open(slug) } }
            },
            onOpenComments = {
                showComments = episode
                viewModel.clearSelectedEpisode()
            },
            onDismiss = { viewModel.clearSelectedEpisode() }
        )
    }

    showComments?.let { ep ->
        CommentsSheet(
            episodeSlug = ep.slug,
            title = listOfNotNull(animeTitle, "Episodio ${ep.number}").joinToString(" · "),
            authViewModel = authViewModel,
            onRequireLogin = {
                showComments = null
                onRequireLogin()
            },
            onDismiss = {
                showComments = null
                authViewModel.clearComments()
            }
        )
    }

    // Calidades de Okru
    viewModel.videoOptions.value?.let { opts ->
        AlertDialog(
            onDismissRequest = { viewModel.clearVideoOptions() },
            containerColor = AfColors.Card,
            confirmButton = {},
            title = { Text("Elige calidad") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    opts.forEach { option ->
                        AfOutlineButton(
                            text = option.quality,
                            onClick = {
                                viewModel.clearVideoOptions()
                                context.startActivity(
                                    Intent(context, VideoPlayerActivity::class.java).apply {
                                        putExtra("videoUrl", option.url)
                                        putExtra("headers", HashMap(option.headers))
                                    }
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        )
    }

    if (viewModel.isLoadingEpisode) {
        LoadingOverlay("Cargando episodio...")
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EpisodeSheet(
    title: String?,
    episode: Episode,
    servers: List<Server>?,
    isLoading: Boolean,
    preferredVariant: String,
    onVariantChange: (String) -> Unit,
    isSeen: Boolean,
    onToggleSeen: ((Boolean) -> Unit)?,
    onPlay: (Server) -> Unit,
    onOpenAnime: (() -> Unit)?,
    onOpenComments: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AfColors.Background,
        contentColor = AfColors.Foreground,
        dragHandle = { BottomSheetDefaults.DragHandle(color = AfColors.Border) }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                "Episodio ${episode.number}",
                style = MaterialTheme.typography.titleLarge,
                color = AfColors.Foreground
            )
            if (!title.isNullOrBlank()) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = AfColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Spacer(Modifier.height(16.dp))
            AfCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("Servidores", style = MaterialTheme.typography.titleMedium)
                        Text("Si uno no funciona, prueba otro", style = MaterialTheme.typography.bodySmall, color = AfColors.Muted)
                    }
                    if (!servers.isNullOrEmpty()) {
                        AfBadge("${servers.size}")
                    }
                }

                when {
                    isLoading -> {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = AfColors.Foreground, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        }
                    }

                    servers.isNullOrEmpty() -> {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "No se encontraron servidores disponibles para este episodio.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AfColors.Muted
                        )
                    }

                    else -> {
                        val variants = servers.map { it.variantLabel }.distinct().sorted().reversed() // SUB, DUB
                        val activeVariant = if (preferredVariant in variants) preferredVariant else variants.first()
                        if (variants.size > 1) {
                            Spacer(Modifier.height(14.dp))
                            SegmentedPills(
                                options = variants.map { it to if (it == "DUB") "Doblado" else "Subtitulado" },
                                selected = activeVariant,
                                onSelect = onVariantChange,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            servers.filter { it.variantLabel == activeVariant }.forEachIndexed { index, server ->
                                if (index == 0) {
                                    AfPrimaryButton(server.name, onClick = { onPlay(server) }, icon = Icons.Default.PlayArrow)
                                } else {
                                    AfOutlineButton(server.name, onClick = { onPlay(server) })
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AfOutlineButton(
                    text = "Comentarios",
                    icon = Icons.Default.ChatBubbleOutline,
                    onClick = onOpenComments,
                    modifier = Modifier.weight(1f)
                )
                if (onToggleSeen != null) {
                    AfOutlineButton(
                        text = if (isSeen) "Visto" else "Marcar visto",
                        icon = if (isSeen) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        iconTint = if (isSeen) AfColors.Success else AfColors.Muted,
                        onClick = { onToggleSeen(!isSeen) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (onOpenAnime != null) {
                Spacer(Modifier.height(8.dp))
                AfOutlineButton(
                    text = "Ver ficha del anime",
                    icon = Icons.Default.Info,
                    onClick = onOpenAnime,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

// ------------------------------------------------------------------
// Comentarios (comments-section.tsx de la web)
// ------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(
    episodeSlug: String,
    title: String,
    authViewModel: AuthViewModel,
    onRequireLogin: () -> Unit,
    onDismiss: () -> Unit
) {
    val state by authViewModel.comments.collectAsState()
    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()
    val myId = remember(isLoggedIn) { authViewModel.getUserId() }
    var draft by remember { mutableStateOf("") }
    var sendError by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<SupabaseApiService.Comment?>(null) }

    LaunchedEffect(episodeSlug) { authViewModel.loadComments(episodeSlug) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AfColors.Background,
        contentColor = AfColors.Foreground,
        dragHandle = { BottomSheetDefaults.DragHandle(color = AfColors.Border) }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 20.dp)
                .imePadding()
        ) {
            Text("Comentarios", style = MaterialTheme.typography.titleLarge)
            Text(title, style = MaterialTheme.typography.bodySmall, color = AfColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))

            Box(Modifier.weight(1f)) {
                when {
                    state.isLoading -> CenteredLoader()
                    state.error != null && state.comments.isEmpty() ->
                        ErrorState(description = state.error ?: "", onRetry = { authViewModel.loadComments(episodeSlug) })
                    state.comments.isEmpty() ->
                        EmptyState("Aún no hay comentarios", "Sé el primero en comentar este episodio.")
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.comments, key = { it.id }) { c ->
                            CommentItem(
                                comment = c,
                                isMine = myId != null && myId != "null" && c.user_id == myId,
                                onDelete = { confirmDelete = c }
                            )
                        }
                        item { Spacer(Modifier.height(8.dp)) }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            if (isLoggedIn) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 1000) draft = it },
                        placeholder = { Text("Escribe un comentario…", color = AfColors.MutedDim) },
                        modifier = Modifier.weight(1f),
                        shape = Shape2xl,
                        maxLines = 4,
                        colors = afTextFieldColors()
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            sendError = null
                            authViewModel.postComment(draft) { ok, err ->
                                if (ok) draft = "" else sendError = err ?: "No se pudo publicar"
                            }
                        },
                        enabled = draft.isNotBlank() && !state.isSending,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (draft.isNotBlank()) AfColors.Foreground else AfColors.Accent)
                    ) {
                        if (state.isSending) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = AfColors.Background)
                        } else {
                            Icon(Icons.Default.Send, "Enviar", tint = if (draft.isNotBlank()) AfColors.Background else AfColors.MutedDim)
                        }
                    }
                }
                sendError?.let {
                    Text(it, color = AfColors.Destructive, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                }
            } else {
                AfOutlineButton(
                    text = "Inicia sesión para comentar",
                    onClick = onRequireLogin,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    confirmDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = AfColors.Card,
            title = { Text("¿Borrar comentario?") },
            text = { Text("No se puede deshacer.", color = AfColors.Muted) },
            confirmButton = {
                TextButton(onClick = {
                    authViewModel.deleteComment(c.id)
                    confirmDelete = null
                }) { Text("Borrar", color = AfColors.Destructive) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancelar", color = AfColors.Foreground) }
            }
        )
    }
}

@Composable
private fun CommentItem(
    comment: SupabaseApiService.Comment,
    isMine: Boolean,
    onDelete: () -> Unit
) {
    val name = comment.display_name?.takeIf { it.isNotBlank() } ?: "Usuario"
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Shape2xl)
            .background(AfColors.Card)
            .border(1.dp, AfColors.Border, Shape2xl)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AvatarInitials(name, size = 24.dp)
            Spacer(Modifier.width(8.dp))
            Text(name, style = MaterialTheme.typography.labelMedium, color = AfColors.Foreground, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            Text(formatCommentDate(comment.created_at), style = MaterialTheme.typography.labelSmall, color = AfColors.MutedDim)
            Spacer(Modifier.weight(1f))
            if (isMine) {
                Icon(
                    Icons.Default.DeleteOutline, "Borrar",
                    tint = AfColors.MutedDim,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDelete)
                        .padding(4.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(comment.content.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = AfColors.Foreground)
    }
}

private fun formatCommentDate(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    return formatIsoDate(iso)
}

/** "2026-12-09T10:20:30.123+00:00" -> "9 dic 2026" (compatible con Android 7). */
fun formatIsoDate(iso: String?): String {
    if (iso.isNullOrBlank() || iso.length < 10) return iso.orEmpty()
    return try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso.take(10)) ?: return iso.take(10)
        SimpleDateFormat("d MMM yyyy", Locale("es", "ES")).format(parsed)
    } catch (_: Exception) {
        iso.take(10)
    }
}
