package io.github.realmrlogan.treehouse.rules

import io.github.realmrlogan.treehouse.rules.AdminFilter.Group
import io.github.realmrlogan.treehouse.rules.AdminFilter.Show
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminFilterTest {
    private fun store(id: String, name: String, category: String) =
        StoreApp(id, name, "", category, 1, null, "https://store.example/$id.apk", "", 1)

    private val installed = mapOf("camera" to "Camera", "chess" to "Chess")
    private val catalog = listOf(store("chess", "Chess for all", "Games"), store("atlas", "Atlas", "Learning"))
    private val apps = AdminFilter.merge(installed, catalog, seen = setOf("camera", "chess"))

    private fun AdminFilter.names(approved: Set<String> = emptySet()) = apply(apps, approved).map { it.packageName }

    @Test
    fun `an app from the device and the store is listed once, under its name on the device`() = assertEquals(
        listOf(
            AdminApp("atlas", "Atlas", "Learning", isInstalled = false, isNew = true),
            AdminApp("camera", "Camera", null, isInstalled = true, isNew = false),
            AdminApp("chess", "Chess", "Games", isInstalled = true, isNew = false),
        ),
        apps,
    )

    @Test
    fun `nothing is new at the first look`() =
        assertTrue(AdminFilter.merge(installed, catalog, seen = null).none { it.isNew })

    @Test
    fun `each filter narrows the list`() {
        assertEquals(listOf("chess"), AdminFilter(group = Group.Category("Games")).names())
        assertEquals(listOf("camera"), AdminFilter(group = Group.NotFromStore).names())
        assertEquals(listOf("atlas"), AdminFilter(show = Show.NEW).names())
        assertEquals(listOf("camera"), AdminFilter(show = Show.ON).names(approved = setOf("camera")))
        assertEquals(listOf("atlas", "chess"), AdminFilter(show = Show.OFF).names(approved = setOf("camera")))
        assertEquals(listOf("camera"), AdminFilter(search = " CAM").names())
    }

    @Test
    fun `all apps at once can only be switched in a part of the list`() {
        assertFalse(AdminFilter(search = " ").isNarrow)
        assertTrue(AdminFilter(search = "a").isNarrow)
        assertTrue(AdminFilter(show = Show.NEW).isNarrow)
    }
}
