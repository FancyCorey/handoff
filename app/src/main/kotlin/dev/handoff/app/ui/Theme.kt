package dev.handoff.app.ui

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import dev.handoff.core.handoff.Platforms

/** Brand colours from the logo (see docs/brand). Shared look with the Windows app. */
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
    /** The Home header and hero circles, with white on top. */
    val brand: Brush = Brand.gradient,
) {
    companion object {
        /**
         * Whether this device really hands apps its wallpaper's or theme's colours. Android 13
         * requires it of every certified device; on Android 12 only these makers did (the list
         * Google's Material library uses). And a palette still at Android's stock values means
         * the maker left it unfilled: Handoff stays teal rather than show Android's default blue.
         */
        fun phoneColoursAvailable(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                Build.MANUFACTURER.lowercase() !in ANDROID_12_MAKERS && Build.BRAND.lowercase() !in ANDROID_12_MAKERS
            ) {
                return false
            }
            val accent = context.getColor(android.R.color.system_accent1_500) to context.getColor(android.R.color.system_accent1_600)
            return accent !in STOCK_PALETTES
        }

        private val ANDROID_12_MAKERS = setOf(
            "fcnt", "google", "hmd global", "infinix", "infinix mobility limited", "itel", "kyocera", "lenovo", "lge",
            "meizu", "motorola", "nothing", "oneplus", "oppo", "realme", "robolectric", "samsung", "sharp", "shift",
            "sony", "tcl", "tecno", "tecno mobile limited", "vivo", "wingtech", "xiaomi",
        )

        /** Android's own accent1 500/600 when nothing filled the palette (read from the SDK's android.jar). */
        private val STOCK_PALETTES = setOf(0xFF6076AC.toInt() to 0xFF475D92.toInt())
    }
}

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

/**
 * Handoff teal, or with [phoneColours] (Android 12+) the device's own palette from its wallpaper
 * or theme. Only the brand surfaces follow the device: the yellow headphones badge, Online green
 * and warnings keep their meaning in every palette. docs/DESIGN.md, "Colours".
 */
@Composable
fun HandoffTheme(phoneColours: Boolean, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val (scheme, colors) = if (phoneColours && HandoffColors.phoneColoursAvailable(context)) {
        phoneTheme(context, dark)
    } else if (dark) {
        Dark to DarkTokens
    } else {
        Light to LightTokens
    }
    CompositionLocalProvider(LocalHandoffColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** The device's palette laid out like Handoff's own: white cards on a tinted page, the accent as the outline. */
@RequiresApi(Build.VERSION_CODES.S)
private fun phoneTheme(context: Context, dark: Boolean): Pair<ColorScheme, HandoffColors> {
    val base = if (dark) Dark else Light
    val fixed = if (dark) DarkTokens else LightTokens
    val d = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    val card = if (dark) d.surfaceContainer else d.surfaceContainerLowest
    val scheme = d.copy(
        secondaryContainer = d.primaryContainer,
        onSecondaryContainer = d.onPrimaryContainer,
        // Tertiary is the warning colour in Handoff: it keeps its meaning.
        tertiary = base.tertiary,
        tertiaryContainer = base.tertiaryContainer,
        onTertiaryContainer = base.onTertiaryContainer,
        surfaceContainerLowest = card,
        surfaceContainerLow = card,
        surfaceContainer = card,
        outline = d.primary,
    )
    // The header keeps teal's depth: the accent's mid tone into its deep tone, white on top.
    val brand = Brush.linearGradient(
        listOf(Color(context.getColor(android.R.color.system_accent1_600)), Color(context.getColor(android.R.color.system_accent1_800))),
    )
    val colors = fixed.copy(
        tile = d.surfaceContainerHigh,
        tileOutline = d.outline,
        accent = d.primary,
        onAccent = d.onPrimary,
        accentSoft = d.primaryContainer,
        onAccentSoft = d.onPrimaryContainer,
        brand = brand,
    )
    return scheme to colors
}

/** How this Android device names itself and which platform it reports. */
object ThisDevice {
    private fun tablet(context: Context) = context.resources.configuration.smallestScreenWidthDp >= 600

    fun platform(context: Context): String = if (tablet(context)) Platforms.ANDROID_TABLET else Platforms.ANDROID_PHONE

    fun label(context: Context): String = if (tablet(context)) "This tablet" else "This phone"

    /**
     * Whether this device makes phone calls over the mobile network (Android's own answer, not the
     * screen size): such a device is the hub unless the person chose otherwise.
     */
    fun makesCalls(context: Context): Boolean =
        context.getSystemService(android.telephony.TelephonyManager::class.java)?.isVoiceCapable == true

    /** "phone" or "tablet", for sentences. */
    fun noun(context: Context): String = if (tablet(context)) "tablet" else "phone"
}
