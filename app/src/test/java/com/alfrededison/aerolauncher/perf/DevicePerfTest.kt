package com.alfrededison.aerolauncher.perf

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Đọc từ một cây file giả thay cho `/sys` của máy. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class DevicePerfTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun file(path: String, text: String) = File(folder.root, path).apply {
        parentFile!!.mkdirs()
        writeText(text)
    }

    private fun core(index: Int, current: String?, max: String?) {
        val directory = "sys/devices/system/cpu/cpu$index/cpufreq"
        if (current != null) file("$directory/scaling_cur_freq", current)
        if (max != null) file("$directory/cpuinfo_max_freq", max)
    }

    private fun read() = runBlocking { DevicePerf(context, folder.root).read(quick = false) }

    @Test
    fun `doc CPU, bo nhan khong doc duoc`() {
        core(0, "975000\n", "1950000\n")
        core(1, "2730000\n", "2730000\n")
        core(2, null, "2730000\n")
        core(10, "1\n", null)
        file("sys/devices/system/cpu/cpufreq/x", "")
        val cpu = checkNotNull(read().cpu)
        assertEquals(75, cpu.percent)
        assertEquals(2, cpu.cores.size)
        assertEquals(1.8525, cpu.averageGhz, 1e-6)
    }

    @Test
    fun `thu lan luot cac file GPU`() {
        assertNull("Máy không có file nào", read().gpu)
        file("sys/class/misc/mali0/device/utilization", "12\n")
        assertEquals(12, read().gpu)
        file("sys/kernel/gpu/gpu_busy", "35%\n")
        assertEquals("File của Samsung đứng trước", 35, read().gpu)
        file("sys/kernel/gpu/gpu_busy", "???\n")
        assertEquals("File đọc được mà không hiểu thì thử file sau", 12, read().gpu)
    }

    @Test
    fun `khong co file nao thi van co RAM va bo nho`() {
        val reading = read()
        assertNull(reading.cpu)
        assertTrue(Metric.Cpu !in Metric.entries.filter { it.isIn(reading) })
        assertTrue(Metric.Ram.isIn(reading) && Metric.Storage.isIn(reading))
    }

    @Test
    @Suppress("DEPRECATION")
    fun `doc pin va nhiet do`() {
        context.sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED)
                .putExtra(BatteryManager.EXTRA_LEVEL, 36)
                .putExtra(BatteryManager.EXTRA_SCALE, 50)
                .putExtra(BatteryManager.EXTRA_VOLTAGE, 3600)
                .putExtra(BatteryManager.EXTRA_TEMPERATURE, 435)
                .putExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD),
        )
        val reading = read()
        assertEquals(72, reading.battery?.percent)
        assertEquals(3.6f, reading.battery?.volts)
        assertEquals(PowerSource.Battery, reading.battery?.source)
        assertNull("Không có sự cố thì không nói gì về pin", reading.battery?.fault)
        assertEquals(HeatLevel.Hot, reading.heat?.level)
    }

    @Test
    @Suppress("DEPRECATION")
    fun `su co pin`() {
        fun fault(health: Int): BatteryFault? {
            context.sendStickyBroadcast(
                Intent(Intent.ACTION_BATTERY_CHANGED)
                    .putExtra(BatteryManager.EXTRA_LEVEL, 50)
                    .putExtra(BatteryManager.EXTRA_SCALE, 50)
                    .putExtra(BatteryManager.EXTRA_HEALTH, health),
            )
            return checkNotNull(read().battery).fault
        }
        assertEquals(BatteryFault.Hot, fault(BatteryManager.BATTERY_HEALTH_OVERHEAT))
        assertEquals(BatteryFault.Cold, fault(BatteryManager.BATTERY_HEALTH_COLD))
        assertEquals(BatteryFault.Broken, fault(BatteryManager.BATTERY_HEALTH_DEAD))
        assertNull(fault(BatteryManager.BATTERY_HEALTH_UNKNOWN))
    }

    @Test
    @Suppress("DEPRECATION")
    fun `cam sac ma khong nap, may khong bao dien ap`() {
        fun battery(status: Int): Battery {
            context.sendStickyBroadcast(
                Intent(Intent.ACTION_BATTERY_CHANGED)
                    .putExtra(BatteryManager.EXTRA_LEVEL, 50)
                    .putExtra(BatteryManager.EXTRA_SCALE, 50)
                    .putExtra(BatteryManager.EXTRA_PLUGGED, BatteryManager.BATTERY_PLUGGED_AC)
                    .putExtra(BatteryManager.EXTRA_STATUS, status),
            )
            return checkNotNull(read().battery)
        }
        assertEquals(PowerSource.Charging, battery(BatteryManager.BATTERY_STATUS_CHARGING).source)
        assertEquals(PowerSource.Plugged, battery(BatteryManager.BATTERY_STATUS_NOT_CHARGING).source)
        assertEquals(PowerSource.Plugged, battery(BatteryManager.BATTERY_STATUS_DISCHARGING).source)
        val full = battery(BatteryManager.BATTERY_STATUS_FULL)
        assertEquals(PowerSource.Plugged, full.source)
        assertNull("Không biết điện áp thì ẩn, không ghi 0 V", full.volts)
        assertNull(full.watts)
    }

    /** Dòng điện tính bằng mA khi máy trả [raw]. */
    @Suppress("DEPRECATION")
    private fun DevicePerf.current(raw: Long, plugged: Boolean): Double? {
        context.sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED)
                .putExtra(BatteryManager.EXTRA_LEVEL, 50)
                .putExtra(BatteryManager.EXTRA_SCALE, 50)
                .putExtra(BatteryManager.EXTRA_PLUGGED, if (plugged) BatteryManager.BATTERY_PLUGGED_AC else 0),
        )
        shadowOf(context.getSystemService(BatteryManager::class.java)).setLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW, raw)
        return runBlocking { read(quick = true) }.battery?.milliAmps
    }

    @Test
    fun `may tra uA thi dong nap rat nho khong bi doc thanh mA, ke ca sau khi mo lai`() {
        val source = DevicePerf(context, folder.root)
        assertEquals(3000.0, source.current(3_000_000, plugged = true))
        assertEquals(8.0, source.current(8_000, plugged = true))
        assertEquals("Mở lại launcher vẫn nhớ", 8.0, DevicePerf(context, folder.root).current(8_000, plugged = true))
    }

    @Test
    fun `may tra mA thi sac tren 10 A van dung, ke ca sau khi mo lai`() {
        val source = DevicePerf(context, folder.root)
        assertEquals(400.0, source.current(-400, plugged = false))
        assertEquals(12_000.0, source.current(12_000, plugged = true))
        assertEquals("Số sau đó không bị chia nhầm", 3000.0, source.current(3000, plugged = true))
        assertEquals("Mở lại launcher vẫn nhớ", 12_000.0, DevicePerf(context, folder.root).current(12_000, plugged = true))
    }

    @Test
    fun `lan do dau chua co toc do mang`() = runBlocking {
        var time = 0L
        var bytes: Pair<Long, Long>? = 1000L to 500L
        val source = DevicePerf(context, folder.root, traffic = { bytes }) { time }
        assertEquals(Network(null, null, 1000, 500), source.read(quick = true).network)
        time += 2000
        bytes = 5000L to 700L
        assertEquals(Network(2000f, 100f, 5000, 700), source.read(quick = true).network)
        time += 60_000
        assertNull("Rời launcher lâu thì không lấy hiệu của cả quãng", source.read(quick = true).network?.down)
        bytes = null
        assertNull("Máy không đếm thì ẩn", source.read(quick = true).network)
    }
}
