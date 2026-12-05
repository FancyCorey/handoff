package dev.handoff.app.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.handoff.app.QuickSoundActivity
import dev.handoff.app.R
import dev.handoff.app.audio.AudioHub
import dev.handoff.app.persistence.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Quick Settings tile "Sound": shows the volume limit (or that a call is on) and opens the quick
 * sound sheet over the shade. On while a volume limit is set.
 */
class SoundTileService : TileService() {
    private val settings: SettingsRepository by inject()
    private val hub: AudioHub by inject()
    private var scope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        val listening = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = listening
        listening.launch {
            combine(settings.settings, hub.call) { s, call -> s.audioRules.mediaLimit to call.inCall }.collect { (limit, inCall) ->
                val tile = qsTile ?: return@collect
                tile.label = getString(R.string.tile_sound)
                tile.subtitle = when {
                    inCall -> getString(R.string.tile_sound_call)
                    limit != null -> getString(R.string.tile_sound_limit, limit)
                    else -> getString(R.string.tile_sound_no_limit)
                }
                tile.state = if (limit != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                tile.updateTile()
            }
        }
    }

    override fun onStopListening() {
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intent = QuickSoundActivity.intent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
