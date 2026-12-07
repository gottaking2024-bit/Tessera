package dev.tessera.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun String.color(fallback: Color = Color.White): Color =
    runCatching { Color(android.graphics.Color.parseColor(this)) }.getOrDefault(fallback)

internal fun font(label: String) = when(label) {
    "Моноширинный" -> FontFamily.Monospace
    "С засечками" -> FontFamily.Serif
    "Акцентный" -> FontFamily.Cursive
    else -> FontFamily.SansSerif
}

internal fun IconStyle.resolved(global: IconStyle) = copy(
    mode = mode.ifEmpty { global.mode }, ink = ink.ifEmpty { global.ink },
    fill = fill.ifEmpty { global.fill }, end = end.ifEmpty { global.end },
    shape = shape.ifEmpty { global.shape }, radius = if (radius == 0) global.radius else radius,
    size = if (size == 0) global.size else size, alpha = if (alpha == 0) global.alpha else alpha,
    border = border.ifEmpty { global.border }, shadow = shadow ?: global.shadow
)

@Composable
internal fun AppIcon(app: AppEntry?, style: IconStyle, diameter: Dp, theme: Theme) {
    val resolved = style.resolved(theme.icons)
    val size = diameter * (resolved.size.takeIf { it > 0 } ?: 100) / 100
    val shape = if (resolved.shape == "circle") CircleShape
        else RoundedCornerShape((resolved.radius - 1).coerceIn(0,50))
    val recolored = resolved.mode == "tint"
    val context = LocalContext.current
    val pack = remember(context, theme.pack) { theme.pack.takeIf { it.isNotBlank() }?.let { IconPack.installed(context,it) } }
    val custom = remember(resolved.mode,resolved.image) {
        if (resolved.mode == "image") imageData(resolved.image) else null
    }
    val packed = if (style.mode.isBlank() && app != null && !recolored) pack?.icon(app.id) else null
    val bitmap = custom ?: packed ?: if (recolored) app?.symbol else app?.icon
    val fill = resolved.fill.color(theme.surface.color())
    val border = if (resolved.border.isEmpty() || resolved.border == "-") Modifier
        else Modifier.border(1.dp, resolved.border.color(), shape)
    var modifier = Modifier.size(size).alpha(((resolved.alpha.takeIf { it > 0 } ?: 100) - 1) / 99f)
    if (resolved.shadow == true) modifier = modifier.shadow(8.dp, shape)
    modifier = modifier.clip(shape).then(border)
    if (recolored) modifier = modifier.background(Brush.linearGradient(listOf(fill, resolved.end.color(fill))))
    Box(modifier, contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), null, Modifier.size(if (recolored) size * .78f else size),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                colorFilter = if (recolored) ColorFilter.tint(resolved.ink.color()) else null)
        } else Text("?", color = theme.accent.color(), fontSize = (size.value * .52f).sp)
    }
}
