package com.zeusgd.AnimeFlick.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.zeusgd.AnimeFlick.model.RecentEpisode
import com.zeusgd.AnimeFlick.ui.visuals.AnimeFlickTheme

/**
 * Tarjeta de episodio reciente (como en la portada de la web): miniatura apaisada,
 * título del anime, badge "Ep N" y pie "Episodio N".
 */
@Composable
fun RecentEpisodeItem(
    episode: RecentEpisode,
    isLoading: Boolean,
    onClick: () -> Unit,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSeen: Boolean = false
) {
    AnimePosterCard(
        title = episode.animeTitle,
        coverUrl = episode.cover,
        onClick = onClick,
        onLongClick = onInfoClick,
        enabled = !isLoading,
        topStartBadge = "Ep ${episode.number}",
        footer = if (isSeen) "Episodio ${episode.number} · Visto" else "Episodio ${episode.number}",
        imageAspect = 300f / 175f,
        modifier = modifier
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF0A0A0A)
@Composable
private fun RecentEpisodeItemPreview() {
    AnimeFlickTheme {
        RecentEpisodeItem(
            episode = RecentEpisode("Sousou no Frieren 7", "https://placehold.co/300x175", 7, "sousou-no-frieren-7"),
            isLoading = false,
            onClick = {},
            onInfoClick = {}
        )
    }
}
