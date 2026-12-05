package dev.handoff.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Battery5Bar
import androidx.compose.material.icons.filled.Battery3Bar
import androidx.compose.material.icons.filled.Battery2Bar
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.TabletAndroid
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.handoff.app.R
import dev.handoff.core.handoff.Platforms
import dev.handoff.core.model.AudioDeviceKind

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HandoffScaffold(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            // The bar lines up with the content column below it, not the edges of a wide screen.
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
            TopAppBar(
                modifier = Modifier.widthIn(max = MAX_CONTENT_WIDTH),
                title = { Text(title, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = { actions() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        // On tablets and in landscape, keep lines and buttons at a readable width.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = MAX_CONTENT_WIDTH).fillMaxSize()) { content(padding) }
        }
    }
}

/** Widest a screen's content gets, so it stays readable on tablets. */
val MAX_CONTENT_WIDTH = 720.dp

/**
 * The one left edge: cards, section headings, the header's logo and the quick sheet all start
 * here, so nothing sits a few dp off the thing below it. Text inside a card starts 16 dp further in.
 */
val EDGE = 16.dp

/** From this width Home shows two columns (headphones and devices | this device's sound). */
val TWO_COLUMNS_FROM = 840.dp

/** The widest Home gets in two columns, header included. */
val MAX_WIDE_WIDTH = 1200.dp

@Composable
fun Logo(size: Dp, onBrand: Boolean = false) {
    if (onBrand) {
        // On the indigo header the full icon would blend in: show the mark on a soft backing instead.
        Box(
            Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)).background(Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(R.drawable.ic_mark), contentDescription = "Handoff", modifier = Modifier.size(size * 0.78f))
        }
    } else {
        Image(painterResource(R.drawable.ic_logo), contentDescription = "Handoff", modifier = Modifier.size(size))
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = EDGE, end = 4.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        trailing()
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
        modifier = modifier.padding(start = EDGE, end = EDGE, top = 12.dp, bottom = 6.dp),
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

/** Rounded surface card used for grouped content. */
@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        content = content,
    )
}

@Composable
fun KeyValue(key: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(key, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.45f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.55f))
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

enum class Tone { POSITIVE, ACTIVE, NEUTRAL, WARNING }

/** The pill for a headphones' status, from its tone. */
@Composable
fun StatusPill(text: String, tone: dev.handoff.core.stage.Tone, modifier: Modifier = Modifier) = StatusPill(
    text,
    when (tone) {
        dev.handoff.core.stage.Tone.ACCENT -> Tone.ACTIVE
        dev.handoff.core.stage.Tone.POSITIVE -> Tone.POSITIVE
        dev.handoff.core.stage.Tone.WARNING -> Tone.WARNING
        dev.handoff.core.stage.Tone.NORMAL -> Tone.NEUTRAL
    },
    modifier,
)

/** The branded header on Home: the mark, "Handoff", this device's name, and actions. */
@Composable
fun BrandHeader(title: String, subtitle: String, maxWidth: Dp = MAX_CONTENT_WIDTH, actions: @Composable () -> Unit) {
    // The gradient runs edge to edge; the logo and actions line up with the content column below.
    Box(
        Modifier
            .fillMaxWidth()
            .background(Brand.gradient)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            Modifier.widthIn(max = maxWidth).fillMaxWidth().padding(start = EDGE, end = 4.dp, top = 14.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Logo(44.dp, onBrand = true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
            }
            actions()
        }
    }
}

/** Small rounded status label with a coloured dot. */
@Composable
fun StatusPill(text: String, tone: Tone, modifier: Modifier = Modifier) {
    val (bg, fg) = when (tone) {
        Tone.POSITIVE -> Brand.Success.copy(alpha = 0.16f) to Brand.Success
        Tone.ACTIVE -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        Tone.WARNING -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        Tone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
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
fun IconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    tint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    size: Dp = 44.dp,
) {
    Surface(modifier.size(size), shape = CircleShape, color = container) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f)) }
    }
}

/** Gradient circle with a white icon, for empty states and results. */
@Composable
fun HeroIcon(icon: ImageVector, size: Dp = 72.dp, brush: androidx.compose.ui.graphics.Brush = Brand.gradient) {
    Box(Modifier.size(size).clip(CircleShape).background(brush), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.48f))
    }
}

/** Compact battery read-out, e.g. "80%", with an icon that reflects the level. */
@Composable
fun BatteryChip(percent: Int, modifier: Modifier = Modifier) {
    val icon = when {
        percent >= 90 -> Icons.Filled.BatteryFull
        percent >= 60 -> Icons.Filled.Battery5Bar
        percent >= 35 -> Icons.Filled.Battery3Bar
        percent >= 15 -> Icons.Filled.Battery2Bar
        else -> Icons.Filled.BatteryAlert
    }
    val tint = if (percent < 15) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(icon, contentDescription = "Battery", tint = tint, modifier = Modifier.size(16.dp))
        Text("$percent%", style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1, softWrap = false)
    }
}

fun platformIcon(platform: String?): ImageVector = when (platform) {
    Platforms.WINDOWS -> Icons.Filled.Computer
    Platforms.ANDROID_TABLET -> Icons.Filled.TabletAndroid
    Platforms.ANDROID_PHONE -> Icons.Filled.PhoneAndroid
    else -> Icons.Filled.Devices
}
