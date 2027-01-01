package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alfrededison.aerolauncher.data.LetterOrder
import com.alfrededison.aerolauncher.layout.PinPlace
import com.alfrededison.aerolauncher.model.SettingsTab
import com.alfrededison.aerolauncher.model.StartGroup
import com.alfrededison.aerolauncher.model.label
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Menu Start và tìm app. */
class StartMenuTest : AeroScreenBase() {
    @Test
    fun `cham Start de mo va dong menu`() {
        assertMenu(open = false)
        start.performClick()
        assertMenu(open = true)
        start.performClick()
        assertMenu(open = false)
        start.performSemanticsAction(SemanticsActions.OnClick)
        assertMenu(open = true)
        compose.onRoot().performTouchInput { click(Offset(centerX, 60.dp())) }
        assertMenu(open = false)
        start.performClick()
        back()
        assertMenu(open = false)
        back()
        assertFalse("Back không được thoát launcher", compose.activity.isFinishing)
    }

    @Test
    fun `giu Start roi truot thi khong mo gi`() {
        compose.onRoot().performTouchInput {
            down(center(start.getBoundsInRoot()))
            moveBy(Offset(10.dp(), (-30).dp()))
        }
        compose.mainClock.advanceTimeBy(500)
        assertMenu(open = false)
        compose.onRoot().performTouchInput {
            moveBy(Offset(0f, (-200).dp()))
            up()
        }
        assertMenu(open = false)
        assertTrue(catalog.launched.isEmpty())
    }

    @Test
    fun `bam chu cai de tim`() {
        start.performClick()
        capture("05-start")
        letter('E').assertIsNotEnabled()
        letter('M').performClick()
        letter('T').performClick()
        compose.onNodeWithText("Máy tính").assertIsDisplayed()
        assertEquals(1, model.start.rows.size)
        compose.onNodeWithContentDescription("Xóa một chữ").performClick()
        assertEquals("M", model.start.query)
        capture("05b-bam-chu")
        compose.onNodeWithText("MB Bank").performClick()
        assertEquals(listOf(Sample.key("MB Bank")), catalog.launched)
    }

    @Test
    fun `go de tim va Enter mo ket qua tot nhat`() {
        start.performClick()
        val field = compose.onNodeWithContentDescription("Tìm app theo tên")
        field.performTextInput("ytb")
        compose.onNodeWithText("YouTube").assertIsDisplayed()
        capture("07-go-tat")
        field.performTextReplacement("qqq")
        compose.onNodeWithText("Không có app nào khớp. Xóa bớt chữ rồi thử lại.").assertIsDisplayed()
        capture("07b-khong-khop")
        field.performTextReplacement("ytb")
        field.performImeAction()
        assertEquals(listOf(Sample.key("YouTube")), catalog.launched)
    }

    @Test
    fun `chon nhom va giu app trong danh sach`() {
        start.performClick()
        compose.runOnUiThread { model.unpin(Sample.key("Chrome")) }
        compose.onNodeWithText("Tài chính").performClick()
        compose.onNodeWithText("Techcombank").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Ghim vào taskbar").performClick()
        assertEquals(Sample.key("Techcombank"), model.layout.pins.last())
        assertMenu(open = true)
        compose.onNodeWithText("Đã ghim Techcombank").assertIsDisplayed()
        compose.onNodeWithText("Hoàn tác").performClick()
        assertEquals(1, model.layout.pins.size)

        compose.onNodeWithText("Techcombank").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Ghim vào menu Start").performClick()
        compose.onNodeWithText("Hay dùng").performClick()
        compose.waitForIdle()
        capture("05c-ghim-start")
        assertTrue(top("Techcombank") < top("Zalo"))
    }

    @Test
    fun `tim thi khung giu nguyen co, ket qua tran het chieu ngang`() {
        start.performClick()
        compose.waitForIdle()
        val letterA = letter('A').getBoundsInRoot()
        val group = compose.onNodeWithText("Hay dùng").getBoundsInRoot()
        val app = compose.onNodeWithText("Zalo").getBoundsInRoot()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { model.start.tapLetter('M') }
        frames(5)
        assertEquals("Cột nhóm mờ đi tại chỗ", group, compose.onNodeWithText("Hay dùng").getBoundsInRoot())
        assertEquals("Danh sách cũ mờ đi tại chỗ", app, compose.onNodeWithText("Zalo").getBoundsInRoot())
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onAllNodesWithText("Hay dùng").assertCountEquals(0)
        assertEquals(letterA, letter('A').getBoundsInRoot())
        val count = model.start.rows.size
        val header = compose.onNodeWithText("Ứng dụng ($count)")
        header.assertIsDisplayed()
        assertTrue("Tiêu đề ở trên kết quả", header.getBoundsInRoot().top < top(model.start.rows.last().app.label))
        capture("05d-ket-qua")

        // Tốt nhất ở trên cùng, sát tiêu đề
        compose.runOnUiThread { model.change(model.settings.copy(bestAtBottom = false)) }
        compose.waitForIdle()
        val best = model.start.rows.first().app.label
        assertTrue(model.start.rows.drop(1).all { top(best) < top(it.app.label) })
        capture("05e-ket-qua-tren-dau")

        compose.onNodeWithContentDescription("Xóa một chữ").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Hay dùng").assertIsDisplayed()
    }

    @Test
    fun `go them chu thi ket qua mo dan tai cho, khong truot`() {
        start.performClick()
        compose.runOnUiThread { model.start.type("m") }
        compose.waitForIdle()
        val kept = iconPixel("Máy ảnh")
        val gone = iconPixel("Messenger")
        val before = capture("05g-truoc")

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { model.start.type("ma") }
        frames(5)
        val between = capture("05g-giua-chung")
        val moved = top("Máy tính")
        compose.mainClock.autoAdvance = true
        val after = capture("05g-sau")

        assertEquals("App đổi chỗ hiện ngay ở chỗ mới", top("Máy tính"), moved)
        val colors = listOf(before, between, after).map { it.getPixel(gone.first, gone.second) }
        assertEquals("Icon đang mờ dần", 3, colors.distinct().size)
        assertEquals("App giữ nguyên chỗ thì đứng yên", before.getPixel(kept.first, kept.second), between.getPixel(kept.first, kept.second))
    }

    @Test
    fun `xoa het chu thi ket qua mo di deu, khong chop`() {
        start.performClick()
        compose.runOnUiThread { model.start.type("m") }
        compose.waitForIdle()
        val (x, y) = iconPixel("Messenger")
        fun shot(name: String) = capture(name).getPixel(x, y)
        val full = shot("05h-truoc")
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { model.start.type("") }
        frames(4)
        val first = shot("05h-bat-dau-mo")
        frames(5)
        val empty = shot("05h-giua-chung")
        compose.mainClock.autoAdvance = true
        assertTrue("Khung đầu còn gần nguyên", distance(first, full) < distance(first, empty))
    }

    private fun distance(a: Int, b: Int) =
        listOf(Color::red, Color::green, Color::blue).sumOf { channel -> abs(channel(a) - channel(b)) }

    /** Một điểm nằm trên nền icon của dòng kết quả, tránh hình ở giữa. */
    private fun iconPixel(app: String): Pair<Int, Int> {
        val row = compose.onNodeWithText(app).getBoundsInRoot()
        return (row.left + 9.dp).toPx().toInt() to ((row.top + row.bottom) / 2).toPx().toInt()
    }

    @Test
    fun `app moi cai co quang sang toi khi mo`() {
        start.performClick()
        compose.runOnUiThread {
            now += 10_000
            catalog.apps.value = Sample.apps(mapOf("Tài liệu" to now - 2, "Netflix" to now - 1))
        }
        compose.onNodeWithContentDescription("Netflix, mới cài").assertIsDisplayed()
        compose.onNodeWithContentDescription("Tài liệu, mới cài").assertIsDisplayed()
        compose.onNodeWithContentDescription("Giải trí, có app mới").assertIsDisplayed()
        compose.onNodeWithContentDescription("Tất cả, có app mới").assertIsDisplayed()
        compose.onNodeWithContentDescription("Hay dùng, có app mới").assertDoesNotExist()
        assertTrue(top("Spotify") < top("Netflix") && top("Netflix") < top("Tài liệu") && top("Tài liệu") < top("Zalo"))
        capture("22b-app-moi")

        compose.onNodeWithText("Công việc").performClick()
        compose.onNodeWithContentDescription("Công việc, có app mới").assertDoesNotExist()
        compose.onNodeWithContentDescription("Tài liệu, mới cài").assertIsDisplayed()
        capture("22c-nhom-co-app-moi")
        compose.runOnUiThread { model.start.type("net") }
        compose.waitForIdle()
        capture("22d-tim-app-moi")
        compose.onNodeWithContentDescription("Netflix, mới cài").performClick()
        assertEquals(listOf(Sample.key("Netflix")), catalog.launched)

        start.performClick()
        compose.onNodeWithContentDescription("Netflix, mới cài").assertDoesNotExist()
        compose.onNodeWithContentDescription("Giải trí, có app mới").assertDoesNotExist()
        compose.runOnUiThread {
            model.openSettings()
            model.settingsTab = SettingsTab.Search
        }
        val switch = compose.onNodeWithContentDescription("Làm nổi app mới cài")
        switch.assertIsOn()
        compose.onNodeWithText("Tới khi mở lần đầu hoặc hết 7 ngày").assertIsDisplayed()
        capture("22e-cai-dat")
        switch.performClick()
        start.performClick()
        compose.onNodeWithContentDescription("Tài liệu, mới cài").assertDoesNotExist()
    }

    /** Các hàng điểm ảnh có màu của chữ "Mới cài" trong dòng của [app], tính từ đỉnh dòng. */
    private fun labelLines(shot: Bitmap, app: String): List<Int> {
        val row = compose.onNodeWithText(app).getBoundsInRoot()
        val top = row.top.toPx().toInt()
        return (top until row.bottom.toPx().toInt()).filter { y ->
            (row.left.toPx().toInt() until row.right.toPx().toInt()).any { distance(shot.getPixel(it, y), 0xFFFFD978.toInt()) < 12 }
        }.map { it - top }
    }

    @Test
    fun `app moi cai co chu Moi cai duoi ten, co chu lon van du cho`() {
        now += 10_000
        compose.runOnUiThread { catalog.apps.value = Sample.apps(mapOf("Netflix" to now - 1)).onEach { it.icon = null } }
        start.performClick()
        val normal = labelLines(capture("22i-moi-cai-1.0"), "Netflix")
        assertTrue("Có chữ dưới tên", normal.isNotEmpty() && normal.first() > 24.dp())
        assertTrue("App cũ không có", labelLines(capture("22i-moi-cai-1.0"), "Zalo").isEmpty())
        val height = compose.onNodeWithText("Netflix").getBoundsInRoot().run { bottom - top }
        assertEquals("Dòng cao như các dòng khác", compose.onNodeWithText("Zalo").getBoundsInRoot().run { bottom - top }, height)
        for (scale in listOf(1.3f, 2f)) {
            compose.runOnUiThread { fontScale = scale }
            compose.waitForIdle()
            val large = labelLines(capture("22i-moi-cai-$scale"), "Netflix")
            assertEquals("Cỡ chữ $scale", normal.run { last() - first() } * scale, (large.last() - large.first()).toFloat(), 4f)
        }
        compose.onAllNodesWithText("Mới cài").assertCountEquals(0)
    }

    @Test
    fun `ten app moi cai in dam trong danh sach, khi tim thi khong`() {
        now += 10_000
        compose.runOnUiThread { catalog.apps.value = Sample.apps(mapOf("Techcombank" to now - 1)) }
        start.performClick()
        fun weight(app: String) = textLayout(app).layoutInput.style.fontWeight
        assertEquals(FontWeight.SemiBold, weight("Techcombank"))
        assertEquals(FontWeight.Normal, weight("Zalo"))
        compose.runOnUiThread { model.start.type("tech") }
        compose.waitForIdle()
        assertEquals("Để chữ khớp nổi hơn phần còn lại", FontWeight.Normal, weight("Techcombank"))
    }

    @Test
    fun `khi tim van co chu Moi cai`() {
        now += 10_000
        compose.runOnUiThread { catalog.apps.value = Sample.apps(mapOf("Shopee" to now - 1)).onEach { it.icon = null } }
        start.performClick()
        compose.runOnUiThread { model.start.type("s") }
        compose.waitForIdle()
        val shot = capture("22j-tim-moi-cai")
        assertTrue("App mới có chữ dưới tên", labelLines(shot, "Shopee").isNotEmpty())
        assertTrue("App cũ không có", labelLines(shot, "Spotify").isEmpty())
    }

    private fun brightness(color: Int) = Color.red(color) + Color.green(color) + Color.blue(color)

    /** Các nhóm không hiện đủ tên. */
    private fun cutGroups() = StartGroup.entries.map { model.nameOf(it) }
        .filter { textLayout(it).run { hasVisualOverflow || isLineEllipsized(0) } }

    @Test
    fun `cham khong lam mat chu khi co chu lon`() {
        start.performClick()
        now += 10_000
        for (scale in listOf(1f, 1.15f, 1.3f)) {
            compose.runOnUiThread {
                fontScale = scale
                catalog.apps.value = Sample.apps()
            }
            compose.waitForIdle()
            val before = cutGroups()
            compose.runOnUiThread { catalog.apps.value = Sample.apps().map { it.label to now - 1 }.let { Sample.apps(it.toMap()) } }
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Mua sắm, có app mới").assertIsDisplayed()
            capture("22h-co-chu-$scale")
            assertEquals("Cỡ chữ $scale", before, cutGroups())
        }
    }

    @Test
    @Config(qualifiers = "vi-w360dp-h640dp-480dpi")
    fun `app cai xong khi menu dang mo thi hien ngay tren dau`() {
        compose.runOnUiThread { for (app in listOf("YouTube", "Spotify")) model.unpin(Sample.key(app), PinPlace.Start) }
        start.performClick()
        compose.waitForIdle()
        val first = top(model.start.rows.first().app.label)
        now += 10_000
        compose.runOnUiThread { catalog.apps.value = Sample.apps(mapOf("Netflix" to now - 1)) }
        compose.waitForIdle()
        assertEquals(first, top("Netflix"))
    }

    @Test
    fun `quang sang chi nam ngoai icon`() {
        // Icon trong suốt, để thấy ngay nếu quầng sáng lọt vào bên trong
        fun apps(installed: Map<String, Long>) = Sample.apps(installed).onEach { it.icon = null }
        fun shot(name: String, installed: Map<String, Long>): Bitmap {
            compose.runOnUiThread { catalog.apps.value = apps(installed) }
            return capture(name)
        }
        start.performClick()
        compose.onNodeWithText("Công việc").performClick()
        now += 10_000
        val plain = shot("22f-khung-trong", emptyMap())
        val lit = shot("22g-khung-trong-sang", mapOf("Tài liệu" to now - 1))
        val row = compose.onNodeWithText("Tài liệu").getBoundsInRoot()
        val x = (row.left + 25.dp).toPx().toInt()
        fun change(down: Int): Int {
            val y = (row.top + down.dp).toPx().toInt()
            return distance(plain.getPixel(x, y), lit.getPixel(x, y))
        }
        assertTrue("Sáng ngay trên icon", change(4) > 100)
        val rim = ((row.top + 6.dp).toPx() + 1).toInt()
        assertTrue("Viền icon sáng hơn", brightness(lit.getPixel(x, rim)) > brightness(plain.getPixel(x, rim)) + 60)

        val all = compose.onNodeWithText("Tất cả").getBoundsInRoot()
        val dot = (all.right - 15.dp).toPx().toInt() to ((all.top + all.bottom) / 2).toPx().toInt()
        assertNotEquals(0xFFE4F5FF.toInt(), plain.getPixel(dot.first, dot.second))
        assertEquals("Chấm ở cuối dòng", 0xFFE4F5FF.toInt(), lit.getPixel(dot.first, dot.second))
        for (down in listOf(8, 12, 24, 36, 40)) assertEquals("Bên trong icon giữ nguyên, cách đỉnh dòng $down dp", 0, change(down))
    }

    @Test
    fun `doi bang chu cai giua ABC va QWERTY`() {
        start.performClick()
        assertTrue(leftOf('A') < leftOf('S') || top("A") < top("S"))
        val corner = compose.onNodeWithContentDescription("Xếp chữ theo bàn phím QWERTY")
        val before = corner.getBoundsInRoot()
        corner.performClick()
        compose.waitForIdle()
        assertEquals(LetterOrder.Qwerty, model.settings.letterOrder)
        capture("05f-qwerty")
        val rows = LetterOrder.Qwerty.rows.map { row -> row.uppercase().map { top("$it") }.distinct() }
        assertEquals("Mỗi hàng nằm trên một đường", listOf(1, 1, 1), rows.map { it.size })
        assertTrue(rows[0][0] < rows[1][0] && rows[1][0] < rows[2][0])
        for (row in LetterOrder.Qwerty.rows) assertEquals(row.uppercase().toList(), row.uppercase().toList().sortedBy(::leftOf))
        val back = compose.onNodeWithContentDescription("Xếp chữ theo ABC")
        assertEquals("Nút vẫn ở góc dưới phải", before.right, back.getBoundsInRoot().right)
        assertEquals(before.bottom, back.getBoundsInRoot().bottom)

        letter('M').performClick()
        back.assertDoesNotExist()
        compose.onNodeWithContentDescription("Xóa một chữ").performClick()
        back.performClick()
        assertEquals(LetterOrder.Abc, model.settings.letterOrder)
    }

    @Test
    @Config(qualifiers = "en-w412dp-h869dp-480dpi")
    fun `giao dien tieng Anh`() {
        badges.set("Shopee" to 1, "MB Bank" to 3)
        compose.runOnUiThread { history.keep(true) }
        waitFor { history.on }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Shopee, 1 notification").assertIsDisplayed()
        compose.onNodeWithContentDescription("MB Bank, 3 notifications").assertIsDisplayed()
        compose.onNodeWithContentDescription("Open app list").performClick()
        compose.onNodeWithText("Frequent").assertIsDisplayed()
        capture("20-en-start")
        letter('M').performClick()
        capture("20b-en-tim")
        press(center("MB Bank"))
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Pin to Start menu").assertIsDisplayed()
        capture("20c-en-giu-app")
        for ((index, tab) in SettingsTab.entries.withIndex()) {
            compose.runOnUiThread {
                model.openSettings()
                model.settingsTab = tab
            }
            capture("21-en-cai-dat-$index")
        }
        compose.runOnUiThread {
            catalog.apps.value = Sample.apps(unsure = unsure)
            model.settingsTab = SettingsTab.Search
        }
        compose.onNodeWithText("11 uncategorized apps").assertIsDisplayed()
        capture("21-en-cai-dat-chua-ro")
        compose.runOnUiThread { model.openSort(Sample.key("Be")) }
        compose.onNodeWithText("1 app selected").assertIsDisplayed()
        capture("21b-en-sap-xep")
        compose.runOnUiThread { model.openWidgets() }
        compose.onNodeWithText("Performance").assertIsDisplayed()
        compose.onNodeWithText("Thời tiết").performClick()
        compose.onNodeWithText("3 × 1 cells").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "fr-w412dp-h869dp-480dpi")
    fun `ngon ngu chua dich thi dung tieng Anh`() {
        compose.onNodeWithContentDescription("Open app list").assertIsDisplayed()
    }
}
