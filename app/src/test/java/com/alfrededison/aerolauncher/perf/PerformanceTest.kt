package com.alfrededison.aerolauncher.perf

import com.alfrededison.aerolauncher.Sample
import com.alfrededison.aerolauncher.sheet.chartTop
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chuỗi 60 giây, cảnh báo và những lúc phải bỏ qua số đo. Đồng hồ giả, mỗi mẫu tốn đúng một giây. */
class PerformanceTest {
    private var time = 100_000L
    private var beforeRead: (Int) -> Unit = {}
    private var cpu: Int? = 30
    private var left = 0

    private val source = object : PerfSource {
        override suspend fun read(quick: Boolean): PerfReading {
            if (quick) return Sample.reading(cpu)
            // Hết số mẫu cần lấy thì dừng như khi launcher khuất
            if (left-- == 0) throw CancellationException("đủ mẫu")
            beforeRead(left)
            time += 1000
            return Sample.reading(cpu)
        }
    }
    private val performance = Performance(source) { time }

    private fun measure(samples: Int) = runBlocking {
        left = samples
        try {
            performance.run(flowOf(1))
        } catch (_: CancellationException) {
        }
    }

    @Test
    fun `bo qua hai giay dau sau khi ve desktop`() {
        cpu = 99
        measure(6)
        assertEquals("Hai mẫu đầu không tính, còn bốn mẫu", CpuState.Normal, performance.cpuState)
        assertEquals("Nhưng vẫn vẽ lên biểu đồ", 6, performance.history.size)
        time += 60_000
        measure(7)
        assertEquals(CpuState.Over, performance.cpuState)
    }

    @Test
    fun `mau doi ngay tu mau dau tien`() {
        cpu = 72
        measure(1)
        assertTrue(performance.cpuHigh)
        assertEquals("Cảnh báo thì vẫn chờ", CpuState.Normal, performance.cpuState)
        cpu = 57
        measure(1)
        assertTrue("Chưa xuống dưới 55 thì chưa đổi lại, để không nhấp nháy", performance.cpuHigh)
        cpu = 54
        measure(1)
        assertFalse(performance.cpuHigh)
        cpu = 57
        measure(1)
        assertFalse(performance.cpuHigh)
    }

    @Test
    fun `dang cham thi khong tinh la ban`() {
        cpu = 99
        beforeRead = { if (it % 3 == 0) performance.touched(down = false) }
        measure(30)
        assertEquals(CpuState.Normal, performance.cpuState)
        beforeRead = {}
        measure(10)
        assertEquals(CpuState.Over, performance.cpuState)
    }

    @Test
    fun `quay lai sau hon ba giay thi bat dau chuoi moi`() {
        cpu = 70
        measure(10)
        assertEquals(CpuState.Busy, performance.cpuState)
        time += 2900
        measure(1)
        assertEquals("Rời đi chưa tới 3 giây thì giữ", 11, performance.history.size)
        assertEquals(CpuState.Busy, performance.cpuState)
        time += 3100
        measure(1)
        assertEquals(1, performance.history.size)
        assertEquals(CpuState.Normal, performance.cpuState)
        assertTrue(performance.cpuHigh)
        time += 3100
        cpu = 57
        measure(1)
        assertFalse("Màu cũng tính lại từ đầu, không giữ màu của lần trước", performance.cpuHigh)
    }

    @Test
    fun `chi giu 60 giay va khong bia so khi khong doc duoc`() {
        measure(100)
        assertTrue(performance.history.last().at - performance.history.first().at <= 60_000)
        cpu = null
        measure(8)
        assertEquals(null, performance.reading?.cpu)
        assertFalse(performance.history.last().cpu != null)
    }

    @Test
    fun `chon bo cuc theo co`() {
        val expected = mapOf(
            (2 to 2) to PerfLayout.Bars, (3 to 2) to PerfLayout.Line, (4 to 2) to PerfLayout.Line,
            (2 to 3) to PerfLayout.Small, (3 to 3) to PerfLayout.Small, (4 to 3) to PerfLayout.Small,
            (2 to 4) to PerfLayout.Small, (2 to 10) to PerfLayout.Small,
            (3 to 4) to PerfLayout.Tall, (3 to 6) to PerfLayout.Tall, (4 to 4) to PerfLayout.Wide, (4 to 6) to PerfLayout.Wide,
            (3 to 7) to PerfLayout.Chart, (4 to 8) to PerfLayout.Chart,
        )
        expected.forEach { (size, layout) -> assertEquals("$size", layout, PerfLayout.of(size.first, size.second)) }
    }

    @Test
    fun `viet so va chia thang bieu do mang`() {
        val vi = Numbers(Locale.forLanguageTag("vi"))
        assertEquals("6,3", vi.gb(6_340_000_000, 1))
        assertEquals("6.3", Numbers(Locale.ENGLISH).gb(6_340_000_000, 1))
        assertEquals("–", vi.megabytes(null))
        assertEquals("9,9", vi.megabytes(9.94e6f))
        assertEquals("Từ 10 MB/s thì bỏ số lẻ cho gọn", "10", vi.megabytes(9.96e6f))
        assertEquals("112", vi.megabytes(112.4e6f))
        assertEquals(listOf(1, 1, 2, 5, 10, 200), listOf(0f, 1f, 1.2f, 2.4f, 6f, 120f).map(::chartTop))
    }

    @Test
    fun `don vi dong dien`() {
        val micro = CurrentUnit.MicroAmps
        val milli = CurrentUnit.MilliAmps
        assertEquals("Sạc 12 A chưa chắc là µA", null, currentUnit(12_000, onBattery = false, known = null))
        assertEquals(micro, currentUnit(-300_000, onBattery = true, known = null))
        assertEquals(milli, currentUnit(-300, onBattery = true, known = null))
        assertEquals("Vừa rút sạc số còn nhỏ thì vẫn là µA", micro, currentUnit(300, onBattery = true, known = micro))
        assertEquals("Lỡ đoán mA thì sửa lại được", micro, currentUnit(300_000, onBattery = true, known = milli))
        assertEquals("Đang sạc số nhỏ thì chưa biết", null, currentUnit(300, onBattery = false, known = null))
    }

    @Test
    fun `muc dung va muc sac khong lan nhau`() {
        val battery = checkNotNull(Sample.reading().battery)
        assertEquals(.785, checkNotNull(battery.watts), .001)
        assertEquals(null, battery.chargeWatts)
        val charging = battery.copy(source = PowerSource.Charging, milliAmps = 4000.0)
        assertEquals(null, charging.watts)
        assertEquals(14.4, checkNotNull(charging.chargeWatts), .001)
        val plugged = battery.copy(source = PowerSource.Plugged)
        assertEquals(listOf(null, null), listOf(plugged.watts, plugged.chargeWatts))
        assertEquals(null, battery.copy(milliAmps = null).watts)
    }

    @Test
    fun `gom nhan theo xung nhip cao nhat`() {
        assertEquals(listOf(4, 2, 2), checkNotNull(Sample.reading().cpu).clusters.map { it.size })
    }
}
