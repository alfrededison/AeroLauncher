package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.perf.Limit
import com.alfrededison.aerolauncher.perf.Metric
import com.alfrededison.aerolauncher.perf.Network
import com.alfrededison.aerolauncher.perf.Performance
import com.alfrededison.aerolauncher.perf.Space
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

/** Số nào hiện trên widget Hiệu năng thì hiện đủ chữ, không đủ chỗ thì bỏ hẳn chứ không cắt. */
class PerformanceNumbersTest : PerformanceScreenBase() {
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

    /** Mép dưới của widget thứ [index] trong [allSizes]. */
    private fun Bitmap.widgetBottom(index: Int): Float {
        val widgets = compose.onAllNodesWithContentDescription("CPU, 44%").fetchSemanticsNodes()
        val first = widgets[index].parent!!.boundsInRoot
        return first.bottom.coerceAtMost(height.toFloat())
    }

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
}
