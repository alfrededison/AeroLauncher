package com.alfrededison.aerolauncher.model

import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.GridSize
import com.alfrededison.aerolauncher.widgets.ResizeLimits

/** Cỡ mới khi kéo một cạnh. Cạnh đối diện đứng yên, và không vượt giới hạn của widget hay lưới. */
internal fun resized(cell: Cell, edge: Edge, columns: Int, halfRows: Int, limits: ResizeLimits, grid: GridSize): Cell {
    val right = cell.column + cell.width
    val bottom = cell.row + cell.height
    fun width(wanted: Int, room: Int): Int = wanted.within(limits.minWidth, room)
    fun height(wanted: Int, room: Int): Int = wanted.within(limits.minHeight, room)
    return when (edge) {
        Edge.Right -> cell.copy(width = width(cell.width + columns, grid.columns - cell.column))
        Edge.Bottom -> cell.copy(height = height(cell.height + halfRows, grid.rows - cell.row))
        Edge.Left -> width(cell.width - columns, right).let { cell.copy(column = right - it, width = it) }
        Edge.Top -> height(cell.height - halfRows, bottom).let { cell.copy(row = bottom - it, height = it) }
    }
}

/** Như coerceIn, nhưng chỗ trống nhỏ hơn mức nhỏ nhất thì lấy theo chỗ trống. */
private fun Int.within(min: Int, max: Int) = coerceAtLeast(min).coerceAtMost(max)
