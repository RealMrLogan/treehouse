package io.github.realmrlogan.treehouse.rules

import io.github.realmrlogan.treehouse.rules.HomeLayout.Area.DOCK
import io.github.realmrlogan.treehouse.rules.HomeLayout.Area.GRID
import io.github.realmrlogan.treehouse.rules.HomeLayout.Spot
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLayoutTest {
    private val layout = HomeLayout(grid = listOf("a", "b", "c"), dock = listOf("d", "e"))

    @Test
    fun `new items go to the end of the grid and gone ones leave`() = assertEquals(
        HomeLayout(listOf("a", "c", "new"), listOf("e")),
        layout.arranged(listOf("new", "a", "c", "e")),
    )

    @Test
    fun `an item moves within the grid`() {
        assertEquals(listOf("b", "c", "a"), layout.move("a", Spot(GRID, 2), 4).grid)
        assertEquals(listOf("c", "a", "b"), layout.move("c", Spot(GRID, 0), 4).grid)
    }

    @Test
    fun `an item moves between the grid and the dock`() {
        assertEquals(HomeLayout(listOf("a", "c"), listOf("d", "b", "e")), layout.move("b", Spot(DOCK, 1), 4))
        assertEquals(HomeLayout(listOf("d", "a", "b", "c"), listOf("e")), layout.move("d", Spot(GRID, 0), 4))
    }

    @Test
    fun `a full dock takes nothing more, but can still be sorted`() {
        assertEquals(layout, layout.move("a", Spot(DOCK, 0), 2))
        assertEquals(listOf("e", "d"), layout.move("e", Spot(DOCK, 0), 2).dock)
    }

    @Test
    fun `a place past the end is the end`() =
        assertEquals(listOf("b", "c", "a"), layout.move("a", Spot(GRID, 99), 4).grid)
}
