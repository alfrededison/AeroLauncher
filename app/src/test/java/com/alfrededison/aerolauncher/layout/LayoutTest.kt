package com.alfrededison.aerolauncher.layout

import com.alfrededison.aerolauncher.design.Tokens
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LayoutTest {
    private val grid = GridSize(4, 14)
    private val key = AppKey("app", "app.Main", 0)
    private var lastId = 100L
    private val factory = DesktopFactory({ ++lastId }) { "Desktop $it" }

    /** Bản tham chiếu là `layout/arrange.js`. */
    @Test
    fun `don cho theo vectors`() {
        val cases = JSONArray(File("../layout/vectors.json").readText()).objects()
        assertEquals(9, cases.size)
        for (case in cases) {
            val before = case.getJSONArray("before").objects().map(::item)
            val expected = case.optJSONArray("after")?.objects()?.map(::item)
            val moved = case.optJSONArray("moved")?.objects() ?: listOf(case.getJSONObject("moved"))
            assertEquals(case.getString("name"), expected, arrange(before, moved.map(::item), grid))
        }
    }

    @Test
    fun `het cho thi sang desktop sau roi moi tao them`() {
        val full = icon(1, desktop = 0, Cell(0, 0, 4, 14))
        val two = Layout(listOf(Desktop(0, "A"), Desktop(1, "B")), listOf(full), emptyList())
        assertEquals(1L, two.place(icon(2), from = 0, grid, factory)!!.second.desktop)

        val both = two.copy(items = listOf(full, full.copy(id = 3, desktop = 1)))
        val (grown, placed) = both.place(icon(2), from = 0, grid, factory)!!
        assertEquals(listOf("A", "B", "Desktop 3"), grown.desktops.map { it.name })
        assertEquals(grown.desktops.last().id, placed.desktop)

        val desktops = List(Tokens.Desktop.MAX_DESKTOPS) { Desktop(it.toLong(), "$it") }
        val packed = Layout(desktops, desktops.map { full.copy(id = 10 + it.id, desktop = it.id) }, emptyList())
        assertNull(packed.place(icon(2), from = 0, grid, factory))
    }

    @Test
    fun `luoi nho di thi khong mat o nao`() {
        val items = List(7) { icon(it + 1L, 0, Cell(0, it * 2, 1, 2)) } + icon(8, 0, Cell(1, 6, 3, 8))
        val smaller = GridSize(4, 10)
        val fitted = Layout(listOf(Desktop(0, "A")), items, emptyList()).fitTo(smaller, factory)
        assertEquals(items.map { it.id }.toSet(), fitted.items.map { it.id }.toSet())
        for (item in fitted.items) {
            assert(smaller.holds(item.cell)) { item }
            assert(fitted.items.none { it !== item && it.desktop == item.desktop && it.cell.overlaps(item.cell) }) { item }
        }
        // Widget cao hơn cả lưới mới thì phải cắt bớt chứ không được bỏ
        assertNotNull(fitted.items.find { it.id == 8L })
    }

    private fun icon(id: Long, desktop: Long = 0, cell: Cell = Cell(0, 0, 1, 2)) =
        DesktopItem(id, desktop, cell, ItemContent.App(key))

    private fun item(json: JSONObject) = icon(
        json.getString("id").hashCode().toLong(),
        json.getString("p").hashCode().toLong(),
        Cell(json.getInt("c"), json.getInt("r"), json.getInt("w"), json.getInt("h")),
    )

    private fun JSONArray.objects() = List(length(), ::getJSONObject)
}
