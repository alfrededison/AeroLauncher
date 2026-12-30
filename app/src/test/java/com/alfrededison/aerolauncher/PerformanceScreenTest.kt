package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextPainter
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.history.NotificationHistory
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.Desktop
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.layout.Layout
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.model.Panel
import com.alfrededison.aerolauncher.perf.CpuState
import com.alfrededison.aerolauncher.perf.Limit
import com.alfrededison.aerolauncher.perf.Metric
import com.alfrededison.aerolauncher.perf.Network
import com.alfrededison.aerolauncher.perf.PerfReading
import com.alfrededison.aerolauncher.perf.Performance
import com.alfrededison.aerolauncher.perf.Session
import com.alfrededison.aerolauncher.perf.SessionRecorder
import com.alfrededison.aerolauncher.perf.Space
import com.alfrededison.aerolauncher.perf.Stats
import java.util.concurrent.TimeUnit
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Widget và bảng Hiệu năng trên khung thiết kế, so với `design/screens/18` tới `35`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31, 33], qualifiers = "vi-w412dp-h869dp-480dpi")
class PerformanceScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val catalog = FakeCatalog()
    private val perf = FakePerf()
    private val performance = Performance(perf)
    private val files = CoroutineScope(Dispatchers.IO)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val recorder = SessionRecorder(perf, flowOf(true), scope)
    private lateinit var model: LauncherModel
    private var fontScale by mutableFloatStateOf(1f)
    private lateinit var measurer: TextMeasurer

    /** Các lần dùng app đã ghi từ trước. */
    private var recorded: List<Session> = emptyList()

    @After
    fun tearDown() {
        scope.cancel()
        files.cancel()
    }

    private fun widget(id: Long, column: Int, row: Int, width: Int, height: Int) = DesktopItem(
        id,
        PAGE,
        Cell(column, row, width, height),
        ItemContent.Widget(AppKey("com.alfrededison.aerolauncher", "builtin.performance", 0), null),
    )

    private val allSizes = listOf(
        widget(1, 0, 0, 4, 4),
        widget(2, 0, 4, 3, 4),
        widget(3, 0, 8, 4, 2),
        widget(4, 0, 10, 2, 3),
        widget(5, 2, 10, 2, 2),
    )

    /** Mở launcher chỉ có [items], rồi đo trong [seconds] giây. */
    private fun show(items: List<DesktopItem>, seconds: Int = 3, reading: (Int) -> PerfReading = { Sample.reading() }) {
        perf.next = reading
        val now = System.currentTimeMillis()
        val store = Sample.store(compose.activity, files)
        runBlocking {
            store.saveLayout(Layout(listOf(Desktop(PAGE, "Máy"), Desktop(20, "Khác")), items, emptyList()))
            Sample.usages(now).forEach { store.saveUsage(it) }
            store.sessions(recorded, now)
        }
        val history = NotificationHistory(Sample.historyDao(compose.activity), store, scope) { now }
        model = LauncherModel(compose.activity, catalog, FakeWidgets(), FakeBadges(), history, store, scope, performance, recorder) { now }
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                measurer = rememberTextMeasurer()
                AeroScreen(model, Dispatchers.Unconfined)
            }
        }
        compose.waitUntil(5_000) {
            ShadowLooper.idleMainLooper()
            model.ready
        }
        wait(seconds)
    }

    private fun wait(seconds: Int) = repeat(seconds) {
        // Đồng hồ của máy và đồng hồ của Compose chạy riêng, phải đẩy cả hai
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
    }

    private fun capture(name: String): Bitmap = compose.capture(name)

    private fun open(metric: Metric) {
        compose.runOnUiThread { model.openPerformance(metric) }
        // Lịch sử đọc ở luồng khác, sau khi bảng mở
        compose.waitUntil(5_000) {
            ShadowLooper.idleMainLooper()
            recorded.isEmpty() || model.lastSessions(Metric.Cpu).isNotEmpty()
        }
        compose.waitForIdle()
    }

    private fun wave(index: Int, middle: Int, reach: Int) = middle + (sin(index * .9) * reach).toInt()

    @Test
    fun `sau bo cuc luc binh thuong`() {
        show(allSizes)
        capture("18-cac-co")
        compose.onAllNodesWithContentDescription("CPU, 44%").assertCountEquals(5)
        compose.onAllNodesWithContentDescription("GPU, 1%").assertCountEquals(4)
        // Hai cỡ có đồng hồ lớn luôn hiện dung lượng, có GPU hay không
        compose.onAllNodesWithContentDescription("Bộ nhớ, 118 / 247 GB").assertCountEquals(2)
        compose.runOnUiThread { model.change(model.settings.copy(perfGpu = false)) }
        capture("35-tat-gpu")
        compose.onAllNodesWithContentDescription("GPU, 1%").assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Bộ nhớ, 118 / 247 GB").assertCountEquals(2)
    }

    @Test
    @Config(qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `dung luong khong bi cat tren man hinh hep`() {
        show(allSizes.take(2), seconds = 9) { Sample.reading(cpu = 98, ramUsed = 11.0, gpu = 72, celsius = 44.2f, limit = Limit.Strong) }
        capture("42-dung-luong-hep")
        assertWhole("Bộ nhớ, 118 / 247 GB", "Nhiệt, 44,2 °C, Nóng", "GPU, 72%, GPU đang bận")
    }

    @Test
    @Config(sdk = [33])
    fun `dung luong va mang khong bi cat`() = checkNumbers("dong-ho", allSizes.take(2))

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `dung luong va mang khong bi cat tren man hinh hep`() = checkNumbers("dong-ho-hep", allSizes.take(2))

    @Test
    @Config(sdk = [33])
    fun `dung luong va mang khong bi cat o co co bieu do`() = checkNumbers("bieu-do", listOf(widget(1, 0, 0, 4, 7), widget(2, 0, 7, 3, 7)))

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `dung luong va mang khong bi cat o co co bieu do tren man hinh hep`() = checkNumbers("bieu-do-hep", listOf(widget(1, 0, 0, 3, 7)))

    /** Thử [widgets] với mọi cỡ chữ, lúc máy rảnh và lúc máy 1 TB có mạng rất nhanh, GPU bận hết cỡ. */
    private fun checkNumbers(file: String, widgets: List<DesktopItem>) {
        val idle = Sample.reading()
        val full = Sample.reading(gpu = 100).copy(
            storage = Space(612_000_000_000, 1_000_000_000_000),
            network = Network(112.4e6f, 108.3e6f, 3_400_000_000, 600_000_000),
        )
        var reading = idle
        show(widgets) { reading }
        val cut = mutableListOf<String>()
        for ((kind, storage, network) in listOf(
            Triple("rảnh", "118 / 247 GB", "2,3" to "0,7"),
            Triple("bận", "612 / 1.000 GB", "112" to "108"),
        )) {
            reading = if (kind == "bận") full else idle
            // Đợi đủ lâu để có hình cảnh báo cạnh chữ GPU
            wait(8)
            for (gpu in listOf(true, false)) for (scale in listOf(.85f, 1f, 1.15f, 1.3f, 1.5f)) {
                compose.runOnUiThread {
                    model.change(model.settings.copy(perfGpu = gpu))
                    fontScale = scale
                }
                wait(1)
                val name = "$kind, GPU $gpu, chữ $scale"
                val image = capture("43-$file-${if (kind == "bận") "ban" else "ranh"}-${if (gpu) "gpu" else "khong-gpu"}-$scale")
                val disks = compose.onAllNodesWithContentDescription("Bộ nhớ, $storage").fetchSemanticsNodes()
                assertEquals(name, widgets.size, disks.size)
                val (down, up) = network
                val speeds = compose.onAllNodesWithContentDescription("Tải xuống, $down MB/s, Tải lên, $up MB/s").fetchSemanticsNodes()
                if (scale <= 1f && speeds.size != widgets.size) cut += "$name: chỉ còn ${speeds.size} chỗ có mạng"
                for ((nodes, text) in listOf(disks to storage, speeds to "↓ $down  ↑ $up")) {
                    val letters = whiteOf(text)
                    nodes.forEachIndexed { index, node ->
                        val seen = image.whiteIn(node.boundsInWindow)
                        if (seen < letters * .9) cut += "$name, $text thứ $index: thiếu chữ, $seen / $letters"
                    }
                }
                val near = Tokens.Performance.gapSmall.value * compose.activity.resources.displayMetrics.density
                disks.forEachIndexed { index, node ->
                    if (node.positionInWindow.y + node.size.height > image.widgetBottom(index) - near) cut += "$name, widget $index: tràn khung"
                }
                if (widgets != allSizes.take(2)) continue
                // Cỡ 3 cột: các số ở hàng trên không dính nhau, và thẳng lề với dòng bộ nhớ
                val row = listOf("Nhiệt, ", "GPU, ", "Tải xuống, ").mapNotNull { start ->
                    compose.onAllNodesWithContentDescription(start, substring = true).fetchSemanticsNodes()
                        .map { it.boundsInWindow }.firstOrNull { it.top > disks[0].boundsInWindow.bottom }
                }
                if (row.zipWithNext().any { (left, right) -> right.left - left.right < near * 2 - 1 }) cut += "$name: số dính nhau"
                if (row.first().left != disks[1].boundsInWindow.left) cut += "$name: lệch lề"
            }
        }
        assertEquals(emptyList<String>(), cut)
    }

    private fun Bitmap.whiteIn(place: Rect) = (place.top.toInt() until place.bottom.toInt()).sumOf { y ->
        (place.left.toInt() until place.right.toInt()).count { x -> getPixel(x, y).isWhite }
    }

    /** Mép dưới của widget thứ [index] trong [allSizes]. */
    private fun Bitmap.widgetBottom(index: Int): Float {
        val widgets = compose.onAllNodesWithContentDescription("CPU, 44%").fetchSemanticsNodes()
        val first = widgets[index].parent!!.boundsInRoot
        return first.bottom.coerceAtMost(height.toFloat())
    }

    /** Số điểm trắng của [text] khi vẽ đủ bằng kiểu chữ của giá trị. */
    private fun whiteOf(text: String): Int {
        val layout = measurer.measure(text, AeroText.rowStrong)
        val image = ImageBitmap(layout.size.width, layout.size.height)
        TextPainter.paint(Canvas(image), layout)
        val pixels = image.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        return (0 until pixels.height).sumOf { y -> (0 until pixels.width).count { x -> pixels.getPixel(x, y).isWhite } }
    }

    private val Int.isWhite get() = Color.alpha(this) > 245 && Color.red(this) > 245 && Color.green(this) > 245 && Color.blue(this) > 245

    @Test
    fun `chu rat lon thi bo mang, khong co nhiet thi van con mang`() {
        var heat = Sample.reading().heat
        show(allSizes.take(1)) { Sample.reading().copy(heat = heat) }
        fontScale = 1.3f
        wait(1)
        compose.onAllNodesWithContentDescription("Tải xuống", substring = true).assertCountEquals(0)
        heat = null
        wait(2)
        compose.onAllNodesWithContentDescription("Tải xuống", substring = true).assertCountEquals(1)
    }

    /** Cả hai widget đều có từng số trong [spoken], nằm gọn trong khung chứ không bị cắt. */
    private fun assertWhole(vararg spoken: String) {
        val frames = allSizes.take(2).size
        for (text in spoken) {
            val nodes = compose.onAllNodesWithContentDescription(text).fetchSemanticsNodes()
            assertEquals(text, frames, nodes.size)
            for (node in nodes) assertEquals("$text bị khung cắt", node.size.height.toFloat(), node.boundsInWindow.height, 1f)
        }
    }

    @Test
    fun `bo cuc co bieu do`() {
        show(listOf(widget(1, 0, 0, 4, 7), widget(2, 0, 7, 3, 7)), seconds = 65) { Sample.reading(cpu = wave(it, 40, 9)) }
        capture("19-bieu-do")
        compose.runOnUiThread { model.change(model.settings.copy(perfGpu = false)) }
        capture("19b-bieu-do-tat-gpu")
        compose.onAllNodesWithContentDescription("Pin, 72%").assertCountEquals(2)
    }

    @Test
    fun `CPU qua tai`() {
        show(allSizes, seconds = 9) { Sample.reading(cpu = 98) }
        assertEquals(CpuState.Over, performance.cpuState)
        capture("20-qua-tai")
        compose.onAllNodesWithContentDescription("CPU, 98%, CPU quá tải").assertCountEquals(6)
    }

    @Test
    fun `mau doi ngay, canh bao cho giu du lau`() {
        show(allSizes, seconds = 4) { Sample.reading(cpu = 72, gpu = 55) }
        assertTrue(performance.cpuHigh && performance.gpuHigh)
        assertEquals(CpuState.Normal, performance.cpuState)
        val image = capture("37-mau-doi-ngay")
        assertEquals("Mọi bố cục đều đổi màu CPU", List(5) { true }, image.warnings("CPU, 72%"))
        // Cỡ 3 × 4 cũng có GPU nhưng chỉ có chữ, không có thanh
        assertEquals("Ba thanh GPU", 3, image.warnings("GPU, 55%").count { it })
        assertEquals("RAM thì không", List(5) { false }, image.warnings("RAM, 54%"))
    }

    /** Từng nơi đọc là [spoken] có vẽ màu cảnh báo không. */
    private fun Bitmap.warnings(spoken: String): List<Boolean> =
        compose.onAllNodesWithContentDescription(spoken).fetchSemanticsNodes().map { node ->
            val place = node.boundsInWindow
            val color = Tokens.Performance.warning.toArgb()
            (place.top.toInt() until place.bottom.toInt()).any { y ->
                (place.left.toInt() until place.right.toInt()).any { x -> getPixel(x, y) == color }
            }
        }

    @Test
    fun `may nong va sap het RAM`() {
        show(allSizes) { Sample.reading(ramUsed = 11.0, celsius = 44.2f, limit = Limit.Strong) }
        capture("21-may-nong")
        compose.onAllNodesWithContentDescription("RAM, 93%, Sắp thiếu RAM").assertCountEquals(5)
        open(Metric.Heat)
        compose.onNodeWithText("Nóng, đang giảm tốc").assertIsDisplayed()
        capture("25-nhiet")
    }

    @Test
    fun `GPU ban bat thuong`() {
        show(allSizes, seconds = 9) { Sample.reading(gpu = 72) }
        capture("31-gpu-ban")
        open(Metric.Gpu)
        wait(1)
        compose.onNodeWithText("Bận bất thường").assertIsDisplayed()
        capture("33-chi-tiet-gpu-ban")
    }

    @Test
    fun `may khong cho doc CPU va GPU`() {
        show(allSizes) { Sample.reading(cpu = null, gpu = null) }
        capture("36-khong-cpu-gpu")
        compose.onAllNodesWithText("CPU").assertCountEquals(0)
        open(Metric.Cpu)
        capture("36b-bang-khong-cpu-gpu")
        compose.onAllNodesWithText("CPU").assertCountEquals(0)
        compose.onAllNodesWithText("GPU").assertCountEquals(0)
        compose.onNodeWithText("đang dùng trong 11,8 GB").assertIsDisplayed()
    }

    @Test
    fun `cham mot so thi mo dung muc`() {
        show(listOf(widget(1, 0, 0, 4, 4)))
        compose.onNodeWithContentDescription("RAM, 54%").performClick()
        assertEquals(Panel.Performance, model.panel)
        assertEquals(Metric.Ram, model.metric)
        capture("26-ram")
        compose.onNodeWithText("Bộ nhớ").performClick()
        compose.onNodeWithText("đã dùng trong 247 GB").assertIsDisplayed()
        capture("28-bo-nho")
        compose.onNodeWithText("Pin").performClick()
        compose.onNodeWithText("đang dùng khoảng 0,8 W").assertIsDisplayed()
        capture("29-pin")
        compose.onNodeWithText("Mạng").performClick()
        compose.onNodeWithText("tải xuống, tải lên 0,7 MB/s").assertIsDisplayed()
        capture("27-mang")
        compose.onNodeWithContentDescription("Đóng").performClick()
        assertNull(model.panel)
    }

    @Test
    fun `vuot len va giu tren widget khong bi tinh la cham`() {
        show(listOf(widget(1, 0, 0, 4, 8)))
        // Vuốt trong lòng biểu đồ, chưa ra khỏi nút CPU
        compose.onRoot().performTouchInput { swipe(Offset(200.dp(), 230.dp()), Offset(200.dp(), 130.dp()), 200) }
        compose.waitForIdle()
        assertTrue("Vuốt lên mở menu Start", model.panel is Panel.Start)
        compose.runOnUiThread { model.closePanel() }
        compose.onRoot().performTouchInput { swipe(Offset(300.dp(), 200.dp()), Offset(100.dp(), 200.dp()), 200) }
        compose.waitForIdle()
        assertEquals(1, model.desktop.page)
        assertNull(model.panel)
        compose.runOnUiThread { model.desktop.jump(2, 0) }
        compose.waitForIdle()

        compose.onRoot().performTouchInput { down(Offset(200.dp(), 200.dp())) }
        compose.mainClock.advanceTimeBy(1000)
        compose.onRoot().performTouchInput { up() }
        assertTrue("Giữ để sắp xếp", model.editing)
        assertNull(model.panel)
        compose.onRoot().performTouchInput { click(Offset(200.dp(), 200.dp())) }
        compose.waitForIdle()
        assertNull("Đang sắp xếp thì chạm không mở bảng", model.panel)
    }

    @Test
    fun `bang CPU binh thuong, chi vao bieu do va doi nhip`() {
        show(listOf(widget(1, 0, 0, 4, 4)), seconds = 65) { Sample.reading(cpu = wave(it, 40, 9)) }
        open(Metric.Cpu)
        capture("23-cpu")
        compose.onNodeWithText("4 nhỏ").assertIsDisplayed()
        compose.onNodeWithText("2 mạnh").assertIsDisplayed()
        compose.onRoot().performTouchInput { down(Offset(250.dp(), 440.dp())) }
        compose.waitForIdle()
        capture("23b-chi-vao-bieu-do")
        compose.onNode(hasText("giây trước: ", substring = true)).assertIsDisplayed()
        compose.onRoot().performTouchInput { up() }

        compose.onNodeWithText("10 giây").performClick()
        assertEquals(10, model.settings.perfRate)
        val before = perf.reads
        wait(20)
        assertTrue("Đo mỗi 10 giây: ${perf.reads - before} lần", perf.reads - before in 1..3)
    }

    @Test
    fun `CPU ban thi hien app vua mo va mo duoc Thong tin app`() {
        show(listOf(widget(1, 0, 0, 4, 4)), seconds = 65) { Sample.reading(cpu = if (it < 30) wave(it, 45, 9) else 66) }
        open(Metric.Cpu)
        capture("24-cpu-ban")
        compose.onNodeWithText("App vừa mở").assertIsDisplayed()
        compose.onNodeWithContentDescription("Thông tin app Google Maps").performClick()
        assertEquals(listOf(Sample.key("Google Maps")), catalog.infoOpened)
        compose.onNodeWithText("Chăm sóc thiết bị").performClick()
        assertEquals(1, catalog.deviceCareOpened)
    }

    @Test
    @Config(qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `app vua mo tren man hinh hep`() {
        show(listOf(widget(1, 0, 0, 4, 4)), seconds = 8) { Sample.reading(cpu = 66) }
        open(Metric.Cpu)
        capture("38-app-vua-mo-hep")
        compose.onNodeWithContentDescription("Thông tin app Google Maps").assertIsDisplayed()
    }

    @Test
    fun `may khong co Cham soc thiet bi thi an nut`() {
        catalog.hasDeviceCare = false
        show(listOf(widget(1, 0, 0, 4, 4)), seconds = 8) { Sample.reading(cpu = 66) }
        open(Metric.Cpu)
        compose.onNodeWithText("Chăm sóc thiết bị").assertDoesNotExist()
        compose.onNodeWithContentDescription("Thông tin app Google Maps").assertIsDisplayed()
    }

    /** Lần dùng [app] kết thúc cách đây [ago] phút. Số đo lượn quanh [cpu] và [gpu]. */
    private fun session(app: String, minutes: Int, ago: Int, cpu: Int, gpu: Int, partial: Boolean = false): Session {
        val end = System.currentTimeMillis() - ago * 60_000L
        fun points(middle: Int) = List(60) { if (partial && it > 20) null else wave(it, middle, 6) }
        return Session(
            Sample.key(app), end - minutes * 60_000L, end, Stats(cpu, cpu + 20), Stats(gpu, gpu + 26), partial, points(cpu), points(gpu),
        )
    }

    private val fiveApps
        get() = listOf(
            session("CapCut", 21, 60, 72, 68),
            session("Google Maps", 12, 30, 54, 44),
            session("Máy ảnh", 2, 90, 60, 39, partial = true),
            session("Chrome", 8, 40, 44, 16),
            session("Spotify", 3, 45, 33, 6),
        )

    @Test
    fun `xem GPU theo app`() {
        recorded = fiveApps
        show(listOf(widget(1, 0, 0, 4, 4)))
        open(Metric.Gpu)
        compose.onNodeWithText("Theo app").performClick()
        capture("34-gpu-theo-app")
        compose.onNodeWithText("khi dùng CapCut, cao nhất 94%").assertIsDisplayed()
        compose.onRoot().performTouchInput { down(Offset(300.dp(), 360.dp())) }
        compose.onNode(hasText(" phút: ", substring = true)).assertIsDisplayed()
        capture("34c-cham-lich-su")
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Cập nhật mỗi").assertDoesNotExist()

        compose.onNodeWithText("Máy ảnh").performClick()
        compose.onNodeWithText("khi dùng Máy ảnh, cao nhất 65%, ghi chưa đủ").assertIsDisplayed()
        capture("34b-ghi-chua-du")

        // Đổi sang CPU thì giữ kiểu xem, còn RAM thì không có lịch sử
        compose.onNodeWithText("CPU").performClick()
        compose.onNodeWithText("khi dùng Máy ảnh, cao nhất 80%, ghi chưa đủ").assertIsDisplayed()
        compose.onNodeWithText("RAM").performClick()
        compose.onNodeWithText("Theo app").assertDoesNotExist()
        compose.onNodeWithText("Cập nhật mỗi").assertIsDisplayed()
    }

    @Test
    fun `chua ghi lan nao, bat roi mo app thi co`() {
        show(listOf(widget(1, 0, 0, 4, 4)))
        open(Metric.Cpu)
        compose.onNodeWithText("Theo app").performClick()
        capture("39-theo-app-dang-tat")
        compose.onNodeWithText("Bật \"Ghi hiệu năng từng app\"", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Ghi hiệu năng từng app").assertIsOff().performClick()
        compose.onNodeWithText("Chưa ghi được lần nào", substring = true).assertIsDisplayed()
        capture("39b-theo-app-da-bat")

        // Đi qua đúng vòng đời của Activity như khi mở app thật
        compose.runOnUiThread { model.open(Sample.key("Chrome")) }
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ShadowLooper.idleMainLooper(40, TimeUnit.SECONDS)
        assertTrue("Đọc mỗi 3 giây: ${perf.loads}", perf.loads in 13..14)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitUntil(5_000) {
            ShadowLooper.idleMainLooper()
            model.lastSessions(Metric.Cpu).isNotEmpty()
        }
        wait(2)
        open(Metric.Cpu)
        compose.onNodeWithText("Theo app").performClick()
        compose.onNodeWithText("khi dùng Chrome, cao nhất 60%").assertIsDisplayed()
        capture("41-lan-dung-ngan")
        compose.onRoot().performTouchInput { down(Offset(250.dp(), 355.dp())) }
        compose.onNode(hasText("giây: 60%", substring = true)).assertIsDisplayed().assert(hasText("sau 0", substring = true).not())
        capture("41b-cham-lan-dung-ngan")
        compose.onRoot().performTouchInput { up() }
    }

    @Test
    @Config(qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `theo app tren man hinh hep`() {
        recorded = fiveApps
        show(listOf(widget(1, 0, 0, 4, 4)), seconds = 8) { Sample.reading(cpu = 66) }
        open(Metric.Cpu)
        capture("40-bay-gio-hep")
        // Đang bận thì app vừa mở có kèm mức của lần dùng gần nhất
        compose.onNodeWithContentDescription("Thông tin app Google Maps, CPU 54%, 12 phút").assertExists()
        compose.onNodeWithText("Theo app").performClick()
        capture("40b-theo-app-hep")
        compose.onNodeWithText("khi dùng CapCut, cao nhất 92%").assertIsDisplayed()
    }

    @Test
    fun `tat GPU tren widget tu bang`() {
        show(listOf(widget(1, 0, 0, 4, 4)))
        open(Metric.Gpu)
        capture("32-gpu")
        val toggle = compose.onNode(isToggleable() and hasContentDescription("Hiện trên widget"))
        toggle.assertIsOn().performClick()
        toggle.assertIsOff()
        compose.onNodeWithText("thời gian GPU bận").assertIsDisplayed()
        compose.runOnUiThread { model.closePanel() }
        compose.onAllNodesWithContentDescription("GPU, 1%").assertCountEquals(0)
    }

    @Test
    fun `them tu bang them widget`() {
        show(emptyList())
        val before = perf.reads
        wait(2)
        assertEquals("Chưa có widget thì không đo", before, perf.reads)
        compose.runOnUiThread { model.openWidgets() }
        wait(2)
        assertTrue("Đang xem trước thì đo", perf.reads > before)
        capture("22-them-widget")
        compose.onNodeWithText("AeroLauncher").assertIsDisplayed()
        compose.onNodeWithContentDescription("Thêm Hiệu năng").performClick()
        assertEquals(Cell(0, 0, 4, 4), model.layout.items.single().cell)
        capture("22b-dang-sap-xep")
    }

    private fun Int.dp() = this * 3f

    private companion object {
        const val PAGE = 10L
    }
}
