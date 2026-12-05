package dev.handoff.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.handoff.core.handoff.StepKind
import dev.handoff.core.handoff.TransferStep
import dev.handoff.core.stage.Arc
import dev.handoff.core.stage.Mark
import dev.handoff.core.stage.Stage
import dev.handoff.core.stage.StageTile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * The move picture (docs/DESIGN.md): each device as a tile with its icon, and the headphones as a
 * yellow badge on the device that has them. When a move runs, the badge waits on the old device
 * while it lets go, flies along an arc to this device, hovers while they connect, and settles with
 * a pulse when they're here. The badge always animates between where it was and where it is now,
 * so a move away from this device is shown the same way.
 *
 * Motion follows the system animation setting: with animations removed, the badge jumps.
 * Screen readers hear [Stage.spoken] instead of the picture.
 */
@Composable
fun StageView(
    stage: Stage,
    modifier: Modifier = Modifier,
    steps: List<TransferStep> = emptyList(),
    /** The colour behind the picture, used for the ring that separates the badge from a tile. */
    background: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
    val c = tokens
    val tiles = stage.tiles
    val running = stage.arc == Arc.SOLID
    val phase = if (running) phaseOf(steps) else Phase.REST
    val sourceIndex = tiles.indexOfFirst { it.arcFrom }.takeIf { it >= 0 }
    val thisIndex = tiles.indexOfLast { it.isThis }

    // Where the one moving badge belongs now: a tile's corner, or hovering above this device.
    val restIndex = tiles.indexOfFirst { it.isThis && it.mark == Mark.HOLDS }.takeIf { it >= 0 }
        ?: tiles.indexOfFirst { it.mark == Mark.HOLDS || it.mark == Mark.MAYBE }.takeIf { it >= 0 }
    val badgeAt: Pair<Int, Boolean>? = when (phase) {
        Phase.WAIT -> (sourceIndex ?: restIndex)?.let { it to false }
        Phase.FLY -> thisIndex to true
        Phase.LAND -> thisIndex to false
        Phase.REST -> restIndex?.let { it to false }
    }
    val badgeUnsure = phase == Phase.REST && restIndex != null && tiles[restIndex].mark == Mark.MAYBE

    BoxWithConstraints(
        modifier
            .alpha(if (stage.dimmed) 0.45f else 1f)
            .clearAndSetSemantics { contentDescription = stage.spoken },
    ) {
        val n = tiles.size.coerceAtLeast(1)
        val col = maxWidth / n
        val tileSize = minOf(64.dp, col - 12.dp)
        val headroom = 18.dp
        val labelArea = if (tiles.any { it.offline }) 38.dp else 22.dp
        val height = headroom + tileSize + 8.dp + labelArea
        fun tileLeft(i: Int): Dp = col * i + (col - tileSize) / 2
        fun slot(i: Int, hover: Boolean): Offset =
            Offset((tileLeft(i) + tileSize - BADGE + 8.dp).value, (headroom - 8.dp - if (hover) 14.dp else 0.dp).value)

        // The badge's flight: from where it was to where it belongs, along a lifted arc.
        val target = badgeAt?.let { slot(it.first, it.second) }
        var from by remember { mutableStateOf(target) }
        var to by remember { mutableStateOf(target) }
        val flight = remember { Animatable(1f) }
        var landedOn by remember { mutableStateOf<Int?>(null) }
        var landings by remember { mutableStateOf(0) }
        LaunchedEffect(target) {
            if (target == null) {
                to = null
                return@LaunchedEffect
            }
            val start = to?.let { current(it, from, flight.value) } ?: target
            from = start
            to = target
            if (start == target) return@LaunchedEffect
            flight.snapTo(0f)
            flight.animateTo(1f, tween(FLIGHT_MS, easing = FastOutSlowInEasing))
            if (badgeAt?.second == false) {
                landedOn = badgeAt.first
                landings++
            }
        }

        val bob = rememberInfiniteTransition(label = "wait")
        val bobY by bob.animateFloat(0f, -4f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "bob")
        val pulse by bob.animateFloat(1f, 1.08f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "pulse")

        Box(Modifier.fillMaxWidth().height(height)) {
            // The dotted trail behind the badge while it flies.
            val f = from
            val t = to
            val trailAlpha by animateFloatAsState(if (flight.value < 1f && f != null && t != null && f != t) 0.9f else 0f, tween(300), label = "trail")
            if (f != null && t != null && trailAlpha > 0f) {
                Canvas(Modifier.fillMaxWidth().height(height)) {
                    val a = Offset(f.x.dp.toPx() + BADGE.toPx() / 2, f.y.dp.toPx() + BADGE.toPx() / 2)
                    val b = Offset(t.x.dp.toPx() + BADGE.toPx() / 2, t.y.dp.toPx() + BADGE.toPx() / 2)
                    val lift = LIFT.toPx() * 1.6f
                    val path = Path().apply {
                        moveTo(a.x, a.y)
                        quadraticTo((a.x + b.x) / 2, minOf(a.y, b.y) - lift, b.x, b.y)
                    }
                    drawPath(
                        path, c.tag.copy(alpha = trailAlpha),
                        style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 8.dp.toPx()))),
                    )
                }
            }

            tiles.forEachIndexed { i, tile ->
                val filled = when (phase) {
                    Phase.WAIT -> i == (sourceIndex ?: restIndex)
                    Phase.FLY -> false
                    Phase.LAND -> i == thisIndex
                    Phase.REST -> tile.mark == Mark.HOLDS
                }
                Box(Modifier.offset(x = tileLeft(i), y = headroom)) {
                    Tile(tile, tileSize, filled, ringKey = if (landedOn == i) landings else 0)
                }
                Column(Modifier.offset(x = col * i, y = headroom + tileSize + 8.dp).width(col)) {
                    Text(
                        tile.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (filled || tile.isThis) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (filled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (tile.offline) {
                        Text("Offline", style = MaterialTheme.typography.labelSmall, color = c.warning, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
                // The empty spot the headphones can move to, or join.
                if ((tile.mark == Mark.TARGET && phase == Phase.REST) || tile.mark == Mark.JOIN) {
                    val s = slot(i, false)
                    Box(Modifier.offset(s.x.dp, s.y.dp)) { EmptySlot(join = tile.mark == Mark.JOIN, background) }
                }
                // Other devices that have them too (multipoint): a still badge each.
                if (tile.mark == Mark.HOLDS && phase == Phase.REST && i != restIndex) {
                    val s = slot(i, false)
                    Box(Modifier.offset(s.x.dp, s.y.dp)) { Badge(unsure = false, background) }
                }
            }

            // The moving badge, drawn last so it flies over the tiles.
            to?.let { end ->
                val p = current(end, from, flight.value)
                val waiting = phase == Phase.WAIT && flight.value >= 1f
                val hovering = phase == Phase.FLY && flight.value >= 1f
                val travel = if (flight.value < 1f) sin(PI * flight.value).toFloat() else 0f
                Box(
                    Modifier
                        .offset(p.x.dp, (p.y + if (waiting) bobY else 0f).dp)
                        .graphicsLayer {
                            val s = (1f + 0.18f * travel) * if (hovering) pulse else 1f
                            scaleX = s
                            scaleY = s
                            val dir = if ((from?.x ?: end.x) < end.x) 1f else -1f
                            rotationZ = 10f * travel * dir
                        },
                ) { Badge(unsure = badgeUnsure, background) }
            }
        }
    }
}

/** Where the badge is [p] of the way from [from] to [to], lifted into an arc. */
private fun current(to: Offset, from: Offset?, p: Float): Offset {
    val a = from ?: return to
    val x = a.x + (to.x - a.x) * p
    val y = a.y + (to.y - a.y) * p - if (abs(to.x - a.x) > 1f) LIFT.value * sin(PI * p).toFloat() else 0f
    return Offset(x, y)
}

@Composable
private fun Tile(tile: StageTile, size: Dp, filled: Boolean, ringKey: Int) {
    val c = tokens
    val shape = RoundedCornerShape(20.dp)
    val bg by animateColorAsState(if (filled) c.accent else c.tile, tween(450), label = "tile")
    val fg by animateColorAsState(
        when {
            filled -> c.onAccent
            tile.offline -> c.tileOutline
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        tween(450), label = "icon",
    )
    // A ring that spreads out once when the headphones land here.
    val ring = remember { Animatable(1f) }
    LaunchedEffect(ringKey) {
        if (ringKey > 0) {
            ring.snapTo(0f)
            ring.animateTo(1f, tween(700))
        }
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (ring.value < 1f) {
            Box(
                Modifier
                    .size(size)
                    .graphicsLayer {
                        val s = 1f + 0.45f * ring.value
                        scaleX = s
                        scaleY = s
                        alpha = 0.9f * (1f - ring.value)
                    }
                    .border(2.dp, c.tag, shape),
            )
        }
        val base = Modifier.size(size).clip(shape)
        Box(
            if (tile.offline && !filled) base.drawBehind {
                drawRoundRect(
                    c.tileOutline, cornerRadius = CornerRadius(20.dp.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                )
            } else base.background(bg),
            contentAlignment = Alignment.Center,
        ) {
            if (tile.folded > 0) {
                Text("+${tile.folded}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = fg)
            } else {
                Icon(platformIcon(tile.platform), contentDescription = null, tint = fg, modifier = Modifier.size(size * 0.44f))
            }
        }
    }
}

/** The headphones: a yellow circle with the headphones icon, ringed in the card's colour. */
@Composable
private fun Badge(unsure: Boolean, background: Color) {
    val c = tokens
    val shape = CircleShape
    Box(
        Modifier
            .size(BADGE)
            .clip(shape)
            .background(background)
            .border(3.dp, background, shape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(BADGE - 6.dp)
                .clip(shape)
                .let { if (unsure) it.border(2.dp, c.tag, shape) else it.background(c.tag) },
            contentAlignment = Alignment.Center,
        ) {
            if (unsure) {
                Text("?", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.warning)
            } else {
                Icon(Icons.Filled.Headphones, contentDescription = null, tint = c.onTag, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** Where the headphones would go: a dashed circle, with a plus when they'd join rather than move. */
@Composable
private fun EmptySlot(join: Boolean, background: Color) {
    val c = tokens
    Box(
        Modifier
            .size(BADGE)
            .clip(CircleShape)
            .background(background)
            .drawBehind {
                val r = (BADGE - 6.dp).toPx() / 2
                drawCircle(
                    c.accent, r, center,
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (join) Icon(Icons.Filled.Add, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
    }
}

private enum class Phase {
    /** Not moving: the badge sits where the headphones are. */
    REST,

    /** Asking the old device to let go: the badge bobs where it is. */
    WAIT,

    /** Let go and connecting here: the badge flies over and hovers above this device. */
    FLY,

    /** Connected here: the badge settles on this device. */
    LAND,
}

private fun phaseOf(steps: List<TransferStep>): Phase = steps.fold(Phase.WAIT) { p, step ->
    val next = when (step.kind) {
        StepKind.RELEASED, StepKind.PEER_NOT_CONNECTED, StepKind.DIRECT_TAKEOVER,
        StepKind.CONNECTING, StepKind.RETRYING, StepKind.AUTO_RETRY, StepKind.VERIFYING -> Phase.FLY
        StepKind.CONNECTED, StepKind.ALREADY_CONNECTED -> Phase.LAND
        else -> p
    }
    if (next.ordinal > p.ordinal) next else p
}

private val BADGE = 30.dp
private val LIFT = 34.dp
private const val FLIGHT_MS = 950
