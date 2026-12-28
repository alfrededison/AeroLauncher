package com.alfrededison.aerolauncher.model

import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.GridSize
import com.alfrededison.aerolauncher.widgets.ResizeLimits
import org.junit.Assert.assertEquals
import org.junit.Test

class ResizeTest {
    private val grid = GridSize(4, 14)
    private val cell = Cell(1, 2, 2, 4)
    private val free = ResizeLimits(minWidth = 1, minHeight = 2)

    private fun drag(edge: Edge, columns: Int = 0, halfRows: Int = 0, limits: ResizeLimits = free) =
        resized(cell, edge, columns, halfRows, limits, grid)

    @Test
    fun `canh doi dien dung yen`() {
        assertEquals(Cell(1, 2, 3, 4), drag(Edge.Right, columns = 1))
        assertEquals(Cell(0, 2, 3, 4), drag(Edge.Left, columns = -1))
        assertEquals(Cell(1, 1, 2, 5), drag(Edge.Top, halfRows = -1))
        assertEquals(Cell(1, 2, 2, 3), drag(Edge.Bottom, halfRows = -1))
    }

    @Test
    fun `khong vuot luoi va gioi han cua widget`() {
        assertEquals(Cell(1, 2, 3, 4), drag(Edge.Right, columns = 9))
        assertEquals(Cell(0, 2, 3, 4), drag(Edge.Left, columns = -9))
        assertEquals(Cell(2, 2, 1, 4), drag(Edge.Left, columns = 9))
        assertEquals(Cell(1, 2, 2, 12), drag(Edge.Bottom, halfRows = 30))
        assertEquals(Cell(1, 3, 2, 3), drag(Edge.Top, halfRows = 9, limits = free.copy(minHeight = 3)))
    }
}
