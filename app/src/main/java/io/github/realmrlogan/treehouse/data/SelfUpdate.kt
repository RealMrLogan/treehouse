package io.github.realmrlogan.treehouse.data

import android.content.Context
import android.util.Log
import io.github.realmrlogan.treehouse.BuildConfig
import io.github.realmrlogan.treehouse.device.Installer
import io.github.realmrlogan.treehouse.rules.mayUpdate
import java.io.File
import java.io.IOException
import org.json.JSONException
import org.json.JSONObject

/** Keeps Treehouse itself up to date from its GitHub releases. */
class SelfUpdate(private val context: Context, private val installer: Installer) {
    enum class Result { LATEST, INSTALLING, FAILED }

    /** Downloads and installs a newer release. Android closes Treehouse for that. Call it off the main thread. */
    fun run(): Result {
        val file = File(context.cacheDir, "treehouse.apk")
        return try {
            val release = Web.open(BuildConfig.RELEASES_URL).use { it.reader().readText() }
            val address = newer(release, BuildConfig.VERSION_CODE.toLong()) ?: return Result.LATEST
            Web.open(address).use { input -> file.outputStream().use(input::copyTo) }
            val (name, version) = installer.read(file) ?: throw IOException("Not an app")
            val own = context.packageName
            if (!mayUpdate(name, version, installer.installedVersion(own), setOf(own))) return Result.LATEST
            installer.install(own, file, ACTION_DONE)
            Result.INSTALLING
        } catch (e: IOException) {
            Log.w(TAG, "No update", e)
            Result.FAILED
        } catch (e: JSONException) {
            Log.w(TAG, "GitHub sent something unexpected", e)
            Result.FAILED
        } finally {
            file.delete()
        }
    }

    companion object {
        private const val TAG = "Treehouse"

        /** Nobody listens to this. A failed update shows in Android's log, and the next check tries again. */
        private const val ACTION_DONE = "io.github.realmrlogan.treehouse.UPDATED"

        /** The address of the app file in [release], or null if it is not newer. Its tag ends in the version code. */
        @Throws(JSONException::class)
        fun newer(release: String, current: Long): String? {
            val json = JSONObject(release)
            val version = json.getString("tag_name").substringAfterLast('.').toLongOrNull() ?: return null
            if (version <= current) return null
            val files = json.getJSONArray("assets")
            return (0 until files.length()).map(files::getJSONObject)
                .firstOrNull { it.getString("name").endsWith(".apk") }
                ?.getString("browser_download_url")
        }
    }
}
