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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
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
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
import com.alfrededison.aerolauncher.perf.BatteryFault
import com.alfrededison.aerolauncher.perf.ChartLine
import com.alfrededison.aerolauncher.perf.CpuState
import com.alfrededison.aerolauncher.perf.DIAL_ARC_BOTTOM
import com.alfrededison.aerolauncher.perf.Limit
import com.alfrededison.aerolauncher.perf.Metric
import com.alfrededison.aerolauncher.perf.Network
import com.alfrededison.aerolauncher.perf.PerfPoint
import com.alfrededison.aerolauncher.perf.PerfReading
import com.alfrededison.aerolauncher.perf.Performance
import com.alfrededison.aerolauncher.perf.PowerSource
import com.alfrededison.aerolauncher.perf.Space
import com.alfrededison.aerolauncher.perf.Tone
import com.alfrededison.aerolauncher.perf.plotsOf
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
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
    private lateinit var model: LauncherModel
    private var fontScale by mutableFloatStateOf(1f)
    private lateinit var measurer: TextMeasurer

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
            store.saveUsages(Sample.usages(now))
        }
        val history = NotificationHistory(Sample.historyDao(compose.activity), store, scope) { now }
        model = LauncherModel(compose.activity, catalog, FakeWidgets(), FakeBadges(), history, store, scope, performance) { now }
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
        compose.waitForIdle()
    }

    private fun wave(index: Int, middle: Int, reach: Int) = middle + (sin(index * .9) * reach).toInt()

    @Test
    fun `sau bo cuc luc binh thuong`() {
        show(allSizes)
        capture("18-cac-co")
        compose.onAllNodesWithContentDescription("CPU, 44%").assertCountEquals(5)
        compose.onAllNodesWithContentDescription("GPU, 1%").assertCountEquals(5)
        // Hai cỡ có đồng hồ lớn luôn hiện dung lượng, có GPU hay không
        compose.onAllNodesWithContentDescription("Bộ nhớ, 118 / 247 GB").assertCountEquals(2)
        compose.runOnUiThread { model.change(model.settings.copy(perfHidden = setOf(Metric.Gpu))) }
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

    @Test
    @Config(sdk = [33])
    fun `so phan tram khong bi cat`() = checkPercents("rong")

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `so phan tram khong bi cat tren man hinh hep`() = checkPercents("hep")

    /** Các cỡ nhỏ và cỡ biểu đồ 3 cột, khi CPU, GPU đều 100% có hình cảnh báo và máy 1 TB. */
    private fun checkPercents(file: String) {
        val small = listOf(widget(1, 0, 0, 4, 2), widget(2, 0, 2, 3, 2), widget(3, 0, 4, 2, 2), widget(4, 2, 4, 2, 3))
        val chart = listOf(widget(5, 0, 0, 3, 7))
        show(small + chart.map { it.copy(desktop = 20) }, seconds = 9) {
            Sample.reading(cpu = 100, gpu = 100, celsius = 44.2f).copy(storage = Space(612_000_000_000, 1_000_000_000_000))
        }
        val cut = mutableListOf<String>()
        // [index] là null thì lấy cái cuối, tức là ở desktop thứ hai
        fun check(name: String, image: Bitmap, spoken: String, index: Int?, strong: String, style: TextStyle, label: String? = null) {
            val node = compose.onAllNodesWithContentDescription(spoken).fetchSemanticsNodes().let { it.getOrNull(index ?: it.lastIndex) }
            if (node == null) {
                cut += "$name: không có $spoken thứ $index"
                return
            }
            val seen = image.whiteIn(node.boundsInWindow)
            val letters = whiteOf(strong, style)
            if (seen < letters * .9) cut += "$name, $spoken thứ $index: thiếu chữ, $seen / $letters"
            if (label != null && node.size.width < measurer.measure(label, AeroText.tiny).size.width) cut += "$name, $spoken thứ $index: thiếu tên"
        }
        val scales = listOf(.85f, 1f, 1.15f, 1.3f, 1.5f)
        val bars = AeroText.small.copy(color = Tokens.Palette.text, fontWeight = FontWeight.SemiBold)
        for (scale in scales) {
            fontScale = scale
            wait(1)
            val image = capture("44-$file-nho-$scale")
            for (index in 0..1) {
                check("chữ $scale", image, "CPU, 100%, CPU quá tải", index, "100%", AeroText.rowStrong)
                check("chữ $scale", image, "GPU, 100%, GPU đang bận", index, "100%", AeroText.rowStrong)
                check("chữ $scale", image, "RAM, 54%", index, "54%", AeroText.rowStrong)
            }
            check("chữ $scale", image, "CPU, 100%, CPU quá tải", 2, "CPU100%", bars)
            check("chữ $scale", image, "GPU, 100%, GPU đang bận", 2, "GPU100%", bars)
            check("chữ $scale", image, "RAM, 54%", 2, "RAM54%", bars)
        }
        compose.runOnUiThread { model.desktop.jump(2, 1) }
        wait(1)
        for (scale in scales) {
            fontScale = scale
            wait(1)
            val image = capture("44-$file-bieu-do-$scale")
            check("biểu đồ, chữ $scale", image, "GPU, 100%, GPU đang bận", null, "100%", AeroText.rowStrong, "GPU")
            check("biểu đồ, chữ $scale", image, "Pin, 72%", null, "72%", AeroText.rowStrong, "Pin")
        }
        assertEquals(emptyList<String>(), cut)
    }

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
                    model.change(model.settings.copy(perfHidden = if (gpu) emptySet() else setOf(Metric.Gpu)))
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

    /** Số điểm trắng của [text] khi vẽ đủ bằng [style], mặc định là kiểu chữ của giá trị. */
    private fun whiteOf(text: String, style: TextStyle = AeroText.rowStrong): Int {
        val layout = measurer.measure(text, style)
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
        compose.runOnUiThread { model.change(model.settings.copy(perfHidden = setOf(Metric.Gpu))) }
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
        val tip = { compose.onNode(hasText("giây trước: ", substring = true)).fetchSemanticsNode().config[SemanticsProperties.Text].single().text }
        val pointed = tip()
        compose.onRoot().performTouchInput { up() }

        compose.onRoot().performTouchInput { down(Offset(200.dp(), 440.dp())) }
        compose.waitForIdle()
        assertNotEquals(pointed, tip())
        compose.runOnUiThread { model.grip.slide(Offset(49.dp(), 0f)) }
        compose.onRoot().performTouchInput { moveBy(Offset(1.dp(), 0f)) }
        compose.waitForIdle()
        assertEquals("Cửa sổ trượt thì điểm chỉ vào vẫn ở dưới ngón tay", pointed, tip())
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
    fun `moi muc deu tat bat duoc tren widget`() {
        show(listOf(widget(1, 0, 0, 4, 4)))
        for (metric in Metric.entries) {
            open(metric)
            val toggle = compose.onNode(isToggleable() and hasContentDescription("Hiện trên widget"))
            toggle.assertIsOn().performClick()
            toggle.assertIsOff()
            capture("62-tat-${metric.name.lowercase()}")
            assertEquals(Metric.entries.take(metric.ordinal + 1).toSet(), model.settings.perfHidden)
        }
        compose.runOnUiThread { model.closePanel() }
        compose.waitForIdle()
        capture("62-tat-het")
        // Tắt hết thì widget vẫn mở được bảng để bật lại
        compose.onNodeWithContentDescription("Chạm để chọn số đo").performClick()
        assertEquals(Panel.Performance, model.panel)
        compose.onNode(isToggleable() and hasContentDescription("Hiện trên widget")).assertIsOff().performClick()
        assertEquals(Metric.entries.toSet() - Metric.Cpu, model.settings.perfHidden)
    }

    /** Lời đọc của từng mục trong [Sample.reading]. */
    private val spoken = mapOf(
        Metric.Cpu to "CPU, 44%",
        Metric.Gpu to "GPU, 1%",
        Metric.Ram to "RAM, 54%",
        Metric.Heat to "Nhiệt, 26,5 °C, Bình thường",
        Metric.Network to "Tải xuống, 2,3 MB/s, Tải lên, 0,7 MB/s",
        Metric.Storage to "Bộ nhớ, 118 / 247 GB",
        Metric.Battery to "Pin, 72%",
    )

    @Test
    @Config(sdk = [33])
    fun `chon so nao thi widget nho hien so do`() = checkChosen("rong", 4)

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `chon so nao thi widget nho hien so do tren man hinh hep`() = checkChosen("hep", 3)

    /** Mọi cách chọn từ một tới ba số: cỡ nào cũng hiện đủ, không hiện số đã tắt và không tràn khung. */
    private fun checkChosen(file: String, chart: Int) {
        // Xếp sao cho màn hình thấp cũng đủ chỗ. Trang sau có cỡ biểu đồ rộng [chart] cột
        val dials = listOf(widget(1, 0, 0, 4, 4), widget(2, 0, 4, 3, 4), widget(3, 0, 8, 2, 3), widget(4, 2, 8, 2, 2))
        val others = listOf(widget(5, 0, 0, chart, 7), widget(6, 0, 7, 4, 2), widget(7, 0, 9, 3, 2))
        show(dials + others.map { it.copy(desktop = 20) })
        val wrong = mutableListOf<String>()
        val choices = allChoices.filter { it.size <= 3 }
        for ((page, count) in listOf(0 to dials.size, 1 to others.size)) {
            compose.runOnUiThread { model.desktop.jump(2, page) }
            wait(1)
            for (chosen in choices) {
                choose(chosen)
                val name = chosen.joinToString("-") { it.name.lowercase() }
                if (chosen in picked) capture("63-$file-$page-$name")
                for ((metric, words) in spoken) {
                    val nodes = compose.onAllNodesWithContentDescription(words).fetchSemanticsNodes().filter { it.boundsInWindow.width > 0 }
                    val want = if (metric in chosen) count else 0
                    if (nodes.size != want) wrong += "$name, trang $page: ${metric.name} có ${nodes.size}, cần $want"
                    for (node in nodes) {
                        if (node.boundsInWindow.height < node.size.height - 1 || node.boundsInWindow.width < node.size.width - 1) {
                            wrong += "$name, trang $page: ${metric.name} bị khung cắt"
                        }
                    }
                }
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `chu to gap doi van chi hien so da chon`() {
        fontScale = 2f
        show(listOf(widget(1, 0, 0, 4, 4), widget(2, 0, 4, 3, 4), widget(3, 0, 8, 2, 3), widget(4, 2, 8, 2, 2)))
        for (chosen in picked) {
            choose(chosen)
            val image = capture("64-chu-to-${chosen.joinToString("-") { it.name.lowercase() }}")
            for ((metric, value) in listOf(Metric.Heat to "26,5 °C", Metric.Network to "↓ 2,3  ↑ 0,7")) {
                val letters = whiteOf(value, AeroText.small.copy(color = Tokens.Palette.text))
                for (node in compose.onAllNodesWithContentDescription(spoken.getValue(metric)).fetchSemanticsNodes()) {
                    val seen = image.whiteIn(node.boundsInWindow)
                    // Cỡ nhỏ được thu chữ một chút để số dài cũng vừa
                    assertTrue("$chosen: $value bị cắt, $seen / $letters", seen > letters * .85 && !image.endsInDots(node.boundsInWindow))
                }
            }
            for ((metric, words) in spoken) {
                val count = compose.onAllNodesWithContentDescription(words).fetchSemanticsNodes().size
                if (metric !in chosen) assertEquals("$chosen: ${metric.name} đã tắt", 0, count)
                // Cỡ 4 × 4 và 2 × 2 luôn còn ít nhất hai số, chỉ mạng mới bị bỏ sớm
                else if (chosen.size <= 2) assertTrue("$chosen: ${metric.name} có $count", count >= 2)
            }
        }
    }

    private val allChoices = (1 until (1 shl Metric.entries.size))
        .map { bits -> Metric.entries.filter { bits and (1 shl it.ordinal) != 0 }.toSet() }

    private fun choose(chosen: Set<Metric>) {
        compose.runOnUiThread { model.change(model.settings.copy(perfHidden = Metric.entries.toSet() - chosen)) }
        compose.waitForIdle()
    }

    /** Các ô đang hiện trên widget, theo lời đọc. */
    private fun cells() = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        .mapNotNull { node -> node.config.getOrNull(SemanticsProperties.ContentDescription)?.singleOrNull()?.let { it to node } }
        .filter { (words, _) -> metricStarts.any(words::startsWith) }

    private val metricStarts get() =
        if (Locale.getDefault().language == "vi") listOf("CPU, ", "GPU, ", "RAM, ", "Nhiệt, ", "Tải xuống, ", "Bộ nhớ, ", "Pin, ")
        else listOf("CPU, ", "GPU, ", "RAM, ", "Heat, ", "Download, ", "Storage, ", "Battery, ")

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `so lon tren bieu do khong bi ep o moi co chu`() {
        var reading = Sample.reading()
        show(listOf(widget(1, 0, 0, 3, 7))) { reading }
        val wrong = mutableListOf<String>()
        val facts = mutableMapOf<String, MutableMap<String, Float>>()
        fun check(name: String) {
            val cells = cells()
            // Chỉ tính khi có biểu đồ, tức là số đầu là số phần trăm vẽ được
            if (metricStarts.take(3).none(cells.first().first::startsWith)) return
            // Dòng chữ được ép phần trống trên dưới, nhưng chữ số cao khoảng .7 cỡ chữ thì phải còn nguyên
            val need = (Tokens.Performance.bigNumber.value * fontScale * .75f).dp()
            val top = cells.first().second.boundsInWindow.height
            if (top < need - 1) wrong += "$name, chữ $fontScale: số lớn cao $top, cần $need"
            for ((words, node) in cells) {
                if (metricStarts.drop(3).any(words::startsWith)) facts.getOrPut("$words, chữ $fontScale") { mutableMapOf() }[name] = node.boundsInWindow.height
            }
        }
        for (scale in (10..20).map { it / 10f }) {
            fontScale = scale
            for (chosen in allChoices) {
                choose(chosen)
                check(chosen.joinToString("-") { it.name })
            }
            choose(Metric.entries.toSet() - Metric.Heat)
            capture("65-so-lon-$scale")
            choose(setOf(Metric.Cpu, Metric.Gpu, Metric.Ram, Metric.Network, Metric.Battery))
            capture("65-so-lon-mang-$scale")
        }
        // Máy không đọc được nhiệt độ, chưa tắt số nào
        choose(Metric.entries.toSet())
        reading = reading.copy(heat = null)
        wait(2)
        check("không có nhiệt")
        capture("65-so-lon-khong-nhiet")
        for (words in listOf("CPU, 44%", "RAM, 54%", "GPU, 1%", "Bộ nhớ, 118 / 247 GB", "Pin, 72%")) {
            compose.onAllNodesWithContentDescription(words).assertCountEquals(1)
        }
        // Một số phải cao như nhau ở mọi cách chọn, thấp hơn là bị ép
        for ((fact, heights) in facts) heights.filterValues { it < heights.values.max() - 2 }.forEach { (name, height) -> wrong += "$name, $fact: cao $height" }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    @Config(sdk = [33])
    fun `bieu do GPU va RAM van co hinh canh bao`() {
        show(listOf(widget(1, 0, 0, 4, 7)), seconds = 9) { Sample.reading(gpu = 72, ramUsed = 11.0) }
        for ((metric, words) in listOf(Metric.Gpu to "GPU, 72%, GPU đang bận", Metric.Ram to "RAM, 93%, Sắp thiếu RAM")) {
            choose(setOf(metric, Metric.Heat, Metric.Battery))
            val image = capture("66-bieu-do-${metric.name.lowercase()}-canh-bao")
            val place = compose.onNodeWithContentDescription(words).fetchSemanticsNode().boundsInWindow
            assertTrue("${metric.name} thiếu hình cảnh báo", image.marksIn(place).isNotEmpty())
        }
    }

    @Test
    @Config(sdk = [33])
    fun `gia tri va canh bao doi thi khong so nao luc an luc hien`() = checkSteady(1f, 1.5f)

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `gia tri va canh bao doi thi khong so nao luc an luc hien tren man hinh hep`() = checkSteady(1f, 1.3f, 2f)

    @Test
    @Config(sdk = [33], qualifiers = "en-w360dp-h740dp-480dpi")
    fun `gia tri va canh bao doi thi khong so nao luc an luc hien tieng Anh`() = checkSteady(1f, 1.3f, 2f)

    /** Ở mọi cách chọn, các số trên widget không đổi khi tốc độ mạng, nhiệt độ, GPU hoặc pin đổi, kể cả khi có cảnh báo. */
    private fun checkSteady(vararg scales: Float) {
        val idle = Sample.reading()
        val battery = idle.battery!!
        fun network(down: Float, up: Float) = idle.copy(network = idle.network!!.copy(down = down * 1e6f, up = up * 1e6f))
        val readings = mapOf(
            "rảnh" to idle,
            "mạng chậm" to network(.3f, .1f),
            "mạng vừa" to network(12f, 1.1f),
            "mạng nhanh" to network(112f, 108f),
            "hơi nóng" to Sample.reading(celsius = 39.4f),
            "nóng" to Sample.reading(celsius = 44.4f),
            "pin có sự cố" to idle.copy(battery = battery.copy(fault = BatteryFault.Broken)),
            "pin 9" to idle.copy(battery = battery.copy(percent = 9)),
            "pin đầy" to idle.copy(battery = battery.copy(percent = 100, source = PowerSource.Plugged)),
            // Vọt lên rồi thôi, chưa đủ lâu để thành cảnh báo bận
            "GPU 100" to Sample.reading(gpu = 100),
        )
        var reading = idle
        show(listOf(widget(1, 0, 0, 2, 3), widget(2, 2, 0, 2, 2), widget(3, 0, 3, 3, 4), widget(4, 0, 7, 4, 3))) { reading }
        val seen = mutableMapOf<String, MutableMap<List<String>, MutableList<String>>>()
        for ((name, next) in readings) {
            for (scale in scales) {
                // Về bình thường rồi mới đổi, để GPU không kịp thành bận
                reading = idle
                wait(2)
                reading = next
                wait(2)
                fontScale = scale
                for (chosen in allChoices.filter { it.size >= 3 }) {
                    choose(chosen)
                    val starts = cells().map { (words, _) -> words.substringBefore(',') }
                    seen.getOrPut("$chosen, chữ $scale") { mutableMapOf() }.getOrPut(starts) { mutableListOf() } += name
                }
            }
        }
        assertEquals(emptyMap<String, Any>(), seen.filterValues { it.size > 1 })
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w360dp-h740dp-480dpi")
    fun `pin co su co thi dong duoi van co pin va hinh canh bao`() {
        val idle = Sample.reading()
        show(listOf(widget(1, 0, 0, 4, 3))) { idle.copy(battery = idle.battery!!.copy(fault = BatteryFault.Broken)) }
        val image = capture("70-pin-su-co-4x3")
        val place = compose.onNodeWithContentDescription("Battery, 72%", substring = true).fetchSemanticsNode().boundsInWindow
        assertTrue("Thiếu hình cảnh báo", image.marksIn(place).isNotEmpty())
        assertFalse("Số pin bị cắt", image.endsInDots(place))
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w360dp-h740dp-480dpi")
    fun `chu gap doi khong cat ten va so o co lon`() {
        val idle = Sample.reading(gpu = 100)
        show(listOf(widget(1, 0, 0, 3, 7), widget(2, 0, 7, 4, 4)), seconds = 9) { idle.copy(battery = idle.battery!!.copy(fault = BatteryFault.Broken)) }
        fontScale = 2f
        val cut = mutableListOf<String>()
        fun place(start: String, index: Int) =
            compose.onAllNodesWithContentDescription(start, substring = true).fetchSemanticsNodes().map { it.boundsInWindow }.sortedBy { it.top }[index]
        fun check(name: String, image: Bitmap, place: Rect) {
            if (image.endsInDots(place)) cut += name
        }
        choose(Metric.entries.toSet())
        check("nhiệt độ, cỡ 3 × 7", capture("71-tat-ca"), place("Heat, ", 0))
        choose(Metric.entries.toSet() - Metric.Gpu)
        var row = place("RAM, ", 0)
        check("tên RAM, cỡ 3 × 7", capture("71-khong-gpu"), row.copy(right = row.left + row.width * .38f))
        choose(setOf(Metric.Cpu, Metric.Gpu, Metric.Ram))
        row = place("GPU, ", 1)
        val value = measurer.measure("100%", AeroText.rowStrong).size.width
        check("tên GPU, cỡ 4 × 4", capture("71-gpu"), Rect(row.left, row.top, row.right - value, row.top + row.height * .6f))
        choose(setOf(Metric.Cpu, Metric.Heat, Metric.Battery))
        row = place("Battery, ", 1)
        check("tên pin dưới đồng hồ, cỡ 4 × 4", capture("71-pin"), Rect(row.left - 8.dp(), row.top + row.width * DIAL_ARC_BOTTOM, row.right + 8.dp(), row.bottom))
        assertEquals(emptyList<String>(), cut)
    }

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `con cho thi khong bo so da chon`() {
        val tall = widget(1, 0, 0, 3, 4)
        val small = widget(2, 0, 4, 2, 3)
        val wide = widget(3, 0, 7, 4, 3)
        show(listOf(tall, small, wide))
        val order = mutableListOf<String>()
        fun count(scale: Float, metric: Metric, want: Int, vararg chosen: Metric) {
            fontScale = scale
            choose(chosen.toSet())
            capture("67-con-cho-$scale-${chosen.joinToString("-") { it.name.lowercase() }}")
            val count = compose.onAllNodesWithContentDescription(spoken.getValue(metric)).fetchSemanticsNodes().size
            if (count != want) order += "${chosen.toList()}, chữ $scale: ${metric.name} có $count, cần $want"
        }
        // Widget 3 × 4 chỉ có hai đồng hồ thì còn cả nửa dưới
        for (scale in listOf(1.8f, 2f)) for (last in listOf(Metric.Storage, Metric.Battery)) count(scale, last, 3, Metric.Cpu, Metric.Ram, last)
        count(1.5f, Metric.Network, 3, Metric.Cpu, Metric.Ram, Metric.Network)
        count(1.5f, Metric.Heat, 3, Metric.Cpu, Metric.Heat, Metric.Network)
        count(1.5f, Metric.Network, 3, Metric.Cpu, Metric.Heat, Metric.Network)
        // Widget 2 × 3: mạng không vừa cạnh nhiệt thì tới pin
        count(1.5f, Metric.Battery, 3, Metric.Cpu, Metric.Ram, Metric.Heat, Metric.Network, Metric.Battery)
        // Chữ to vừa thì hai số ở dòng dưới thu nhỏ một chút, GPU không bị bỏ
        count(1.3f, Metric.Gpu, 3, Metric.Cpu, Metric.Ram, Metric.Heat, Metric.Gpu, Metric.Storage)
        // Widget 4 × 3 rộng nên hiện hơn hai số ở dòng dưới, còn 2 × 3 thì chỉ hai số
        count(1f, Metric.Battery, 2, Metric.Cpu, Metric.Ram, Metric.Heat, Metric.Gpu, Metric.Battery)
        // Widget 3 × 4: mạng xuống dòng cuối để pin lên hàng trên, và ngược lại
        fun tall(scale: Float, chosen: Set<Metric>) {
            fontScale = scale
            choose(chosen)
            capture("67-3x4-$scale-${chosen.size}")
            val bottom = compose.onAllNodesWithContentDescription("CPU, 44%").fetchSemanticsNodes().map { it.boundsInWindow.top }.sorted()[1]
            val seen = cells().filter { (_, node) -> node.boundsInWindow.bottom < bottom }.map { (words, _) -> words }
            val missing = chosen.filter { spoken.getValue(it) !in seen }
            if (missing.isNotEmpty()) order += "3 × 4, chữ $scale: thiếu $missing"
        }
        tall(1.3f, Metric.entries.toSet() - Metric.Storage)
        tall(1.5f, setOf(Metric.Cpu, Metric.Ram, Metric.Heat, Metric.Network, Metric.Battery))
        assertEquals(emptyList<String>(), order)
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w360dp-h740dp-480dpi")
    fun `chu to van doc duoc ten va so phan tram`() = checkEnds("en", mapOf(Metric.Gpu to "GPU, 44%", Metric.Storage to "Storage, 48 / 100 GB", Metric.Battery to "Battery, 72%"))

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `chu to van doc duoc ten va so phan tram tieng Viet`() = checkEnds("vi", mapOf(Metric.Gpu to "GPU, 44%", Metric.Storage to "Bộ nhớ, 48 / 100 GB", Metric.Battery to "Pin, 72%"))

    /** Chữ cuối của tên và của số không thành dấu ba chấm. */
    private fun checkEnds(file: String, spoken: Map<Metric, String>) {
        show(listOf(widget(1, 0, 0, 2, 3), widget(2, 2, 0, 2, 2))) { Sample.reading(gpu = 44).copy(storage = Space(48_000_000_000, 100_000_000_000)) }
        val cut = mutableListOf<String>()
        fun place(metric: Metric, index: Int) = compose.onAllNodesWithContentDescription(spoken.getValue(metric)).fetchSemanticsNodes()[index].boundsInWindow
        for (scale in listOf(1f, 1.3f, 1.5f, 1.6f, 1.7f, 1.8f, 1.9f, 2f)) {
            fontScale = scale
            for (metric in spoken.keys) {
                choose(setOf(Metric.Cpu, Metric.Ram, metric))
                val image = capture("68-$file-so-${metric.name.lowercase()}-$scale")
                if (image.endsInDots(place(metric, 0))) cut += "Chữ $scale: số ${metric.name}"
            }
            choose(setOf(Metric.Storage, Metric.Battery))
            val image = capture("68-$file-ten-$scale")
            val value = measurer.measure("100%", AeroText.small.copy(fontWeight = FontWeight.SemiBold)).size.width
            for (metric in listOf(Metric.Storage, Metric.Battery)) {
                val row = place(metric, 1)
                if (image.endsInDots(Rect(row.left, row.top, row.right - value, row.bottom))) cut += "Chữ $scale: tên ${metric.name}"
            }
        }
        assertEquals(emptyList<String>(), cut)
    }

    /** Chữ sáng ngoài cùng bên phải thấp như dấu chấm. */
    private fun Bitmap.endsInDots(place: Rect): Boolean {
        fun rows(x: Int) = (place.top.toInt() until place.bottom.toInt()).filter { y ->
            getPixel(x, y).let { Color.red(it) > 205 && Color.green(it) > 205 && Color.blue(it) > 215 }
        }
        val last = (place.left.toInt() until place.right.toInt()).last { rows(it).isNotEmpty() }
        val seen = (last - 4.dp().toInt()..last).flatMap(::rows)
        return seen.max() - seen.min() < 4.dp()
    }

    @Test
    @Config(sdk = [33])
    fun `ghi chu trong bang hien du ma khong can cuon`() {
        show(listOf(widget(1, 0, 0, 4, 4)))
        for ((metric, note) in listOf(
            Metric.Cpu to "Tính theo xung nhịp",
            Metric.Heat to "Máy tự chạy chậm lại",
            Metric.Battery to "Một số máy báo dòng điện",
        )) {
            open(metric)
            capture("69-ghi-chu-${metric.name.lowercase()}")
            val node = compose.onNodeWithText(note, substring = true).fetchSemanticsNode()
            assertEquals("${metric.name}: ghi chú bị khuất", node.size.height.toFloat(), node.boundsInWindow.height, 1f)
        }
    }

    private val picked = listOf(
        setOf(Metric.Ram),
        setOf(Metric.Network),
        setOf(Metric.Heat, Metric.Battery),
        setOf(Metric.Heat, Metric.Network),
        setOf(Metric.Storage, Metric.Battery),
        setOf(Metric.Ram, Metric.Heat, Metric.Battery),
        setOf(Metric.Gpu, Metric.Heat, Metric.Network),
        setOf(Metric.Network, Metric.Storage, Metric.Battery),
        setOf(Metric.Cpu, Metric.Ram, Metric.Network),
    )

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

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `pin chi hien canh bao khi co su co`() {
        var battery = Sample.reading().battery!!
        show(listOf(widget(1, 0, 0, 3, 7))) { Sample.reading().copy(battery = battery) }
        open(Metric.Battery)
        for (word in listOf("Tình trạng", "Tốt")) compose.onAllNodesWithText(word, substring = true).assertCountEquals(0)
        battery = battery.copy(fault = BatteryFault.Broken)
        wait(2)
        capture("46-pin-su-co")
        compose.onNodeWithText("Nên kiểm tra pin").assertIsDisplayed()
        compose.runOnUiThread { model.closePanel() }
        compose.waitForIdle()
        capture("46b-pin-su-co-widget")
        compose.onNodeWithContentDescription("Pin, 72%, Nên kiểm tra pin").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `canh bao khong de len vanh dong ho`() {
        show(listOf(widget(1, 0, 0, 4, 4), widget(2, 0, 4, 3, 4), widget(3, 0, 8, 2, 3)), seconds = 9) { Sample.reading(cpu = 98, ramUsed = 11.0) }
        for (scale in listOf(1f, 1.15f, 1.3f, 1.5f)) {
            fontScale = scale
            wait(1)
            val image = capture("47-canh-bao-dong-ho-$scale")
            val dials = compose.onAllNodesWithContentDescription("CPU, 98%, CPU quá tải").fetchSemanticsNodes().map { it.boundsInWindow }
            val rams = compose.onAllNodesWithContentDescription("RAM, 93%, Sắp thiếu RAM").fetchSemanticsNodes().map { it.boundsInWindow }
            assertEquals("Chữ $scale", 3, rams.size)
            for ((index, dial) in (dials.take(2) + rams).withIndex()) {
                // Tên dài được lấn ra ngoài đồng hồ một chút
                val marks = image.marksIn(dial.inflate(Tokens.Performance.gap.value.toInt().dp()))
                assertTrue("Chữ $scale, đồng hồ $index: không có hình cảnh báo", marks.isNotEmpty())
                // Vành luôn nằm sát mép trên và rộng bằng .93 đồng hồ
                val arcBottom = dial.top + dial.width * DIAL_ARC_BOTTOM
                assertTrue("Chữ $scale, đồng hồ $index: hình cảnh báo đè vành", marks.min() >= arcBottom - 1)
            }
            assertEquals("Chữ $scale: đồng hồ CPU cỡ nhỏ có hình cảnh báo", 0, image.marksIn(dials[2]).size)
            assertTrue("Chữ $scale: dòng dưới thiếu hình cảnh báo", image.marksIn(dials[3]).isNotEmpty())
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w360dp-h740dp-480dpi")
    fun `ten canh bao tieng Anh hien du o co chu thuong`() {
        show(listOf(widget(1, 0, 0, 4, 4), widget(2, 0, 4, 3, 4)), seconds = 9) { Sample.reading(cpu = 98, ramUsed = 11.0) }
        val image = capture("48-canh-bao-en")
        val dials = compose.onAllNodesWithContentDescription("CPU, 98%, CPU overloaded").fetchSemanticsNodes().map { it.boundsInWindow }
        assertEquals(2, dials.size)
        val letters = whiteOf("CPU overloaded", AeroText.small.copy(color = Tokens.Palette.text, fontWeight = FontWeight.Medium))
        for ((index, dial) in dials.withIndex()) {
            val below = Rect(dial.left - 8.dp(), dial.top + dial.width * DIAL_ARC_BOTTOM, dial.right + 8.dp(), dial.bottom)
            // Tên thu nhỏ tới .8 nên số điểm trắng giảm theo, còn "CPU" thì chỉ được khoảng một phần tư
            val seen = image.whiteIn(below)
            assertTrue("Đồng hồ $index chỉ có $seen / $letters", seen > letters * .5)
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `khong co mang thi pin van con tren widget bieu do hep`() {
        // Bộ nhớ dài tới mức pin phải lên hàng của mạng
        show(listOf(widget(1, 0, 0, 3, 7))) { Sample.reading().copy(network = null, storage = Space(1_612_000_000_000, 2_000_000_000_000)) }
        for (scale in listOf(1f, 1.15f, 1.3f, 1.5f)) {
            fontScale = scale
            wait(1)
            compose.onAllNodesWithContentDescription("Pin, 72%").assertCountEquals(1)
        }
    }

    @Test
    fun `bieu do cong suat`() {
        val battery = Sample.reading().battery!!
        var source = PowerSource.Battery
        show(emptyList()) { Sample.reading() }
        perf.next = {
            Sample.reading().copy(battery = battery.copy(source = source, milliAmps = if (source == PowerSource.Charging) 4000.0 else wave(it, 700, 250).toDouble()))
        }
        open(Metric.Battery)
        wait(65)
        capture("49-cong-suat")
        val axis = compose.onNodeWithText("60 giây trước").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput { down(Offset(axis.left + 60.dp(), axis.top - 60.dp())) }
        compose.waitForIdle()
        capture("49b-cong-suat-do")
        // Từ 450 tới 950 mA, 3,6 V
        val tip = compose.onNodeWithText("giây trước: ", substring = true).fetchSemanticsNode().config[SemanticsProperties.Text].single().text
        val watts = Regex("(\\d+,\\d) W$").find(tip)?.groupValues?.get(1)?.replace(',', '.')?.toFloat()
        assertTrue(tip, watts != null && watts in 1.6f..3.5f)
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Biểu đồ là công suất", substring = true).assertExists()
        assertFalse("Chỉ có mức dùng thì không cần chú thích", compose.onAllNodesWithText("Đang sạc").fetchSemanticsNodes().any())

        source = PowerSource.Charging
        wait(20)
        compose.onNodeWithText("đang sạc khoảng 14,4 W").assertIsDisplayed()
        for (name in listOf("Đang dùng", "Đang sạc")) compose.onNodeWithText(name).assertIsDisplayed()
        compose.onNodeWithText("“Đang sạc” là phần nạp vào pin", substring = true).assertExists()
        capture("50-cong-suat-sac")
        val now = compose.onNodeWithText("Bây giờ").fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput { down(Offset(now.center.x, now.top - 60.dp())) }
        compose.waitForIdle()
        compose.onNodeWithText("+14,4 W", substring = true).assertExists()
        compose.onRoot().performTouchInput { up() }

        source = PowerSource.Plugged
        wait(2)
        compose.onNodeWithText("đang cắm sạc, không nạp thêm").assertIsDisplayed()
        compose.onAllNodesWithText("60 giây trước").assertCountEquals(0)
        source = PowerSource.Battery
        wait(8)
        capture("51-cong-suat-sau-sac")
        compose.onNodeWithText("“Đang sạc” là phần nạp vào pin", substring = true).assertExists()
    }

    @Test
    @Config(sdk = [33])
    fun `bieu do de trong hoac noi qua cho khong co so`() {
        val battery = checkNotNull(Sample.reading().battery)
        val points = listOf(PowerSource.Battery, PowerSource.Charging, PowerSource.Battery).mapIndexed { index, source ->
            PerfPoint(index * 1000L, Sample.reading().copy(battery = battery.copy(source = source)))
        }
        fun spots(gaps: Boolean) = plotsOf(points, listOf(ChartLine({ it.watts }, Tone.Normal, gaps = gaps)), 0f..1f).single().spots
        assertEquals(listOf(true, false, true), spots(gaps = true).map { it != null })
        assertEquals(listOf(true, true), spots(gaps = false).map { it != null })
    }

    @Test
    fun `widget co tia set truoc cong suat sac`() {
        var source = PowerSource.Plugged
        show(listOf(widget(1, 0, 0, 4, 7))) {
            Sample.reading().copy(battery = Sample.reading().battery!!.copy(source = source, milliAmps = 4000.0))
        }
        /** Số điểm trắng của chữ và các cột có màu tia sét trong ô pin. */
        fun look(name: String, spoken: String): Pair<Int, List<Int>> {
            val image = capture(name)
            val place = compose.onNodeWithContentDescription(spoken).fetchSemanticsNode().boundsInWindow
            val color = Tone.Warning.color.toArgb()
            val columns = (place.left.toInt() until place.right.toInt()).filter { x ->
                (place.top.toInt() until place.bottom.toInt()).any { y -> image.getPixel(x, y) == color }
            }
            return image.whiteIn(place) to columns
        }
        val letters = whiteOf("14,4 W", AeroText.small.copy(color = Tokens.Palette.text))
        val (plugged, none) = look("52-widget-khong-sac", "Pin, 72%")
        assertEquals("Cắm mà không nạp thì không có tia sét", emptyList<Int>(), none)
        source = PowerSource.Battery
        wait(2)
        val (used, still) = look("52-widget-dang-dung", "Pin, 72%")
        assertTrue("Thiếu số W", used - plugged > letters * .9)
        assertEquals("Đang dùng pin thì không có tia sét", emptyList<Int>(), still)
        source = PowerSource.Charging
        wait(2)
        val (charged, bolt) = look("52-widget-sac", "Pin, 72%, đang sạc khoảng 14,4 W")
        assertTrue("Thiếu số W", charged - plugged > letters * .9)
        assertTrue("Thiếu tia sét", bolt.size > 5.dp())
    }

    @Test
    @Config(sdk = [33])
    fun `dong pin duoi hai dong ho`() = checkBatteryRow("rong")

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `dong pin duoi hai dong ho tren man hinh hep`() = checkBatteryRow("hep")

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `pin 100 phan tram khong bi cat khi chu rat to`() = checkFullBattery("360", 2f)

    @Test
    @Config(sdk = [33], qualifiers = "vi-w320dp-h740dp-480dpi")
    fun `pin 100 phan tram khong bi cat tren man hinh rat hep`() = checkFullBattery("320", 1.5f)

    private fun checkFullBattery(file: String, scale: Float) {
        fontScale = scale
        val battery = Sample.reading().battery!!.copy(percent = 100, source = PowerSource.Plugged)
        var reading = Sample.reading().copy(battery = battery)
        show(listOf(widget(1, 0, 0, 4, 4))) { reading }
        for ((fault, spoken) in listOf(null to "Pin, 100%", BatteryFault.Hot to "Pin, 100%, Pin quá nóng")) {
            reading = reading.copy(battery = battery.copy(fault = fault))
            wait(2)
            val image = capture("55-pin-day-$file-$fault")
            val place = compose.onNodeWithContentDescription(spoken).fetchSemanticsNode().boundsInWindow
            val seen = image.whiteIn(place)
            assertTrue("$fault: $seen / ${whiteOf("100%")}", seen > whiteOf("100%") * .9)
        }
    }

    @Test
    @Config(sdk = [33])
    fun `chu to gap doi thi bo bot chu khong cat`() = checkDoubleText("rong")

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `chu to gap doi thi bo bot chu khong cat tren man hinh hep`() = checkDoubleText("hep")

    private fun checkDoubleText(file: String) {
        show(listOf(widget(1, 0, 0, 4, 4), widget(2, 0, 4, 3, 4), widget(3, 0, 8, 2, 2)) + widget(4, 0, 0, 4, 7).copy(desktop = 20), seconds = 20) {
            Sample.reading(gpu = 12)
        }
        // Chỉ các ô đang thấy, vì desktop bên cạnh cũng được vẽ sẵn
        fun nodes(spoken: String) = compose.onAllNodesWithContentDescription(spoken).fetchSemanticsNodes().map { it.boundsInWindow }.filter { it.width > 0 }
        val ring = Tokens.Performance.chartDotRingColor.toArgb()
        fun Bitmap.hasChart(place: Rect) = (place.top.toInt() until place.bottom.toInt()).any { y ->
            (place.left.toInt() until place.right.toInt()).any { x -> getPixel(x, y) == ring }
        }

        fontScale = 1.5f
        wait(1)
        capture("57-$file-dong-ho-1.5")
        assertEquals("Cỡ 1.5 chưa phải bỏ gì", 3, nodes("GPU, 12%").size)
        assertEquals(2, nodes("Bộ nhớ, 118 / 247 GB").size)
        fontScale = 2f
        wait(1)
        capture("57-$file-dong-ho-2.0")
        val (wideCpu, tallCpu, barsCpu) = nodes("CPU, 44%")
        assertEquals("Cỡ 2x2 bỏ GPU", 2, nodes("GPU, 12%").size)
        val barsRam = nodes("RAM, 54%")[2]
        assertTrue("Cỡ 2x2 bị cắt", barsRam.height >= barsCpu.height && barsRam.bottom <= barsCpu.top + 104.dp())
        assertTrue("Đồng hồ cỡ 3x4 nhỏ quá: ${tallCpu.width}", tallCpu.width >= Tokens.Performance.dialMin.value.toInt().dp())
        val storage = nodes("Bộ nhớ, 118 / 247 GB").single()
        val heat = nodes("Nhiệt, 26,5 °C, Bình thường").first()
        // Cột bên phải nằm giữa widget cao 4 nửa hàng, nên trên và dưới còn trống bằng nhau
        val free = 4 * 52.dp() - (storage.bottom - heat.top)
        assertTrue("Cột bên phải cỡ 4x4 chạm mép: $free", free >= 16.dp())
        assertTrue(wideCpu.bottom < storage.bottom)

        compose.runOnUiThread { model.desktop.jump(2, 1) }
        fontScale = 1.5f
        wait(1)
        assertTrue("Cỡ 1.5 còn biểu đồ", capture("57-$file-bieu-do-1.5").hasChart(nodes("CPU, 44%").last()))
        fontScale = 2f
        wait(1)
        val image = capture("57-$file-bieu-do-2.0")
        assertFalse("Biểu đồ bị ép dẹt", image.hasChart(nodes("CPU, 44%").last()))
        val ram = image.whiteIn(nodes("RAM, 54%").last())
        val whole = listOf("6,4 / 11,8 GB", "6,4 GB").map { whiteOf(it) }
        assertTrue("RAM bị cắt: $ram / $whole", whole.any { ram > it * .95 && ram < it * 1.05 })
    }

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `dong ho qua nho thi hien CPU va RAM bang chu`() {
        var reading = Sample.reading()
        show(listOf(widget(1, 0, 0, 4, 4))) { reading }
        fontScale = 1.5f
        wait(1)
        capture("59-dong-ho-1.5")
        fun place(metric: String) = compose.onNodeWithContentDescription(metric, substring = true).fetchSemanticsNode().boundsInWindow
        assertTrue("Cỡ 1.5 còn đồng hồ", place("CPU, ").right < place("RAM, ").left)
        fontScale = 2f
        for ((kind, next) in listOf(
            "thuong" to reading,
            "ban" to Sample.reading(cpu = 98, ramUsed = 11.0),
            "day" to Sample.reading(cpu = 100, ramUsed = 11.8),
        )) {
            reading = next
            wait(9)
            val image = capture("59-chu-2.0-$kind")
            val cpu = place("CPU, ")
            val ram = place("RAM, ")
            assertEquals("CPU và RAM thẳng lề", cpu.left to cpu.right, ram.left to ram.right)
            assertTrue("Đè lên nhau", cpu.bottom <= ram.top && ram.bottom <= place("Pin, ").top)
            for ((spot, percent) in listOf(cpu to reading.cpu!!.percent, ram to reading.ram.percent)) {
                val seen = image.whiteIn(spot)
                val letters = whiteOf("$percent%")
                assertTrue("$kind: $seen / $letters", seen > letters * .95 && seen < letters * 1.05)
            }
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `may 1 TB van con ten CPU va RAM, co chu khong doi`() {
        val terabyte = Space(612_000_000_000, 1_000_000_000_000)
        for ((storage, text) in listOf(Sample.reading().storage to "118 GB", terabyte to "612 GB")) {
            var reading = Sample.reading(cpu = 9).copy(storage = storage)
            if (storage == terabyte) perf.next = { reading } else show(listOf(widget(1, 0, 0, 4, 4))) { reading }
            fontScale = 2f
            val names = listOf(9 to 6.4, 98 to 11.0, 100 to 11.8).map { (cpu, ram) ->
                reading = Sample.reading(cpu = cpu, ramUsed = ram).copy(storage = storage)
                wait(9)
                val image = capture("60-ten-${storage.total / 1_000_000_000}-$cpu")
                val disk = compose.onNodeWithContentDescription("Bộ nhớ, ", substring = true).fetchSemanticsNode().boundsInWindow
                val value = whiteOf(text)
                assertTrue("Dung lượng", image.whiteIn(disk).let { it > value * .95 && it < value * 1.05 })
                listOf("CPU, " to "$cpu%", "RAM, " to "${reading.ram.percent}%").map { (metric, percent) ->
                    val row = compose.onNodeWithContentDescription(metric, substring = true).fetchSemanticsNode().boundsInWindow
                    val seen = image.whiteIn(row)
                    assertTrue("$percent: $seen", seen > whiteOf(percent) * .95)
                    image.nameIn(row)
                }
            }
            // Chữ CPU và RAM cao bằng nhau, và không đổi khi số đổi hay có cảnh báo
            val heights = names.flatten().map { it.height }
            assertTrue("Cỡ tên đổi: $heights", heights.max() - heights.min() <= 2f)
            assertTrue("Tên nhỏ quá: $heights", heights.min() > 14.dp())
            for (at in 0..1) assertTrue("Tên bị cắt: $names", names.map { it[at].width }.let { it.max() - it.min() <= 2f && it.min() > 20.dp() })
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w360dp-h740dp-480dpi")
    fun `canh bao pin khong lam doi CPU, RAM va dung luong`() {
        val idle = Sample.reading()
        var reading = idle
        show(listOf(widget(1, 0, 0, 4, 4))) { reading }
        fun places() = listOf("CPU, ", "RAM, ", "Storage, ").map {
            compose.onNodeWithContentDescription(it, substring = true).fetchSemanticsNode().boundsInWindow
        }
        val changed = mutableListOf<String>()
        for (storage in listOf(idle.storage, Space(64_000_000_000, 128_000_000_000), Space(612_000_000_000, 1_000_000_000_000))) {
            for (step in 30..40) {
                fontScale = step / 20f
                reading = idle.copy(storage = storage)
                wait(2)
                val before = places()
                reading = reading.copy(battery = idle.battery!!.copy(fault = BatteryFault.Hot))
                wait(2)
                if (places() != before) changed += "${storage.total / 1_000_000_000} GB, chữ $fontScale"
            }
        }
        assertEquals(emptyList<String>(), changed)
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w412dp-h869dp-480dpi")
    fun `ten Battery chi nho vua du khi con dong ho`() {
        fontScale = 2f
        var reading = Sample.reading().copy(storage = Space(612_000_000_000, 1_000_000_000_000))
        show(listOf(widget(1, 0, 0, 4, 4))) { reading }
        fun name(percent: Int): Rect {
            reading = reading.copy(battery = reading.battery!!.copy(percent = percent))
            wait(2)
            val image = capture("61-battery-$percent")
            return image.nameIn(compose.onNodeWithContentDescription("Battery, $percent%").fetchSemanticsNode().boundsInWindow)
        }
        val (usual, full) = name(72) to name(100)
        fun place(metric: String) = compose.onNodeWithContentDescription(metric, substring = true).fetchSemanticsNode().boundsInWindow
        assertTrue("Phải còn đồng hồ", place("CPU, ").right < place("RAM, ").left)
        assertTrue("72%: ${usual.width}, 100%: ${full.width}", usual.width > full.width * 1.1f && full.width > 40.dp())
    }

    /** Khung của chữ sáng đầu tiên trong [row], tới khoảng trống rộng 5 dp. */
    private fun Bitmap.nameIn(row: Rect): Rect {
        fun bright(x: Int, y: Int) = getPixel(x, y).let { Color.red(it) > 205 && Color.green(it) > 205 && Color.blue(it) > 215 }
        val lines = row.top.toInt() until row.bottom.toInt()
        val columns = (row.left.toInt() until row.right.toInt()).filter { x -> lines.any { bright(x, it) } }
        val end = columns.zipWithNext().firstOrNull { (a, b) -> b - a > 5.dp() }?.first ?: columns.last()
        val tall = lines.filter { y -> (columns.first()..end).any { bright(it, y) } }
        return Rect(columns.first().toFloat(), tall.first().toFloat(), end + 1f, tall.last() + 1f)
    }

    @Test
    @Config(sdk = [33])
    fun `tong RAM va muc nhiet hien du hoac an han`() = checkAsides("rong")

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `tong RAM va muc nhiet hien du hoac an han tren man hinh hep`() = checkAsides("hep")

    private fun checkAsides(file: String) {
        var used = 6.4
        show(listOf(widget(1, 0, 0, 4, 7))) { Sample.reading(ramUsed = used) }
        fun Bitmap.white(spoken: String) =
            whiteIn(compose.onNodeWithContentDescription(spoken, substring = true).fetchSemanticsNode().boundsInWindow)
        val wrong = mutableListOf<String>()
        for (scale in listOf(.85f, 1f, 1.15f, 1.3f, 1.5f, 2f)) {
            fontScale = scale
            // 1,1 là số hẹp nhất, 4,4 là số rộng nhất
            val totals = listOf(1.1 to "1,1", 6.4 to "6,4", 4.4 to "4,4").map { (gb, number) ->
                used = gb
                wait(2)
                val image = capture("58-$file-$scale-$number")
                val seen = image.white("RAM, ")
                val short = whiteOf("$number GB")
                val long = whiteOf("$number / 11,8 GB")
                if (listOf(short, long).none { seen > it * .95 && seen < it * 1.05 }) wrong += "RAM $number, chữ $scale: $seen / $short / $long"
                val heat = image.white("Nhiệt, ")
                val degrees = whiteOf("26,5 °C")
                val whole = degrees + whiteOf("Bình thường", AeroText.small.copy(color = Tokens.Palette.text))
                if (listOf(degrees, whole).none { heat > it * .95 && heat < it * 1.05 }) wrong += "Nhiệt, chữ $scale: $heat / $degrees / $whole"
                if (scale <= 1f && heat < whole * .95) wrong += "Nhiệt, chữ $scale: thiếu mức nhiệt"
                seen > (short + long) / 2
            }
            if (totals.distinct().size > 1) wrong += "Tổng RAM lúc hiện lúc ẩn, chữ $scale: $totals"
            if (scale <= 1.5f && false in totals) wrong += "Thiếu tổng RAM, chữ $scale"
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    @Config(sdk = [33])
    fun `sac tren 100 W van du chu W`() {
        // Từ 100 W, số rộng hơn hẳn số mẫu
        val battery = Sample.reading().battery!!.copy(source = PowerSource.Charging, milliAmps = 41_333.0)
        show(listOf(widget(1, 0, 0, 4, 4))) { Sample.reading().copy(battery = battery) }
        for (scale in listOf(1f, 1.15f, 1.3f)) {
            fontScale = scale
            wait(1)
            val image = capture("56-sac-100-w-$scale")
            val place = compose.onNodeWithContentDescription("Pin, 72%, đang sạc khoảng 148,8 W").fetchSemanticsNode().boundsInWindow
            val percent = whiteOf("72%")
            val both = percent + whiteOf("148,8 W", AeroText.small.copy(color = Tokens.Palette.text))
            val seen = image.whiteIn(place)
            // Hoặc đủ cả số W, hoặc bỏ hẳn
            assertTrue("Chữ $scale: $seen / $percent / $both", seen > both * .95 || (scale > 1f && seen < percent * 1.1))
        }
    }

    /** Dòng pin nằm gọn trong widget 4 cột, phần trăm luôn đủ chữ, số W thì đủ hoặc bỏ hẳn. */
    private fun checkBatteryRow(file: String) {
        val idle = Sample.reading()
        val charging = idle.battery!!.copy(source = PowerSource.Charging, milliAmps = 4000.0)
        var reading = idle
        show(listOf(widget(1, 0, 0, 4, 4))) { reading }
        val cut = mutableListOf<String>()
        val small = AeroText.small.copy(color = Tokens.Palette.text)
        for ((kind, next, spoken) in listOf(
            Triple("dung", idle, "Pin, 72%"),
            Triple("sac", idle.copy(battery = charging), "Pin, 72%, đang sạc khoảng 14,4 W"),
            Triple("nong", Sample.reading(cpu = 98, ramUsed = 11.0).copy(battery = charging.copy(fault = BatteryFault.Hot)), "Pin, 72%, đang sạc khoảng 14,4 W, Pin quá nóng"),
        )) {
            reading = next
            wait(8)
            for (scale in listOf(.85f, 1f, 1.15f, 1.3f, 1.5f)) {
                fontScale = scale
                wait(1)
                val image = capture("54-$file-$kind-$scale")
                val node = compose.onNodeWithContentDescription(spoken).fetchSemanticsNode()
                val place = node.boundsInWindow
                val percent = whiteOf("72%")
                val watts = whiteOf(if (kind == "dung") "${"%.1f".format(Locale.forLanguageTag("vi"), idle.battery!!.watts)} W" else "14,4 W", small)
                val seen = image.whiteIn(place)
                val whole = seen > (percent + watts) * .9
                if (!whole && (seen < percent * .9 || seen > percent * 1.15)) cut += "$kind, chữ $scale: $seen / $percent + $watts"
                if (scale <= 1f && !whole) cut += "$kind, chữ $scale: thiếu số W"
                val frame = node.parent!!.boundsInWindow
                if (place.bottom > frame.bottom - 8.dp() || place.left < frame.left) cut += "$kind, chữ $scale: tràn khung"
                val cpu = compose.onNodeWithContentDescription("CPU, ", substring = true).fetchSemanticsNode().boundsInWindow
                if (cpu.bottom > place.top) cut += "$kind, chữ $scale: đè lên đồng hồ"
            }
        }
        assertEquals(emptyList<String>(), cut)
    }

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `tia set khong lam cat so tren widget hep`() {
        show(listOf(widget(1, 0, 0, 3, 7), widget(2, 0, 7, 3, 4))) {
            Sample.reading().copy(battery = Sample.reading().battery!!.copy(source = PowerSource.Charging, milliAmps = 4000.0))
        }
        for (scale in listOf(.85f, 1f, 1.15f, 1.3f, 1.5f)) {
            fontScale = scale
            wait(1)
            val image = capture("53-widget-sac-hep-$scale")
            // Pin ở widget trên. Chữ to thì widget dưới cũng có pin, nhưng không kèm số W
            val node = compose.onAllNodesWithContentDescription("Pin, 72%, đang sạc khoảng 14,4 W").fetchSemanticsNodes()
                .map { it.boundsInWindow }.minBy { it.top }
            val seen = image.whiteIn(node)
            val percent = whiteOf("72%")
            val both = percent + whiteOf("14,4 W", AeroText.small.copy(color = Tokens.Palette.text))
            // Hoặc đủ cả số W, hoặc bỏ hẳn
            assertTrue("Chữ $scale: $seen / $percent / $both", seen > both * .9 || (seen > percent * .9 && seen < percent * 1.1))
        }
    }

    /** Các hàng có nét chấm than của hình cảnh báo. */
    private fun Bitmap.marksIn(place: Rect): List<Int> {
        val color = Tokens.Performance.iconMark.toArgb()
        return (place.top.toInt() until place.bottom.toInt()).filter { y ->
            (place.left.toInt() until place.right.toInt()).any { x -> getPixel(x, y) == color }
        }
    }

    @Test
    fun `roi launcher hoac sang desktop khong co widget thi ngung do`() {
        show(listOf(widget(1, 0, 0, 4, 4)))
        fun readsIn(seconds: Int): Int {
            val before = perf.reads
            wait(seconds)
            return perf.reads - before
        }
        assertTrue("Đang thấy widget thì đo", readsIn(3) > 0)
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals("Đã rời launcher", 0, readsIn(5))
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertTrue("Quay lại thì đo tiếp", readsIn(3) > 0)
        compose.runOnUiThread { model.desktop.jump(2, 1) }
        wait(1)
        assertEquals("Desktop này không có widget", 0, readsIn(5))
    }

    @Test
    @Config(sdk = [33], qualifiers = "vi-w360dp-h740dp-480dpi")
    fun `nhip do va pin dang cam sac`() {
        var battery = Sample.reading().battery!!
        show(emptyList()) { Sample.reading().copy(battery = battery) }
        open(Metric.Battery)
        compose.onNodeWithText("3,60 V").assertIsDisplayed()
        battery = battery.copy(volts = null, source = PowerSource.Plugged)
        wait(2)
        compose.onNodeWithText("đang cắm sạc, không nạp thêm").assertIsDisplayed()
        compose.onAllNodesWithText(" V", substring = true).assertCountEquals(0)
        for (scale in listOf(1f, 1.3f)) {
            fontScale = scale
            wait(1)
            capture("45-nhip-do-hep-$scale")
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText("Đo mỗi").assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertFalse("Chữ $scale: bị cắt", layouts.single().isLineEllipsized(0))
            assertEquals(1, layouts.single().lineCount)
            compose.onNodeWithText("10 giây").assertIsDisplayed()
        }
        compose.onNodeWithText("10 giây").performClick()
        open(Metric.Cpu)
        compose.onNodeWithText("trong khoảng 10 giây", substring = true).assertExists()
    }

    private fun Int.dp() = this * 3f
    private fun Float.dp() = this * 3f

    private companion object {
        const val PAGE = 10L
    }
}
