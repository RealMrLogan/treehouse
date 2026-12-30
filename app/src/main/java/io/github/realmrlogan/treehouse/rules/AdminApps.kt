package io.github.realmrlogan.treehouse.rules

/** One app that an admin can switch on, from this device, from the store, or from both. */
data class AdminApp(
    val packageName: String,
    val name: String,
    /** Null for an app that is not from the store. */
    val category: String?,
    val isInstalled: Boolean,
    val isNew: Boolean,
)

/** Which apps an admin wants to see. */
data class AdminFilter(
    val search: String = "",
    val group: Group = Group.Everything,
    val show: Show = Show.ALL,
) {
    enum class Show { ALL, NEW, ON, OFF }

    sealed interface Group {
        data object Everything : Group
        data object NotFromStore : Group
        data class Category(val name: String) : Group
    }

    /** Changing all apps at once is only offered for a part of them, so that nobody does it by accident. */
    val isNarrow get() = search.isNotBlank() || group != Group.Everything || show != Show.ALL

    fun apply(apps: List<AdminApp>, approved: Set<String>) = apps.filter { app ->
        search.trim().split(' ').all { app.name.contains(it, ignoreCase = true) } &&
            when (group) {
                Group.Everything -> true
                Group.NotFromStore -> app.category == null
                is Group.Category -> app.category == group.name
            } &&
            when (show) {
                Show.ALL -> true
                Show.NEW -> app.isNew
                Show.ON -> app.packageName in approved
                Show.OFF -> app.packageName !in approved
            }
    }

    companion object {
        /**
         * Puts the apps of this device and of the store into one list, by name. [seen] holds the ones that the admin
         * already knows. Before the first look at the list, that is null, and nothing counts as new.
         */
        fun merge(installed: Map<String, String>, store: List<StoreApp>, seen: Set<String>?): List<AdminApp> {
            val categories = store.associate { it.packageName to it.category }
            val names = store.associate { it.packageName to it.name } + installed
            return names.map { (id, name) ->
                AdminApp(id, name, categories[id], isInstalled = id in installed, isNew = seen != null && id !in seen)
            }.sortedBy { it.name.lowercase() }
        }

        fun groups(apps: List<AdminApp>): List<Group> = listOf(Group.Everything, Group.NotFromStore) +
            apps.mapNotNull { it.category }.distinct().sortedBy { it.lowercase() }.map(Group::Category)
    }
}
