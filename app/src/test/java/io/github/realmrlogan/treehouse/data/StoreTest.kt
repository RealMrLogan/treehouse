package io.github.realmrlogan.treehouse.data

import io.github.realmrlogan.treehouse.rules.StoreApp
import java.io.File
import java.io.IOException
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class StoreTest {
    private val address = "https://store.example/toybox/index.json"

    private fun entry(
        name: String,
        id: String = "games.$name",
        apk: String = "apps/$name.apk",
        sha256: String = "a".repeat(64),
        icon: String = "null",
        more: String = "",
    ) = """{"packageName":"$id","name":"$name","versionCode":3,"summary":"Fun","icon":$icon,"apk":"$apk","sha256":"$sha256","size":9$more}"""

    private fun parse(vararg entries: String, format: Int = 1) =
        Catalog.parse("""{"format":$format,"apps":[${entries.joinToString()}]}""", address)

    @Test
    fun `apps are sorted by name and their paths start at the catalog`() {
        val apps = parse(entry("tag", icon = "\"apps/tag.png\""), entry("Hop"))
        assertEquals(listOf("Hop", "tag"), apps.map { it.name })
        assertEquals("https://store.example/toybox/apps/Hop.apk", apps[0].apk)
        assertNull(apps[0].icon)
        assertEquals("https://store.example/toybox/apps/tag.png", apps[1].icon)
    }

    @Test
    fun `Toybox and Treehouse are left out`() {
        val apps = parse(
            entry("Toybox", id = "io.github.realmrlogan.toybox"),
            entry("Treehouse", id = "io.github.realmrlogan.treehouse"),
            entry("Hop"),
        )
        assertEquals(listOf("Hop"), apps.map { it.name })
    }

    @Test
    fun `a bad entry is left out`() {
        val bad = listOf(
            entry("x", id = "../x"),
            entry("x", sha256 = "short"),
            entry("x", apk = "http://elsewhere.example/x.apk"),
            entry("x", apk = "file:///x.apk"),
            "{}",
        )
        assertEquals(listOf("Hop"), parse(entry("Hop"), *bad.toTypedArray()).map { it.name })
        assertThrows(JSONException::class.java) { parse(*bad.toTypedArray()) }
        assertThrows(JSONException::class.java) { parse(entry("Hop"), format = 2) }
    }

    @Test
    fun `an app may be on another secure server`() =
        assertEquals("https://files.example/x.apk", parse(entry("x", apk = "https://files.example/x.apk")).single().apk)

    @Test
    fun `apps are found by category and by every word of the search`() {
        val apps = parse(entry("Hop"), entry("Maps", more = ""","category":"Travel" """))
        assertEquals(listOf("Games", "Travel"), StoreApp.categories(apps))
        fun found(search: String, category: String?) = apps.filter { it.matches(search, category) }.map { it.name }
        assertEquals(listOf("Hop", "Maps"), found("", null))
        assertEquals(listOf("Maps"), found("", "Travel"))
        assertEquals(listOf("Hop"), found(" fun HO ", null))
        assertEquals(emptyList<String>(), found("hop", "Travel"))
    }

    @Test
    fun `a download is measured and hashed`() {
        val file = File.createTempFile("store", null)
        try {
            val shown = mutableListOf<Int>()
            val sha256 = Web.save("abc".byteInputStream(), file, 3, shown::add)
            assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256)
            assertEquals("abc", file.readText())
            assertEquals(listOf(100), shown)
            assertThrows(IOException::class.java) { Web.save("abcd".byteInputStream(), file, 3) {} }
        } finally {
            file.delete()
        }
    }
}
