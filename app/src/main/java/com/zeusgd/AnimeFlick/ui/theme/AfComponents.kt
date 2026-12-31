package com.zeusgd.AnimeFlick.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.zeusgd.AnimeFlick.network.RetrofitInstance
import coil.request.ImageRequest
import com.zeusgd.AnimeFlick.ui.visuals.AfColors

/*
 * Componentes con el mismo aspecto que la web (Tailwind):
 *   rounded-2xl = 16dp, rounded-3xl = 24dp, border = 1dp #262626, bg-card = #121212.
 */

val ShapeXl = RoundedCornerShape(12.dp)
val Shape2xl = RoundedCornerShape(16.dp)
val Shape3xl = RoundedCornerShape(24.dp)

/** Proporción de las portadas de la web (230x326). */
const val POSTER_RATIO = 230f / 326f

// ------------------------------------------------------------------
// Contenedores
// ------------------------------------------------------------------

@Composable
fun AfCard(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = Shape3xl,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(shape)
            .background(AfColors.Card)
            .border(1.dp, AfColors.Border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content
    )
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = AfColors.Foreground)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AfColors.Muted)
            }
        }
        if (actionLabel != null && onAction != null) {
            Text(
                text = "$actionLabel →",
                style = MaterialTheme.typography.labelLarge,
                color = AfColors.Muted,
                modifier = Modifier
                    .clip(ShapeXl)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

// ------------------------------------------------------------------
// Chips y badges
// ------------------------------------------------------------------

/** Badge con borde (fichas de la web). */
@Composable
fun AfBadge(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(AfColors.Card.copy(alpha = 0.7f))
            .border(1.dp, AfColors.Border, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = AfColors.Muted, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = AfColors.Muted, maxLines = 1)
    }
}

/** Badge sólido (bg-foreground text-background), p. ej. "Destacado". */
@Composable
fun AfSolidBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = AfColors.Background,
        modifier = modifier
            .clip(CircleShape)
            .background(AfColors.Foreground)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

/** Chip translúcido sobre imágenes (bg-white/15). */
@Composable
fun OverlayChip(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        maxLines = 1,
        modifier = modifier
            .clip(CircleShape)
            .background(AfColors.Chip)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

/** Fila de filtros rápidos (quick-filters de la web). */
@Composable
fun <T> FilterPillRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp)
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            FilterPill(label = label, selected = value == selected, onClick = { onSelect(value) })
        }
    }
}

@Composable
fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) AfColors.Background else AfColors.Foreground,
        modifier = modifier
            .clip(Shape2xl)
            .background(if (selected) AfColors.Foreground else AfColors.Card)
            .border(1.dp, if (selected) AfColors.Foreground else AfColors.Border, Shape2xl)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

/** Selector segmentado (pestañas SUB/DUB de la web). */
@Composable
fun <T> SegmentedPills(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(Shape2xl)
            .background(AfColors.Accent.copy(alpha = 0.5f))
            .border(1.dp, AfColors.Border, Shape2xl)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (value, label) ->
            val isSel = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(ShapeXl)
                    .background(if (isSel) AfColors.Foreground else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSel) AfColors.Background else AfColors.Muted
                )
            }
        }
    }
}

// ------------------------------------------------------------------
// Botones
// ------------------------------------------------------------------

@Composable
fun AfPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.heightIn(min = 44.dp),
        shape = Shape2xl,
        colors = ButtonDefaults.buttonColors(
            containerColor = AfColors.Foreground,
            contentColor = AfColors.Background,
            disabledContainerColor = AfColors.Foreground.copy(alpha = 0.4f),
            disabledContentColor = AfColors.Background.copy(alpha = 0.7f)
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = AfColors.Background)
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
    }
}

@Composable
fun AfOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = AfColors.Foreground,
    enabled: Boolean = true,
    contentColor: Color = AfColors.Foreground
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp),
        shape = Shape2xl,
        border = BorderStroke(1.dp, AfColors.Border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = AfColors.Card,
            contentColor = contentColor
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (icon != null) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
    }
}

// ------------------------------------------------------------------
// Imágenes y tarjetas de anime
// ------------------------------------------------------------------

@Composable
fun AfImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val source = RetrofitInstance.imageUrl(url)
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(source)
            .apply {
                RetrofitInstance.imageAuthorization(source)?.let {
                    setHeader("Authorization", it)
                    // Caché aparte: sin sesión no se reutilizan portadas vistas con sesión, ni al revés
                    diskCacheKey("session:$source")
                    memoryCacheKey("session:$source")
                }
            }
            .crossfade(true)
            .build(),
        contentDescription = contentDescription,
        contentScale = contentScale,
        placeholder = ColorPainter(AfColors.Accent),
        error = ColorPainter(AfColors.Accent),
        modifier = modifier
    )
}

/**
 * Tarjeta de anime de la web (anime-card.tsx): portada, degradado inferior con título y chips,
 * y una línea de pie opcional (episodio o sinopsis).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AnimePosterCard(
    title: String,
    coverUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    chips: List<String> = emptyList(),
    footer: String? = null,
    footerLines: Int = 1,
    topStartBadge: String? = null,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    imageAspect: Float = POSTER_RATIO
) {
    Column(
        modifier = modifier
            .clip(Shape2xl)
            .background(AfColors.Card)
            .border(1.dp, AfColors.Border, Shape2xl)
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(imageAspect)
        ) {
            AfImage(coverUrl, title, Modifier.fillMaxSize())
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.45f to Color.Transparent,
                            0.75f to Color.Black.copy(alpha = 0.3f),
                            1f to Color.Black.copy(alpha = 0.85f)
                        )
                    )
            )
            if (topStartBadge != null) {
                Text(
                    text = topStartBadge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = AfColors.Background,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(AfColors.Foreground)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (chips.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        chips.take(2).forEach { OverlayChip(it) }
                    }
                }
            }
        }
        if (footer != null) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = AfColors.Muted,
                maxLines = footerLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
}

/** Fila horizontal (lista de la web en móvil): portada pequeña + texto. */
@Composable
fun AnimeRowCard(
    title: String,
    coverUrl: String?,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(Shape2xl)
            .background(AfColors.Card)
            .border(1.dp, AfColors.Border, Shape2xl)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AfImage(
            coverUrl, title,
            Modifier
                .width(56.dp)
                .aspectRatio(POSTER_RATIO)
                .clip(ShapeXl)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = AfColors.Foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AfColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

// ------------------------------------------------------------------
// Estados
// ------------------------------------------------------------------

@Composable
fun EmptyState(
    title: String,
    description: String? = null,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    AfCard(modifier = modifier.fillMaxWidth(), padding = 20.dp) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = AfColors.Foreground)
        if (description != null) {
            Spacer(Modifier.height(6.dp))
            Text(description, style = MaterialTheme.typography.bodyMedium, color = AfColors.Muted)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(14.dp))
            AfPrimaryButton(actionLabel, onAction)
        }
    }
}

@Composable
fun ErrorState(
    title: String = "No se ha podido cargar",
    description: String = "Puede ser un fallo temporal. Prueba a recargar.",
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) = EmptyState(title, description, modifier, if (onRetry != null) "Reintentar" else null, onRetry)

@Composable
fun CenteredLoader(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = AfColors.Foreground, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
    }
}

/** Hueco gris con la forma de una tarjeta mientras carga. */
@Composable
fun PosterPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(Shape2xl)
            .background(AfColors.Card)
            .border(1.dp, AfColors.Border, Shape2xl)
            .aspectRatio(POSTER_RATIO)
    )
}

// ------------------------------------------------------------------
// Formularios
// ------------------------------------------------------------------

@Composable
fun AfTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    leadingIcon: ImageVector? = null,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it, color = AfColors.MutedDim) } },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = minLines,
        enabled = enabled,
        shape = Shape2xl,
        leadingIcon = leadingIcon?.let { { Icon(it, null, tint = AfColors.Muted) } },
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (isPassword) KeyboardType.Password else keyboardType),
        keyboardActions = keyboardActions,
        colors = afTextFieldColors()
    )
}

@Composable
fun afTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AfColors.Foreground.copy(alpha = 0.6f),
    unfocusedBorderColor = AfColors.Border,
    focusedLabelColor = AfColors.Foreground,
    unfocusedLabelColor = AfColors.Muted,
    cursorColor = AfColors.Foreground,
    focusedTextColor = AfColors.Foreground,
    unfocusedTextColor = AfColors.Foreground,
    focusedContainerColor = AfColors.Card,
    unfocusedContainerColor = AfColors.Card,
    disabledContainerColor = AfColors.Card,
    disabledBorderColor = AfColors.Border
)

/** Estadística pequeña (Stat de la web). */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    AfCard(modifier = modifier, shape = Shape2xl, padding = 12.dp) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = AfColors.Muted, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = AfColors.Foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun AvatarInitials(name: String, size: Dp = 36.dp, modifier: Modifier = Modifier) {
    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        .take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(AfColors.Foreground),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initials,
            style = if (size >= 48.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
            color = AfColors.Background,
            textAlign = TextAlign.Center
        )
    }
}
