package io.github.realmrlogan.treehouse.rules

/** A place in the store that a user can go to. */
sealed interface StorePlace {
    data object Browse : StorePlace
    data object Updates : StorePlace
    data object Mine : StorePlace
    data object All : StorePlace
    data object New : StorePlace
    data class Category(val name: String) : StorePlace
}

/** The approved [apps], sorted into places. */
class StoreShelves(
    private val apps: List<StoreApp>,
    private val isMine: (StoreApp) -> Boolean,
    private val isNew: (StoreApp) -> Boolean,
    hasUpdate: (StoreApp) -> Boolean,
) {
    data class Shelf(val place: StorePlace, val apps: List<StoreApp>)

    /** Those with a newer version. An app stays in here after its update, so that it does not vanish under a finger. */
    val updates = apps.filter(hasUpdate)

    val isEmpty get() = apps.isEmpty()

    /** Everywhere a user can go, in order. */
    val places = listOf(StorePlace.Browse) +
        listOfNotNull(StorePlace.Updates.takeIf { updates.isNotEmpty() }) +
        listOf(StorePlace.Mine, StorePlace.All) +
        StoreApp.categories(apps).map(StorePlace::Category)

    fun at(place: StorePlace) = when (place) {
        StorePlace.Browse, StorePlace.All -> apps
        StorePlace.Updates -> updates
        StorePlace.Mine -> apps.filter(isMine)
        StorePlace.New -> apps.filter(isNew)
        is StorePlace.Category -> apps.filter { it.category == place.name }
    }

    /** A search always looks everywhere. */
    fun search(words: String) = apps.filter { it.matches(words, category = null) }

    /** The first few apps of every place that has any. */
    fun shelves(limit: Int) = (listOf(StorePlace.Updates, StorePlace.New) + places.filterIsInstance<StorePlace.Category>())
        .map { Shelf(it, at(it).take(limit)) }
        .filter { it.apps.isNotEmpty() }
}
