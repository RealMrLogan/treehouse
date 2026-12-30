package io.github.realmrlogan.treehouse

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.UserManager

/** Everything that locks the device to Treehouse, and everything that undoes it. */
class Lock(private val context: Context) {
    private val policy = context.getSystemService(DevicePolicyManager::class.java)
    private val admin = ComponentName(context, AdminReceiver::class.java)
    private val updates = ComponentName(context, UpdateActivity::class.java)
    private val settings = Settings(context)

    val isOwner get() = policy.isDeviceOwnerApp(context.packageName)

    /** The command an admin runs once on a computer. */
    val setupCommand get() = "adb shell $ownerCommand"

    /** The same as the device itself has to run it. */
    val ownerCommand get() = "dpm set-device-owner ${admin.flattenToShortString()}"

    /** Prepares user mode. The activity then starts it with startLockTask. */
    fun turnOn() {
        allowApproved()
        // Home brings a user back to Treehouse. The power menu stays, so the device can be switched off.
        // Without the last one, an approved app could open any other app, such as the settings, on top of itself.
        policy.setLockTaskFeatures(
            admin,
            DevicePolicyManager.LOCK_TASK_FEATURE_HOME or
                DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS or
                DevicePolicyManager.LOCK_TASK_FEATURE_BLOCK_ACTIVITY_START_IN_TASK,
        )
        makeHome(ComponentName(context, MainActivity::class.java))
        BLOCKED.forEach { policy.addUserRestriction(admin, it) }
        takeUpdates()
        SelfUpdate.schedule(context)
        settings.userMode = true
    }

    /** Lets the approved apps open in user mode, and closes any other. */
    fun allowApproved() {
        policy.setLockTaskPackages(admin, (settings.approved + context.packageName).toTypedArray())
    }

    /** Ends user mode. Android closes lock mode by itself once no app is allowed to use it. */
    fun turnOff() {
        settings.userMode = false
        if (!isOwner) return
        policy.setLockTaskPackages(admin, emptyArray())
        BLOCKED.forEach { policy.clearUserRestriction(admin, it) }
        setUpdates(PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        // Treehouse stays the first app after a restart, so a user never sees the normal launcher before the lock is back.
        // Without a PIN there is nothing to lock, and the normal launcher takes over completely.
        val home = if (settings.hash == null) normalLauncher() else ComponentName(context, MainActivity::class.java)
        home?.let(::makeHome)
    }

    /** Gives up control of the device. Only a computer can set it up again. */
    @Suppress("DEPRECATION") // Android has no other way to do this without erasing the device.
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

    /** Sends app files to [UpdateActivity]. Android's own installer cannot open in user mode. */
    private fun takeUpdates() {
        setUpdates(PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        val apk = IntentFilter(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataScheme("content")
            addDataType("application/vnd.android.package-archive")
        }
        policy.addPersistentPreferredActivity(admin, apk, updates)
    }

    private fun setUpdates(state: Int) =
        context.packageManager.setComponentEnabledSetting(updates, state, PackageManager.DONT_KILL_APP)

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

    private companion object {
        /** USB debugging is left out on purpose: it is the way back in when something goes wrong. */
        val BLOCKED = listOf(
            UserManager.DISALLOW_SAFE_BOOT,
            UserManager.DISALLOW_FACTORY_RESET,
            UserManager.DISALLOW_ADD_USER,
            UserManager.DISALLOW_UNINSTALL_APPS,
        )
    }
}
