package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.text.font.FontWeight
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.perf.BatteryFault
import com.alfrededison.aerolauncher.perf.DIAL_ARC_BOTTOM
import com.alfrededison.aerolauncher.perf.Metric
import com.alfrededison.aerolauncher.perf.Performance
import com.alfrededison.aerolauncher.perf.PowerSource
import com.alfrededison.aerolauncher.perf.Space
import com.alfrededison.aerolauncher.perf.Tone
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Dòng pin, tên và hình cảnh báo trên widget Hiệu năng khi chữ to hoặc màn hình hẹp. */
class PerformanceLargeTextTest : PerformanceScreenBase() {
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
}
