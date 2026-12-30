package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.alfrededison.aerolauncher.apps.PinnedShortcut
import com.alfrededison.aerolauncher.badges.BadgeOwner
import com.alfrededison.aerolauncher.data.AppCategory
import com.alfrededison.aerolauncher.data.HistoryGrouping
import com.alfrededison.aerolauncher.data.IconStyle
import com.alfrededison.aerolauncher.data.LetterOrder
import com.alfrededison.aerolauncher.data.WallpaperChoice
import com.alfrededison.aerolauncher.design.TaskbarSize
import com.alfrededison.aerolauncher.history.HistoryNote
import com.alfrededison.aerolauncher.history.NotificationHistory
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.PinPlace
import com.alfrededison.aerolauncher.model.Edge
import com.alfrededison.aerolauncher.model.LauncherActions
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.model.Panel
import com.alfrededison.aerolauncher.model.SettingsTab
import com.alfrededison.aerolauncher.model.StartGroup
import com.alfrededison.aerolauncher.model.label
import com.alfrededison.aerolauncher.widgets.WidgetRequest
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Dựng màn hình ở đúng khung thiết kế 412 x 869 dp, 3x, trên cả hai đời Android của máy thử. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31, 33], qualifiers = "vi-w412dp-h869dp-480dpi")
class AeroScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val catalog = FakeCatalog()
    private val widgets = FakeWidgets()
    private val badges = FakeBadges()
    private var now = 0L
    private var fontScale by mutableFloatStateOf(1f)
    private val files = CoroutineScope(Dispatchers.IO)
    private val scope = CoroutineScope(Dispatchers.Main)
    private lateinit var history: NotificationHistory
    private lateinit var model: LauncherModel
    private val start get() = compose.onNodeWithContentDescription("Mở danh sách app")

    @Before
    fun setUp() {
        now = System.currentTimeMillis()
        val store = Sample.store(compose.activity, files)
        runBlocking {
            store.saveLayout(Sample.layout)
            store.saveUsages(Sample.usages(now))
        }
        history = NotificationHistory(Sample.historyDao(compose.activity), store, scope) { now }
        model = LauncherModel(compose.activity, catalog, widgets, badges, history, store, scope) { now }
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) { AeroScreen(model, Dispatchers.Unconfined) }
        }
        waitFor { model.ready }
        compose.waitForIdle()
    }

    @After
    fun tearDown() {
        scope.cancel()
        files.cancel()
    }

    // Menu Start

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

    private fun brightness(color: Int) = Color.red(color) + Color.green(color) + Color.blue(color)

    private fun textLayout(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNode(hasText(text) and !hasClickAction(), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    /** Các nhóm không hiện đủ tên. */
    private fun cutGroups() = StartGroup.entries.map { compose.activity.getString(it.label) }
        .filter { textLayout(it).run { hasVisualOverflow || isLineEllipsized(0) } }

    private fun endsInDots(text: String) = textLayout(text).run { isLineEllipsized(lineCount - 1) }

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
        compose.onNodeWithText("3 × 1 cells").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "fr-w412dp-h869dp-480dpi")
    fun `ngon ngu chua dich thi dung tieng Anh`() {
        compose.onNodeWithContentDescription("Open app list").assertIsDisplayed()
    }

    private fun top(text: String) = compose.onNodeWithText(text).getBoundsInRoot().top

    private fun leftOf(letter: Char) = letter(letter).getBoundsInRoot().left

    // Desktop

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

    // Tất cả desktop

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

    // Bảng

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
        capture("17-cai-dat-desktop")
        compose.onNodeWithContentDescription("Hiện tên dưới icon").performClick()
        assertFalse(model.settings.showLabels)
        compose.onNodeWithContentDescription("Đóng").performClick()
        assertNull(model.panel)
        capture("08-taskbar-lon")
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

    private fun left(name: String) = compose.onNodeWithText(name).getBoundsInRoot().left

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

    // Sắp xếp danh mục

    private val unsure = listOf(
        "Be", "CapCut", "Claude", "Đồng hồ", "File của bạn", "Ghi chú", "Lazada", "Máy tính", "Thời tiết", "Tiki", "Vietmap",
    )

    private fun openSort(unsure: Collection<String> = this.unsure) {
        compose.runOnUiThread {
            catalog.apps.value = Sample.apps(unsure = unsure)
            model.openSort()
        }
        compose.waitForIdle()
    }

    private fun picked() = model.sort.selected.map { it.label }

    private fun tile(name: String) = compose.onNode(hasContentDescription("$name, ", substring = true) and hasClickAction())

    @Test
    fun `cham va vuot ngang de chon app`() {
        openSort()
        compose.onNodeWithText("Chưa rõ, 11 app").assertIsDisplayed()
        compose.onNodeWithText("Chạm hoặc vuốt ngang để chọn app").assertIsDisplayed()
        capture("23-sap-xep")
        compose.onNodeWithText("Be").performTouchInput { click() }
        compose.onNodeWithText("Be").assertIsOn()

        // Một nhịp nhảy qua cả hàng và hơi chéo, như khi vuốt nhanh
        val from = center("Thời tiết")
        compose.onRoot().performTouchInput {
            down(from)
            moveTo(center("Vietmap") + Offset(0f, 20.dp()))
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf("Be", "Thời tiết", "Tiki", "Vietmap"), picked())
        compose.onNodeWithText("Đã chọn 4 app").assertIsDisplayed()
        capture("23b-da-chon")

        // Bắt đầu từ app đã chọn thì quét để bỏ, kể cả khi đi qua app chưa chọn
        compose.onRoot().performTouchInput {
            down(center("Be"))
            moveTo(center("Claude"))
            moveTo(center("Lazada"))
            moveTo(center("Tiki"))
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf("Thời tiết", "Vietmap"), picked())

        compose.onNodeWithText("Bỏ chọn").performClick()
        assertEquals(emptyList<String>(), picked())
        compose.onNodeWithText("Chọn hết").performClick()
        assertEquals(11, picked().size)
        tile("Đi lại").performClick()
        assertEquals("Đang chọn mà chạm nhóm thì chỉ bỏ chọn", emptyList<String>(), picked())
        assertNull(model.sort.group)
        tile("Đi lại").performClick()
        assertEquals(AppCategory.Travel, model.sort.group)
        compose.onNodeWithText("Đi lại, 2 app").assertIsDisplayed()
    }

    @Test
    fun `vuot doc trong bang sap xep la cuon`() {
        openSort(Sample.apps().map { it.label })
        compose.onNodeWithText("Zalo").assertDoesNotExist()
        compose.onNodeWithText("Techcombank").assertIsNotDisplayed()
        val at = center("Gmail")
        compose.onRoot().performTouchInput {
            swipe(at, at - Offset(30.dp(), 300.dp()), 300)
        }
        compose.waitForIdle()
        compose.onNodeWithText("Techcombank").assertIsDisplayed()
        assertEquals(emptyList<String>(), picked())
    }

    @Test
    fun `cuon xong thi cham va giu app an ngay lan dau`() {
        openSort(Sample.apps().map { it.label })
        fun scroll(by: Offset) {
            val at = center("Techcombank".takeIf { by.y > 0 } ?: "Gmail")
            compose.onRoot().performTouchInput { swipe(at, at + by, 300) }
            compose.waitForIdle()
        }
        scroll(Offset(0f, -300.dp()))
        compose.onRoot().performTouchInput { click(center("Techcombank")) }
        assertEquals(listOf("Techcombank"), picked())

        scroll(Offset(0f, 300.dp()))
        press(center("Gmail"))
        assertEquals(listOf("Gmail", "Techcombank"), picked())
        assertEquals(Sample.key("Gmail"), model.sort.lift?.front)
        compose.onRoot().performTouchInput { up() }
    }

    @Test
    fun `cham luc danh sach con troi chi de dung lai`() {
        openSort(Sample.apps().map { it.label })
        val at = center("Gmail")
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { swipe(at, at - Offset(0f, 150.dp()), 60) }
        compose.mainClock.advanceTimeBy(50)
        compose.onRoot().performTouchInput { click(at) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(emptyList<String>(), picked())
    }

    @Test
    fun `keo chong app vao nhom roi hoan tac`() {
        openSort()
        for (app in listOf("Be", "Vietmap")) compose.onNodeWithText(app).performTouchInput { click() }
        press(center("Tiki"))
        assertEquals("Giữ app chưa chọn thì thêm vào chồng", listOf("Be", "Tiki", "Vietmap"), picked())
        compose.onNodeWithText("Thả vào một nhóm").assertIsDisplayed()
        val travel = center(tile("Đi lại").getBoundsInRoot())
        val viewed = center(tile("Chưa rõ").getBoundsInRoot())

        compose.onRoot().performTouchInput { moveTo(viewed) }
        assertNull("Nhóm đang xem không nhận thả", model.sort.lift!!.over)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertNull(model.sort.lift)
        assertEquals("Thả ngoài nhóm thì giữ nguyên lựa chọn", 3, picked().size)
        compose.onNodeWithText("Chưa rõ, 11 app").assertDoesNotExist()

        press(center("Tiki"))
        compose.onRoot().performTouchInput { moveTo(travel) }
        assertEquals(AppCategory.Travel, model.sort.lift!!.over)
        capture("23c-dang-keo")
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Đã chuyển 3 app vào Đi lại").assertIsDisplayed()
        assertNull("Không dùng thông báo", model.notice)
        compose.onNodeWithText("Chưa rõ, 8 app").assertIsDisplayed()
        tile("Đi lại").assert(hasContentDescription("Đi lại, 5 app"))
        capture("23d-da-chuyen")

        compose.onNodeWithText("Hoàn tác").performClick()
        compose.onNodeWithText("Chưa rõ, 11 app").assertIsDisplayed()
        compose.onNodeWithText("Hoàn tác").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "vi-w360dp-h640dp-480dpi")
    fun `bang sap xep vua man hinh nho va chu lon`() {
        fontScale = 1.3f
        openSort()
        compose.onNodeWithText("Be").performTouchInput { click() }
        capture("23g-man-hinh-nho")
        assertFalse(endsInDots("Giữ một app đã chọn rồi kéo vào nhóm"))
        assertEquals("Tên nhóm hiện đủ", emptyList<String>(), listOf("Chưa rõ", "Công việc", "Tài chính", "Mua sắm", "Công cụ").filter(::endsInDots))
        press(center("Đồng hồ"))
        val tools = center(tile("Công cụ").getBoundsInRoot())
        compose.onRoot().performTouchInput {
            moveTo(tools)
            up()
        }
        compose.onNodeWithText("Đã chuyển 2 app vào Công cụ").assertIsDisplayed()
        assertFalse(endsInDots("Đã chuyển 2 app vào Công cụ"))
        capture("23h-man-hinh-nho-da-chuyen")
    }

    @Test
    fun `dong bang giua luc keo thi bo chong app`() {
        openSort()
        press(center("Be"))
        back()
        assertNull("Back bỏ kéo trước", model.sort.lift)
        assertEquals(Panel.Sort, model.panel)
        compose.onRoot().performTouchInput { up() }

        press(center("Be"))
        compose.runOnUiThread { model.closePanel() }
        compose.waitForIdle()
        assertNull(model.sort.lift)
        compose.onRoot().performTouchInput { up() }
    }

    @Test
    fun `trinh doc man hinh chuyen ca chong app`() {
        openSort()
        compose.onNodeWithText("Be").performSemanticsAction(SemanticsActions.OnClick)
        val actions = compose.onNodeWithText("Vietmap").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(8, actions.size)
        compose.runOnUiThread { actions.first { it.label == "Chuyển vào Đi lại" }.action() }
        compose.onNodeWithText("Đã chuyển 2 app vào Đi lại").assertIsDisplayed()
        tile("Đi lại").performClick()
        val inTravel = compose.onNodeWithText("Vietmap").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertFalse("Không có nhóm đang xem", inTravel.any { it.label == "Chuyển vào Đi lại" })
    }

    @Test
    fun `mo bang sap xep tu cai dat va tu menu cua app`() {
        catalog.apps.value = Sample.apps(unsure = unsure)
        compose.runOnUiThread {
            model.openSettings()
            model.settingsTab = SettingsTab.Search
        }
        compose.onNodeWithText("11 app chưa rõ danh mục").assertIsDisplayed()
        capture("16b-cai-dat-chua-ro")
        compose.onNodeWithText("Sắp xếp danh mục").performClick()
        assertEquals(Panel.Sort, model.panel)
        assertNull(model.sort.group)
        compose.onNodeWithText("Chọn hết").performClick()
        press(center("Be"))
        val tools = center(tile("Công cụ").getBoundsInRoot())
        compose.onRoot().performTouchInput {
            moveTo(tools)
            up()
        }
        compose.onNodeWithText("Đã xếp hết. Chạm một nhóm bên dưới để xem lại.").assertIsDisplayed()
        capture("23e-da-xep-het")

        // App nằm cuối danh sách thì cuộn sẵn tới nó
        compose.runOnUiThread {
            model.closePanel()
            Sample.apps().forEach { model.setCategory(it.key, AppCategory.Fun) }
            model.openStart()
            model.holdApp(Sample.key("Zalo"), Offset(100.dp(), 300.dp()))
            model.chooseCategory(true)
        }
        compose.waitForIdle()
        capture("23f-menu-danh-muc")
        assertFalse("Dòng dài nhất không bị cắt", endsInDots("Xếp nhiều app cùng lúc"))
        compose.onNodeWithText("Xếp nhiều app cùng lúc").performClick()
        assertEquals(AppCategory.Fun, model.sort.group)
        compose.onNodeWithText("Zalo").assertIsDisplayed().assertIsOn()
        assertEquals(listOf("Zalo"), picked())
    }

    // Trợ giúp

    private fun Int.dp() = this * DENSITY
    private fun androidx.compose.ui.unit.Dp.toPx() = value * DENSITY

    /** Giữa một ô icon trên lưới. */
    private fun cell(column: Int, halfRow: Int) = Offset((6 + column * 100 + 50).dp(), (42 + halfRow * 52 + 40).dp())

    private fun item(app: String) = model.layout.items.first { it.app == Sample.key(app) }

    private fun tab(name: String) = compose.onNode(
        hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab),
    )

    private fun letter(letter: Char) = compose.onNode(hasText("$letter") and hasClickAction())

    private fun center(text: String) = center(compose.onNodeWithText(text).getBoundsInRoot())

    private fun center(it: DpRect) = Offset((it.left + it.right).toPx() / 2, (it.top + it.bottom).toPx() / 2)

    /** Đi từng khung hình, để màn hình kịp vẽ lại giữa các khung như trên máy thật. */
    private fun frames(count: Int) = repeat(count) {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    /** Đặt tay và giữ đủ lâu, chưa nhấc. */
    private fun press(at: Offset) {
        compose.onRoot().performTouchInput { down(at) }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    private fun swipe(end: TouchInjectionScope.() -> Unit = { up() }, drag: TouchInjectionScope.() -> Unit) {
        compose.onRoot().performTouchInput {
            down(Offset(centerX, 700.dp()))
            drag()
            end()
        }
        compose.waitForIdle()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** Chờ cả việc đọc và ghi ở luồng khác. */
    private fun waitFor(done: () -> Boolean) = compose.waitUntil(5_000) {
        ShadowLooper.idleMainLooper()
        done()
    }

    private fun assertMenu(open: Boolean) {
        compose.waitForIdle()
        assertEquals(open, model.panel is Panel.Start)
        assertEquals(open, compose.onAllNodesWithText("A").fetchSemanticsNodes().isNotEmpty())
        start.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, if (open) "Đang mở" else "Đang đóng"))
    }

    private fun capture(name: String): Bitmap {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        var result = -1
        compose.runOnUiThread {
            PixelCopy.request(compose.activity.window, bitmap, { result = it }, Handler(Looper.getMainLooper()))
        }
        compose.waitForIdle()
        ShadowLooper.idleMainLooper()
        assertEquals(PixelCopy.SUCCESS, result)
        val directory = File("build/screenshots").apply { mkdirs() }
        File(directory, "$name-api${android.os.Build.VERSION.SDK_INT}.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return bitmap
    }

    private companion object {
        const val DENSITY = 3f
    }
}
