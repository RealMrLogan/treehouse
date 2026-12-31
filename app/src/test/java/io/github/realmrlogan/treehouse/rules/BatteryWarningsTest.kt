package io.github.realmrlogan.treehouse.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryWarningsTest {
    private val warnings = BatteryWarnings()

    private fun at(level: Int, isCharging: Boolean = false, sees: Boolean = true) = warnings.isDue(level, isCharging, sees)

    @Test
    fun `warns once at 15 and once at 5`() =
        assertEquals(listOf(15, 5), (100 downTo 0).flatMap { listOf(it, it) }.filter { at(it) })

    @Test
    fun `a jump past both steps is one warning`() {
        assertTrue(at(3))
        assertFalse(at(2))
    }

    @Test
    fun `a level that wavers does not repeat it`() {
        assertTrue(at(15))
        assertFalse(at(16))
        assertFalse(at(15))
    }

    @Test
    fun `waits until someone sees it`() {
        assertFalse(at(14, sees = false))
        assertTrue(at(13))
    }

    @Test
    fun `charging is quiet and starts over`() {
        assertTrue(at(4))
        assertFalse(at(4, isCharging = true))
        assertFalse("A loose cable", at(4))
        assertFalse(at(10, isCharging = true))
        assertFalse(at(10))
        assertTrue(at(5))
        assertFalse(at(80, isCharging = true))
        assertFalse(at(80))
        assertTrue(at(15))
    }
}
