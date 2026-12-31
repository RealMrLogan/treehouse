package io.github.realmrlogan.treehouse.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreShelvesTest {
    private fun app(name: String, category: String) =
        StoreApp("test.$name", name, "", category, 1, null, "https://store.example/$name.apk", "", 1)

    private val chess = app("Chess", "Games")
    private val ludo = app("Ludo", "Games")
    private val atlas = app("Atlas", "Learning")
    private val shelves = shelves(hasUpdate = { false })

    private fun shelves(hasUpdate: (StoreApp) -> Boolean) =
        StoreShelves(listOf(atlas, chess, ludo), isMine = { it == ludo }, isNew = { it == chess }, hasUpdate)

    @Test
    fun `a category needs nothing but an app`() = assertEquals(
        listOf(StorePlace.Browse, StorePlace.Mine, StorePlace.All, StorePlace.Category("Games"), StorePlace.Category("Learning")),
        shelves.places,
    )

    @Test
    fun `every place has its own apps`() {
        assertEquals(listOf(ludo), shelves.at(StorePlace.Mine))
        assertEquals(listOf(chess), shelves.at(StorePlace.New))
        assertEquals(listOf(chess, ludo), shelves.at(StorePlace.Category("Games")))
        assertEquals(3, shelves.at(StorePlace.All).size)
    }

    @Test
    fun `the start page shows the first apps of each place that has any`() {
        assertEquals(
            listOf(
                StoreShelves.Shelf(StorePlace.New, listOf(chess)),
                StoreShelves.Shelf(StorePlace.Category("Games"), listOf(chess)),
                StoreShelves.Shelf(StorePlace.Category("Learning"), listOf(atlas)),
            ),
            shelves.shelves(limit = 1),
        )
        assertTrue(StoreShelves(emptyList(), { false }, { false }, { false }).shelves(6).isEmpty())
    }

    @Test
    fun `a search looks in every category`() = assertEquals(listOf(atlas), shelves.search(" atl "))

    @Test
    fun `updates come first, and only while there are any`() {
        val waiting = shelves(hasUpdate = { it == ludo })
        assertEquals(listOf(StorePlace.Browse, StorePlace.Updates, StorePlace.Mine), waiting.places.take(3))
        assertEquals(StoreShelves.Shelf(StorePlace.Updates, listOf(ludo)), waiting.shelves(limit = 1).first())
        assertTrue(StorePlace.Updates !in shelves.places)
    }

    @Test
    fun `an updated app stays in its place until the store is opened again`() {
        var installed = 1
        val waiting = shelves(hasUpdate = { it == ludo && installed < 2 })
        installed = 2
        assertEquals(listOf(ludo), waiting.at(StorePlace.Updates))
    }
}
