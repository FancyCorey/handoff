package dev.handoff.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dev.handoff.app.MainActivity
import dev.handoff.app.QuickSoundActivity
import dev.handoff.app.R
import dev.handoff.core.model.LogicalDeviceId
import dev.handoff.core.overview.DeviceOverview

/**
 * Every Handoff notification. All of them carry the brand teal and act from the shade: the
 * buttons do the thing without opening the app. docs/DESIGN.md, "Quick controls".
 */
class Notifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val teal = context.getColor(R.color.brand_teal)

    fun createChannels() {
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_SERVICE, context.getString(R.string.channel_service), NotificationManager.IMPORTANCE_MIN)
                    .apply { description = context.getString(R.string.channel_service_desc) },
                NotificationChannel(CHANNEL_PROMPTS, context.getString(R.string.channel_prompts), NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = context.getString(R.string.channel_prompts_desc) },
                // Default, so it sits with the call at the top of the shade, but silent: it never talks over the call.
                NotificationChannel(CHANNEL_CALLS, context.getString(R.string.channel_calls), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply {
                        description = context.getString(R.string.channel_calls_desc)
                        setSound(null, null)
                        enableVibration(false)
                    },
                NotificationChannel(CHANNEL_MOVES, context.getString(R.string.channel_moves), NotificationManager.IMPORTANCE_LOW)
                    .apply { description = context.getString(R.string.channel_moves_desc) },
                NotificationChannel(CHANNEL_PLAY, context.getString(R.string.channel_play), NotificationManager.IMPORTANCE_LOW)
                    .apply { description = context.getString(R.string.channel_play_desc) },
            ),
        )
    }

    // Each channel is its own group: otherwise Android folds them all under "Staying reachable",
    // collapsed, and the call buttons are hidden.
    private fun builder(channel: String) = Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_tile)
        .setColor(teal)
        .setGroup(channel)

    private fun action(title: Int, intent: PendingIntent, vararg args: Any) =
        Notification.Action.Builder(null, context.getString(title, *args), intent).build()

    /**
     * Staying reachable. With [move] (headphones that are on another device, see [dev.handoff.core.overview.QuickMove]),
     * it says where they are and **Move here** comes first: one tap from the shade.
     */
    fun serviceNotification(move: DeviceOverview? = null): Notification {
        val b = builder(CHANNEL_SERVICE)
            .setContentIntent(openApp())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        val holder = move?.holders?.firstOrNull()
        if (move != null && holder != null) {
            b.setContentTitle(context.getString(R.string.notif_service_elsewhere_title, move.device.displayName, holder))
                .setContentText(context.getString(R.string.notif_service_elsewhere_text, dev.handoff.app.ui.ThisDevice.noun(context)))
                .addAction(action(R.string.notif_action_move_here, NotificationActionReceiver.moveHereIntent(context, move.device.logicalId)))
        } else {
            b.setContentTitle(context.getString(R.string.notif_service_title))
                .setContentText(context.getString(R.string.notif_service_text))
        }
        return b.addAction(action(R.string.notif_action_sound, openSound()))
            .addAction(action(R.string.notif_action_stop, NotificationActionReceiver.stopIntent(context)))
            .build()
    }

    fun updateService(move: DeviceOverview?) {
        runCatching { manager.notify(ID_SERVICE, serviceNotification(move)) }
    }

    fun showAsk(logicalId: LogicalDeviceId, deviceName: String, ownerName: String) {
        val notification = builder(CHANNEL_PROMPTS)
            .setContentTitle(context.getString(R.string.notif_ask_title, deviceName))
            .setContentText(context.getString(R.string.notif_ask_text, ownerName))
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .setTimeoutAfter(ASK_TIMEOUT_MS)
            .addAction(action(R.string.notif_action_move_here, NotificationActionReceiver.moveHereIntent(context, logicalId)))
            .build()
        runCatching { manager.notify(ID_ASK, notification) }
    }

    fun cancelAsk() = manager.cancel(ID_ASK)

    /**
     * Something started playing here while the hub holds the headphones: play through the hub
     * (first; Android asks for the capture) or move them here.
     */
    fun showAskHub(logicalId: LogicalDeviceId, deviceName: String, hubName: String, hubPeer: String) {
        val noun = dev.handoff.app.ui.ThisDevice.noun(context)
        val through = PendingIntent.getActivity(
            context,
            ("through" + hubPeer).hashCode(),
            dev.handoff.app.sound.PlayElsewhereActivity.intent(context, hubPeer),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = builder(CHANNEL_PROMPTS)
            .setContentTitle(context.getString(R.string.notif_ask_hub_title, deviceName, hubName))
            .setContentText(context.getString(R.string.notif_ask_hub_text, noun))
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .setTimeoutAfter(ASK_TIMEOUT_MS)
            .addAction(action(R.string.notif_action_play_through, through))
            .addAction(action(R.string.notif_action_move_here, NotificationActionReceiver.moveHereIntent(context, logicalId)))
            .build()
        runCatching { manager.notify(ID_ASK, notification) }
    }

    /** On the hub: other devices' sound playing here, mixed into [output]. Gone when none play. */
    fun showHubPlaying(names: List<String>, output: String?) {
        if (names.isEmpty() || output == null) {
            manager.cancel(ID_HUB)
            return
        }
        val title = if (names.size == 1) {
            context.getString(R.string.notif_hub_title, names.first(), output)
        } else {
            context.getString(R.string.notif_hub_title_many, names.size, output)
        }
        val n = builder(CHANNEL_PLAY)
            .setSmallIcon(R.drawable.ic_sound_tile)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.notif_hub_text, dev.handoff.app.ui.ThisDevice.noun(context)))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openSound())
            .addAction(action(R.string.notif_action_balance, openSound()))
            .addAction(action(R.string.notif_action_stop_playing, NotificationActionReceiver.callIntent(context, NotificationActionReceiver.ACTION_STOP_INCOMING)))
            .build()
        runCatching { manager.notify(ID_HUB, n) }
    }

    /** On the hub: [borrower] has the headphones for a call in an app; they come back after. */
    fun showLentForCall(logicalId: LogicalDeviceId, name: String, borrower: String) {
        val n = builder(CHANNEL_MOVES)
            .setContentTitle(context.getString(R.string.notif_lent_title, name, borrower))
            .setContentText(context.getString(R.string.notif_lent_text, dev.handoff.app.ui.ThisDevice.noun(context)))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp())
            .addAction(action(R.string.notif_action_bring_back, NotificationActionReceiver.moveIntent(context, NotificationActionReceiver.ACTION_BRING_BACK, logicalId)))
            .build()
        runCatching { manager.notify(logicalId.value, ID_LOAN, n) }
    }

    fun cancelLent(logicalId: LogicalDeviceId) = manager.cancel(logicalId.value, ID_LOAN)

    /** Here: the hub's headphones came for a call in an app and go back when it ends. */
    fun showBorrowedForCall(logicalId: LogicalDeviceId, name: String, hubName: String) {
        val n = builder(CHANNEL_MOVES)
            .setContentTitle(context.getString(R.string.notif_borrowed_title, name))
            .setContentText(context.getString(R.string.notif_borrowed_text, hubName))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp())
            .addAction(action(R.string.notif_action_keep_here, NotificationActionReceiver.moveIntent(context, NotificationActionReceiver.ACTION_KEEP_LOAN, logicalId)))
            .build()
        runCatching { manager.notify(logicalId.value, ID_LOAN, n) }
    }

    fun cancelBorrowed(logicalId: LogicalDeviceId) = manager.cancel(logicalId.value, ID_LOAN)

    /**
     * The music during a call. [before] is the level before Handoff turned it down (null when it
     * didn't); [paused] when Handoff paused it; [playing] when music is playing now. Each button
     * changes the music at once.
     */
    fun showCallMusic(media: Int, before: Int?, paused: Boolean, playing: Boolean) {
        val b = builder(CHANNEL_CALLS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openSound())
        val quieter = NotificationActionReceiver.callIntent(context, NotificationActionReceiver.ACTION_QUIETER)
        val pause = NotificationActionReceiver.callIntent(context, NotificationActionReceiver.ACTION_PAUSE)
        val restore = NotificationActionReceiver.callIntent(context, NotificationActionReceiver.ACTION_RESTORE)
        when {
            paused -> b.setContentTitle(context.getString(R.string.notif_call_paused_title))
                .setContentText(context.getString(R.string.notif_call_paused_text))
                .addAction(action(R.string.notif_action_back_to_normal, restore))
            before != null -> {
                b.setContentTitle(context.getString(if (media == 0) R.string.notif_call_muted_title else R.string.notif_call_down_title))
                    .setContentText(context.getString(R.string.notif_call_down_text, media, before))
                if (media > 0) b.addAction(action(R.string.notif_action_quieter, quieter))
                if (playing) b.addAction(action(R.string.notif_action_pause_music, pause))
                b.addAction(action(R.string.notif_action_back_to, restore, before))
            }
            else -> b.setContentTitle(context.getString(R.string.notif_call_playing_title))
                .setContentText(context.getString(R.string.notif_call_playing_text, media))
                .addAction(action(R.string.notif_action_quieter, quieter))
                .addAction(action(R.string.notif_action_pause_music, pause))
        }
        runCatching { manager.notify(ID_CALL, b.build()) }
    }

    fun cancelCallMusic() = manager.cancel(ID_CALL)

    /** A move started from outside the app (the tile or a notification) is under way. */
    fun showMoving(logicalId: LogicalDeviceId, name: String) {
        val n = builder(CHANNEL_MOVES)
            .setContentTitle(context.getString(R.string.notif_moving_title, name))
            .setContentText(context.getString(R.string.notif_moving_text))
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp())
            .addAction(action(R.string.notif_action_cancel, NotificationActionReceiver.moveIntent(context, NotificationActionReceiver.ACTION_CANCEL_MOVE, logicalId)))
            .build()
        runCatching { manager.notify(logicalId.value, ID_MOVE, n) }
    }

    /** A move started from outside the app failed: the reason, and Try again. */
    fun showMoveFailed(logicalId: LogicalDeviceId, name: String, reason: String?) {
        val n = builder(CHANNEL_MOVES)
            .setContentTitle(context.getString(R.string.notif_failed_title, name))
            .setContentText(reason)
            .setAutoCancel(true)
            .setTimeoutAfter(FAILED_TIMEOUT_MS)
            .setContentIntent(openDevice(logicalId))
            .addAction(action(R.string.notif_action_try_again, NotificationActionReceiver.moveIntent(context, NotificationActionReceiver.ACTION_TRY_AGAIN, logicalId)))
            .build()
        runCatching { manager.notify(logicalId.value, ID_MOVE, n) }
    }

    fun cancelMove(logicalId: LogicalDeviceId) = manager.cancel(logicalId.value, ID_MOVE)

    /** This phone's sound is playing on [name]: Stop ends it and the phone's volume comes back. */
    fun playingElsewhere(name: String, starting: Boolean = false): Notification =
        builder(CHANNEL_PLAY)
            .setSmallIcon(R.drawable.ic_sound_tile)
            .setContentTitle(context.getString(if (starting) R.string.notif_play_starting else R.string.notif_play_title, name))
            .setContentText(context.getString(R.string.notif_play_text, dev.handoff.app.ui.ThisDevice.noun(context)))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openSound())
            .addAction(action(R.string.notif_action_stop_playing, stopPlaying()))
            .build()

    fun updatePlaying(name: String) {
        runCatching { manager.notify(ID_PLAY, playingElsewhere(name)) }
    }

    /** It didn't start, and why. Shown after the service (and its notification) ended. */
    fun showPlayFailed(name: String, reason: String) {
        val n = builder(CHANNEL_PLAY)
            .setSmallIcon(R.drawable.ic_sound_tile)
            .setContentTitle(context.getString(R.string.notif_play_failed, name))
            .setContentText(reason)
            .setAutoCancel(true)
            .setTimeoutAfter(FAILED_TIMEOUT_MS)
            .setContentIntent(openSound())
            .build()
        runCatching { manager.notify(ID_PLAY_FAILED, n) }
    }

    private fun stopPlaying(): PendingIntent = PendingIntent.getService(
        context,
        2,
        dev.handoff.app.sound.SoundShareService.stopIntent(context),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openDevice(logicalId: LogicalDeviceId): PendingIntent = PendingIntent.getActivity(
        context,
        logicalId.value.hashCode(),
        MainActivity.openDevice(context, logicalId.value),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun openSound(): PendingIntent = PendingIntent.getActivity(
        context,
        1,
        QuickSoundActivity.intent(context),
        PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val CHANNEL_SERVICE = "handoff_service"
        const val CHANNEL_PROMPTS = "handoff_prompts"
        const val CHANNEL_CALLS = "handoff_call_music"
        const val CHANNEL_MOVES = "handoff_moves"
        const val CHANNEL_PLAY = "handoff_play_elsewhere"
        const val ID_SERVICE = 1
        const val ID_ASK = 2
        const val ID_CALL = 3
        const val ID_MOVE = 4
        const val ID_PLAY = 5
        const val ID_PLAY_FAILED = 6
        const val ID_HUB = 7
        const val ID_LOAN = 8
        private const val ASK_TIMEOUT_MS = 60_000L
        private const val FAILED_TIMEOUT_MS = 5 * 60_000L
    }
}
