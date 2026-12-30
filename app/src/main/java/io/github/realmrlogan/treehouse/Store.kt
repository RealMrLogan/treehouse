package io.github.realmrlogan.treehouse

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import java.io.File
import java.io.IOException
import java.net.URI
import org.json.JSONException
import org.json.JSONObject

/** One app in the store's catalog. The addresses are complete. */
class StoreApp(
    val packageName: String,
    val name: String,
    val summary: String,
    val category: String,
    val version: Long,
    val icon: String?,
    val apk: String,
    val sha256: String,
    val size: Long,
) {
    fun matches(search: String, category: String?) = (category == null || category == this.category) &&
        search.trim().split(' ').all { name.contains(it, ignoreCase = true) || summary.contains(it, ignoreCase = true) }

    companion object {
        fun categories(apps: List<StoreApp>) = apps.map { it.category }.distinct().sortedBy { it.lowercase() }
    }
}

/** The apps that can be downloaded. Call all of it off the main thread. */
class Store(private val context: Context) {
    private val saved = File(context.filesDir, "store.json")
    private val version = File(context.filesDir, "store.version")

    /** The current catalog, or the last good one while there is no connection, or null without either. */
    fun apps(): List<StoreApp>? = try {
        val old = savedApps()
        val new = Web.readIfNew(BuildConfig.STORE_URL, if (old != null && version.exists()) version.readText() else null)
        if (new == null) old else parse(new.first, BuildConfig.STORE_URL).also { keep(new.first, new.second) }
    } catch (e: IOException) {
        Log.w(TAG, "No answer from the store", e)
        savedApps()
    } catch (e: JSONException) {
        Log.w(TAG, "The store sent something unexpected", e)
        savedApps()
    }

    /** The last good catalog, without asking the server. */
    fun savedApps(): List<StoreApp>? = try {
        parse(saved.readText(), BuildConfig.STORE_URL)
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
            val installer = Installer(context)
            if (installer.read(file) != app.packageName to app.version) throw IOException("Not the app from the catalog")
            installer.install(app.packageName, file, action)
        } finally {
            file.delete()
        }
    }

    /** Brings the installed apps from the store up to date. An app that was only approved is left for a user to get. */
    fun update() {
        val installer = Installer(context)
        val approved = Settings(context).approved
        apps().orEmpty()
            .filter { Installer.mayUpdate(it.packageName, it.version, installer.installedVersion(it.packageName), approved) }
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

        /** Toybox's catalog has no categories, because it holds only games. */
        private const val NO_CATEGORY = "Games"
        private val lock = Any()

        /** Nobody listens to this. A failed update shows in Android's log, and the next check tries again. */
        private const val ACTION_UPDATED = "io.github.realmrlogan.treehouse.STORE_UPDATED"

        /** Toybox's own store has no use here. Treehouse updates itself from its own releases. */
        private val LEFT_OUT = setOf("io.github.realmrlogan.toybox", "io.github.realmrlogan.treehouse")

        private val PACKAGE = Regex("[a-zA-Z]\\w*(\\.[a-zA-Z]\\w*)+")
        private val SHA256 = Regex("[0-9a-f]{64}")

        /** Reads the catalog at [address]. A bad entry is left out, so that it cannot take hundreds of others with it. */
        @Throws(JSONException::class)
        fun parse(text: String, address: String): List<StoreApp> {
            val json = JSONObject(text)
            if (json.getInt("format") != 1) throw JSONException("Unknown format")
            val base = URI(address)
            val apps = json.getJSONArray("apps")
            val good = (0 until apps.length()).mapNotNull {
                try {
                    app(apps.getJSONObject(it), base)
                } catch (_: JSONException) {
                    null
                }
            }
            if (good.isEmpty() && apps.length() > 0) throw JSONException("No usable apps")
            return good
                .filter { it.packageName !in LEFT_OUT }
                .distinctBy { it.packageName }
                .sortedBy { it.name.lowercase() }
        }

        private fun app(json: JSONObject, base: URI) = StoreApp(
            packageName = json.getString("packageName").also { check(PACKAGE.matches(it), "packageName") },
            name = json.getString("name").also { check(it.isNotBlank(), "name") },
            summary = json.optString("summary"),
            category = json.optString("category").trim().ifEmpty { NO_CATEGORY },
            version = json.getLong("versionCode").also { check(it > 0, "versionCode") },
            icon = if (json.isNull("icon")) null else resolve(base, json.getString("icon")),
            apk = resolve(base, json.getString("apk")),
            sha256 = json.getString("sha256").also { check(SHA256.matches(it), "sha256") },
            size = json.getLong("size").also { check(it > 0, "size") },
        )

        /** Apps may be on other servers, because their SHA-256 is checked. Only a test catalog may use plain HTTP. */
        private fun resolve(base: URI, path: String): String {
            val address = try {
                base.resolve(path)
            } catch (_: IllegalArgumentException) {
                throw JSONException("Bad address")
            }
            val sameServer = address.scheme == base.scheme && address.authority == base.authority
            check(address.host != null && (address.scheme == "https" || sameServer), "address")
            return address.toString()
        }

        private fun check(good: Boolean, what: String) {
            if (!good) throw JSONException("Bad $what")
        }
    }
}
