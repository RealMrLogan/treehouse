package io.github.realmrlogan.treehouse

import android.app.ActivityManager
import android.app.admin.DeviceAdminService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import io.github.realmrlogan.treehouse.device.Battery
import io.github.realmrlogan.treehouse.rules.BatteryWarnings

/**
 * Looks after user mode while another app is in front, or none of Treehouse's screens is left.
 *
 * Android keeps this service running by itself from the moment Treehouse is in control of the device, and starts it again
 * after a crash. Even if Treehouse keeps crashing, a computer can still end user mode through [RecoveryReceiver].
 */
class UserModeService : DeviceAdminService() {
    private val warnings = BatteryWarnings()

    private val changed = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = check()
    }

    override fun onCreate() {
        super.onCreate()
        val changes = IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply { addAction(Intent.ACTION_SCREEN_ON) }
        registerReceiver(changed, changes)
        returnAfterCrash()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(changed)
    }

    /** A crash of the screen that started the lock ends the lock too, and the normal launcher can be what is left. */
    private fun returnAfterCrash() {
        if (isLocked || !treehouse.userMode.isWanted) return
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private val isLocked get() =
        getSystemService(ActivityManager::class.java).lockTaskModeState == ActivityManager.LOCK_TASK_MODE_LOCKED

    /** Warns of a low battery over any app, because lock mode hides Android's own warning. */
    private fun check() {
        val battery = Battery.now(this) ?: return
        val isScreenOn = getSystemService(PowerManager::class.java).isInteractive
        if (!warnings.isDue(battery.level, battery.isCharging, sees = isLocked && isScreenOn)) return
        // Android lets the app in control of the device open a screen over another app.
        startActivity(Intent(this, BatteryActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
