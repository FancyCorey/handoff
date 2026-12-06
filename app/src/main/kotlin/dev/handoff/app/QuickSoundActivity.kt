package dev.handoff.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.handoff.app.audio.AudioHub
import dev.handoff.app.audio.CallState
import dev.handoff.app.feature.home.Chips
import dev.handoff.app.feature.home.DEFAULT_LIMIT
import dev.handoff.app.feature.home.Divider
import dev.handoff.app.feature.home.PercentSlider
import dev.handoff.app.feature.home.SwitchRow
import dev.handoff.app.persistence.SettingsRepository
import dev.handoff.app.runtime.HandoffRuntime
import dev.handoff.app.service.HandoffService
import dev.handoff.app.ui.HandoffTheme
import dev.handoff.app.ui.ThisDevice
import dev.handoff.bluetooth.AndroidBluetoothAudioController
import dev.handoff.bluetooth.CodecPreferenceStatus
import dev.handoff.core.audio.AudioEvent
import dev.handoff.core.audio.AudioRuleEngine
import dev.handoff.core.audio.CallMusic
import dev.handoff.core.model.BluetoothDeviceId
import dev.handoff.core.overview.OverviewRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import org.koin.core.qualifier.named

/**
 * The quick sound sheet, over whatever is on screen: from the Sound tile in Quick Settings and the
 * Sound button on Handoff's notification. The few things people change in a hurry (the volume and
 * its limit, the music on a call, Bluetooth audio for the headphones connected now), each one tap
 * away; everything else stays in the audio hub on Home ("All rules"). docs/DESIGN.md, "Quick controls".
 */
class QuickSoundActivity : ComponentActivity() {
    private val hub: AudioHub by inject()
    private val settings: SettingsRepository by inject()
    private val overview: OverviewRepository by inject()
    private val bluetooth: AndroidBluetoothAudioController by inject()
    private val runtime: HandoffRuntime by inject()
    private val play: dev.handoff.app.sound.PlayElsewhere by inject()
    private val mixer: dev.handoff.app.sound.HubMixer by inject()
    private val appScope: CoroutineScope by inject(named(HandoffService.APP_SCOPE))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val s by settings.settings.collectAsStateWithLifecycle()
            HandoffTheme(phoneColours = s.phoneColours) { Sheet() }
        }
    }

    // The hub only listens while the runtime runs: hold it while the sheet is showing.
    override fun onStart() {
        super.onStart()
        appScope.launch { runtime.acquire(HOLDER) }
    }

    override fun onStop() {
        appScope.launch { withContext(NonCancellable) { runtime.release(HOLDER) } }
        super.onStop()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Sheet() {
        val s by settings.settings.collectAsStateWithLifecycle()
        val media by hub.media.collectAsStateWithLifecycle()
        val call by hub.call.collectAsStateWithLifecycle()
        val devices by overview.devices.collectAsStateWithLifecycle(emptyList())
        val codecStates by bluetooth.codecPreferences.states.collectAsStateWithLifecycle()
        val peers by overview.peers.collectAsStateWithLifecycle(emptyList())
        val playing by play.state.collectAsStateWithLifecycle()
        val sources by mixer.sources.collectAsStateWithLifecycle()
        val rules = s.audioRules
        val here = devices.filter { it.connectedHere && it.device.localDeviceId != null }
        val connected = here.mapNotNullTo(mutableSetOf()) { it.device.localDeviceId?.address?.uppercase() }
        val limit = AudioRuleEngine.mediaLimit(rules, connected)
        fun rulesChange(change: (dev.handoff.core.audio.AudioRules) -> dev.handoff.core.audio.AudioRules) {
            appScope.launch { settings.updateAudioRules(change) }
        }

        ModalBottomSheet(onDismissRequest = ::finish, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Sound on this ${ThisDevice.noun(this@QuickSoundActivity)}",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { startActivity(MainActivity.openSound(this@QuickSoundActivity)); finish() }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("All rules")
                    }
                }
                // The hub holding headphones set up here comes first: playing through it is the usual way.
                val targets = peers.filter { it.online }.mapNotNull { p ->
                    dev.handoff.core.overview.Hub.holdsMine(p, devices)?.let { p to it.device.displayName }
                        ?: (p to null).takeIf { p.platform == dev.handoff.core.handoff.Platforms.WINDOWS }
                }.sortedByDescending { it.second != null }
                PlayRow(playing, targets)
                if (call.inCall) {
                    CallBox(call, media, limit)
                } else {
                    PercentSlider("Media volume", media, live = true, limit = limit, onDone = hub::setMedia, modifier = Modifier.padding(top = 4.dp))
                }
                // On the hub: the other devices playing through it, each compared with this one.
                sources.forEach { src ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PercentSlider(src.name, src.percent, relative = true, onDone = { mixer.setLevel(src.peerId, it) }, modifier = Modifier.weight(1f))
                        TextButton(onClick = { mixer.stop(src.peerId) }, modifier = Modifier.heightIn(min = 48.dp).padding(end = 4.dp)) { Text("Stop") }
                    }
                }
                SwitchRow(
                    "Volume limit",
                    rules.mediaLimit?.let { "Never louder than $it%" } ?: "Off",
                    checked = rules.mediaLimit != null,
                ) { on -> rulesChange { it.copy(mediaLimit = if (on) DEFAULT_LIMIT else null) } }
                Divider()
                SheetLabel("Music on calls")
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Chips(
                        listOf(CallMusic.TURN_DOWN to "Turn down", CallMusic.PAUSE to "Pause", CallMusic.LEAVE to "Leave it"),
                        selected = rules.duringCalls,
                    ) { choice -> rulesChange { it.copy(duringCalls = choice) } }
                }
                if (bluetooth.codecPreferences.supported) {
                    here.forEach { d ->
                        val id = BluetoothDeviceId(d.device.localDeviceId!!.address.uppercase())
                        Spacer(Modifier.height(8.dp))
                        Divider()
                        SheetLabel("${d.device.displayName} · connected")
                        CodecChoice(
                            sbc = id in s.preferSbc,
                            status = codecStates[id],
                            automatic = { appScope.launch { settings.setPreferSbc(id, false) } },
                            chooseSbc = {
                                val codecs = bluetooth.codecPreferences
                                when {
                                    codecs.hasAccess(id) -> appScope.launch { settings.setPreferSbc(id, true) }
                                    // Android asks for approval once per pair: that happens in their details.
                                    else -> {
                                        startActivity(MainActivity.openDevice(this@QuickSoundActivity, d.device.logicalId.value))
                                        finish()
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    /**
     * While this phone plays on a PC: where, and Stop. Otherwise Play there for the first linked PC
     * that is online. Nothing without one.
     */
    @Composable
    private fun PlayRow(playing: dev.handoff.app.sound.PlayElsewhere.State, online: List<Pair<dev.handoff.core.overview.PeerOverview, String?>>) {
        val ctx = this@QuickSoundActivity
        val noun = ThisDevice.noun(ctx)
        val (title, line, active) = when (playing) {
            is dev.handoff.app.sound.PlayElsewhere.State.Playing -> Triple("Playing on ${playing.name}", "This $noun is quiet", true)
            is dev.handoff.app.sound.PlayElsewhere.State.Starting -> Triple("Playing on ${playing.name}", "Starting…", true)
            else -> online.firstOrNull()?.let { (p, holds) ->
                if (holds != null) Triple("Play through ${p.peer.displayName}", "In $holds. This $noun goes quiet", false)
                else Triple("Play on ${p.peer.displayName}", "This $noun goes quiet", false)
            } ?: return
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (active) {
                androidx.compose.material3.Button(onClick = { startService(dev.handoff.app.sound.SoundShareService.stopIntent(ctx)) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop") }
            } else {
                androidx.compose.material3.FilledTonalButton(
                    onClick = { dev.handoff.app.sound.PlayElsewhereActivity.start(ctx, online.first().first.peer.peerId.value); finish() },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Play there") }
            }
        }
        Divider()
    }

    @Composable
    private fun CallBox(call: CallState, media: Int, limit: Int?) {
        val before = call.adjustment.before
        // Outlined, not filled: a filled box would hide the slider's track, which is the tile colour.
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Column(Modifier.padding(vertical = 12.dp)) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        when {
                            call.adjustment.paused -> "On a call · music paused"
                            before != null -> "On a call · music was $before%"
                            else -> "On a call"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (!call.adjustment.paused) {
                    PercentSlider("Music", media, live = true, limit = limit, onDone = hub::setMedia)
                }
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (call.musicPlaying && !call.adjustment.paused) {
                        OutlinedButton(onClick = { hub.onCallChoice(AudioEvent.CallMusicPause) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pause music")
                        }
                    }
                    if (call.adjustment.changed) {
                        OutlinedButton(onClick = { hub.onCallChoice(AudioEvent.CallMusicRestore) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(if (before != null && !call.adjustment.paused) "Back to $before%" else "Back to normal")
                        }
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun CodecChoice(sbc: Boolean, status: CodecPreferenceStatus?, automatic: () -> Unit, chooseSbc: () -> Unit) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            SegmentedButton(selected = !sbc, onClick = automatic, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Automatic") }
            SegmentedButton(selected = sbc, onClick = chooseSbc, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("SBC") }
        }
        val line = if (!sbc) {
            "If the sound cuts out or stutters, try SBC."
        } else {
            when (status) {
                CodecPreferenceStatus.WAITING_FOR_PAUSE -> "Pause the music for a moment to switch to SBC."
                CodecPreferenceStatus.CHECKING -> "Checking which Bluetooth audio they’re using…"
                CodecPreferenceStatus.SBC_CONFIRMED -> "SBC is in use."
                CodecPreferenceStatus.ACCESS_NEEDED -> "Allow access again in their details."
                CodecPreferenceStatus.UNAVAILABLE -> "Android didn’t switch to SBC."
                CodecPreferenceStatus.WAITING_FOR_CONNECTION, null -> "Switches to SBC when they connect."
            }
        }
        Text(
            line,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
    }

    @Composable
    private fun SheetLabel(text: String) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        )
    }

    companion object {
        private const val HOLDER = "quick-sound"

        fun intent(context: Context): Intent = Intent(context, QuickSoundActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
