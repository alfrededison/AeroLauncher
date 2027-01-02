package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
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
import androidx.lifecycle.Lifecycle
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.Desktop
import com.alfrededison.aerolauncher.model.Panel
import com.alfrededison.aerolauncher.perf.BatteryFault
import com.alfrededison.aerolauncher.perf.ChartLine
import com.alfrededison.aerolauncher.perf.CpuState
import com.alfrededison.aerolauncher.perf.Limit
import com.alfrededison.aerolauncher.perf.Metric
import com.alfrededison.aerolauncher.perf.PerfPoint
import com.alfrededison.aerolauncher.perf.Performance
import com.alfrededison.aerolauncher.perf.PowerSource
import com.alfrededison.aerolauncher.perf.Tone
import com.alfrededison.aerolauncher.perf.plotsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Widget và bảng Hiệu năng: bố cục, cảnh báo và thao tác. */
class PerformanceScreenTest : PerformanceScreenBase() {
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
}
