package io.github.realmrlogan.treehouse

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
    ) = """{"packageName":"$id","name":"$name","versionCode":3,"summary":"Fun","icon":$icon,"apk":"$apk","sha256":"$sha256","size":9}"""

    private fun parse(vararg entries: String, format: Int = 1) =
        Store.parse("""{"format":$format,"apps":[${entries.joinToString()}]}""", address)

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
    fun `one bad entry rejects the catalog`() {
        listOf(
            { parse(entry("Hop"), format = 2) },
            { parse(entry("Hop"), entry("x", id = "../x")) },
            { parse(entry("Hop"), entry("x", sha256 = "short")) },
            { parse(entry("Hop"), entry("x", apk = "https://elsewhere.example/x.apk")) },
            { parse(entry("Hop"), entry("x", apk = "http://store.example/x.apk")) },
            { parse(entry("Hop"), "{}") },
        ).forEach { assertThrows(JSONException::class.java) { it() } }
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
