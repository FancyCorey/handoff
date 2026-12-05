package dev.handoff.desktop.ui

import androidx.compose.ui.unit.sp
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Image as SkiaImage

/** Brand colours from the logo (see docs/brand). Kept the same as the Android app's Theme.kt. */
object Brand {
    val Teal = Color(0xFF2B6676)
    val DeepTeal = Color(0xFF173C46)
    val LightTeal = Color(0xFF9ED2DE)
    val Success = Color(0xFF1E9E61)
    val gradient = Brush.linearGradient(listOf(Teal, DeepTeal))
}

/** The move picture and status colours from the token table in docs/DESIGN.md. */
@Immutable
data class HandoffColors(
    /** A device tile at rest. */
    val tile: Color,
    /** Dashed outline and icon of a device that can't be reached. */
    val tileOutline: Color,
    /** The headphones badge: the one yellow thing, it marks where the headphones are. */
    val tag: Color,
    val onTag: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val onAccentSoft: Color,
    val warning: Color,
    val online: Color,
)

private val LightTokens = HandoffColors(
    tile = Color(0xFFE4ECEE),
    tileOutline = Color(0xFF8FA3A8),
    tag = Color(0xFFF2B134),
    onTag = Color(0xFF3B2A00),
    accent = Color(0xFF1E4A57),
    onAccent = Color.White,
    accentSoft = Color(0xFFD3E6EB),
    onAccentSoft = Color(0xFF12343E),
    warning = Color(0xFF8A5A00),
    online = Color(0xFF2F6B4D),
)

private val DarkTokens = HandoffColors(
    tile = Color(0xFF22363C),
    tileOutline = Color(0xFF5E777E),
    tag = Color(0xFFF2B134),
    onTag = Color(0xFF3B2A00),
    accent = Color(0xFF8CC6D4),
    onAccent = Color(0xFF0B2830),
    accentSoft = Color(0xFF1F3E47),
    onAccentSoft = Color(0xFFCFE7EE),
    warning = Color(0xFFF2C46B),
    online = Color(0xFF8FD3AE),
)

val LocalHandoffColors = staticCompositionLocalOf { LightTokens }

/** The design tokens for the current light or dark theme. */
val tokens: HandoffColors @Composable get() = LocalHandoffColors.current

private val Light = lightColorScheme(
    primary = LightTokens.accent,
    onPrimary = LightTokens.onAccent,
    primaryContainer = LightTokens.accentSoft,
    onPrimaryContainer = LightTokens.onAccentSoft,
    secondary = Color(0xFF2A6474),
    secondaryContainer = LightTokens.accentSoft,
    onSecondaryContainer = LightTokens.onAccentSoft,
    tertiary = LightTokens.warning,
    tertiaryContainer = Color(0xFFFBEBC8),
    onTertiaryContainer = Color(0xFF3B2A00),
    background = Color(0xFFEEF2F3),
    onBackground = Color(0xFF14262C),
    surface = Color(0xFFEEF2F3),
    onSurface = Color(0xFF14262C),
    onSurfaceVariant = Color(0xFF4A5E64),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFE4ECEE),
    surfaceContainerHighest = Color(0xFFD9E3E6),
    outline = LightTokens.accent,
    outlineVariant = Color(0xFFD6E0E2),
)

private val Dark = darkColorScheme(
    primary = DarkTokens.accent,
    onPrimary = DarkTokens.onAccent,
    primaryContainer = DarkTokens.accentSoft,
    onPrimaryContainer = DarkTokens.onAccentSoft,
    secondary = Color(0xFF9ED2DE),
    secondaryContainer = DarkTokens.accentSoft,
    onSecondaryContainer = DarkTokens.onAccentSoft,
    tertiary = DarkTokens.warning,
    tertiaryContainer = Color(0xFF3A2E12),
    onTertiaryContainer = Color(0xFFFBE3B0),
    background = Color(0xFF0E1A1E),
    onBackground = Color(0xFFE3ECEE),
    surface = Color(0xFF0E1A1E),
    onSurface = Color(0xFFE3ECEE),
    onSurfaceVariant = Color(0xFFA6B8BD),
    surfaceContainerLowest = Color(0xFF16262B),
    surfaceContainerLow = Color(0xFF16262B),
    surfaceContainer = Color(0xFF16262B),
    surfaceContainerHigh = Color(0xFF22363C),
    surfaceContainerHighest = Color(0xFF2C4148),
    outline = DarkTokens.accent,
    outlineVariant = Color(0xFF2C4148),
)

@Composable
fun HandoffTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalHandoffColors provides if (dark) DarkTokens else LightTokens) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}


object Resources {
    fun image(name: String): ImageBitmap {
        val bytes = Resources::class.java.getResourceAsStream("/$name")!!.use { it.readBytes() }
        return SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
    }

    val logo: ImageBitmap by lazy { image("handoff.png") }
    val mark: ImageBitmap by lazy { image("handoff-mark.png") }
    val logoPainter by lazy { BitmapPainter(logo) }
    val trayPainter by lazy { BitmapPainter(image("tray.png")) }
}

@Composable
fun Logo(size: Dp, onBrand: Boolean = false) {
    if (onBrand) {
        // On the teal header the full icon would blend in: show the mark on a soft backing instead.
        Box(
            Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)).background(Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Image(Resources.mark, contentDescription = "Handoff", modifier = Modifier.size(size * 0.78f))
        }
    } else {
        Image(Resources.logo, contentDescription = "Handoff", modifier = Modifier.size(size))
    }
}

/** Small uppercase label above a group of cards or chips. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
    )
}

/** Text colour for a stage tone. [quiet] keeps normal lines in the secondary colour. */
@Composable
fun toneColor(tone: dev.handoff.core.stage.Tone, quiet: Boolean = false): Color = when (tone) {
    dev.handoff.core.stage.Tone.ACCENT -> tokens.accent
    dev.handoff.core.stage.Tone.POSITIVE -> tokens.online
    dev.handoff.core.stage.Tone.WARNING -> tokens.warning
    dev.handoff.core.stage.Tone.NORMAL -> if (quiet) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
}


/** Small rounded status label with a dot, coloured by tone. */
@Composable
fun StatusPill(text: String, tone: dev.handoff.core.stage.Tone, modifier: Modifier = Modifier) {
    val (bg, fg) = when (tone) {
        dev.handoff.core.stage.Tone.ACCENT -> tokens.accentSoft to tokens.onAccentSoft
        dev.handoff.core.stage.Tone.POSITIVE -> tokens.online.copy(alpha = 0.16f) to tokens.online
        dev.handoff.core.stage.Tone.WARNING -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        dev.handoff.core.stage.Tone.NORMAL -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(fg))
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg, fontWeight = FontWeight.Medium)
    }
}

/** Round tonal container for an icon. */
@Composable
fun IconBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, size: Dp = 44.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(tokens.accentSoft), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = tokens.onAccentSoft, modifier = Modifier.size(size * 0.5f))
    }
}
