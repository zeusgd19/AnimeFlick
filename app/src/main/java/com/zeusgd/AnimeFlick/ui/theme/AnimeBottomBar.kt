package com.zeusgd.AnimeFlick.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeusgd.AnimeFlick.Screen
import com.zeusgd.AnimeFlick.getLabel
import com.zeusgd.AnimeFlick.ui.visuals.AfColors

private data class NavItem(val screen: Screen, val icon: ImageVector, val selectedIcon: ImageVector)

private val NAV_ITEMS = listOf(
    NavItem(Screen.Recientes, Icons.Outlined.Home, Icons.Filled.Home),
    NavItem(Screen.Explorar, Icons.Outlined.Explore, Icons.Filled.Explore),
    NavItem(Screen.Temporada, Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth),
    NavItem(Screen.MisAnime, Icons.Outlined.Bookmarks, Icons.Filled.Bookmarks),
    NavItem(Screen.Ajustes, Icons.Outlined.Person, Icons.Filled.Person),
)

/** Barra inferior con el estilo de la cabecera de la web: fondo negro, borde superior fino. */
@Composable
fun AnimeBottomBar(
    currentScreen: Screen,
    onScreenSelected: (Screen) -> Unit
) {
    // "Favoritos" vive dentro de "Mi lista"
    val current = if (currentScreen == Screen.Favoritos) Screen.MisAnime else currentScreen
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(AfColors.Border)
        )
        NavigationBar(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            containerColor = AfColors.Background,
            contentColor = AfColors.Muted,
            tonalElevation = 0.dp
        ) {
            NAV_ITEMS.forEach { item ->
                val selected = item.screen == current
                NavigationBarItem(
                    selected = selected,
                    onClick = { onScreenSelected(item.screen) },
                    icon = {
                        Icon(
                            if (selected) item.selectedIcon else item.icon,
                            contentDescription = item.screen.getLabel(),
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    label = {
                        Text(
                            item.screen.getLabel(),
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1
                        )
                    },
                    alwaysShowLabel = true,
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AfColors.Background,
                        selectedTextColor = AfColors.Foreground,
                        indicatorColor = AfColors.Foreground,
                        unselectedIconColor = AfColors.Muted,
                        unselectedTextColor = AfColors.Muted
                    )
                )
            }
        }
    }
}
