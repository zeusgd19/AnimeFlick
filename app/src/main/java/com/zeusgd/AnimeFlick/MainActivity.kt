package com.zeusgd.AnimeFlick

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.zeusgd.AnimeFlick.ui.auth.AuthViewModel
import com.zeusgd.AnimeFlick.ui.theme.MainAnimeScreen
import com.zeusgd.AnimeFlick.ui.visuals.AfColors
import com.zeusgd.AnimeFlick.ui.visuals.AnimeFlickTheme
import com.zeusgd.AnimeFlick.util.LanguageManager
import com.zeusgd.AnimeFlick.viewmodel.AnimeViewModel
import androidx.compose.ui.graphics.toArgb

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<AnimeViewModel>()
    private val authViewModel by viewModels<AuthViewModel>()

    /** La pantalla principal registra aquí cómo cerrar la búsqueda si está abierta. */
    var closeSearchIfOpen: (() -> Boolean)? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.applyLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.zeusgd.AnimeFlick.network.RetrofitInstance.init(this)

        // Pantalla de borde a borde en todas las versiones (en Android 15 es obligatorio):
        // la interfaz reserva el hueco de la barra de estado y la de navegación con insets.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AfColors.Background.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(AfColors.Background.toArgb())
        )

        setContent {
            AnimeFlickTheme {
                MainAnimeScreen(this@MainActivity, viewModel, window, authViewModel)
            }
        }

        onBackPressedDispatcher.addCallback(this) {
            when {
                authViewModel.showLoginScreen.value -> authViewModel.setShowLoginScreen(false)
                viewModel.selectedEpisode != null -> viewModel.clearSelectedEpisode()
                viewModel.selectedAnime != null -> viewModel.closeAnime()
                closeSearchIfOpen?.invoke() == true -> Unit
                viewModel.currentScreen != Screen.Recientes -> viewModel.navigateTo(Screen.Recientes)
                else -> finish()
            }
        }
    }
}

enum class Screen {
    Recientes,
    Favoritos,
    Explorar,
    Temporada,
    Ajustes,
    MisAnime
}

@Composable
fun Screen.getLabel(): String = when (this) {
    Screen.Recientes -> stringResource(R.string.nav_home)
    Screen.Favoritos -> stringResource(R.string.favorite)
    Screen.Explorar -> stringResource(R.string.nav_explore)
    Screen.Temporada -> stringResource(R.string.nav_airing)
    Screen.Ajustes -> stringResource(R.string.nav_profile)
    Screen.MisAnime -> stringResource(R.string.nav_mylist)
}
