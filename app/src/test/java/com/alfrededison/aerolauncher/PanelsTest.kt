package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.alfrededison.aerolauncher.badges.BadgeOwner
import com.alfrededison.aerolauncher.data.HistoryGrouping
import com.alfrededison.aerolauncher.data.IconStyle
import com.alfrededison.aerolauncher.data.WallpaperChoice
import com.alfrededison.aerolauncher.design.TaskbarSize
import com.alfrededison.aerolauncher.history.HistoryNote
import com.alfrededison.aerolauncher.model.Edge
import com.alfrededison.aerolauncher.model.LauncherActions
import com.alfrededison.aerolauncher.model.Panel
import com.alfrededison.aerolauncher.model.label
import com.alfrededison.aerolauncher.sheet.versionText
import com.alfrededison.aerolauncher.widgets.WidgetRequest
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Cài đặt, taskbar, số trên icon, lịch sử thông báo, hình nền và bảng thêm widget. */
class PanelsTest : AeroScreenBase() {
    @Test
    fun `cai dat ap dung ngay`() {
        compose.runOnUiThread { model.openSettings() }
        capture("14-cai-dat-giao-dien")
        val slider = compose.onNodeWithContentDescription("Độ trong")
        slider.performTouchInput { click(Offset(8.dp(), centerY)) }
        assertEquals(0, model.settings.glass.clear)
        slider.performTouchInput {
            down(Offset(8.dp(), centerY))
            moveBy(Offset(20.dp(), 0f))
            moveTo(Offset(width - 1f, centerY))
            up()
        }
        assertEquals(100, model.settings.glass.clear)
        compose.onNodeWithContentDescription("Mận").performClick()
        compose.onNodeWithText("Biển sâu").performScrollTo().performClick()
        assertEquals(WallpaperChoice.Bien, model.settings.wallpaper)
        capture("14b-doi-hinh-nen")
        tab("Taskbar").performClick()
        capture("15-cai-dat-taskbar")
        compose.onNodeWithText("Lớn").performClick()
        assertEquals(TaskbarSize.Large, model.settings.taskbarSize)
        compose.onNodeWithContentDescription("Đưa Chrome lên trước").performClick()
        assertEquals(Sample.key("Chrome"), model.layout.pins.first())
        compose.onNodeWithContentDescription("Bỏ ghim Zalo").performClick()
        assertEquals(listOf(Sample.key("Chrome")), model.layout.pins)

        tab("Tìm app").performClick()
        capture("16-cai-dat-tim-app")
        compose.onNodeWithContentDescription("Tự mở khi còn 1 app").performClick()
        assertTrue(model.settings.autoOpen)

        tab("Desktop").performClick()
        compose.onNodeWithText(versionText(BuildConfig.VERSION_NAME, BuildConfig.COMMIT_SHA)).assertIsDisplayed()
        capture("17-cai-dat-desktop")
        compose.onNodeWithContentDescription("Hiện tên dưới icon").performClick()
        assertFalse(model.settings.showLabels)
        compose.onNodeWithContentDescription("Đóng").performClick()
        assertNull(model.panel)
        capture("08-taskbar-lon")
    }

    @Test
    fun `phien ban kem ma commit`() {
        assertEquals("1.4.1 (708d3e6)", versionText("1.4.1", "708d3e6"))
        assertEquals("Không có mã commit thì chỉ hiện version", "1.4.1", versionText("1.4.1", ""))
    }

    @Test
    fun `chinh sua widget da them`() {
        val opened = mutableListOf<Int>()
        model.actions = object : LauncherActions {
            override fun askNotificationAccess() = Unit
            override fun openNotifications() = true
            override fun unlock() = true
            override val pendingWidgetId = null
            override fun bindWidget(request: WidgetRequest) = Unit
            override fun configureWidget(appWidgetId: Int) {
                opened += appWidgetId
            }
        }
        val weather = model.layout.items.first { it.id == 1L }
        val pencil = Offset((112 + 12).dp(), (42 + 6 + 8).dp())
        press(cell(2, 0))
        compose.onRoot().performTouchInput { up() }
        assertEquals(1L, model.selected)
        assertNull("Gợi ý không được che nút của ô đang chọn", model.notice)
        capture("12c-chinh-sua-widget")
        compose.onRoot().performTouchInput { click(pencil) }
        compose.waitForIdle()
        assertEquals(listOf(weather.widget!!.appWidgetId), opened)
        assertEquals(weather, model.layout.items.first { it.id == 1L })

        // Widget không có màn hình cài đặt thì không có nút
        compose.onRoot().performTouchInput { click(cell(2, 8)) }
        assertEquals(3L, model.selected)
        compose.runOnUiThread { model.configureWidget(model.layout.items.first { it.id == 3L }) }
        assertEquals(1, opened.size)
    }

    @Test
    fun `widget thap van doi co duoc, widget tu to nen thi khong co khung`() {
        val calendar = model.layout.items.first { it.id == 1L }
        compose.runOnUiThread {
            widgets.painted += calendar.widget!!.appWidgetId!!
            model.resize(calendar, Edge.Bottom, 0, -1)
            model.finishResize()
        }
        capture("01c-widget-tu-to-nen")
        val low = model.layout.items.first { it.id == 1L }.cell
        assertEquals(1, low.height)
        press(Offset(250.dp(), (42 + 26).dp()))
        compose.onRoot().performTouchInput { up() }
        assertEquals(1L, model.selected)
        // Tay nắm phải nằm sát nút gỡ
        compose.onRoot().performTouchInput {
            down(Offset(404.dp(), (42 + 30).dp()))
            moveBy(Offset((-100).dp(), 0f))
            up()
        }
        compose.waitForIdle()
        assertEquals(low.copy(width = low.width - 1), model.layout.items.first { it.id == 1L }.cell)
    }

    @Test
    fun `app ghim dung yen, app vua mo cuon ngang`() {
        listOf("Shopee", "Grab", "Be", "Slack", "Spotify", "MB Bank").forEach {
            compose.runOnUiThread { model.open(Sample.key(it)) }
            now += 1000
        }
        compose.waitForIdle()
        val pinned = model.pinnedApps().map { it.label }
        assertEquals(2, pinned.size)
        fun leftOf(name: String) = compose.onAllNodes(hasContentDescription(name, substring = true) and hasClickAction())
            .fetchSemanticsNodes().map { it.boundsInRoot }.firstOrNull { it.top > 780.dp() }?.left
        val before = pinned.map(::leftOf)
        capture("18-taskbar-vua-mo")
        val first = leftOf("MB Bank")!!
        assertTrue(first > before.maxOf { it!! })
        compose.onNodeWithContentDescription("MB Bank, vừa mở").performTouchInput {
            swipe(center, Offset(center.x - 400.dp(), center.y), 300)
        }
        compose.waitForIdle()
        capture("18b-taskbar-da-cuon")
        assertEquals(before, pinned.map(::leftOf))
        assertNotEquals("Đã cuộn đi", first, leftOf("MB Bank"))

        // Mở app khác thì quay về đầu
        compose.runOnUiThread { model.open(Sample.key("Google Maps")) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Google Maps, vừa mở").assertIsDisplayed()
    }

    @Test
    fun `so thong bao tren icon`() {
        badges.set("Gmail" to 3, "Zalo" to 128, "Google Maps" to 1, "Shopee" to 12, "ACB ONE" to 5)
        compose.waitForIdle()
        capture("19-so-thong-bao")
        compose.onNodeWithContentDescription("Shopee, 12 thông báo").assertIsDisplayed()
        compose.onAllNodes(hasContentDescription("128 thông báo")).assertCountEquals(1)
        start.performClick()
        compose.waitForIdle()
        capture("19b-so-thong-bao-start")
        start.performClick()

        // Đang sắp xếp thì ẩn số, để không lẫn với nút gỡ
        compose.runOnUiThread { model.startEditing() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Shopee, 12 thông báo").assertDoesNotExist()
        compose.onNodeWithText("Xong").performClick()

        compose.runOnUiThread { model.showBadges(false) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Shopee, 12 thông báo").assertDoesNotExist()
        compose.onAllNodes(hasContentDescription("128 thông báo")).assertCountEquals(0)
    }

    @Test
    fun `bat so thong bao khi chua co quyen thi mo cai dat cua may`() {
        var asked = 0
        model.actions = object : LauncherActions {
            override fun bindWidget(request: WidgetRequest) = Unit
            override fun configureWidget(appWidgetId: Int) = Unit
            override fun openNotifications() = true
            override fun askNotificationAccess() {
                asked++
            }
            override fun unlock() = true
            override val pendingWidgetId: Int? = null
        }
        badges.allowed = false
        compose.runOnUiThread { model.openSettings() }
        tab("Desktop").performClick()
        val toggle = compose.onNodeWithContentDescription("Hiện số thông báo trên icon")
        toggle.assertIsOff()
        capture("17b-chua-cho-doc-thong-bao")
        toggle.performClick()
        assertEquals(1, asked)
        toggle.assertIsOff()
        badges.allowed = true
        toggle.assertIsOn()
        toggle.performClick()
        assertEquals(1, asked)
        toggle.assertIsOff()
    }

    @Test
    fun `lich su thong bao chi xem duoc sau khi mo khoa`() {
        var hasLock = false
        var asked = 0
        model.actions = object : LauncherActions {
            override fun bindWidget(request: WidgetRequest) = Unit
            override fun configureWidget(appWidgetId: Int) = Unit
            override fun openNotifications() = true
            override fun askNotificationAccess() = Unit
            override fun unlock(): Boolean {
                asked++
                return hasLock
            }
            override val pendingWidgetId: Int? = null
        }
        start.performClick()
        compose.onNodeWithContentDescription("Lịch sử thông báo").assertDoesNotExist()
        compose.runOnUiThread { model.openSettings() }
        tab("Desktop").performClick()
        val toggle = compose.onNodeWithContentDescription("Lưu lịch sử thông báo")
        toggle.assertIsOff()
        toggle.performClick()
        waitFor { history.on }
        toggle.assertIsOn()
        capture("23-bat-lich-su-thong-bao")

        val hour = 3_600_000L
        fun note(app: String, ago: Long, title: String, text: String) = history.posted(
            HistoryNote("$app$ago", BadgeOwner(Sample.key(app).packageName, 0), now - ago * hour, title, text),
        )
        compose.runOnUiThread {
            note("Gmail", 75, "Hóa đơn tháng này", "Hóa đơn điện của bạn đã sẵn sàng. Hạn thanh toán là ngày 15.")
            note("Shopee", 26, "Đơn hàng đang giao", "Đơn hàng của bạn sẽ tới trong hôm nay, nhớ để ý điện thoại.")
            note("Zalo", 49, "Lan", "Mai đi cà phê nhé")
            note("Zalo", 0, "Mẹ", "Tối nay về ăn cơm không con?")
            history.posted(HistoryNote("sys", BadgeOwner("he.thong", 0), now, "Đã cập nhật", ""))
        }

        // Máy chưa có khóa màn hình thì không mở
        start.performClick()
        compose.waitForIdle()
        capture("23c-start-co-lich-su")
        fontScale = 1.3f
        capture("23d-start-co-lich-su-chu-lon")
        fontScale = 1f
        val open = compose.onNodeWithContentDescription("Lịch sử thông báo")
        open.performClick()
        compose.onNodeWithText("Hãy đặt khóa màn hình trong cài đặt của máy trước").assertIsDisplayed()
        assertEquals(1, asked)

        // Hỏi xong mà chưa mở khóa được thì vẫn chưa thấy gì
        hasLock = true
        open.performClick()
        assertEquals(2, asked)
        assertMenu(open = true)

        compose.runOnUiThread { model.unlocked() }
        waitFor { compose.onAllNodesWithText("he.thong").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Hôm nay").assertIsDisplayed()
        compose.onNodeWithText("he.thong").assertIsDisplayed()
        compose.onNodeWithText("Hóa đơn tháng này").assertIsDisplayed()
        assertTrue("Theo ngày", top("Đơn hàng đang giao") < top("Lan"))
        capture("23b-lich-su-thong-bao")

        compose.onNodeWithText("Theo app").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Zalo").assertCountEquals(1)
        assertTrue("Các thông báo của một app đứng liền nhau", top("Lan") < top("Đơn hàng đang giao"))
        assertEquals(HistoryGrouping.App, model.settings.historyGrouping)
        capture("23e-lich-su-theo-app")

        compose.runOnUiThread { model.lockHistory() }
        compose.waitForIdle()
        assertNull("Rời launcher là khóa lại", model.panel)
        compose.onNodeWithText("Mẹ").assertDoesNotExist()

        compose.runOnUiThread { model.unlocked() }
        waitFor { compose.onAllNodesWithText("Mẹ").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Mẹ").performClick()
        assertEquals(listOf(Sample.key("Zalo")), catalog.launched)
        assertNull(model.panel)
    }

    @Test
    fun `mat quyen doc thong bao thi van tat va xoa duoc lich su`() {
        var asked = 0
        model.actions = object : LauncherActions {
            override fun bindWidget(request: WidgetRequest) = Unit
            override fun configureWidget(appWidgetId: Int) = Unit
            override fun openNotifications() = true
            override fun askNotificationAccess() {
                asked++
            }
            override fun unlock() = true
            override val pendingWidgetId: Int? = null
        }
        badges.allowed = false
        compose.runOnUiThread { model.openSettings() }
        tab("Desktop").performClick()
        val toggle = compose.onNodeWithContentDescription("Lưu lịch sử thông báo")
        toggle.performClick()
        waitFor { history.on }
        assertEquals(1, asked)
        toggle.assertIsOn()
        compose.onNodeWithText("Đang không ghi vì chưa được đọc thông báo.").assertIsDisplayed()
        capture("23f-lich-su-thieu-quyen")
        compose.onNodeWithText("Cho đọc thông báo").performClick()
        assertEquals(2, asked)

        compose.runOnUiThread { model.unlocked() }
        waitFor { compose.onAllNodesWithText("Đang không ghi", substring = true).fetchSemanticsNodes().isNotEmpty() }

        compose.runOnUiThread { model.openSettings() }
        tab("Desktop").performClick()
        toggle.performClick()
        waitFor { !history.on }
        toggle.assertIsOff()
        assertEquals("Tắt thì không hỏi quyền", 2, asked)
        compose.onNodeWithText("Cho đọc thông báo").assertDoesNotExist()
    }

    @Test
    fun `vuot xuong mo bang thong bao`() {
        var opened = 0
        var works = true
        model.actions = object : LauncherActions {
            override fun bindWidget(request: WidgetRequest) = Unit
            override fun configureWidget(appWidgetId: Int) = Unit
            override fun askNotificationAccess() = Unit
            override fun openNotifications(): Boolean {
                opened++
                return works
            }
            override fun unlock() = true
            override val pendingWidgetId: Int? = null
        }
        swipe { moveBy(Offset(0f, 30.dp())) }
        assertEquals("Mới nhích tay thì chưa mở", 0, opened)
        swipe {
            moveBy(Offset(0f, 45.dp()))
            moveBy(Offset(0f, 45.dp()))
            moveBy(Offset(0f, 45.dp()))
        }
        assertEquals("Mỗi lần vuốt chỉ mở một lần", 1, opened)
        assertNull(model.panel)

        // Bắt đầu trên widget và trên icon cũng được, và không mở app
        for (at in listOf(cell(2, 0), cell(0, 0))) {
            compose.onRoot().performTouchInput {
                down(at)
                moveBy(Offset(0f, 20.dp()))
                moveBy(Offset(0f, 60.dp()))
                up()
            }
        }
        compose.waitForIdle()
        assertEquals(3, opened)
        assertTrue(catalog.launched.isEmpty())

        works = false
        swipe { moveBy(Offset(0f, 80.dp())) }
        compose.onNodeWithText("Máy này không cho launcher mở bảng thông báo").assertIsDisplayed()

        compose.runOnUiThread { model.startEditing() }
        compose.waitForIdle()
        swipe { moveBy(Offset(0f, 80.dp())) }
        assertEquals("Đang sắp xếp thì không mở", 4, opened)
    }

    @Test
    fun `nhieu anh nen rieng`() {
        compose.runOnUiThread { model.openSettings() }
        compose.onNodeWithText("Ảnh của bạn").assertIsDisplayed()
        addPhoto(0xFF14532D.toInt(), 0xFFF59E0B.toInt())
        addPhoto(0xFF7F1D1D.toInt(), 0xFFFBCFE8.toInt())
        // Ảnh rất sáng là trường hợp khó đọc nhất
        addPhoto(0xFFFFFFFF.toInt(), 0xFF8FD3FF.toInt())
        compose.onNodeWithText("Ảnh 3").assertIsDisplayed().assertIsSelected()
        capture("14c-anh-cua-ban")

        compose.onNodeWithText("Ảnh của bạn").assertIsDisplayed()
        scrollToPhoto("Ảnh 2").performClick()
        assertEquals(model.settings.ownWallpapers[1], model.settings.ownWallpaper)
        assertTrue("Ô thêm ảnh ở cuối", left("Ảnh của bạn") > left("Ảnh 3"))
        assertTrue(left("Ảnh 3") > left("Ảnh 2"))
        capture("14d-vuot-toi-cuoi")

        compose.onNodeWithContentDescription("Xóa ảnh 2").performClick()
        compose.onNodeWithText("Đã xóa ảnh 2").assertIsDisplayed()
        assertEquals(2, model.settings.ownWallpapers.size)
        assertEquals(WallpaperChoice.Dai, model.settings.wallpaper)
        capture("14e-da-xoa-anh")
        compose.onNodeWithText("Hoàn tác").performClick()
        assertEquals(3, model.settings.ownWallpapers.size)
        compose.onNodeWithText("Ảnh 2").assertIsDisplayed().assertIsSelected()
    }

    private fun scrollToPhoto(name: String): SemanticsNodeInteraction {
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex) and hasAnyDescendant(hasText("Ảnh", substring = true)))
            .performScrollToNode(hasText(name))
        return compose.onNodeWithText(name)
    }

    private fun addPhoto(from: Int, to: Int) {
        val file = File.createTempFile("photo", ".png", org.robolectric.RuntimeEnvironment.getApplication().cacheDir)
        val image = android.graphics.Bitmap.createBitmap(600, 900, android.graphics.Bitmap.Config.ARGB_8888)
        val paint = android.graphics.Paint()
        paint.shader = android.graphics.LinearGradient(0f, 0f, 600f, 900f, from, to, android.graphics.Shader.TileMode.CLAMP)
        android.graphics.Canvas(image).drawPaint(paint)
        file.outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val before = model.settings.ownWallpapers.size
        compose.runOnUiThread { model.addWallpaper(android.net.Uri.fromFile(file)) }
        compose.waitUntil(5_000) {
            ShadowLooper.idleMainLooper()
            model.settings.ownWallpapers.size > before
        }
        compose.waitForIdle()
    }

    @Test
    fun `bang them widget`() {
        compose.runOnUiThread {
            model.openDesktop(2)
            model.openWidgets()
        }
        compose.onNodeWithText("Hiệu năng").assertIsDisplayed()
        compose.onNodeWithText("Thời tiết").performClick()
        compose.onNodeWithText("3 × 1 ô").assertIsDisplayed()
        capture("11-them-widget")
        compose.onNodeWithText("Lịch").performClick()
        compose.onNodeWithText("3 × 3 ô").assertIsDisplayed()
        capture("11b-widget-lich")
        assertEquals(Panel.Widgets, model.panel)
    }

    @Test
    fun `anh chup cac desktop`() {
        capture("01-desktop")
        compose.runOnUiThread { model.openDesktop(1) }
        capture("02-desktop")
        compose.runOnUiThread { model.openDesktop(2) }
        capture("03-desktop")
        compose.runOnUiThread {
            model.openDesktop(1)
            model.change(model.settings.copy(iconStyle = IconStyle.Glass, wallpaper = WallpaperChoice.Chieu, taskbarSize = TaskbarSize.Small))
        }
        capture("02b-chieu-nho")
    }

    @Test
    fun `anh chup dang keo`() {
        compose.runOnUiThread { model.openDesktop(1) }
        compose.waitForIdle()
        press(cell(2, 7))
        compose.onRoot().performTouchInput { moveTo(Offset(282.dp(), 540.dp())) }
        capture("13-keo-tha")
        compose.onRoot().performTouchInput { moveTo(Offset(300.dp(), 830.dp())) }
        capture("13b-keo-xuong-taskbar")
        compose.onRoot().performTouchInput { up() }
    }
}
