package dev.handoff.app.sound

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/**
 * No screen of its own: asks Android for what playing elsewhere needs (the microphone permission
 * once, which covers recording what apps play, then the capture itself, every time), then starts
 * [SoundShareService]. Works from Home, the quick sound sheet or anywhere else.
 */
class PlayElsewhereActivity : ComponentActivity() {
    private lateinit var peerId: String

    private val capture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            SoundShareService.start(this, peerId, result.resultCode, result.data!!)
        }
        finish()
    }

    private val microphone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) askCapture() else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        peerId = intent.getStringExtra(EXTRA_PEER) ?: return finish()
        if (savedInstanceState != null) return // a request is already showing
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) askCapture()
        else microphone.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun askCapture() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        // Sound only: from Android 14 skip the "A single app" picker, which asks for an app to show.
        val request = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            manager.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            manager.createScreenCaptureIntent()
        }
        capture.launch(request)
    }

    companion object {
        private const val EXTRA_PEER = "peer"

        fun intent(context: Context, peerId: String): Intent =
            Intent(context, PlayElsewhereActivity::class.java).putExtra(EXTRA_PEER, peerId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun start(context: Context, peerId: String) {
            context.startActivity(intent(context, peerId))
        }
    }
}
