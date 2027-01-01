package io.github.realmrlogan.treehouse.device

import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Resources
import android.database.ContentObserver
import android.hardware.Sensor
import android.hardware.SensorManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings.System
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The loudness and the brightness of the device. All values are in percent. */
class SoundAndScreen(private val context: Context, private val admin: ComponentName) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val policy = context.getSystemService(DevicePolicyManager::class.java)
    private var watcher: ContentObserver? = null

    /**
     * The eye sees dark steps better than bright ones, so Android's value grows with the square of the percentage.
     *
     * With auto brightness on, Android keeps changing it, and learns from a new value what the user likes in this light.
     */
    var brightness: Int
        get() = (100 * sqrt(System.getInt(context.contentResolver, System.SCREEN_BRIGHTNESS, 128) / BRIGHTEST)).roundToInt()
        set(value) {
            val level = ((value / 100.0).pow(2) * BRIGHTEST).roundToInt().coerceAtLeast(1)
            policy.setSystemSetting(admin, System.SCREEN_BRIGHTNESS, "$level")
        }

    /** False without a light sensor, or if this device's Android does not use it. */
    val hasAutoBrightness by lazy {
        androidUsesLight() && context.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_LIGHT) != null
    }

    @SuppressLint("DiscouragedApi") // Android's own settings ask for the same value, and apps have no other way to it.
    private fun androidUsesLight(): Boolean {
        val system = Resources.getSystem()
        val id = system.getIdentifier("config_automatic_brightness_available", "bool", "android")
        return id != 0 && system.getBoolean(id)
    }

    var isAutoBrightness: Boolean
        get() = System.getInt(context.contentResolver, System.SCREEN_BRIGHTNESS_MODE, MANUAL) != MANUAL
        set(value) = policy.setSystemSetting(
            admin,
            System.SCREEN_BRIGHTNESS_MODE,
            "${if (value) System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else MANUAL}",
        )

    /** Runs [changed] on the main thread whenever the brightness or its mode changes, until the result is closed. */
    fun watchBrightness(changed: () -> Unit): AutoCloseable {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = changed()
        }
        listOf(System.SCREEN_BRIGHTNESS, System.SCREEN_BRIGHTNESS_MODE).forEach {
            context.contentResolver.registerContentObserver(System.getUriFor(it), false, observer)
        }
        return AutoCloseable { context.contentResolver.unregisterContentObserver(observer) }
    }

    /** Turns the volume down now and whenever it goes above [percent], until the next call. At 100, nothing is watched. */
    fun limitVolume(percent: Int) {
        watcher?.let(context.contentResolver::unregisterContentObserver)
        watcher = null
        if (percent >= 100) return
        turnDownTo(percent)
        // Android stores every volume here, shortly after it changed.
        watcher = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = turnDownTo(percent)
        }.also { context.contentResolver.registerContentObserver(System.CONTENT_URI, true, it) }
    }

    private fun turnDownTo(percent: Int) = STREAMS.forEach { stream ->
        val loudest = audio.getStreamMaxVolume(stream) * percent / 100
        if (audio.getStreamVolume(stream) > loudest) audio.setStreamVolume(stream, loudest, 0)
    }

    private companion object {
        const val BRIGHTEST = 255.0
        const val MANUAL = System.SCREEN_BRIGHTNESS_MODE_MANUAL

        /** Alarms stay as loud as they are. */
        val STREAMS = listOf(AudioManager.STREAM_MUSIC)
    }
}
