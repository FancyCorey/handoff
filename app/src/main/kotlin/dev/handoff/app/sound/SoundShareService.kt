package dev.handoff.app.sound

import android.app.Activity
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.IBinder
import dev.handoff.app.service.Notifications
import dev.handoff.core.model.PeerId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/** Holds the capture while this phone's sound plays elsewhere; its notification has Stop. */
class SoundShareService : Service() {
    private val play: PlayElsewhere by inject()
    private val notifications: Notifications by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                play.stop()
                stopSelf()
            }
            ACTION_START -> {
                val peer = intent.getStringExtra(EXTRA_PEER)?.let(::PeerId)
                val data = androidx.core.content.IntentCompat.getParcelableExtra(intent, EXTRA_DATA, Intent::class.java)
                val code = intent.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED)
                if (peer == null || data == null || code != Activity.RESULT_OK) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                // Foreground first: Android 14+ hands out the capture only to a running media-projection service.
                startForeground(
                    Notifications.ID_PLAY,
                    notifications.playingElsewhere(play.nameOf(peer), starting = true),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
                )
                val projection = getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data)
                if (projection == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                play.start(projection, peer) { scope.launch { stopSelf() } }
                scope.launch {
                    play.state.collectLatest { s ->
                        when (s) {
                            is PlayElsewhere.State.Playing -> notifications.updatePlaying(s.name)
                            is PlayElsewhere.State.Failed -> notifications.showPlayFailed(s.name, s.reason)
                            else -> Unit
                        }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        play.stop()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_START = "dev.handoff.app.sound.START"
        const val ACTION_STOP = "dev.handoff.app.sound.STOP"
        private const val EXTRA_PEER = "peer"
        private const val EXTRA_DATA = "data"
        private const val EXTRA_CODE = "code"

        fun start(context: Context, peerId: String, code: Int, data: Intent) {
            context.startForegroundService(
                Intent(context, SoundShareService::class.java).setAction(ACTION_START)
                    .putExtra(EXTRA_PEER, peerId).putExtra(EXTRA_CODE, code).putExtra(EXTRA_DATA, data),
            )
        }

        fun stopIntent(context: Context): Intent = Intent(context, SoundShareService::class.java).setAction(ACTION_STOP)
    }
}
