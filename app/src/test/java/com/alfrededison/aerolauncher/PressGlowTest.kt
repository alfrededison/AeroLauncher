package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import com.alfrededison.aerolauncher.badges.BadgeOwner
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.history.HistoryNote
import com.alfrededison.aerolauncher.model.SettingsTab
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** Nút và mục sáng lên khi bấm, và nhấp nháy khi chờ màn hình của hệ thống. */
class PressGlowTest : AeroScreenBase() {
    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())

    private fun Bitmap.brightness(at: Offset): Int {
        val pixel = getPixel(at.x.roundToInt(), at.y.roundToInt())
        return Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)
    }

    /** Đặt tay ở [finger] thì chỗ [seen] sáng lên, nhấc tay thì trở lại như cũ. */
    private fun assertGlows(name: String, finger: Offset, seen: Offset) {
        val before = capture("$name-truoc").brightness(seen)
        compose.onRoot().performTouchInput { down(finger) }
        compose.mainClock.advanceTimeBy(Tokens.Press.RISE_MS * 3L)
        assertTrue("$name phải sáng lên", capture(name).brightness(seen) > before + 40)
        compose.onRoot().performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(Tokens.Press.FADE_MS * 2L)
        assertEquals("$name phải tắt", before, capture("$name-sau").brightness(seen))
    }

    private fun openBackup() {
        compose.runOnUiThread {
            model.openSettings()
            model.settingsTab = SettingsTab.Desktop
        }
        compose.waitForIdle()
    }

    private fun SemanticsNodeInteraction.assertWaiting(waiting: Boolean) = assert(
        if (waiting) SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Đang mở…")
        else SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription),
    )

    @Test
    fun `icon tren desktop, nut Start va nut trong cai dat deu sang khi bam`() {
        // Ngay ngoài góc trên của icon, nơi chỉ có quầng sáng
        val icon = cell(0, 0)
        assertGlows("40-sang-icon", icon, Offset(icon.x, (42 + Tokens.Desktop.iconTop.value.toInt() - 3).dp()))

        val orb = center(start.getBoundsInRoot())
        assertGlows("41-sang-nut-start", orb, orb + Offset(0f, 15.dp()))

        openBackup()
        val backup = button("Sao lưu").getBoundsInRoot()
        assertGlows("42-sang-nut-sao-luu", center(backup), Offset((backup.left.toPx() + backup.right.toPx()) / 2, backup.top.toPx() - 2.dp()))

        openSort()
        val app = compose.onNodeWithText("Claude").getBoundsInRoot()
        assertGlows("44-sang-o-sap-xep", center(app), Offset(center(app).x, (app.top + Tokens.SortSheet.iconTop).toPx() - 3.dp()))
    }

    /** Đặt tay giữa [node] thì quầng sáng hiện ngay ngoài mép trên của nó. */
    private fun assertGlows(name: String, node: SemanticsNodeInteraction) {
        val box = node.getBoundsInRoot()
        assertGlows(name, center(box), Offset(center(box).x, box.top.toPx() - 2.dp()))
    }

    @Test
    fun `nut go va nut chinh sua widget sang khi bam`() {
        compose.runOnUiThread { model.startEditing(1) }
        compose.waitForIdle()
        val reach = Offset(0f, (-16).dp())
        // Widget thời tiết nằm từ cột 1 tới hết cột 3, thụt vào 5 dp mỗi phía
        val inset = Tokens.Grid.widgetInset.value.toInt()
        val remove = Offset((406 - inset - 12).dp(), (42 + inset + 8).dp())
        val configure = Offset((106 + inset + 12).dp(), (42 + inset + 8).dp())
        assertGlows("46-sang-nut-go", remove, remove + reach)
        assertGlows("47-sang-nut-chinh-sua", configure, configure + reach)
        assertEquals("Hủy chạm thì không gỡ", 1L, model.selected)
    }

    @Test
    fun `phim chu, cac nut canh o tim va dong lich su sang khi bam`() {
        compose.runOnUiThread { history.keep(true) }
        waitFor { history.on }
        compose.runOnUiThread {
            history.posted(HistoryNote("zalo", BadgeOwner(Sample.key("Zalo").packageName, 0), now, "Mẹ", "Tối nay về ăn cơm không con?"))
        }
        start.performClick()
        compose.waitForIdle()
        assertGlows("48-sang-phim-chu", letter('C'))
        assertGlows("49-sang-phim-doi-cach-xep", compose.onNodeWithContentDescription("Xếp chữ theo bàn phím QWERTY"))
        assertGlows("50-sang-nut-lich-su", compose.onNodeWithContentDescription("Lịch sử thông báo"))
        assertGlows("51-sang-nut-cai-dat", compose.onNodeWithContentDescription("Cài đặt launcher"))

        compose.runOnUiThread { model.unlocked() }
        waitFor { compose.onAllNodesWithText("Mẹ").fetchSemanticsNodes().isNotEmpty() }
        assertGlows("52-sang-dong-lich-su", compose.onNodeWithText("Mẹ"))
    }

    @Test
    fun `moi dat tay da cuon thi khong loe sang`() {
        val icon = cell(0, 0)
        val halo = Offset(icon.x, (42 + Tokens.Desktop.iconTop.value.toInt() - 3).dp())
        val before = capture("45-cuon-truoc").brightness(halo)
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { down(icon) }
        compose.mainClock.advanceTimeBy(48)
        compose.onRoot().performTouchInput { moveBy(Offset(0f, (-20).dp())) }
        repeat(10) {
            assertEquals("Khung hình $it", before, capture("45-cuon").brightness(halo))
            compose.mainClock.advanceTimeByFrame()
        }
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun `cham nhanh van mo app va van kip sang`() {
        val icon = cell(0, 0)
        val halo = Offset(icon.x, (42 + Tokens.Desktop.iconTop.value.toInt() - 3).dp())
        val before = capture("43-cham-nhanh-truoc").brightness(halo)
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { click(icon) }
        compose.mainClock.advanceTimeBy(Tokens.Press.RISE_MS + 32L)
        assertEquals(1, catalog.launched.size)
        assertTrue("Nhấc tay ngay vẫn phải thấy sáng", capture("43-cham-nhanh").brightness(halo) > before + 40)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun `go xong phim chu mo di ma van sang roi moi tat`() {
        // Gõ S còn nhiều app, nhưng không app nào khớp SS
        start.performClick()
        compose.waitForIdle()
        // Gõ xong thì ô tìm cũng có chữ S
        val key = compose.onNode(hasText("S") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val box = key.getBoundsInRoot()
        val halo = Offset(center(box).x, box.top.toPx() - 2.dp())
        val before = capture("53-go-phim-truoc").brightness(halo)
        compose.mainClock.autoAdvance = false
        key.performClick()
        compose.mainClock.advanceTimeBy(Tokens.Press.RISE_MS + 32L)
        key.assertIsNotEnabled()
        assertTrue("Phím đã mờ vẫn phải thấy sáng", capture("53-go-phim").brightness(halo) > before + 40)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun `cho chon file thi nhap nhay, khong mo hai lan, roi launcher thi het`() {
        openBackup()
        val started = shadowOf(compose.activity)
        val names = listOf("Sao lưu", "Khôi phục")
        for (name in names) {
            button(name).assertWaiting(false)
            button(name).performClick()
            button(name).assertWaiting(true)
            for (again in names) button(again).performClick()
            assertNotNull(started.nextStartedActivityForResult)
            assertNull("$name đang chờ thì không mở thêm", started.nextStartedActivityForResult)

            compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            compose.waitForIdle()
            button(name).assertWaiting(false)
        }
    }
}
