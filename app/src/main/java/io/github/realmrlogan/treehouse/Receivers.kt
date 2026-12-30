package io.github.realmrlogan.treehouse

import android.app.admin.DeviceAdminReceiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AdminReceiver : DeviceAdminReceiver()

/** Returns to kids mode after a restart, even if a parent had exited it. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val lock = Lock(context)
        if (!lock.isOwner || Settings(context).hash == null) return
        lock.turnOn()
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** The way back in from a computer: ends kids mode and forgets the PIN. The README has the command. */
class RecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val lock = Lock(context)
        lock.turnOff()
        PinGate(Settings(context), DeviceClock(context)).clear()
        lock.openNormalLauncher()
        resultData = "Kids mode is off and the PIN is cleared."
    }
}
