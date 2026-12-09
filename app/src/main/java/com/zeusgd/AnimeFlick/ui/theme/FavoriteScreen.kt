package com.zeusgd.AnimeFlick.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.zeusgd.AnimeFlick.FavoriteAnime
import com.zeusgd.AnimeFlick.model.AnimeSearched
import com.zeusgd.AnimeFlick.ui.auth.AuthViewModel
import com.zeusgd.AnimeFlick.viewmodel.AnimeViewModel

/** Favoritos: es la pestaña "Favoritos" de Mi lista (como /me/favorites en la web). */
@Composable
fun FavoritosScreen(
    viewModel: AnimeViewModel,
    authViewModel: AuthViewModel,
    onOpenLogin: () -> Unit = {},
    onExplore: () -> Unit = {}
) {
    MyAnimeScreen(
        context = LocalContext.current,
        viewModel = viewModel,
        authViewModel = authViewModel,
        initialTab = MyListTab.Favorites,
        onOpenLogin = onOpenLogin,
        onExplore = onExplore
    )
}

fun FavoriteAnime.toAnimeSearched(): AnimeSearched = AnimeSearched(
    title = title,
    cover = cover,
    slug = slug,
    rating = rating,
    type = type
)
