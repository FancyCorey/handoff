package dev.handoff.app

import dev.handoff.app.update.UpdateService
import dev.handoff.core.text.HandoffTexts
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.handoff.app.feature.device.DeviceDetailScreen
import dev.handoff.app.feature.device.MapDeviceScreen
import dev.handoff.app.feature.diagnostics.BluetoothTestScreen
import dev.handoff.app.feature.diagnostics.DiagnosticsScreen
import dev.handoff.app.feature.home.HomeScreen
import dev.handoff.app.feature.peers.AddPeerScreen
import dev.handoff.app.feature.peers.PeersScreen
import dev.handoff.app.feature.peers.ScanPeerScreen
import dev.handoff.app.feature.settings.SettingsScreen
import dev.handoff.app.feature.setup.SetupScreen
import dev.handoff.app.feature.transfer.TransferScreen
import dev.handoff.app.persistence.SettingsRepository
import dev.handoff.app.runtime.HandoffRuntime
import dev.handoff.app.service.HandoffService
import dev.handoff.app.ui.HandoffTheme
import dev.handoff.bluetooth.AndroidBluetoothAudioController
import dev.handoff.core.mesh.pairing.PairingManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import org.koin.core.qualifier.named

class MainActivity : ComponentActivity() {
    private val runtime: HandoffRuntime by inject()
    private val settings: SettingsRepository by inject()
    private val bluetooth: AndroidBluetoothAudioController by inject()
    private val pairing: PairingManager by inject()
    private val updates: UpdateService by inject()
    private val appScope: CoroutineScope by inject(named(HandoffService.APP_SCOPE))

    /** Headphones a notification or the quick sheet asked to open, until the screen opens them. */
    private val openRequest = MutableStateFlow<String?>(null)

    /** The quick sheet's "All rules": Home, scrolled to the audio hub. */
    private val soundRequest = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            updates.onAppStart()
            openRequest.value = intent?.getStringExtra(EXTRA_OPEN_DEVICE)
            soundRequest.value = intent?.getBooleanExtra(EXTRA_OPEN_SOUND, false) == true
        }
        lifecycleScope.launch {
            val initial = settings.current()
            setContent {
                val s by settings.settings.collectAsStateWithLifecycle(initial)
                HandoffTheme(phoneColours = s.phoneColours) { App(startAtSetup = !initial.onboardingComplete) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_OPEN_DEVICE)?.let { openRequest.value = it }
        if (intent.getBooleanExtra(EXTRA_OPEN_SOUND, false)) soundRequest.value = true
    }

    override fun onStart() {
        super.onStart()
        bluetooth.refresh()
        lifecycleScope.launch {
            runtime.acquire(UI_HOLDER)
            runtime.setUiVisible(true)
            val s = settings.current()
            if (s.onboardingComplete && s.backgroundEnabled) HandoffService.start(applicationContext)
        }
    }

    override fun onStop() {
        runtime.setUiVisible(false)
        // Not lifecycleScope: it may be cancelled before the release runs, leaking the hold.
        appScope.launch { withContext(NonCancellable) { runtime.release(UI_HOLDER) } }
        super.onStop()
    }

    @Composable
    private fun App(startAtSetup: Boolean) {
        val nav = rememberNavController()
        val pending by pairing.pendingApproval.collectAsStateWithLifecycle()
        val open by openRequest.collectAsStateWithLifecycle()
        val sound by soundRequest.collectAsStateWithLifecycle()
        LaunchedEffect(sound) {
            if (sound && !startAtSetup) nav.popBackStack(Routes.HOME, inclusive = false)
        }
        LaunchedEffect(open) {
            val id = open ?: return@LaunchedEffect
            if (!startAtSetup) nav.navigate(Routes.device(id)) { launchSingleTop = true }
            openRequest.value = null
        }

        NavHost(nav, startDestination = if (startAtSetup) Routes.SETUP else Routes.HOME) {
            composable(Routes.SETUP) {
                SetupScreen(onDone = {
                    nav.navigate(Routes.HOME) { popUpTo(Routes.SETUP) { inclusive = true } }
                })
            }
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenDevice = { nav.navigate(Routes.device(it)) },
                    onOpenTransfer = { nav.navigate(Routes.transferProgress(it)) },
                    onMapDevice = { nav.navigate(Routes.MAP) },
                    onPeers = { nav.navigate(Routes.PEERS) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    showSound = sound,
                    onSoundShown = { soundRequest.value = false },
                )
            }
            composable(
                Routes.DEVICE,
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                DeviceDetailScreen(
                    logicalId = entry.arguments?.getString("id").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onMap = { nav.navigate(Routes.MAP) },
                )
            }
            composable(Routes.MAP) { MapDeviceScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.PEERS) {
                PeersScreen(
                    onBack = { nav.popBackStack() },
                    onAdd = { nav.navigate(Routes.ADD_PEER) },
                    onScan = { nav.navigate(Routes.SCAN_PEER) },
                )
            }
            composable(Routes.ADD_PEER) { AddPeerScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.SCAN_PEER) { ScanPeerScreen(onBack = { nav.popBackStack() }) }
            composable(
                Routes.TRANSFER,
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType },
                    navArgument("view") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { entry ->
                TransferScreen(
                    logicalId = entry.arguments?.getString("id").orEmpty(),
                    viewOnly = entry.arguments?.getBoolean("view") ?: false,
                    onDone = { nav.popBackStack() },
                    onDiagnostics = { nav.navigate(Routes.DIAGNOSTICS) },
                    onPeers = { nav.navigate(Routes.PEERS) },
                    onAdd = { nav.navigate(Routes.device(entry.arguments?.getString("id").orEmpty())) },
                )
            }
            composable(Routes.SETTINGS) { SettingsScreen(onBack = { nav.popBackStack() }, onDiagnostics = { nav.navigate(Routes.DIAGNOSTICS) }) }
            composable(Routes.DIAGNOSTICS) {
                DiagnosticsScreen(
                    onBack = { nav.popBackStack() },
                    onBluetoothTest = { nav.navigate(Routes.BT_TEST) },
                    // Try again follows the move on its progress screen, in place of this one.
                    onMoveStarted = { id -> nav.navigate(Routes.transfer(id)) { popUpTo(Routes.HOME) } },
                    onPeers = { nav.navigate(Routes.PEERS) },
                    onOpenDevice = { nav.navigate(Routes.device(it)) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                )
            }
            composable(Routes.BT_TEST) { BluetoothTestScreen(onBack = { nav.popBackStack() }) }
        }

        pending?.let { request ->
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Link ${request.displayName}?") },
                text = {
                    Column {
                        Text(HandoffTexts.linkCheck(request.displayName))
                        Text(
                            request.sas.chunked(3).joinToString(" "),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Text(HandoffTexts.LINK_WARNING, style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { TextButton(onClick = { pairing.respond(true) }) { Text("Link") } },
                dismissButton = { TextButton(onClick = { pairing.respond(false) }) { Text("Decline") } },
            )
        }
    }

    companion object {
        private const val UI_HOLDER = "ui"
        private const val EXTRA_OPEN_DEVICE = "openDevice"
        private const val EXTRA_OPEN_SOUND = "openSound"

        /** Opens Handoff on these headphones' details. */
        fun openDevice(context: Context, logicalId: String): Intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN_DEVICE, logicalId)

        /** Opens Handoff on Home, scrolled to the audio hub. */
        fun openSound(context: Context): Intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN_SOUND, true)
    }
}

object Routes {
    const val SETUP = "setup"
    const val HOME = "home"
    const val DEVICE = "device/{id}"
    const val MAP = "map"
    const val PEERS = "peers"
    const val ADD_PEER = "peers/add"
    const val SCAN_PEER = "peers/scan"
    const val TRANSFER = "transfer/{id}?view={view}"
    const val SETTINGS = "settings"
    const val DIAGNOSTICS = "diagnostics"
    const val BT_TEST = "diagnostics/bluetooth"

    fun device(id: String) = "device/$id"
    fun transfer(id: String) = "transfer/$id"

    /** The latest move for a headset, running or finished, without starting one. */
    fun transferProgress(id: String) = "transfer/$id?view=true"
}
