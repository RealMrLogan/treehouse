package io.github.realmrlogan.treehouse.device

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageManager.ResolveInfoFlags
import android.graphics.drawable.Drawable
import android.provider.Settings.ACTION_SETTINGS
import android.provider.Settings.ACTION_WIFI_SETTINGS

class App(val packageName: String, val name: String, val icon: Drawable)

class Apps(private val context: Context) {
    private val packages: PackageManager = context.packageManager

    /** Apps an admin can approve, by name. Reads every icon, so call it off the main thread. */
    fun installed(): List<App> {
        // Approving Android's own settings would open a way around every block.
        val never = settingsPackages() + context.packageName
        return find(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER))
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName !in never }
            .map { App(it.activityInfo.packageName, it.loadLabel(packages).toString(), it.loadIcon(packages)) }
            .sortedBy { it.name.lowercase() }
    }

    fun settingsPackages() = find(Intent(ACTION_SETTINGS)).map { it.activityInfo.packageName }.toSet()

    fun openWifiSettings() = context.startActivity(Intent(ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun open(packageName: String) {
        val intent = packages.getLaunchIntentForPackage(packageName) ?: return
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun find(intent: Intent) = packages.queryIntentActivities(intent, ResolveInfoFlags.of(0))
}
