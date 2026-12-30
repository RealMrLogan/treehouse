package io.github.realmrlogan.treehouse.ui

/** Where [count] apps go on pages of [columns] by [rows]. */
data class PageGrid(val count: Int, val columns: Int, val rows: Int) {
    private val perPage = columns * rows

    val pages = ((count + perPage - 1) / perPage).coerceAtLeast(1)

    /** A single page takes only the rows it needs. */
    val usedRows = if (pages > 1) rows else (count + columns - 1) / columns

    data class Cell(val page: Int, val row: Int, val column: Int)

    fun cell(index: Int) = Cell(index / perPage, index % perPage / columns, index % columns)

    /** The nearest place for an app that is held over [cell]. After the last app is a place too. */
    fun index(cell: Cell): Int {
        val row = cell.row.coerceIn(0, rows - 1)
        val column = cell.column.coerceIn(0, columns - 1)
        return (cell.page * perPage + row * columns + column).coerceIn(0, count)
    }

    companion object {
        fun rowsIn(height: Int, cellHeight: Int, gap: Int) = ((height + gap) / (cellHeight + gap)).coerceAtLeast(1)
    }
}
