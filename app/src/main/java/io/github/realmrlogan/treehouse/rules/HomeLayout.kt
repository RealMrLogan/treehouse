package io.github.realmrlogan.treehouse.rules

/** The order of the home screen's items. An item is an app's package name, or one of Treehouse's own. */
data class HomeLayout(val grid: List<String>, val dock: List<String>) {

    data class Spot(val area: Area, val index: Int)
    enum class Area { GRID, DOCK }

    /** The layout without the items that are gone, and with new ones at the end of the grid. */
    fun arranged(available: List<String>): HomeLayout {
        val placed = (grid + dock).toSet()
        return HomeLayout(
            grid = grid.filter { it in available } + available.filterNot { it in placed },
            dock = dock.filter { it in available },
        )
    }

    /** Puts [item] at [spot] and moves the others along. A full dock takes nothing more. */
    fun move(item: String, spot: Spot, dockLimit: Int): HomeLayout {
        val rest = HomeLayout(grid - item, dock - item)
        return when (spot.area) {
            Area.GRID -> rest.copy(grid = rest.grid.with(item, spot.index))
            Area.DOCK -> if (rest.dock.size >= dockLimit) this else rest.copy(dock = rest.dock.with(item, spot.index))
        }
    }

    private fun List<String>.with(item: String, index: Int) =
        toMutableList().apply { add(index.coerceIn(0, size), item) }.toList()

    companion object {
        // Package names always contain a dot, so these can never be one.
        const val STORE = "store"
        const val CUSTOMIZE = "customize"

        val FIRST = HomeLayout(grid = emptyList(), dock = listOf(STORE, CUSTOMIZE))
    }
}
