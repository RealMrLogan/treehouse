package io.github.realmrlogan.treehouse.ui

import io.github.realmrlogan.treehouse.rules.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LookOptionsTest {
    private val sections = lookTabs(isPhone = false) { "" }.flatMap { it.sections }

    @Test
    fun `exactly one option of every section is on`() =
        sections.forEach { section -> assertEquals(1, section.options.count { it.isOn(Look()) }) }

    @Test
    fun `picking an option turns it on and changes nothing in the other sections`() {
        for (section in sections) for (option in section.options.filterNot { it.isOn(Look()) }) {
            val look = option.pick(Look())
            assertNotEquals(Look(), look)
            assertEquals(listOf(option), section.options.filter { it.isOn(look) })
            (sections - section).forEach { other ->
                assertEquals(other.options.map { it.isOn(Look()) }, other.options.map { it.isOn(look) })
            }
        }
    }
}
