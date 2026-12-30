package io.github.realmrlogan.treehouse

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager

/** Everything that locks the tablet to Treehouse, and everything that undoes it. */
class Lock(private val context: Context) {
    private val policy = context.getSystemService(DevicePolicyManager::class.java)
    private val admin = ComponentName(context, AdminReceiver::class.java)
    private val settings = Settings(context)

    val isOwner get() = policy.isDeviceOwnerApp(context.packageName)

    /** The command a parent runs once on a computer. */
    val setupCommand get() = "adb shell dpm set-device-owner ${admin.flattenToShortString()}"

    /** Prepares kids mode. The activity then starts it with startLockTask. */
    fun turnOn() {
        policy.setLockTaskPackages(admin, arrayOf(context.packageName))
        // Home brings a child back to Treehouse. The power menu stays, so the tablet can be switched off.
        policy.setLockTaskFeatures(
            admin,
            DevicePolicyManager.LOCK_TASK_FEATURE_HOME or DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS,
        )
        makeHome(ComponentName(context, MainActivity::class.java))
        settings.kidsMode = true
    }

    /** Ends kids mode. Android closes lock mode by itself once no app is allowed to use it. */
    fun turnOff() {
        settings.kidsMode = false
        if (!isOwner) return
        policy.setLockTaskPackages(admin, emptyArray())
        clearHome()
        normalLauncher()?.let(::makeHome)
    }

    /** Gives up control of the tablet. Only a computer can set it up again. */
    @Suppress("DEPRECATION") // Android has no other way to do this without erasing the tablet.
    fun removeOwner() {
        turnOff()
        clearHome()
        policy.clearDeviceOwnerApp(context.packageName)
    }

    fun openNormalLauncher() {
        val launcher = normalLauncher() ?: return
        context.startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .setComponent(launcher)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun makeHome(launcher: ComponentName) {
        clearHome()
        val home = IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addCategory(Intent.CATEGORY_DEFAULT)
        }
        policy.addPersistentPreferredActivity(admin, home, launcher)
    }

    private fun clearHome() {
        (homes() + ComponentName(context, MainActivity::class.java))
            .map { it.packageName }
            .distinct()
            .forEach { policy.clearPackagePersistentPreferredActivities(admin, it) }
    }

    private fun normalLauncher() = homes().firstOrNull { it.packageName != context.packageName }

    /** Installed launchers, best first. Android's own stand-in for the first seconds of a boot has a negative priority. */
    private fun homes(): List<ComponentName> =
        context.packageManager
            .queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
            )
            .filter { it.priority >= 0 }
            .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
}
