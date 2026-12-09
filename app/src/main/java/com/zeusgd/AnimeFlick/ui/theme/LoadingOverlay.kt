package com.zeusgd.AnimeFlick.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

// ----------------------
// Pure UI
// ----------------------
@Composable
fun LoadingOverlayContent(
    text: String,
    modifier: Modifier = Modifier,
    backgroundAlpha: Float = 0.4f
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backgroundAlpha + 0.2f))
            // Bloquea los toques mientras carga
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(Shape2xl)
                .background(com.zeusgd.AnimeFlick.ui.visuals.AfColors.Card)
                .border(1.dp, com.zeusgd.AnimeFlick.ui.visuals.AfColors.Border, Shape2xl)
                .padding(horizontal = 28.dp, vertical = 20.dp)
        ) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text(text, color = Color.White, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        }
    }
}

// ----------------------
// Wrapper
// ----------------------
@Composable
fun LoadingOverlay(text: String = "Cargando...") {
    LoadingOverlayContent(text = text)
}


// ----------------------
// Previews
// ----------------------
@Preview(showBackground = true, showSystemUi = true, name = "Overlay - Default")
@Composable
private fun LoadingOverlayPreview_Default() {
    LoadingOverlayContent(text = "Cargando...")
}

@Preview(showBackground = true, showSystemUi = true, name = "Overlay - Mensaje largo")
@Composable
private fun LoadingOverlayPreview_Long() {
    LoadingOverlayContent(
        text = "Procesando datos y preparando todo...",
        backgroundAlpha = 0.55f
    )
}
