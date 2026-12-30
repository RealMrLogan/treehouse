package io.github.realmrlogan.treehouse.data

import io.github.realmrlogan.treehouse.rules.StoreApp
import java.net.URI
import org.json.JSONException
import org.json.JSONObject

/** Reads the store's list of apps. It comes from the internet, so nothing in it is trusted unchecked. */
object Catalog {
    /** Toybox's catalog has no categories, because it holds only games. */
    private const val NO_CATEGORY = "Games"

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
