package io.github.realmrlogan.treehouse

import android.app.Activity
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.view.WindowInsets
import io.github.realmrlogan.treehouse.device.Battery
import io.github.realmrlogan.treehouse.ui.BatteryCard
import io.github.realmrlogan.treehouse.ui.IdleTimer

private const val SECONDS = 10

/** Says with a chime that it is time to charge. The app below stays visible, and is back in front after a moment. */
class BatteryActivity : Activity() {
    private val timer = IdleTimer(SECONDS * 1000L, ::finish)
    private var chime: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(BatteryCard(this, Battery.now(this)?.level ?: 0, treehouse.settings.look.accent.color, ::finish))
        // Games hide these too.
        window.insetsController?.hide(WindowInsets.Type.systemBars())
        // As loud as the game or video, so the admin's limit counts here too.
        val sound = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        chime = MediaPlayer.create(this, R.raw.low_battery, sound, AudioManager.AUDIO_SESSION_ID_GENERATE)?.apply { start() }
        timer.start()
    }

    override fun onStop() {
        super.onStop()
        // After the Home button, it should not come back later.
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        timer.stop()
        chime?.release()
    }
}
