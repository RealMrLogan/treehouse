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
    private val shelves = StoreShelves(listOf(atlas, chess, ludo), isMine = { it == ludo }, isNew = { it == chess })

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
        assertTrue(StoreShelves(emptyList(), { false }, { false }).shelves(6).isEmpty())
    }

    @Test
    fun `a search looks in every category`() = assertEquals(listOf(atlas), shelves.search(" atl "))
}
