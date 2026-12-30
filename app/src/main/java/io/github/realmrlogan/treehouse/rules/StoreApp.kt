package io.github.realmrlogan.treehouse.rules

/** One app in the store's catalog. The addresses are complete. */
class StoreApp(
    val packageName: String,
    val name: String,
    val summary: String,
    val category: String,
    val version: Long,
    val icon: String?,
    val apk: String,
    val sha256: String,
    val size: Long,
) {
    fun matches(search: String, category: String?) = (category == null || category == this.category) &&
        search.trim().split(' ').all { name.contains(it, ignoreCase = true) || summary.contains(it, ignoreCase = true) }

    companion object {
        fun categories(apps: List<StoreApp>) = apps.map { it.category }.distinct().sortedBy { it.lowercase() }
    }
}
