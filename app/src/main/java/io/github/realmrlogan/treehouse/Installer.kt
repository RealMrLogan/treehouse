package io.github.realmrlogan.treehouse

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import java.io.File
import java.io.IOException

/** Installs app files without questions, which Android allows a Device Owner to do. */
class Installer(private val context: Context) {
    private val packages = context.packageManager

    /** Name and version of the app in [file], or null if it is not one. */
    fun read(file: File): Pair<String, Long>? =
        packages.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(0))
            ?.let { it.packageName to it.longVersionCode }

    fun installedVersion(name: String): Long? = try {
        packages.getPackageInfo(name, PackageManager.PackageInfoFlags.of(0)).longVersionCode
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    /** Sends the result to [action] as a broadcast. Android refuses a file signed with another key than the installed app. */
    @Throws(IOException::class)
    fun install(name: String, file: File, action: String) {
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(name)
        val id = packages.packageInstaller.createSession(params)
        packages.packageInstaller.openSession(id).use { session ->
            session.openWrite("update", 0, file.length()).use { output ->
                file.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            // Mutable, because Android adds the result to it.
            val result = PendingIntent.getBroadcast(
                context,
                id,
                Intent(action).setPackage(context.packageName),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session.commit(result.intentSender)
        }
    }

    companion object {
        /** An update has to be a newer version of an app that may be updated. */
        fun mayUpdate(name: String?, version: Long?, installedVersion: Long?, allowed: Set<String>) =
            name != null && name in allowed &&
                version != null && installedVersion != null && version > installedVersion
    }
}
