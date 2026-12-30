package io.github.realmrlogan.treehouse.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PageGridTest {
    @Test
    fun `apps fill the pages in order`() {
        val grid = PageGrid(count = 14, columns = 6, rows = 2)
        assertEquals(2, grid.pages)
        assertEquals(PageGrid.Cell(0, 1, 5), grid.cell(11))
        assertEquals(PageGrid.Cell(1, 0, 1), grid.cell(13))
    }

    @Test
    fun `a single page takes only the rows it needs`() {
        assertEquals(1, PageGrid(5, 6, 3).usedRows)
        assertEquals(3, PageGrid(19, 6, 3).usedRows)
        assertEquals(1, PageGrid(0, 6, 3).pages)
    }

    @Test
    fun `an app held outside the grid goes to the nearest place`() {
        val grid = PageGrid(count = 14, columns = 6, rows = 2)
        assertEquals(0, grid.index(PageGrid.Cell(0, -1, -2)))
        assertEquals(11, grid.index(PageGrid.Cell(0, 5, 9)))
        assertEquals(14, grid.index(PageGrid.Cell(1, 1, 3)))
    }

    @Test
    fun `there is always room for one row`() {
        assertEquals(2, PageGrid.rowsIn(height = 298, cellHeight = 142, gap = 14))
        assertEquals(1, PageGrid.rowsIn(height = 297, cellHeight = 142, gap = 14))
        assertEquals(1, PageGrid.rowsIn(height = 20, cellHeight = 142, gap = 14))
    }
}
