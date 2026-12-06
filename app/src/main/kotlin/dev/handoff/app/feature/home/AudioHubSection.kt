package dev.handoff.app.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.handoff.app.audio.PairedAudio
import dev.handoff.app.ui.SectionCard
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import dev.handoff.app.sound.PlayElsewhere
import dev.handoff.app.sound.HubMixer
import dev.handoff.app.ui.SectionHeader
import dev.handoff.app.ui.tokens
import dev.handoff.core.audio.AudioRuleEngine
import dev.handoff.core.audio.AudioRules
import dev.handoff.core.audio.CallMusic
import dev.handoff.core.audio.DeviceRules
import dev.handoff.core.audio.DisconnectAction
import dev.handoff.core.audio.Volume
import dev.handoff.core.text.HandoffTexts
import kotlin.math.roundToInt

/** Headphones Handoff knows, for "Move … here" when a device disconnects. */
data class HubHeadphones(val id: String, val name: String, val address: String?)

/**
 * The audio hub on Home, below the headphones and devices: everything about this device's sound,
 * changed in place. docs/DESIGN.md, "Audio hub".
 */
fun LazyListScope.audioHub(
    rules: AudioRules,
    media: Int,
    reachable: Boolean,
    paired: List<PairedAudio>,
    headphones: List<HubHeadphones>,
    onTurnOnReachable: () -> Unit,
    onMedia: (Int) -> Unit,
    onRules: ((AudioRules) -> AudioRules) -> Unit,
    playTargets: List<PlayTarget> = emptyList(),
    playing: PlayElsewhere.State = PlayElsewhere.State.Idle,
    onPlay: (String) -> Unit = {},
    onStopPlay: () -> Unit = {},
    mix: HubMix? = null,
    onSourceLevel: (String, Int) -> Unit = { _, _ -> },
    onStopSource: (String) -> Unit = {},
) {
    if (!reachable) {
        item(key = "hub-banner") {
            HubBanner(onTurnOnReachable)
        }
    }
    // On the hub, while other devices play through it: the balance first.
    if (mix != null && mix.sources.isNotEmpty()) {
        item(key = "hub-mix") {
            Column {
                SectionHeader("In ${mix.output}")
                SectionCard { MixPanel(mix, media, onMedia, onSourceLevel, onStopSource) }
            }
        }
    }
    item(key = "hub-sound") {
        Column {
            SectionHeader("Sound")
            SectionCard { SoundPanel(rules, media, paired, onMedia, onRules) }
        }
    }
    // A linked PC, or the hub when it holds headphones set up here.
    if (playTargets.isNotEmpty()) {
        item(key = "hub-play") {
            Column {
                SectionHeader("Play this ${dev.handoff.app.ui.ThisDevice.noun(androidx.compose.ui.platform.LocalContext.current)}'s sound on")
                PlayElsewhereCards(playTargets, playing, onPlay, onStopPlay)
            }
        }
    }
    item(key = "hub-calls") {
        Column {
            SectionHeader("During calls")
            SectionCard { CallsPanel(rules, onRules) }
        }
    }
    item(key = "hub-devices") {
        Column {
        SectionHeader("Each device")
        SectionCard { DevicesPanel(rules, paired, headphones, onRules) }
        Text(
            "These settings are for ${HandoffTexts.meInSentence}. Each of your devices keeps its own.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
        )
        }
    }
}

/**
 * A device this one's sound can play on: a linked PC, or the hub, which plays it in [holds] (the
 * headphones it keeps) mixed with its own sound.
 */
data class PlayTarget(val peerId: String, val name: String, val online: Boolean, val holds: String? = null)

/** What plays through this hub now, into [output]. */
data class HubMix(val output: String, val sources: List<HubMixer.Source>, val pausedForCall: Boolean, val inCall: Boolean, val turnedDown: Boolean)

/**
 * The hub's balance: this phone's own level (the media volume, which the volume keys also set)
 * and each other device's, compared with it. docs/DESIGN.md, "The phone as the hub".
 */
@Composable
private fun MixPanel(mix: HubMix, media: Int, onMedia: (Int) -> Unit, onLevel: (String, Int) -> Unit, onStop: (String) -> Unit) {
    val noun = dev.handoff.app.ui.ThisDevice.noun(androidx.compose.ui.platform.LocalContext.current)
    PercentSlider("This $noun", media, live = true, onDone = onMedia, modifier = Modifier.padding(top = 8.dp))
    mix.sources.forEach { s ->
        Divider()
        PercentSlider(s.name, s.percent, relative = true, onDone = { onLevel(s.peerId.value, it) }, modifier = Modifier.padding(top = 6.dp))
        val note = when {
            mix.pausedForCall -> "Paused for the call"
            mix.inCall && mix.turnedDown -> "Turned down for the call"
            else -> null
        }
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = tokens.warning, modifier = Modifier.padding(horizontal = 16.dp)) }
        Row(Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.End) {
            FilledTonalButton(onClick = { onStop(s.peerId.value) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop ${s.name}'s sound") }
        }
    }
    HelpLine2("Each device can be as loud as this $noun or quieter. The volume keys set them all.")
}

@Composable
private fun HelpLine2(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp))
}

/**
 * One card per linked PC; while one plays, only that one, with Stop. docs/DESIGN.md,
 * "Play this phone's sound on".
 */
@Composable
internal fun PlayElsewhereCards(targets: List<PlayTarget>, playing: PlayElsewhere.State, onPlay: (String) -> Unit, onStop: () -> Unit) {
    val active = when (playing) {
        is PlayElsewhere.State.Playing -> playing.peerId.value
        is PlayElsewhere.State.Starting -> playing.peerId.value
        else -> null
    }
    val shown = if (active != null) targets.filter { it.peerId == active } else targets
    val noun = dev.handoff.app.ui.ThisDevice.noun(androidx.compose.ui.platform.LocalContext.current)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { t ->
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(tokens.accentSoft), contentAlignment = Alignment.Center) {
                            Icon(if (t.holds != null) Icons.Filled.Smartphone else Icons.Filled.Computer, contentDescription = null, tint = tokens.onAccentSoft, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1)
                            when {
                                playing is PlayElsewhere.State.Playing && active == t.peerId -> LiveLine(t.holds?.let { "Playing in $it" } ?: "Playing there")
                                playing is PlayElsewhere.State.Starting && active == t.peerId -> Text("Starting…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                playing is PlayElsewhere.State.Failed && playing.peerId.value == t.peerId ->
                                    Text(playing.reason, style = MaterialTheme.typography.bodySmall, color = tokens.warning)
                                else -> Text(
                                    when {
                                        !t.online -> "Offline"
                                        t.holds != null -> "Has ${t.holds}"
                                        else -> "Online"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        when {
                            active == t.peerId -> Button(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop") }
                            t.online -> FilledTonalButton(onClick = { onPlay(t.peerId) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Play there") }
                        }
                    }
                    // The explanation once, under the first card; while playing, what to expect.
                    if (active == t.peerId && playing is PlayElsewhere.State.Playing) {
                        HelpLine(
                            if (t.holds != null) "Videos may be a moment behind. Change the balance on ${t.name}."
                            else "Videos may be a moment behind. Some apps don't allow their sound to be played elsewhere.",
                        )
                    } else if (active == null && t.online && t.holds != null) {
                        HelpLine("${t.holds} stay on ${t.name} and play this $noun's sound too. This $noun goes quiet. Android will ask first.")
                    } else if (active == null && t.online && t == shown.firstOrNull { it.holds == null }) {
                        HelpLine("The $noun goes quiet and its sound plays from ${t.name}. Calls stay on the $noun. Android will ask first.")
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveLine(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(tokens.online))
        Text(text, style = MaterialTheme.typography.bodySmall, color = tokens.online, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun HelpLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, end = 4.dp))
}

@Composable
private fun HubBanner(onTurnOn: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp),
    ) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = tokens.warning)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("These settings only work while Handoff is open", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onTertiaryContainer)
            Text("Let Handoff stay reachable so they work all the time.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f))
            TextButton(onClick = onTurnOn, modifier = Modifier.height(48.dp)) { Text("Turn on Stay reachable", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun SoundPanel(rules: AudioRules, media: Int, paired: List<PairedAudio>, onMedia: (Int) -> Unit, onRules: ((AudioRules) -> AudioRules) -> Unit) {
    val limit = AudioRuleEngine.mediaLimit(rules, paired.filter { it.connected }.mapTo(mutableSetOf()) { it.address.uppercase() })
    PercentSlider("Media volume", media, live = true, limit = limit, onDone = onMedia, modifier = Modifier.padding(top = 8.dp))
    Divider()
    SwitchRow(
        "Volume limit",
        rules.mediaLimit?.let { "Never louder than $it% · ${Volume.dbLabel(it)}" } ?: "Off",
        checked = rules.mediaLimit != null,
    ) { on -> onRules { it.copy(mediaLimit = if (on) DEFAULT_LIMIT else null) } }
    AnimatedVisibility(rules.mediaLimit != null) {
        PercentSlider("Loudest", rules.mediaLimit ?: DEFAULT_LIMIT, small = true, onDone = { v -> onRules { it.copy(mediaLimit = v.coerceAtLeast(MIN_LIMIT)) } })
    }
    Divider()
    SwitchRow("Smooth volume changes", "Handoff fades the volume over a second instead of jumping", checked = rules.smoothChanges) { on ->
        onRules { it.copy(smoothChanges = on) }
    }
}

@Composable
private fun CallsPanel(rules: AudioRules, onRules: ((AudioRules) -> AudioRules) -> Unit) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
        Text("Music while you're on a call", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(10.dp))
        Chips(
            listOf(CallMusic.TURN_DOWN to "Turn down", CallMusic.PAUSE to "Pause", CallMusic.LEAVE to "Leave it"),
            selected = rules.duringCalls,
        ) { choice -> onRules { it.copy(duringCalls = choice) } }
    }
    AnimatedVisibility(rules.duringCalls == CallMusic.TURN_DOWN) {
        PercentSlider(
            "Music level on a call", rules.callMusicLevel, small = true, relative = true, modifier = Modifier.padding(top = 6.dp),
            onDone = { v -> onRules { it.copy(callMusicLevel = v) } },
        )
    }
    Spacer(Modifier.height(10.dp))
    Divider()
    SwitchRow("Limit call volume", rules.callLimit?.let { "Calls never louder than $it%" } ?: "Off", checked = rules.callLimit != null) { on ->
        onRules { it.copy(callLimit = if (on) DEFAULT_CALL_LIMIT else null) }
    }
    AnimatedVisibility(rules.callLimit != null) {
        PercentSlider("Loudest", rules.callLimit ?: DEFAULT_CALL_LIMIT, small = true, onDone = { v -> onRules { it.copy(callLimit = v.coerceAtLeast(MIN_LIMIT)) } })
    }
}

@Composable
private fun DevicesPanel(rules: AudioRules, paired: List<PairedAudio>, headphones: List<HubHeadphones>, onRules: ((AudioRules) -> AudioRules) -> Unit) {
    // Devices with rules always show, even when they're not paired here any more.
    val known = paired.associateBy { it.address.uppercase() }
    val withRules = rules.devices.keys.map { a -> known[a] ?: PairedAudio(a, rules.devices.getValue(a).name, PairedAudio.Kind.OTHER, false) }
    val rest = paired.filter { it.address.uppercase() !in rules.devices }
    val all = withRules + rest
    var showAll by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = if (showAll) all else all.take(SHOWN_DEVICES)

    if (all.isEmpty()) {
        Text(
            "No Bluetooth speakers, headphones or car stereos are paired with ${HandoffTexts.meInSentence} yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
        return
    }
    shown.forEachIndexed { i, d ->
        if (i > 0) Divider()
        val key = d.address.uppercase()
        DeviceRow(
            device = d,
            rules = rules.forDevice(key),
            headphones = headphones.filter { it.address?.uppercase() != key },
            expanded = open == key,
            onToggle = { open = if (open == key) null else key },
            onChange = { change -> onRules { r -> r.withDevice(key, change(r.forDevice(key) ?: DeviceRules(d.name))) } },
        )
    }
    if (all.size > SHOWN_DEVICES) {
        Divider()
        TextButton(onClick = { showAll = !showAll }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(if (showAll) "Show fewer" else "Show ${all.size - SHOWN_DEVICES} more paired devices", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun DeviceRow(
    device: PairedAudio,
    rules: DeviceRules?,
    headphones: List<HubHeadphones>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onChange: ((DeviceRules) -> DeviceRules) -> Unit,
) {
    val r = rules ?: DeviceRules(device.name)
    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { stateDescription = if (expanded) "Open" else "Closed" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tokens.tile), contentAlignment = Alignment.Center) {
            Icon(kindIcon(device.kind), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(device.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Text(summary(r, headphones), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Filled.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.rotate(turn))
    }
    AnimatedVisibility(expanded) {
        Column(Modifier.padding(bottom = 12.dp)) {
            Label("When it connects")
            SwitchRow("Set media volume", r.connectVolume?.let { "To $it% · ${Volume.dbLabel(it)}" } ?: "Off", checked = r.connectVolume != null) { on ->
                onChange { it.copy(connectVolume = if (on) DEFAULT_CONNECT else null) }
            }
            AnimatedVisibility(r.connectVolume != null) {
                PercentSlider("Volume", r.connectVolume ?: DEFAULT_CONNECT, small = true, onDone = { v -> onChange { it.copy(connectVolume = v) } })
            }
            SwitchRow("Start playing", "Plays what you last listened to", checked = r.startPlaying) { on -> onChange { it.copy(startPlaying = on) } }
            Label("While it's connected")
            SwitchRow("Limit how loud media gets", r.limit?.let { "Never louder than $it%" } ?: "Off", checked = r.limit != null) { on ->
                onChange { it.copy(limit = if (on) DEFAULT_LIMIT else null) }
            }
            AnimatedVisibility(r.limit != null) {
                PercentSlider("Loudest", r.limit ?: DEFAULT_LIMIT, small = true, onDone = { v -> onChange { it.copy(limit = v.coerceAtLeast(MIN_LIMIT)) } })
            }
            Label("When it disconnects")
            val choices = buildList {
                add("pause" to "Pause")
                headphones.forEach { add("move:${it.id}" to "Move ${it.name} here") }
                add("nothing" to "Nothing")
            }
            val selected = when (r.onDisconnect) {
                DisconnectAction.PAUSE -> "pause"
                DisconnectAction.MOVE_TO -> "move:${r.moveTo}"
                DisconnectAction.NOTHING -> "nothing"
            }
            Box(Modifier.padding(horizontal = 16.dp)) {
                Chips(choices, selected) { v ->
                    onChange {
                        when {
                            v == "pause" -> it.copy(onDisconnect = DisconnectAction.PAUSE, moveTo = null)
                            v.startsWith("move:") -> it.copy(onDisconnect = DisconnectAction.MOVE_TO, moveTo = v.removePrefix("move:"))
                            else -> it.copy(onDisconnect = DisconnectAction.NOTHING, moveTo = null)
                        }
                    }
                }
            }
        }
    }
}

private fun summary(r: DeviceRules, headphones: List<HubHeadphones>): String {
    val parts = buildList {
        r.connectVolume?.let { add("Volume $it%") }
        if (r.startPlaying) add("starts playing")
        r.limit?.let { add("never louder than $it%") }
        when (r.onDisconnect) {
            DisconnectAction.PAUSE -> add("pauses when it disconnects")
            DisconnectAction.MOVE_TO -> add("then ${headphones.firstOrNull { it.id == r.moveTo }?.name ?: "your headphones"} move here")
            DisconnectAction.NOTHING -> Unit
        }
    }
    return if (parts.isEmpty()) "Nothing set" else parts.joinToString(" · ").replaceFirstChar { it.uppercase() }
}

private fun kindIcon(kind: PairedAudio.Kind): ImageVector = when (kind) {
    PairedAudio.Kind.CAR -> Icons.Filled.DirectionsCar
    PairedAudio.Kind.HEADPHONES -> Icons.Filled.Headphones
    PairedAudio.Kind.SPEAKER -> Icons.Filled.Speaker
    PairedAudio.Kind.OTHER -> Icons.Filled.SpeakerGroup
}

/**
 * A 0-100 % slider with the value and roughly how many dB that is. [live] reports every move
 * (the real volume follows the finger); otherwise only the final value is saved. [limit] draws
 * the ceiling as a mark and stops the thumb there. [relative] labels a share of the volume before.
 */
@Composable
internal fun PercentSlider(
    label: String,
    value: Int,
    onDone: (Int) -> Unit,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    live: Boolean = false,
    relative: Boolean = false,
    limit: Int? = null,
) {
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableFloatStateOf(value.toFloat()) }
    val shown = if (dragging) local.roundToInt() else value
    val db = if (relative) Volume.approxDb(shown)?.let { if (it == 0) "no change" else "about −${-it} dB quieter" } ?: "silent" else Volume.dbLabel(shown)
    Column(modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, style = if (small) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge, color = if (small) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Text("$shown%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Text(db, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = if (dragging) local else value.toFloat(),
            onValueChange = { v ->
                dragging = true
                local = limit?.let { v.coerceAtMost(it.toFloat()) } ?: v
                if (live) onDone(local.roundToInt())
            },
            onValueChangeFinished = {
                dragging = false
                onDone(local.roundToInt())
            },
            valueRange = 0f..100f,
            modifier = Modifier.semantics { contentDescription = label },
            colors = SliderDefaults.colors(inactiveTrackColor = tokens.tile),
        )
        limit?.let {
            Text("Limit $it%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = tokens.warning)
        }
    }
}

@Composable
internal fun SwitchRow(title: String, line: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onChange(!checked) }
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> Chips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, text) ->
            val on = value == selected
            FilterChip(
                selected = on,
                onClick = { onSelect(value) },
                label = { Text(text) },
                leadingIcon = if (on) {
                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                } else null,
                modifier = Modifier.heightIn(min = 40.dp),
            )
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp),
    )
}

@Composable
internal fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

internal const val DEFAULT_LIMIT = 80
private const val DEFAULT_CALL_LIMIT = 70
private const val DEFAULT_CONNECT = 60
internal const val MIN_LIMIT = 10
private const val SHOWN_DEVICES = 4
