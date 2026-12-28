package com.alfrededison.aerolauncher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alfrededison.aerolauncher.design.TaskbarSize
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.desktop.DesktopGeometry
import com.alfrededison.aerolauncher.desktop.pageAfterDrag
import com.alfrededison.aerolauncher.desktop.resist
import com.alfrededison.aerolauncher.desktop.unresist
import com.alfrededison.aerolauncher.glass.cssGradientLine
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.GridSize
import com.alfrededison.aerolauncher.taskbar.taskGap
import com.alfrededison.aerolauncher.taskbar.taskRoom
import com.alfrededison.aerolauncher.taskbar.taskSlots
import com.alfrededison.aerolauncher.wallpaper.coverCrop
import org.junit.Assert.assertEquals
import org.junit.Test

class GeometryTest {
    @Test
    fun `goc gradient theo CSS`() {
        assertLine(Offset(0f, 50f), Offset(200f, 50f), cssGradientLine(90f, 200f, 100f))
        assertLine(Offset(100f, 0f), Offset(100f, 100f), cssGradientLine(180f, 200f, 100f))
        // 45 độ trên hình vuông chạy từ góc dưới trái đến góc trên phải
        assertLine(Offset(0f, 100f), Offset(100f, 0f), cssGradientLine(45f, 100f, 100f))
    }

    @Test
    fun `hinh nen phu kin va lay phan giua`() {
        val target = IntSize(1552, 2400)
        val (scaled, crop) = coverCrop(IntSize(2072, 3042), target)
        assertEquals(2400, scaled.height)
        assertEquals((scaled.width - 1552) / 2, crop.x)
        assertEquals(0, crop.y)
        for (width in 1000..1100) for (height in 2000..2050) {
            val size = coverCrop(IntSize(2072, 3042), IntSize(width, height)).first
            assert(size.width >= width && size.height >= height)
        }
    }

    @Test
    fun `keo qua trang dau va cuoi chi di mot phan tu`() {
        assertEquals(-.25f, resist(-1f, 2), 0f)
        assertEquals(2.25f, resist(3f, 2), 0f)
        assertEquals(1.4f, resist(1.4f, 2), 0f)
        for (raw in listOf(-1f, -.2f, 0f, .7f, 2f, 2.6f)) assertEquals(raw, unresist(resist(raw, 2), 2), 1e-5f)
    }

    @Test
    fun `qua nguong thi sang mot trang`() {
        assertEquals(1, pageAfterDrag(0, -51f, 50f, 1))
        assertEquals(0, pageAfterDrag(0, -50f, 50f, 1))
        assertEquals(0, pageAfterDrag(1, 900f, 50f, 1))
        assertEquals(0, pageAfterDrag(0, 900f, 50f, 1))
        assertEquals(1, pageAfterDrag(1, -900f, 50f, 1))
    }

    private val screen = DesktopGeometry(IntSize(412, 869), statusBar = 24, navigationBar = 0, Density(1f))

    @Test
    fun `luoi tren khung thiet ke`() {
        assertEquals(GridSize(4, 14), screen.grid)
        assertEquals(100f, screen.cellWidth, 0f)
        assertEquals(Offset(106f, 42f + 52 * 2), screen.cellCorner(Cell(1, 2, 3, 6)))
        assertEquals(Cell(1, 12, 3, 2), screen.nearest(Offset(900f, 900f), Cell(0, 0, 3, 2)))
        assertEquals(Cell(0, 3, 1, 2), screen.nearest(Offset(40f, 42f + 52 * 3 - 20), Cell(2, 0, 1, 2)))
        // Tai thỏ cao hơn lề trên của thiết kế thì lưới lùi xuống
        assertEquals(60f, screen.copy(statusBar = 60).originY, 0f)
    }

    @Test
    fun `luoi hinh thu nho khong cham taskbar`() {
        for (height in listOf(640, 869, 960)) for (slots in 2..9) {
            val geometry = screen.copy(screen = IntSize(412, height))
            val grid = geometry.overview(slots)
            val last = grid.spot(slots - 1)
            assert(last.x + grid.thumb.width <= 412) { "$height $slots" }
            assert(last.y + grid.thumb.height <= geometry.pageHeight) { "$height $slots" }
            for (index in 0 until slots) assertEquals(index, grid.nearest(grid.spot(index) + Offset(5f, -5f), slots))
        }
    }

    @Test
    fun `so o app tren taskbar`() {
        val expected = mapOf(TaskbarSize.Small to 6, TaskbarSize.Medium to 5, TaskbarSize.Large to 4)
        for ((size, slots) in expected) {
            val room = taskRoom(412.dp, size)
            assertEquals("$size", slots, taskSlots(room, size))
            val gap = taskGap(room, size, slots)
            assert(gap >= Tokens.Taskbar.cellGap) { "$size $gap" }
            assertEquals(room.value, (size.cellWidth * slots + gap * (slots - 1)).value, 1e-3f)
        }
    }

    private fun assertLine(from: Offset, to: Offset, actual: Pair<Offset, Offset>) {
        assertEquals(0f, (actual.first - from).getDistance(), 1e-3f)
        assertEquals(0f, (actual.second - to).getDistance(), 1e-3f)
    }
}
