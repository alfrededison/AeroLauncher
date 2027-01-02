package com.alfrededison.aerolauncher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.alfrededison.aerolauncher.data.Backup
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.model.DropZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Thư mục trên desktop. */
class FolderScreenTest : AeroScreenBase() {
    private fun names() = model.layout.items.single { it.folder != null }.contents.map(model::labelOf)

    /** Thư mục nằm trên cùng, còn icon hay widget trùng tên có thể ở ngay dưới hoặc ở desktop khác. */
    private fun inFolder(name: String) = compose.onAllNodesWithContentDescription(name).onLast()

    /** Kéo icon ở ô [from] tới ô [to], giữ yên ở đó rồi thả. */
    private fun gather(from: Offset, to: Offset) {
        press(from)
        compose.onRoot().performTouchInput { moveTo(to) }
        compose.mainClock.advanceTimeBy(520)
        compose.waitForIdle()
        assertEquals(DropZone.Folder, model.dropZone)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    @Test
    fun `giu yen tren icon khac thi thanh thu muc, tha nhanh thi doi cho`() {
        press(cell(0, 0))
        compose.onRoot().performTouchInput { moveTo(cell(0, 2)) }
        compose.mainClock.advanceTimeBy(300)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertTrue("Chưa giữ đủ lâu", model.layout.items.none { it.folder != null })
        assertEquals(Cell(0, 2, 1, 2), item("Điện thoại").cell)

        press(cell(0, 0))
        compose.onRoot().performTouchInput { moveTo(cell(0, 2)) }
        compose.mainClock.advanceTimeBy(520)
        compose.waitForIdle()
        capture("21-keo-vao-thu-muc")
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(listOf("Điện thoại", "Máy ảnh"), names())
        gather(cell(0, 4), cell(0, 2))
        gather(cell(0, 6), cell(0, 2))
        gather(cell(0, 8), cell(0, 2))
        assertEquals(listOf("Điện thoại", "Máy ảnh", "MB Bank", "Google Maps", "Gmail"), names())
        compose.onNodeWithText("Xong").performClick()
        compose.runOnUiThread {
            model.dismissNotice()
            badges.set("Gmail" to 4)
        }
        compose.waitForIdle()
        capture("21b-thu-muc-tren-desktop")
    }

    @Test
    fun `hoan tac trong luc dang giu tren icon khac`() {
        compose.runOnUiThread { model.remove(item("Cài đặt").id) }
        press(cell(0, 0))
        compose.onRoot().performTouchInput { moveTo(cell(0, 2)) }
        compose.runOnUiThread { model.undo() }
        compose.mainClock.advanceTimeBy(2000)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(Sample.layout.items.toSet(), model.layout.items.toSet())
    }

    @Test
    fun `mo thu muc, doi ten, mo app va dua ra ngoai`() {
        gather(cell(0, 0), cell(0, 2))
        gather(cell(0, 4), cell(0, 2))
        gather(cell(0, 6), cell(0, 2))
        gather(cell(0, 8), cell(0, 2))
        compose.onNodeWithText("Xong").performClick()
        compose.runOnUiThread { model.dismissNotice() }
        compose.onRoot().performTouchInput { click(cell(0, 2)) }
        compose.waitForIdle()
        assertNotNull(model.openFolder)
        capture("22-mo-thu-muc")

        compose.onNodeWithContentDescription("Đổi tên Thư mục").performClick()
        compose.waitForIdle()
        capture("22b-doi-ten-thu-muc")
        compose.onNodeWithContentDescription("Đổi tên Thư mục").performTextReplacement("Mỗi ngày")
        compose.onNodeWithContentDescription("Đổi tên Thư mục").performImeAction()
        compose.onNodeWithContentDescription("Đổi tên Mỗi ngày").assertIsDisplayed()

        // Giữ app có lối tắt để menu dài nhất
        inFolder("Google Maps").performTouchInput { longClick() }
        compose.waitForIdle()
        capture("22c-giu-app-trong-thu-muc")
        compose.onNodeWithText("Đưa ra desktop").performClick()
        compose.waitForIdle()
        assertNull(model.openFolder)
        assertTrue(model.editing)
        assertEquals(listOf("Máy ảnh", "Điện thoại", "MB Bank", "Gmail"), names())
        item("Google Maps")
        compose.onNodeWithText("Xong").performClick()

        compose.onRoot().performTouchInput { click(cell(0, 2)) }
        compose.waitForIdle()
        inFolder("Gmail").performClick()
        assertEquals(listOf(Sample.key("Gmail")), catalog.launched)
        assertNull(model.openFolder)

        // Chạm ra ngoài thì đóng, giữ thì có menu
        compose.onRoot().performTouchInput { click(cell(0, 2)) }
        compose.waitForIdle()
        compose.onRoot().performTouchInput { click(Offset(20.dp(), 60.dp())) }
        compose.waitForIdle()
        assertNull(model.openFolder)
        press(cell(0, 2))
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        compose.onNodeWithText("4 mục").assertIsDisplayed()
        capture("22d-giu-thu-muc")
        compose.onNodeWithText("Gỡ khỏi desktop").performClick()
        compose.onNodeWithText("Đã gỡ Mỗi ngày").assertIsDisplayed()
        compose.onNodeWithText("Hoàn tác").performClick()
        assertEquals(4, names().size)
    }

    @Test
    fun `thu muc nhieu app thi cuon`() {
        compose.runOnUiThread {
            val many = Sample.apps().take(30).map { ItemContent.App(it.key) }
            val backup = model.layout.copy(
                items = model.layout.items.map {
                    if (it == item("Máy ảnh")) it.copy(content = ItemContent.Folder("Nhiều", many)) else it
                },
            )
            model.restore(Backup.write(backup))
            model.dismissNotice()
            model.open(model.layout.items.single { it.folder != null })
        }
        compose.waitForIdle()
        capture("22e-thu-muc-nhieu-app")
        val last = Sample.apps()[29].label
        compose.onNodeWithContentDescription("Đổi tên Nhiều").assertIsDisplayed()
        repeat(4) {
            compose.onRoot().performTouchInput {
                down(Offset(centerX, 560.dp()))
                moveBy(Offset(0f, (-100).dp()))
                moveBy(Offset(0f, (-200).dp()))
                up()
            }
            compose.waitForIdle()
        }
        inFolder(last).assertIsDisplayed()
        capture("22f-thu-muc-cuon")
        assertNotNull("Cuộn thì không đóng", model.openFolder)
    }

    /** Bốn app trong thư mục ở ô (0, 2), đang mở. */
    private fun openFour() {
        for (row in listOf(0, 4, 6)) gather(cell(0, row), cell(0, 2))
        compose.onNodeWithText("Xong").performClick()
        compose.runOnUiThread { model.dismissNotice() }
        compose.onRoot().performTouchInput { click(cell(0, 2)) }
        compose.waitForIdle()
        assertEquals(listOf("Máy ảnh", "Điện thoại", "MB Bank", "Google Maps"), names())
    }

    private fun middle(name: String) = center(inFolder(name).getBoundsInRoot())

    private fun dragTo(at: Offset) {
        compose.onRoot().performTouchInput { moveTo(at) }
        compose.waitForIdle()
    }

    private fun drop() {
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    @Test
    fun `keo app trong thu muc de doi cho`() {
        openFour()
        val first = middle("Máy ảnh")
        val third = middle("MB Bank")
        press(first)
        assertNotNull("Giữ yên thì có menu", model.holdMenu)
        dragTo(third)
        assertNull(model.holdMenu)
        capture("24-doi-cho-trong-thu-muc")
        drop()
        assertEquals(listOf("Điện thoại", "MB Bank", "Máy ảnh", "Google Maps"), names())
        assertEquals(third, middle("Máy ảnh"))
        assertNotNull("Vẫn mở để đổi chỗ tiếp", model.openFolder)
        assertFalse(model.editing)

        // Giữ rồi nhấc tay thì menu vẫn ở đó
        press(first)
        drop()
        assertNotNull(model.holdMenu)
        back()
        // Kéo lên tiêu đề rồi về chỗ cũ
        press(first)
        dragTo(first - Offset(0f, 70.dp()))
        dragTo(third)
        dragTo(first)
        drop()
        assertEquals(listOf("Điện thoại", "MB Bank", "Máy ảnh", "Google Maps"), names())
        val actions = inFolder("MB Bank").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnUiThread { actions.single { it.label == "Đưa lên trước" }.action() }
        compose.waitForIdle()
        assertEquals(listOf("MB Bank", "Điện thoại", "Máy ảnh", "Google Maps"), names())
    }

    @Test
    fun `keo app tu thu muc ra ngoai`() {
        openFour()
        val before = model.layout
        // Hệ thống lấy mất thao tác thì app vẫn ở trong thư mục
        press(middle("Điện thoại"))
        dragTo(cell(0, 0))
        assertTrue(model.isPulling)
        compose.onRoot().performTouchInput { cancel() }
        compose.waitForIdle()
        assertFalse(model.isPulling)
        assertEquals(before, model.layout)
        compose.onNodeWithText("Xong").performClick()

        compose.onRoot().performTouchInput { click(cell(0, 2)) }
        compose.waitForIdle()
        press(middle("Điện thoại"))
        dragTo(cell(0, 0))
        assertNull(model.openFolder)
        capture("24b-keo-ra-khoi-thu-muc")
        compose.onNodeWithText("Ghim taskbar").assertIsDisplayed()
        compose.onNodeWithText("Gỡ khỏi thư mục").assertIsDisplayed()
        drop()
        assertEquals(Cell(0, 0, 1, 2), item("Điện thoại").cell)
        assertEquals(listOf("Máy ảnh", "MB Bank", "Google Maps"), names())
        // Thả xong thì desktop nhận chạm lại như thường
        compose.onNodeWithText("Xong").performClick()
        compose.onRoot().performTouchInput { click(cell(0, 0)) }
        compose.waitForIdle()
        assertEquals(listOf(Sample.key("Điện thoại")), catalog.launched)
    }

    @Test
    fun `keo app tu thu muc sang desktop khac va sang icon khac`() {
        openFour()
        press(middle("Máy ảnh"))
        dragTo(cell(0, 8))
        compose.mainClock.advanceTimeBy(520)
        compose.waitForIdle()
        assertEquals(DropZone.Folder, model.dropZone)
        drop()
        val folders = model.layout.items.mapNotNull { it.folder?.contents?.map(model::labelOf) }
        assertEquals(setOf(listOf("Điện thoại", "MB Bank", "Google Maps"), listOf("Gmail", "Máy ảnh")), folders.toSet())
        compose.onNodeWithText("Xong").performClick()

        val page = model.desktop.page
        compose.onRoot().performTouchInput { click(cell(0, 2)) }
        compose.waitForIdle()
        press(middle("MB Bank"))
        dragTo(Offset(409.dp(), 400.dp()))
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        assertEquals(page + 1, model.desktop.page)
        dragTo(cell(1, 4))
        drop()
        assertEquals(model.layout.desktops[page + 1].id, item("MB Bank").desktop)
    }

    @Test
    fun `keo toi mep thu muc thi luoi tu cuon`() {
        val many = Sample.apps().take(30).map { ItemContent.App(it.key) }
        compose.runOnUiThread {
            val items = model.layout.items.map { if (it == item("Máy ảnh")) it.copy(content = ItemContent.Folder("Nhiều", many)) else it }
            model.restore(Backup.write(model.layout.copy(items = items)))
            model.dismissNotice()
            model.open(model.layout.items.single { it.folder != null })
        }
        compose.waitForIdle()
        val names = names()
        press(middle(names[0]))
        val second = middle(names[1])
        dragTo(second)
        assertEquals("Lưới không nhảy theo ô đầu tiên", second, middle(names[0]))
        val title = compose.onNodeWithContentDescription("Đổi tên Nhiều").getBoundsInRoot()
        val low = Offset(200.dp(), (title.bottom.value.toInt() + 92 * 9 / 2 - 10).dp())
        compose.onRoot().performTouchInput { moveTo(low) }
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
        capture("24c-keo-toi-mep-duoi")
        drop()
        val at = names().indexOf(names[0])
        assertTrue("Tới hàng cuối: $at", at >= 28)
        assertEquals(30, names().size)
    }
}
