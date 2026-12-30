package io.github.realmrlogan.treehouse

import android.app.admin.DeviceAdminReceiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AdminReceiver : DeviceAdminReceiver()

/** Returns to user mode after a restart, even if an admin had exited it, and after Treehouse updated itself. */
class ReturnReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        // An exit is stored for one boot only, so user mode is wanted again after a restart.
        if (!context.treehouse.userMode.isWanted) return
        context.treehouse.userMode.turnOn()
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** The way back in from a computer: ends user mode and forgets the PIN. The README has the command. */
class RecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.treehouse.gate.clear()
        context.treehouse.userMode.turnOff()
        context.treehouse.lock.openNormalLauncher()
        resultData = "User mode is off and the PIN is cleared."
    }
}
