package io.github.realmrlogan.treehouse

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings.Global

/** What Treehouse remembers. Every write reaches the disk before it returns, so pulling the power loses nothing. */
class Settings(context: Context) : PinGate.Store {
    private val prefs = context.getSharedPreferences("treehouse", Context.MODE_PRIVATE)
    private val clock = DeviceClock(context)

    override var hash: String?
        get() = prefs.getString("pin", null)
        set(value) = save { putString("pin", value) }

    override var wrongTries: Int
        get() = prefs.getInt("wrong_tries", 0)
        set(value) = save { putInt("wrong_tries", value) }

    override var lastWrongTry: Long
        get() = prefs.getLong("last_wrong_try", 0)
        set(value) = save { putLong("last_wrong_try", value) }

    override var lastWrongBoot: Int
        get() = prefs.getInt("last_wrong_boot", 0)
        set(value) = save { putInt("last_wrong_boot", value) }

    /**
     * True while the device should be locked. An admin's exit counts only until the next restart, because it is stored
     * with the number of that boot.
     */
    var userMode: Boolean
        get() = prefs.getInt("exit_boot", NEVER) != clock.bootCount
        set(value) = save { putInt("exit_boot", if (value) NEVER else clock.bootCount) }

    /** Package names of the apps an admin approved. */
    var approved: Set<String>
        get() = prefs.getStringSet("approved", null).orEmpty().toSet()
        set(value) = save { putStringSet("approved", value) }

    @SuppressLint("ApplySharedPref") // apply() could lose a counted wrong try when the power goes.
    private fun save(change: SharedPreferences.Editor.() -> SharedPreferences.Editor) {
        val editor = prefs.edit()
        editor.change()
        editor.commit()
    }

    private companion object {
        const val NEVER = -1
    }
}

class DeviceClock(private val context: Context) : PinGate.Clock {
    override val sinceBoot get() = SystemClock.elapsedRealtime()
    override val bootCount get() = Global.getInt(context.contentResolver, Global.BOOT_COUNT, 0)
}
