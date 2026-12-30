package io.github.realmrlogan.treehouse

import io.github.realmrlogan.treehouse.UpdateActivity.Companion.mayUpdate
import org.junit.Assert.assertFalse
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
}
