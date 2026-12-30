package io.github.realmrlogan.treehouse

import io.github.realmrlogan.treehouse.Installer.Companion.mayUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {
    private val approved = setOf("films")

    @Test
    fun `a newer version of an approved app may install`() = assertTrue(mayUpdate("films", 2, 1, approved))

    @Test
    fun `the same or an older version may not`() {
        assertFalse(mayUpdate("films", 1, 1, approved))
        assertFalse(mayUpdate("films", 1, 2, approved))
    }

    @Test
    fun `an app that is not approved may not`() = assertFalse(mayUpdate("game", 2, 1, approved))

    @Test
    fun `an approved app that is not installed may not`() = assertFalse(mayUpdate("films", 2, null, approved))

    @Test
    fun `a file that is not an app may not`() = assertFalse(mayUpdate(null, null, null, approved))

    private fun release(tag: String, vararg files: String) =
        """{"tag_name":"$tag","assets":[${files.joinToString { """{"name":"$it","browser_download_url":"https://x/$it"}""" }}]}"""

    @Test
    fun `a newer release is found by the last part of its tag`() {
        assertEquals("https://x/treehouse.apk", SelfUpdate.newer(release("0.1.12", "notes.txt", "treehouse.apk"), 9))
        assertNull(SelfUpdate.newer(release("0.1.9", "treehouse.apk"), 9))
        assertNull(SelfUpdate.newer(release("0.1.12"), 9))
        assertNull(SelfUpdate.newer(release("latest", "treehouse.apk"), 9))
    }
}
