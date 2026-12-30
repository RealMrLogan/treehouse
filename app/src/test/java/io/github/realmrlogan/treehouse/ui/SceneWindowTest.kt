package io.github.realmrlogan.treehouse.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneWindowTest {
    @Test
    fun `a wide tablet shows the whole scene`() =
        assertEquals(SceneWindow(0f, 0f, 1280f, 800f), SceneWindow.of(1920, 1200))

    @Test
    fun `every screen keeps its shape and stays inside the scene`() {
        for ((width, height) in listOf(1920 to 1200, 1200 to 1920, 1080 to 2280, 2280 to 1080, 1000 to 1000, 1400 to 1000)) {
            val window = SceneWindow.of(width, height)
            assertEquals(width.toFloat() / height, window.width / window.height, .001f)
            assertTrue(window.left >= 0 && window.left + window.width <= 1280.01f)
            assertTrue(window.top >= -300 && window.top + window.height <= 800.01f)
        }
    }

    @Test
    fun `a phone keeps the tree house in view`() =
        assertTrue(SceneWindow.of(1080, 2280).left < 936)
}
