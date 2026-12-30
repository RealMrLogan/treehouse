package io.github.realmrlogan.treehouse

import android.app.admin.DeviceAdminReceiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AdminReceiver : DeviceAdminReceiver()

/** Returns to user mode after a restart, even if an admin had exited it, and after Treehouse updated itself. */
class ReturnReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val settings = Settings(context)
        val lock = Lock(context)
        val wanted = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> true
            Intent.ACTION_MY_PACKAGE_REPLACED -> settings.userMode
            else -> false
        }
        if (!wanted || !lock.isOwner || settings.hash == null) return
        lock.turnOn()
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** The way back in from a computer: ends user mode and forgets the PIN. The README has the command. */
class RecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val lock = Lock(context)
        PinGate(Settings(context), DeviceClock(context)).clear()
        lock.turnOff()
        lock.openNormalLauncher()
        resultData = "User mode is off and the PIN is cleared."
    }
}
