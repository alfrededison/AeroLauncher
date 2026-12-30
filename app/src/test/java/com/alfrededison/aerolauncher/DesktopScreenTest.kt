package com.alfrededison.aerolauncher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.alfrededison.aerolauncher.apps.PinnedShortcut
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.model.label
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Desktop, sắp xếp, thông báo và bảng tất cả desktop. */
class DesktopScreenTest : AeroScreenBase() {
    @Test
    fun `vuot ngang doi trang va vuot len mo menu`() {
        swipe { moveBy(Offset((-45).dp(), 0f)) }
        assertEquals("Chưa quá 50 dp", 0, model.desktop.page)
        swipe { moveBy(Offset((-60).dp(), 0f)) }
        assertEquals(1, model.desktop.page)
        assertEquals(1f, model.desktop.position, 0f)
        swipe(end = { cancel() }) { moveBy(Offset(130.dp(), 0f)) }
        assertEquals("Bị hệ thống cướp", 1, model.desktop.page)
        swipe { moveBy(Offset((-60).dp(), 0f)) }
        swipe { moveBy(Offset((-130).dp(), 0f)) }
        assertEquals("Hết trang", 2, model.desktop.page)
        assertMenu(open = false)
        swipe { moveBy(Offset(0f, 80.dp())) }
        assertMenu(open = false)
        swipe { moveBy(Offset(0f, (-80).dp())) }
        assertMenu(open = true)
    }

    @Test
    fun `cham icon thi mo, giu thi hien menu`() {
        compose.onRoot().performTouchInput { click(cell(0, 6)) }
        compose.waitForIdle()
        assertEquals(listOf(Sample.key("Google Maps")), catalog.launched)

        press(cell(0, 6))
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Chỉ đường về nhà").assertIsDisplayed()
        capture("10-giu-app")
        compose.onNodeWithText("Đổi danh mục").performClick()
        compose.onNodeWithText("Đi lại (đang chọn)").assertIsDisplayed()
        capture("10b-doi-danh-muc")
        compose.onNodeWithText("Quay lại").performClick()
        compose.onNodeWithText("Gỡ khỏi desktop").performClick()
        compose.onNodeWithText("Đã gỡ Google Maps").assertIsDisplayed()
        capture("10c-hoan-tac")
        compose.onNodeWithText("Hoàn tác").performClick()
        assertEquals(Sample.layout.items.size, model.layout.items.size)
        assertEquals("Giữ rồi nhả không được mở app", 1, catalog.launched.size)
    }

    @Test
    fun `loi tat cham thi mo, giu thi go duoc`() {
        val key = Sample.shortcut("Chrome", "passwords")
        catalog.pinnedShortcuts.value = mapOf(key to PinnedShortcut("Mật khẩu", null))
        compose.runOnUiThread {
            model.remove(item("Máy ảnh").id)
            assertTrue(model.addShortcut(key, "Tên cũ"))
        }
        compose.waitForIdle()
        val item = model.layout.items.first { it.shortcut != null }
        assertEquals(Cell(0, 2, 1, 2), item.cell)
        compose.onRoot().performTouchInput { click(cell(0, 2)) }
        assertEquals(listOf("passwords"), catalog.launchedShortcuts)
        press(cell(0, 2))
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Mật khẩu").assertIsDisplayed()
        compose.onNodeWithText("Thông tin app").assertIsDisplayed()
        capture("03c-giu-loi-tat")
        compose.onNodeWithText("Gỡ khỏi desktop").performClick()
        assertTrue(model.layout.items.none { it.shortcut != null })
    }

    @Test
    fun `giu icon roi keo di trong mot lan cham`() {
        press(cell(0, 0))
        assertNotNull(model.holdMenu)
        compose.onRoot().performTouchInput { moveBy(Offset(0f, 30.dp())) }
        compose.waitForIdle()
        assertNull("Kéo thì menu tắt", model.holdMenu)
        assertNotNull(model.lift)
        compose.onRoot().performTouchInput { moveTo(cell(0, 2)) }
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(Cell(0, 2, 1, 2), item("Điện thoại").cell)
        assertEquals(Cell(0, 0, 1, 2), item("Máy ảnh").cell)
        assertTrue(model.editing)
    }

    @Test
    fun `keo ra mep thi sang desktop ben canh`() {
        press(cell(0, 0))
        compose.onRoot().performTouchInput { moveTo(Offset(width - 4f, 640.dp())) }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(0, model.desktop.page)
        compose.mainClock.advanceTimeBy(100)
        assertEquals(1, model.desktop.page)
        compose.mainClock.advanceTimeBy(560)
        assertEquals("Đứng tiếp ở mép thì đi tiếp", 2, model.desktop.page)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(30L, item("Điện thoại").desktop)
    }

    @Test
    fun `giu widget de sap xep, chon, doi co va go`() {
        press(cell(2, 0))
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertTrue(model.editing)
        assertEquals(1L, model.selected)

        // Tay nắm phải của widget thời tiết
        compose.onRoot().performTouchInput {
            down(Offset(400.dp(), (42 + 52).dp()))
            moveBy(Offset((-100).dp(), 0f))
            up()
        }
        compose.waitForIdle()
        assertEquals(Cell(1, 0, 2, 2), model.layout.items.first { it.id == 1L }.cell)

        // Chạm nơi khác để chọn, chạm icon không mở app
        compose.onRoot().performTouchInput { click(cell(2, 8)) }
        assertEquals(3L, model.selected)
        capture("12-sap-xep")
        compose.onRoot().performTouchInput { click(cell(0, 0)) }
        assertTrue(catalog.launched.isEmpty())
        compose.onRoot().performTouchInput { click(Offset((106 - 11).dp(), (42 + 9).dp())) }
        compose.waitForIdle()
        assertTrue("Nút gỡ ở góc icon", model.layout.items.none { it.app == Sample.key("Điện thoại") })
        compose.onNodeWithText("Xong").performClick()
        assertFalse(model.editing)
    }

    @Test
    fun `trinh doc man hinh chon nhieu o khi sap xep`() {
        fun tap(name: String) = compose.onNodeWithContentDescription(name).performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnUiThread { model.startEditing() }
        tap("Điện thoại")
        tap("Máy ảnh")
        assertEquals(setOf(item("Điện thoại").id, item("Máy ảnh").id), model.selection)
        compose.onNodeWithContentDescription("Máy ảnh").assertIsSelected()
        tap("Điện thoại")
        assertEquals(setOf(item("Máy ảnh").id), model.selection)
        assertTrue("Đang sắp xếp thì không mở app", catalog.launched.isEmpty())

        compose.onNodeWithText("Xong").performClick()
        tap("Máy ảnh")
        assertEquals(listOf(Sample.key("Máy ảnh")), catalog.launched)
    }

    @Test
    fun `giu de chon nhieu o, keo ca nhom roi hoan tac`() {
        val before = model.layout
        press(cell(2, 12))
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Sắp xếp").performClick()
        compose.onNodeWithText("Giữ để chọn nhiều mục rồi kéo cùng lúc").assertIsDisplayed()
        capture("12d-goi-y-chon-nhieu")
        val phone = item("Điện thoại").id
        val camera = item("Máy ảnh").id
        compose.onRoot().performTouchInput { click(cell(0, 0)) }
        compose.onNodeWithText("Giữ để chọn nhiều mục rồi kéo cùng lúc").assertDoesNotExist()
        press(cell(0, 2))
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(setOf(phone, camera), model.selection)
        compose.onNodeWithContentDescription("Máy ảnh").assertIsSelected()
        compose.onRoot().performTouchInput { click(cell(2, 8)) }
        compose.waitForIdle()
        assertEquals(setOf(phone, camera, 3L), model.selection)
        capture("12e-chon-nhieu")
        compose.onRoot().performTouchInput { click(cell(2, 8)) }

        // Giữ một ô ngoài nhóm rồi kéo thì chỉ ô đó đi
        press(cell(0, 4))
        compose.onRoot().performTouchInput { moveBy(Offset(0f, 30.dp())) }
        assertEquals(setOf(item("MB Bank").id), model.lift!!.grabs.keys)
        compose.onRoot().performTouchInput { cancel() }
        compose.waitForIdle()
        assertNull(model.lift)
        compose.onNodeWithContentDescription("Hoàn tác").assertDoesNotExist()

        compose.onRoot().performTouchInput { click(cell(0, 0)) }
        press(cell(0, 2))
        compose.onRoot().performTouchInput { up() }
        compose.onRoot().performTouchInput {
            down(cell(0, 0))
            moveBy(Offset(0f, 40.dp()))
            moveTo(cell(0, 4))
        }
        capture("13c-keo-nhom")
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(Cell(0, 4, 1, 2), item("Điện thoại").cell)
        assertEquals(Cell(0, 6, 1, 2), item("Máy ảnh").cell)
        capture("12f-nut-hoan-tac")
        compose.onNodeWithContentDescription("Hoàn tác").performClick()
        assertEquals(before, model.layout)
        compose.onNodeWithContentDescription("Hoàn tác").assertDoesNotExist()
        assertTrue(model.editing)
    }

    /** Màn hình hẹp nhất hay gặp. Nút Hoàn tác không được ép các nút khác. */
    @Test
    @Config(qualifiers = "en-w360dp-h780dp-480dpi")
    fun `thanh nut sap xep vua man hinh hep`() {
        compose.runOnUiThread {
            model.startEditing()
            model.remove(4)
        }
        for (scale in listOf(1f, 1.3f)) {
            fontScale = scale
            compose.waitForIdle()
            capture("12g-man-hinh-hep-$scale")
            val widget = compose.onNode(hasText("Widget") and hasClickAction()).getBoundsInRoot()
            val app = compose.onNode(hasText("App") and hasClickAction()).getBoundsInRoot()
            val undo = compose.onNodeWithContentDescription("Undo").getBoundsInRoot()
            val done = compose.onNode(hasText("Done") and hasClickAction()).getBoundsInRoot()
            assertTrue("$widget $app $undo $done", widget.right <= app.left && app.right <= undo.left && undo.right <= done.left)
            for (label in listOf("Widget", "App", "Done")) assertEquals("$label, cỡ chữ $scale", 1, lines(label))
        }
    }

    private fun lines(text: String): Int {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single().lineCount
    }

    @Test
    fun `thong bao truot vao tu ben phai, vuot trai hay phai thi bay di`() {
        fun box(text: String) = compose.onNodeWithText(text).getBoundsInRoot()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { model.remove(item("Máy ảnh").id) }
        frames(4)
        val sliding = box("Đã gỡ Máy ảnh")
        capture("20-thong-bao-dang-truot")
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val rest = box("Đã gỡ Máy ảnh")
        val undo = compose.onNode(hasText("Hoàn tác") and hasClickAction()).getBoundsInRoot()
        assertEquals("Nút cách mép phải của thân 12, thân cách màn hình 8", 412f - 8 - 12, undo.right.value, .5f)
        assertEquals(44f, (undo.bottom - undo.top).value, .5f)
        assertTrue("$sliding $rest", sliding.left > rest.left && sliding.top == rest.top)
        assertTrue("Nằm dưới thanh trạng thái, ở phía trên màn hình", rest.top > 0.dp && rest.bottom < 120.dp)
        capture("20b-thong-bao")

        // Mở bảng thì thông báo vẫn ở nguyên chỗ
        start.performClick()
        compose.waitForIdle()
        assertEquals(rest, box("Đã gỡ Máy ảnh"))
        capture("20c-thong-bao-tren-start")

        // Kéo dọc hoặc nhích ngang chút xíu thì vẫn còn
        for (move in listOf(Offset(0f, 40.dp()), Offset(0f, (-40).dp()), Offset(10.dp(), 0f), Offset((-10).dp(), 0f))) {
            compose.onNodeWithText("Đã gỡ Máy ảnh").performTouchInput {
                down(center)
                moveBy(move)
                up()
            }
            compose.waitForIdle()
            assertEquals(rest, box("Đã gỡ Máy ảnh"))
        }
        // Vuốt bên nào thì bay ra bên đó, bắt đầu từ nút Hoàn tác cũng được
        for ((app, side) in listOf("Máy ảnh" to -1, "MB Bank" to 1)) {
            if (model.notice == null) compose.runOnUiThread { model.remove(item(app).id) }
            compose.waitForIdle()
            val before = box("Đã gỡ $app").left
            compose.mainClock.autoAdvance = false
            compose.onNode(hasText("Hoàn tác") and hasClickAction()).performTouchInput {
                down(center)
                repeat(4) { moveBy(Offset(side * 10.dp(), 0f)) }
                up()
            }
            assertNull(model.notice)
            frames(6)
            val leaving = box("Đã gỡ $app").left - before
            assertTrue("$app $leaving", leaving * side > 40.dp)
            compose.mainClock.autoAdvance = true
            compose.onNodeWithText("Đã gỡ $app").assertDoesNotExist()
            assertTrue("Vuốt đi không phải là hoàn tác", model.layout.items.none { it.app == Sample.key(app) })
        }

        // Không có Hoàn tác, câu dài thì xuống dòng
        compose.runOnUiThread { model.backupDone(false) }
        compose.waitForIdle()
        capture("20d-thong-bao-loi")
        compose.runOnUiThread {
            model.renameDesktop(20, "Một cái tên dài WWW")
            model.removeDesktop(20)
        }
        compose.waitForIdle()
        capture("20e-thong-bao-dau-tich")
        fontScale = 1.5f
        compose.waitForIdle()
        val long = compose.onNodeWithText("Đã xóa desktop", substring = true).getBoundsInRoot()
        assertTrue("$long", long.left >= (8 + 12 + 30).dp && long.bottom - long.top > 45.dp)
        capture("20f-thong-bao-dai")
        fontScale = 1f

        // Thông báo mới thay cái cũ
        compose.runOnUiThread {
            model.remove(item("Gmail").id)
            model.remove(item("Shopee").id)
        }
        compose.waitForIdle()
        compose.onNodeWithText("Đã gỡ Gmail").assertDoesNotExist()
        assertEquals(rest.top, box("Đã gỡ Shopee").top)
        compose.onNodeWithText("Hoàn tác").performClick()
        compose.onNodeWithText("Đã gỡ Shopee").assertDoesNotExist()
        item("Shopee")
    }

    @Test
    fun `anh sang chay qua thong bao ma khong lam mo nut hoan tac`() {
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { model.remove(item("Máy ảnh").id) }
        frames(20)
        val undo = compose.onNode(hasText("Hoàn tác") and hasClickAction()).getBoundsInRoot()
        val y = ((undo.top + undo.bottom).toPx() / 2).toInt()
        // Sát mép trái bên trong nút, và trên mặt kính ngay cạnh nút
        val button = (undo.left.toPx() + 6.dp()).toInt()
        val glass = (undo.left.toPx() - 4.dp()).toInt()
        val shots = List(14) {
            frames(7)
            val shot = capture("20g-anh-sang")
            shot.getColor(glass, y).luminance() to shot.getColor(button, y).luminance()
        }
        val (glasses, buttons) = shots.unzip()
        assertTrue("Ánh sáng đi qua: $glasses", glasses.max() - glasses.min() > .08f)
        assertTrue("Nút luôn sáng rõ: $buttons", buttons.min() > .8f && buttons.max() - buttons.min() < .05f)
        assertTrue("Nút tách hẳn khỏi nền: $shots", shots.all { (glass, button) -> (button + .05f) / (glass + .05f) > 2.5f })
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun `giu cho trong thi hien menu desktop`() {
        press(cell(2, 12))
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Thêm widget").assertIsDisplayed()
        capture("09-giu-cho-trong")
        compose.onRoot().performTouchInput { click(Offset(20.dp(), 60.dp())) }
        assertNull(model.holdMenu)
        assertTrue("Chạm ra ngoài chỉ đóng menu", catalog.launched.isEmpty())
        press(cell(2, 12))
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Thêm app").performClick()
        compose.onNodeWithText("Chạm app để thêm vào desktop Chính").assertIsDisplayed()
        capture("09b-them-app")
    }

    @Test
    fun `xem tat ca desktop`() {
        compose.onNodeWithContentDescription("Xem tất cả desktop").performClick()
        compose.waitForIdle()
        capture("04-tat-ca")
        val first = compose.onNodeWithContentDescription("Mở desktop Chính")
        val second = compose.onNodeWithContentDescription("Mở desktop Công việc").getBoundsInRoot()
        first.performTouchInput {
            down(center)
            moveBy(Offset(40.dp(), 0f))
        }
        val from = first.getBoundsInRoot()
        first.performTouchInput {
            moveBy(Offset(second.left.toPx() - from.left.toPx(), 0f))
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf(20L, 10L, 30L), model.layout.desktops.map { it.id })
        assertTrue("Kéo thì không mở desktop", model.overview)

        compose.onNodeWithContentDescription("Đổi tên Giải trí").performClick()
        compose.onNodeWithText("Giải trí").performTextReplacement("Nhà")
        compose.onNodeWithText("Nhà").performImeAction()
        assertEquals("Nhà", model.layout.desktops[2].name)
        compose.onNodeWithText("Thêm desktop").performClick()
        assertEquals("Desktop 4", model.layout.desktops[3].name)
        capture("04b-bon-desktop")
        compose.onNodeWithContentDescription("Xóa desktop Nhà").performClick()
        compose.onNodeWithText("Đã xóa desktop Nhà").assertIsDisplayed()
        compose.onNodeWithContentDescription("Mở desktop Desktop 4").performClick()
        compose.waitForIdle()
        assertFalse(model.overview)
        assertEquals(2, model.desktop.page)
        compose.onNodeWithText("Desktop trống. Giữ vào chỗ trống để thêm app hoặc widget.").assertIsDisplayed()
        capture("01b-desktop-trong")
    }
}
