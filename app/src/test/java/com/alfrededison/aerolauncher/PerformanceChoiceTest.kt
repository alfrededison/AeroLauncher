package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.perf.BatteryFault
import com.alfrededison.aerolauncher.perf.DIAL_ARC_BOTTOM
import com.alfrededison.aerolauncher.perf.Metric
import com.alfrededison.aerolauncher.perf.Network
import com.alfrededison.aerolauncher.perf.Performance
import com.alfrededison.aerolauncher.perf.PowerSource
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Widget Hiệu năng chỉ hiện các số đã chọn, chỉ bỏ bớt khi không đủ chỗ và không cắt số nào. */
class PerformanceChoiceTest : PerformanceScreenBase() {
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
}
