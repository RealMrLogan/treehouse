package io.github.realmrlogan.treehouse.rules

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keeps the layers apart: the rules know nothing of Android, and nothing below the screens knows the screens. */
class LayersTest {
    private val root = "io.github.realmrlogan.treehouse"
    private val source = File("src/main/java/${root.replace('.', '/')}")

    private fun assertNoImports(layer: String, vararg forbidden: String) {
        val files = source.resolve(layer).walk().filter { it.extension == "kt" }.toList()
        assertTrue("No files in $layer", files.isNotEmpty())
        val found = files.flatMap { file ->
            file.readLines()
                .filter { line -> forbidden.any { line.startsWith("import $it") } }
                .map { "${file.name}: $it" }
        }
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun `the rules depend on nothing`() = assertNoImports("rules", "android.", "org.json.", "$root.")

    @Test
    fun `device controls do not know the storage or the screens`() = assertNoImports("device", "$root.data", "$root.ui")

    @Test
    fun `the storage does not know the screens`() = assertNoImports("data", "$root.ui")
}
