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
    val version: Long,
    val icon: String?,
    val apk: String,
    val sha256: String,
    val size: Long,
)

/** The apps that can be downloaded: the games of the Toybox project. Call all of it off the main thread. */
class Store(private val context: Context) {
    private val saved = File(context.filesDir, "store.json")

    /** The current catalog, or the last good one while there is no connection, or null without either. */
    fun apps(): List<StoreApp>? = try {
        val text = Web.open(BuildConfig.STORE_URL).use { it.reader().readText() }
        parse(text, BuildConfig.STORE_URL).also { saved.writeText(text) }
    } catch (e: IOException) {
        Log.w(TAG, "No answer from the store", e)
        lastApps()
    } catch (e: JSONException) {
        Log.w(TAG, "The store sent something unexpected", e)
        lastApps()
    }

    private fun lastApps(): List<StoreApp>? = try {
        parse(saved.readText(), BuildConfig.STORE_URL)
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    }

    /** The icon, kept on the tablet. Its address changes whenever the picture does. */
    fun icon(app: StoreApp): Bitmap? {
        val address = app.icon ?: return null
        val file = File(context.cacheDir, "icon-${app.packageName}-${address.substringAfterLast('/')}")
        try {
            if (!file.exists()) {
                val part = File(context.cacheDir, "icon.part")
                Web.open(address).use { Web.save(it, part, MAX_ICON) {} }
                part.renameTo(file)
            }
        } catch (e: IOException) {
            Log.w(TAG, "No icon for ${app.packageName}", e)
        }
        return BitmapFactory.decodeFile(file.path)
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

    /** Brings the installed apps from the store up to date. An app that was only approved is left for a child to get. */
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

        /** Nobody listens to this. A failed update shows in Android's log, and the next check tries again. */
        private const val ACTION_UPDATED = "io.github.realmrlogan.treehouse.STORE_UPDATED"

        /** Toybox's own store has no use here. Treehouse updates itself from its own releases. */
        private val LEFT_OUT = setOf("io.github.realmrlogan.toybox", "io.github.realmrlogan.treehouse")

        private val PACKAGE = Regex("[a-zA-Z]\\w*(\\.[a-zA-Z]\\w*)+")
        private val SHA256 = Regex("[0-9a-f]{64}")

        /** Reads the catalog at [address]. One bad entry rejects all of it, so that it never replaces a good one. */
        @Throws(JSONException::class)
        fun parse(text: String, address: String): List<StoreApp> {
            val json = JSONObject(text)
            if (json.getInt("format") != 1) throw JSONException("Unknown format")
            val base = URI(address)
            val apps = json.getJSONArray("apps")
            return (0 until apps.length()).map { app(apps.getJSONObject(it), base) }
                .filter { it.packageName !in LEFT_OUT }
                .distinctBy { it.packageName }
                .sortedBy { it.name.lowercase() }
        }

        private fun app(json: JSONObject, base: URI) = StoreApp(
            packageName = json.getString("packageName").also { check(PACKAGE.matches(it), "packageName") },
            name = json.getString("name").also { check(it.isNotBlank(), "name") },
            summary = json.optString("summary"),
            version = json.getLong("versionCode").also { check(it > 0, "versionCode") },
            icon = if (json.isNull("icon")) null else resolve(base, json.getString("icon")),
            apk = resolve(base, json.getString("apk")),
            sha256 = json.getString("sha256").also { check(SHA256.matches(it), "sha256") },
            size = json.getLong("size").also { check(it > 0, "size") },
        )

        /** Everything has to come from the catalog's own server. */
        private fun resolve(base: URI, path: String): String {
            val address = try {
                base.resolve(path)
            } catch (_: IllegalArgumentException) {
                throw JSONException("Bad address")
            }
            check(address.scheme == base.scheme && address.authority == base.authority, "address")
            return address.toString()
        }

        private fun check(good: Boolean, what: String) {
            if (!good) throw JSONException("Bad $what")
        }
    }
}
