package com.zeusgd.AnimeFlick.ui.visuals

import androidx.compose.ui.graphics.Color

/*
 * Paleta de la web (www.animeflick.es): fondo casi negro, texto #EDEDED,
 * tarjetas con borde fino y botones principales blancos con texto negro.
 * Sin color de marca: el acento es el propio blanco, como en la web.
 */
object AfColors {
    val Background = Color(0xFF0A0A0A)       // --background
    val Foreground = Color(0xFFEDEDED)       // --foreground
    val Card = Color(0xFF121212)             // bg-card
    val CardRaised = Color(0xFF181818)
    val Accent = Color(0xFF1F1F1F)           // hover:bg-accent
    val Border = Color(0xFF262626)           // border
    val Muted = Color(0xFFA3A3A3)            // text-muted-foreground
    val MutedDim = Color(0xFF737373)
    val Chip = Color(0x26FFFFFF)             // bg-white/15 de las tarjetas
    val Scrim = Color(0xCC000000)            // from-black/80
    val Destructive = Color(0xFFEF4444)      // text-red-500
    val Success = Color(0xFF22C55E)
    val Seen = Color(0xFF3F3F46)
}

// Alias usados por el tema de Material
val Primary = AfColors.Foreground
val Background = AfColors.Background
val Surface = AfColors.Card
val SurfaceVariant = AfColors.Accent
val OnBackground = AfColors.Foreground
val OnSurface = AfColors.Foreground
val OnSurfaceVariant = AfColors.Muted
