package com.zeusgd.AnimeFlick.ui.theme

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.zeusgd.AnimeFlick.BuildConfig
import com.zeusgd.AnimeFlick.model.animeSlugFromEpisodeSlug
import com.zeusgd.AnimeFlick.model.episodeNumberFromSlug
import com.zeusgd.AnimeFlick.model.slugToTitle
import com.zeusgd.AnimeFlick.network.ApiConfig
import com.zeusgd.AnimeFlick.ui.auth.AuthViewModel
import com.zeusgd.AnimeFlick.ui.visuals.AfColors
import com.zeusgd.AnimeFlick.util.LanguageManager
import checkForUpdateFromGitHub
import downloadAndInstall
import kotlinx.coroutines.launch

/**
 * Perfil: cuenta (estadísticas y ajustes como ProfileStats y UserSettings de la web)
 * y ajustes de la app.
 */
@Composable
fun AjustesScreen(
    authViewModel: AuthViewModel? = null,
    onOpenLogin: () -> Unit = {},
    onLoggedOut: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isLoggedIn = authViewModel?.isLoggedIn?.collectAsState()?.value == true
    val username = authViewModel?.username?.collectAsState()?.value.orEmpty()
    val stats = authViewModel?.stats?.collectAsState()?.value
    val statsLoading = authViewModel?.statsLoading?.collectAsState()?.value == true

    var dialog by remember { mutableStateOf<AccountDialog?>(null) }
    var checkingUpdate by remember { mutableStateOf(false) }

    LaunchedEffect(isLoggedIn) { if (isLoggedIn) authViewModel?.loadStats() }

    fun openUrl(url: String) = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ---------- Cabecera ----------
        if (isLoggedIn && authViewModel != null) {
            AfCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AvatarInitials(username.ifBlank { "?" }, size = 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(username.ifBlank { "Usuario" }, style = MaterialTheme.typography.titleLarge)
                        val email = authViewModel.getEmail()
                        if (email.isNotBlank()) {
                            Text(email, style = MaterialTheme.typography.bodySmall, color = AfColors.Muted)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("Episodios vistos", stats?.total_episodes_watched?.toString() ?: if (statsLoading) "…" else "—", Modifier.weight(1f))
                    StatTile("Completados", stats?.total_completed?.toString() ?: if (statsLoading) "…" else "—", Modifier.weight(1f))
                    StatTile("Favoritos", stats?.total_favorites?.toString() ?: if (statsLoading) "…" else "—", Modifier.weight(1f))
                }
                val lastEp = stats?.last_episode_watched?.episode_slug
                val lastAnime = stats?.last_anime_added
                if (lastEp != null || lastAnime?.anime_id != null) {
                    Spacer(Modifier.height(12.dp))
                    Text("Actividad reciente", style = MaterialTheme.typography.titleSmall)
                    if (lastEp != null) {
                        val animeName = animeSlugFromEpisodeSlug(lastEp)?.let(::slugToTitle) ?: lastEp
                        val num = episodeNumberFromSlug(lastEp)
                        ActivityLine(
                            "Vio el episodio ${num ?: "?"} de \"$animeName\"",
                            formatIsoDate(stats.last_episode_watched.created_at)
                        )
                    }
                    if (lastAnime?.anime_id != null) {
                        ActivityLine(
                            "Añadió ${slugToTitle(lastAnime.anime_id)} a ${lastAnime.list ?: "su lista"}",
                            formatIsoDate(lastAnime.created_at)
                        )
                    }
                }
            }

            SettingsGroup("Cuenta") {
                SettingsRow(Icons.Default.Person, "Cambiar nombre de usuario", username) { dialog = AccountDialog.Username }
                SettingsRow(Icons.Default.Email, "Cambiar correo electrónico", null) { dialog = AccountDialog.Email }
                SettingsRow(Icons.Default.Lock, "Cambiar contraseña", null) { dialog = AccountDialog.Password }
                SettingsRow(Icons.Default.Logout, "Cerrar sesión", null, tint = AfColors.Destructive) {
                    authViewModel.logout(context)
                    onLoggedOut()
                }
            }
        } else {
            AfCard(Modifier.fillMaxWidth()) {
                Text("Tu cuenta de AnimeFlick", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    "La misma cuenta que en www.animeflick.es: favoritos, progreso y episodios vistos sincronizados.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AfColors.Muted
                )
                Spacer(Modifier.height(14.dp))
                AfPrimaryButton("Iniciar sesión o registrarse", onOpenLogin, modifier = Modifier.fillMaxWidth())
            }
        }

        // ---------- App ----------
        SettingsGroup("Aplicación") {
            val current = LanguageManager.getSavedLocale(context)?.language ?: "es"
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Language, null, tint = AfColors.Muted)
                Spacer(Modifier.width(12.dp))
                Text("Idioma", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("es" to "ES", "en" to "EN", "fr" to "FR").forEach { (code, label) ->
                        FilterPill(label, current == code, onClick = {
                            if (current != code) {
                                LanguageManager.setLocale(context, code)
                                (context as? Activity)?.recreate()
                            }
                        })
                    }
                }
            }
            SettingsRow(Icons.Default.SystemUpdate, "Buscar actualizaciones", if (checkingUpdate) "Comprobando…" else "Versión ${BuildConfig.VERSION_NAME}") {
                if (checkingUpdate) return@SettingsRow
                checkingUpdate = true
                scope.launch {
                    val url = runCatching { checkForUpdateFromGitHub(context) }.getOrNull()
                    checkingUpdate = false
                    if (url != null) {
                        Toast.makeText(context, "Descargando la nueva versión…", Toast.LENGTH_SHORT).show()
                        downloadAndInstall(context, url)
                    } else {
                        Toast.makeText(context, "Ya tienes la última versión", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            SettingsRow(Icons.Default.OpenInBrowser, "Abrir AnimeFlick en la web", "www.animeflick.es") { openUrl(ApiConfig.WEB_BASE) }
        }

        SettingsGroup("Ayuda y legal") {
            SettingsRow(Icons.Default.SupportAgent, "Soporte", null) { openUrl("${ApiConfig.WEB_BASE}soporte") }
            SettingsRow(Icons.Default.Policy, "Aviso legal", null) { openUrl("${ApiConfig.WEB_BASE}legal") }
            SettingsRow(Icons.Default.Policy, "Privacidad", null) { openUrl("${ApiConfig.WEB_BASE}privacy") }
        }

        if (isLoggedIn && authViewModel != null) {
            SettingsGroup("Zona peligrosa") {
                SettingsRow(Icons.Default.DeleteForever, "Eliminar mi cuenta", "Borra tu cuenta y todos tus datos", tint = AfColors.Destructive) {
                    dialog = AccountDialog.Delete
                }
            }
        }

        Text(
            "AnimeFlick ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = AfColors.MutedDim,
            modifier = Modifier.padding(vertical = 8.dp)
        )
    }

    if (authViewModel != null) {
        dialog?.let { d ->
            AccountDialogView(
                dialog = d,
                currentUsername = username,
                onDismiss = { dialog = null },
                onSubmit = { value, done ->
                    val callback: (Boolean, String) -> Unit = { ok, msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        done(ok)
                        if (ok) {
                            dialog = null
                            if (d == AccountDialog.Delete) onLoggedOut()
                        }
                    }
                    when (d) {
                        AccountDialog.Username -> authViewModel.updateUsername(value, callback)
                        AccountDialog.Email -> authViewModel.updateEmail(value, callback)
                        AccountDialog.Password -> authViewModel.updatePassword(value, callback)
                        AccountDialog.Delete -> authViewModel.deleteAccount(context, callback)
                    }
                }
            )
        }
    }
}

private enum class AccountDialog { Username, Email, Password, Delete }

private const val DELETE_WORD = "ELIMINAR"

@Composable
private fun AccountDialogView(
    dialog: AccountDialog,
    currentUsername: String,
    onDismiss: () -> Unit,
    onSubmit: (value: String, done: (Boolean) -> Unit) -> Unit
) {
    var value by remember { mutableStateOf(if (dialog == AccountDialog.Username) currentUsername else "") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val (title, label) = when (dialog) {
        AccountDialog.Username -> "Cambiar nombre de usuario" to "Nuevo nombre"
        AccountDialog.Email -> "Cambiar correo" to "Nuevo correo"
        AccountDialog.Password -> "Cambiar contraseña" to "Nueva contraseña"
        AccountDialog.Delete -> "Eliminar cuenta" to "Escribe $DELETE_WORD para confirmar"
    }
    val error: String? = when (dialog) {
        AccountDialog.Username -> if (value.isNotEmpty() && value.trim().length < 3) "Mínimo 3 caracteres" else null
        AccountDialog.Email -> if (value.isNotEmpty() && !android.util.Patterns.EMAIL_ADDRESS.matcher(value.trim()).matches()) "Correo no válido" else null
        AccountDialog.Password -> when {
            value.isNotEmpty() && value.length < 6 -> "Mínimo 6 caracteres"
            confirm.isNotEmpty() && confirm != value -> "Las contraseñas no coinciden"
            else -> null
        }
        AccountDialog.Delete -> null
    }
    val valid = when (dialog) {
        AccountDialog.Username -> value.trim().length >= 3 && value.trim() != currentUsername
        AccountDialog.Email -> error == null && value.isNotBlank()
        AccountDialog.Password -> value.length >= 6 && confirm == value
        AccountDialog.Delete -> value.trim() == DELETE_WORD
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = AfColors.Card,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (dialog == AccountDialog.Delete) {
                    Text(
                        "Se borrarán tu cuenta, tus listas, favoritos, episodios vistos y comentarios. No se puede deshacer.",
                        color = AfColors.Muted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                AfTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = label,
                    isPassword = dialog == AccountDialog.Password,
                    keyboardType = if (dialog == AccountDialog.Email) KeyboardType.Email else KeyboardType.Text,
                    enabled = !busy
                )
                if (dialog == AccountDialog.Password) {
                    AfTextField(value = confirm, onValueChange = { confirm = it }, label = "Repite la contraseña", isPassword = true, enabled = !busy)
                }
                if (error != null) Text(error, color = AfColors.Destructive, style = MaterialTheme.typography.bodySmall)
                if (dialog == AccountDialog.Email) {
                    Text("Te enviaremos un correo a la nueva dirección para confirmar el cambio.", color = AfColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid && !busy,
                onClick = {
                    busy = true
                    onSubmit(value) { busy = false }
                }
            ) {
                Text(
                    if (busy) "Enviando…" else if (dialog == AccountDialog.Delete) "Eliminar" else "Guardar",
                    color = if (dialog == AccountDialog.Delete) AfColors.Destructive else AfColors.Foreground
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancelar", color = AfColors.Muted) }
        }
    )
}

@Composable
private fun ActivityLine(text: String, date: String) {
    Column(Modifier.padding(top = 6.dp)) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = AfColors.Foreground)
        if (date.isNotBlank()) Text(date, style = MaterialTheme.typography.labelSmall, color = AfColors.MutedDim)
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = AfColors.Muted,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        AfCard(Modifier.fillMaxWidth(), shape = Shape3xl, padding = 4.dp, content = content)
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    tint: Color = AfColors.Foreground,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (tint == AfColors.Foreground) AfColors.Muted else tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = tint)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AfColors.Muted)
        }
        Icon(Icons.Default.ChevronRight, null, tint = AfColors.MutedDim)
    }
}
