package com.zeusgd.AnimeFlick.ui.theme

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import checkForUpdateFromGitHub
import com.zeusgd.AnimeFlick.MainActivity
import com.zeusgd.AnimeFlick.R
import com.zeusgd.AnimeFlick.Screen
import com.zeusgd.AnimeFlick.getLabel
import com.zeusgd.AnimeFlick.model.AnimeSearched
import com.zeusgd.AnimeFlick.ui.auth.AuthViewModel
import com.zeusgd.AnimeFlick.ui.auth.LoginScreen
import com.zeusgd.AnimeFlick.ui.visuals.AfColors
import com.zeusgd.AnimeFlick.viewmodel.AnimeViewModel
import downloadAndInstall
import getUpdatedInfo

/**
 * Contenedor principal: cabecera (logo, buscador y menú de usuario como el header de la web),
 * contenido de la sección y barra inferior. La ficha y el login ocupan toda la pantalla.
 */
@Composable
fun MainAnimeScreen(
    context: Context,
    viewModel: AnimeViewModel,
    window: android.view.Window,
    authViewModel: AuthViewModel
) {
    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()
    val username by authViewModel.username.collectAsState()
    val sharedPreferences = remember { context.getSharedPreferences("auth_prefs", Context.MODE_PRIVATE) }
    val screen = viewModel.currentScreen
    val showLoginScreen by authViewModel.showLoginScreen

    var isSearching by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var apkUrl by remember { mutableStateOf<String?>(null) }
    var updateInfo by remember { mutableStateOf<String?>(null) }
    var justLoggedIn by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        authViewModel.checkLoginStatus(sharedPreferences)
        viewModel.ensureHomeLoaded()
        runCatching {
            val url = checkForUpdateFromGitHub(context)
            if (url != null) {
                apkUrl = url
                updateInfo = getUpdatedInfo()
            }
        }
    }

    // Atrás cierra la búsqueda antes de cambiar de sección
    DisposableEffect(isSearching) {
        (context as? MainActivity)?.closeSearchIfOpen = {
            if (isSearching) {
                isSearching = false
                searchQuery = ""
                viewModel.search("")
                true
            } else false
        }
        onDispose { }
    }

    // Sincronización: al iniciar sesión sube lo local y descarga; al volver a la app refresca si han pasado 5 min
    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) {
            if (justLoggedIn) {
                justLoggedIn = false
                authViewModel.mergeLocalIntoAccount(context)
            } else {
                authViewModel.forceSync(context)
            }
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, isLoggedIn) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && isLoggedIn) authViewModel.refreshIfStale(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Errores del ViewModel (p. ej. no se pudo abrir un anime)
    LaunchedEffect(viewModel.errorMessage) {
        viewModel.errorMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearError()
        }
    }

    val openLogin = { authViewModel.setShowLoginScreen(true) }
    val openAnime: (String, AnimeSearched?) -> Unit = { slug, hint -> viewModel.openAnime(slug, hint) }
    val openExplore: (String?) -> Unit = { genre ->
        viewModel.setDirectoryFilter(genre)
        isSearching = false
        viewModel.navigateTo(Screen.Explorar)
    }

    if (apkUrl != null) {
        AlertDialog(
            onDismissRequest = { apkUrl = null },
            containerColor = AfColors.Card,
            title = { Text("Actualización disponible") },
            text = {
                Column {
                    Text("Hay una versión nueva de AnimeFlick. ¿Quieres actualizar ahora?", color = AfColors.Muted)
                    updateInfo?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(10.dp))
                        Text("Novedades", style = MaterialTheme.typography.labelLarge)
                        Text(it, style = MaterialTheme.typography.bodySmall, color = AfColors.Muted)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    apkUrl?.let { downloadAndInstall(context, it) }
                    apkUrl = null
                }) { Text("Actualizar", color = AfColors.Foreground) }
            },
            dismissButton = { TextButton(onClick = { apkUrl = null }) { Text("Más tarde", color = AfColors.Muted) } }
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(AfColors.Background)
            // Deja libre la barra de estado (hora, batería), el recorte de la cámara y la barra de navegación
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    ) {
        when {
            showLoginScreen -> LoginScreen(
                authViewModel = authViewModel,
                onLoginSuccess = {
                    justLoggedIn = true
                    authViewModel.setShowLoginScreen(false)
                    authViewModel.checkLoginStatus(sharedPreferences)
                    Toast.makeText(context, "Sesión iniciada", Toast.LENGTH_SHORT).show()
                },
                onClose = { authViewModel.setShowLoginScreen(false) }
            )

            viewModel.selectedAnime != null && viewModel.animeInfo != null -> AnimeDetailScreen(
                context = context,
                viewModel = viewModel,
                authViewModel = authViewModel,
                onBack = { viewModel.closeAnime() },
                onOpenGenre = { genre ->
                    viewModel.closeAnime()
                    openExplore(genre)
                },
                onRequireLogin = openLogin
            )

            else -> Scaffold(
                containerColor = AfColors.Background,
                topBar = {
                    WebHeader(
                        title = if (screen == Screen.Recientes) null else screen.getLabel(),
                        isSearching = isSearching,
                        query = searchQuery,
                        onQueryChange = {
                            searchQuery = it
                            viewModel.search(it)
                        },
                        onOpenSearch = { isSearching = true },
                        onCloseSearch = {
                            isSearching = false
                            searchQuery = ""
                            viewModel.search("")
                        },
                        isLoggedIn = isLoggedIn,
                        username = username,
                        onLogin = openLogin,
                        onNavigate = { viewModel.navigateTo(it) },
                        onLogout = {
                            authViewModel.logout(context)
                            authViewModel.checkLoginStatus(sharedPreferences)
                            Toast.makeText(context, "Sesión cerrada", Toast.LENGTH_SHORT).show()
                        }
                    )
                },
                bottomBar = {
                    AnimeBottomBar(
                        currentScreen = screen,
                        onScreenSelected = {
                            isSearching = false
                            searchQuery = ""
                            viewModel.search("")
                            viewModel.navigateTo(it)
                        }
                    )
                }
            ) { padding ->
                Box(
                    Modifier
                        .padding(padding)
                        .fillMaxSize()
                ) {
                    if (isSearching) {
                        BuscarScreen(context, viewModel, searchQuery)
                    } else {
                        AnimatedContent(
                            targetState = screen,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "screen"
                        ) { s ->
                            when (s) {
                                Screen.Recientes -> RecientesScreen(
                                    viewModel = viewModel,
                                    authViewModel = authViewModel,
                                    onOpenAnime = openAnime,
                                    onOpenExplore = openExplore,
                                    onOpenLogin = openLogin
                                )
                                Screen.Explorar -> DirectorioScreen(context, viewModel)
                                Screen.Temporada -> TemporadaTab(context, viewModel) { openAnime(it.slug, it) }
                                Screen.MisAnime -> MyAnimeScreen(
                                    context, viewModel, authViewModel,
                                    onOpenLogin = openLogin,
                                    onExplore = { openExplore(null) }
                                )
                                Screen.Favoritos -> FavoritosScreen(
                                    viewModel, authViewModel,
                                    onOpenLogin = openLogin,
                                    onExplore = { openExplore(null) }
                                )
                                Screen.Ajustes -> AjustesScreen(
                                    authViewModel = authViewModel,
                                    onOpenLogin = openLogin,
                                    onLoggedOut = { authViewModel.checkLoginStatus(sharedPreferences) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (viewModel.isLoadingAnime) {
            LoadingOverlay("Cargando anime...")
        }
    }
}

/** Cabecera como la de la web: logo + nombre, buscador y avatar con menú. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WebHeader(
    title: String?,
    isSearching: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    isLoggedIn: Boolean,
    username: String,
    onLogin: () -> Unit,
    onNavigate: (Screen) -> Unit,
    onLogout: () -> Unit
) {
    Column(Modifier.background(AfColors.Background)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSearching) {
                val focus = remember { FocusRequester() }
                val focusManager = LocalFocusManager.current
                LaunchedEffect(Unit) { focus.requestFocus() }
                IconButton(onClick = onCloseSearch) { Icon(Icons.Default.ArrowBack, "Cerrar búsqueda", tint = AfColors.Foreground) }
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Buscar anime…", color = AfColors.MutedDim) },
                    singleLine = true,
                    shape = Shape2xl,
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = AfColors.Muted) },
                    trailingIcon = if (query.isNotEmpty()) ({
                        IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Default.Close, "Borrar", tint = AfColors.Muted) }
                    }) else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    colors = afTextFieldColors(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .focusRequester(focus)
                )
            } else {
                Image(
                    painter = painterResource(R.drawable.logo_a),
                    contentDescription = "AnimeFlick",
                    modifier = Modifier
                        .size(40.dp)
                        .clip(ShapeXl)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("AnimeFlick", style = MaterialTheme.typography.titleLarge, color = AfColors.Foreground)
                    if (title != null) {
                        Text(title, style = MaterialTheme.typography.labelMedium, color = AfColors.Muted)
                    }
                }
                IconButton(onClick = onOpenSearch) { Icon(Icons.Default.Search, "Buscar", tint = AfColors.Foreground) }
                Spacer(Modifier.width(4.dp))
                UserMenu(isLoggedIn, username, onLogin, onNavigate, onLogout)
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(AfColors.Border)
        )
    }
}

@Composable
private fun UserMenu(
    isLoggedIn: Boolean,
    username: String,
    onLogin: () -> Unit,
    onNavigate: (Screen) -> Unit,
    onLogout: () -> Unit
) {
    if (!isLoggedIn) {
        AfOutlineButton("Entrar", onLogin, icon = Icons.Default.Login)
        return
    }
    var open by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.clickable { open = true }) {
            AvatarInitials(username.ifBlank { "?" }, size = 36.dp)
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = AfColors.Card,
            shape = Shape2xl
        ) {
            Text(
                username.ifBlank { "Mi cuenta" },
                style = MaterialTheme.typography.titleSmall,
                color = AfColors.Foreground,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            HorizontalDivider(color = AfColors.Border)
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Default.Person, null, tint = AfColors.Muted) },
                text = { Text("Mi perfil") },
                onClick = { open = false; onNavigate(Screen.Ajustes) }
            )
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Default.Favorite, null, tint = AfColors.Muted) },
                text = { Text("Favoritos") },
                onClick = { open = false; onNavigate(Screen.Favoritos) }
            )
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Default.Bookmarks, null, tint = AfColors.Muted) },
                text = { Text("Mi lista") },
                onClick = { open = false; onNavigate(Screen.MisAnime) }
            )
            HorizontalDivider(color = AfColors.Border)
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Default.Logout, null, tint = AfColors.Destructive) },
                text = { Text("Cerrar sesión", color = AfColors.Destructive) },
                onClick = { open = false; onLogout() }
            )
        }
    }
}
