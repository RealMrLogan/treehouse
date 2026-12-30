package io.github.realmrlogan.treehouse.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import io.github.realmrlogan.treehouse.BuildConfig
import io.github.realmrlogan.treehouse.device.Installer
import io.github.realmrlogan.treehouse.rules.StoreApp
import io.github.realmrlogan.treehouse.rules.mayUpdate
import java.io.File
import java.io.IOException
import org.json.JSONException

/** The apps that can be downloaded. Call all of it off the main thread. */
class Store(private val context: Context, private val installer: Installer) {
    private val saved = File(context.filesDir, "store.json")
    private val version = File(context.filesDir, "store.version")

    /** The current catalog, or the last good one while there is no connection, or null without either. */
    fun apps(): List<StoreApp>? = try {
        val old = savedApps()
        val new = Web.readIfNew(BuildConfig.STORE_URL, if (old != null && version.exists()) version.readText() else null)
        if (new == null) old else Catalog.parse(new.first, BuildConfig.STORE_URL).also { keep(new.first, new.second) }
    } catch (e: IOException) {
        Log.w(TAG, "No answer from the store", e)
        savedApps()
    } catch (e: JSONException) {
        Log.w(TAG, "The store sent something unexpected", e)
        savedApps()
    }

    /** The last good catalog, without asking the server. */
    fun savedApps(): List<StoreApp>? = try {
        Catalog.parse(saved.readText(), BuildConfig.STORE_URL)
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    }

    private fun keep(text: String, tag: String?) = synchronized(lock) {
        // Without a version, a catalog that was only half written is downloaded again.
        version.delete()
        saved.writeText(text)
        if (tag != null) version.writeText(tag)
    }

    /** The icon at about [pixels] wide, kept on the device. Its address changes whenever the picture does. */
    fun icon(app: StoreApp, pixels: Int): Bitmap? {
        val address = app.icon ?: return null
        val file = File(context.cacheDir, "icon-${app.packageName}-${address.substringAfterLast('/')}")
        try {
            if (!file.exists()) {
                val part = File.createTempFile("icon", ".part", context.cacheDir)
                try {
                    Web.open(address).use { Web.save(it, part, MAX_ICON) {} }
                    part.renameTo(file)
                } finally {
                    part.delete()
                }
            }
        } catch (e: IOException) {
            Log.w(TAG, "No icon for ${app.packageName}", e)
        }
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = size.outWidth / pixels })
    }

    /** Downloads [app], checks it and hands it to Android, which sends the result to [action]. */
    @Throws(IOException::class)
    fun install(app: StoreApp, action: String, progress: (Int) -> Unit = {}) {
        val file = File.createTempFile("store", ".apk", context.cacheDir)
        try {
            val sha256 = Web.open(app.apk).use { Web.save(it, file, app.size, progress) }
            if (sha256 != app.sha256) throw IOException("Not the file from the catalog")
            if (installer.read(file) != app.packageName to app.version) throw IOException("Not the app from the catalog")
            installer.install(app.packageName, file, action)
        } finally {
            file.delete()
        }
    }

    /** Brings the installed ones of the [approved] apps up to date. The others are left for a user to get. */
    fun update(approved: Set<String>) {
        apps().orEmpty()
            .filter { mayUpdate(it.packageName, it.version, installer.installedVersion(it.packageName), approved) }
            .forEach {
                try {
                    install(it, ACTION_UPDATED)
                } catch (e: IOException) {
                    Log.w(TAG, "No update for ${it.packageName}", e)
                }
            }
    }

    companion object {
        private const val TAG = "Treehouse"
        private const val MAX_ICON = 4_000_000L

        private val lock = Any()

        /** Nobody listens to this. A failed update shows in Android's log, and the next check tries again. */
        private const val ACTION_UPDATED = "io.github.realmrlogan.treehouse.STORE_UPDATED"
    }
}
