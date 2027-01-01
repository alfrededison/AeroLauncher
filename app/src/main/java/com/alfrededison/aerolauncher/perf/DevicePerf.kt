package com.alfrededison.aerolauncher.perf

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import com.alfrededison.aerolauncher.design.Tokens
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Nơi lấy số đo của máy. */
interface PerfSource {
    /** [quick] thì đọc CPU và GPU một lần cho nhanh, còn không thì lấy trung bình nhiều lần, mất gần một giây. */
    suspend fun read(quick: Boolean): PerfReading
}

/** Đọc số đo từ các file của kernel và API của Android, không cần quyền nào. [root] và [traffic] chỉ đổi khi test. */
class DevicePerf(
    private val context: Context,
    private val root: File = File("/"),
    private val background: CoroutineDispatcher = Dispatchers.IO,
    /** Số byte đã nhận và đã gửi từ lúc bật máy, null khi máy không đếm. */
    private val traffic: () -> Pair<Long, Long>? = ::totalTraffic,
    private val now: () -> Long = SystemClock::elapsedRealtime,
) : PerfSource {
    private val activities = context.getSystemService(ActivityManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)
    private val batteries = context.getSystemService(BatteryManager::class.java)

    private class CoreFile(val current: File, val max: Long)

    private val cores: List<CoreFile> by lazy {
        File(root, "sys/devices/system/cpu").listFiles { file -> file.name.matches(Regex("cpu\\d+")) }.orEmpty()
            .sortedBy { it.name.removePrefix("cpu").toInt() }
            .mapNotNull { core ->
                val max = File(core, "cpufreq/cpuinfo_max_freq").number() ?: return@mapNotNull null
                CoreFile(File(core, "cpufreq/scaling_cur_freq"), max)
            }
    }
    private val gpu: File? by lazy {
        GPU_FILES.map { File(root, it) }.firstOrNull { gpuPercent(it.firstLine()) != null }
    }

    private var throttle: Float? = null

    // Theo từng máy nên không sao lưu sang máy khác
    private val unitFile = File(context.noBackupFilesDir, "current-unit")
    private var unit: CurrentUnit? = null
    private var unitLoaded = false
    private var throttleAt: Long? = null
    private var lastTraffic: Traffic? = null

    private class Traffic(val at: Long, val received: Long, val sent: Long)

    override suspend fun read(quick: Boolean): PerfReading = withContext(background) {
        val (cpu, gpu) = processors(if (quick) 1 else Tokens.Performance.READS)
        val power = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        PerfReading(
            cpu = cpu,
            gpu = gpu,
            ram = ActivityManager.MemoryInfo().also(activities::getMemoryInfo).let { Space(it.totalMem - it.availMem, it.totalMem) },
            heat = power?.let(::heat),
            network = network(),
            storage = StatFs(Environment.getDataDirectory().path).let { Space(it.totalBytes - it.availableBytes, it.totalBytes) },
            battery = power?.let(::battery),
        )
    }

    /** CPU và GPU, trung bình của nhiều lần đọc. */
    private suspend fun processors(times: Int): Pair<Cpu?, Int?> {
        val clocks = mutableListOf<List<Long?>>()
        val loads = mutableListOf<Int>()
        repeat(times) { index ->
            if (index > 0) delay(Tokens.Performance.READ_STEP_MS)
            clocks += cores.map { it.current.number() }
            gpu?.let { gpuPercent(it.firstLine()) }?.let(loads::add)
        }
        return cpu(clocks) to if (loads.isEmpty()) null else loads.average().roundToInt()
    }

    /** Nhân nào không đọc được lần nào, ví dụ đang tắt, thì bỏ ra. */
    private fun cpu(clocks: List<List<Long?>>): Cpu? {
        val read = cores.mapIndexedNotNull { index, core ->
            clocks.mapNotNull { it[index] }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.let { Core(it.average().toLong(), core.max) }
        }
        return clockPercent(read.map { it.current }, read.map { it.max })?.let { Cpu(it, read) }
    }

    private fun heat(status: Intent): Heat? {
        val tenths = status.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        if (tenths == Int.MIN_VALUE) return null
        // Hỏi dày quá thì hệ thống trả NaN, khi đó giữ số cũ
        if (throttleAt?.let { now() - it >= Tokens.Performance.SLOW_EVERY_MS } != false) {
            throttleAt = now()
            power.getThermalHeadroom(0).takeIf { !it.isNaN() }?.let { throttle = it }
        }
        val limit = when {
            power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> Limit.Strong
            power.currentThermalStatus > PowerManager.THERMAL_STATUS_NONE -> Limit.Light
            else -> Limit.None
        }
        return Heat(tenths / 10f, throttle, limit)
    }

    private fun network(): Network? {
        val (received, sent) = traffic() ?: return null
        val next = Traffic(now(), received, sent)
        val last = lastTraffic
        lastTraffic = next
        // Rời launcher một lúc thì hiệu là của cả quãng đó, không phải tốc độ lúc này
        val seconds = last?.let { (next.at - it.at) / 1000f }?.takeIf { it > 0 && it <= MAX_TRAFFIC_GAP_S }
        fun rate(from: Long, to: Long) = seconds?.let { (to - from).coerceAtLeast(0) / it }
        return Network(
            down = last?.let { rate(it.received, received) },
            up = last?.let { rate(it.sent, sent) },
            received,
            sent,
        )
    }

    /** Biết được đơn vị rồi thì nhớ luôn, vì lúc pin gần đầy hay sạc rất nhanh không đoán được từ một số. */
    private fun current(raw: Long, onBattery: Boolean): Double {
        if (!unitLoaded) unit = CurrentUnit.entries.find { it.name == unitFile.firstLine() }
        unitLoaded = true
        val known = unit
        val next = currentUnit(raw, onBattery, known)
        if (next != known) {
            unit = next
            try {
                unitFile.writeText(checkNotNull(next).name)
            } catch (_: IOException) {
                // Đầy bộ nhớ thì lần sau đoán lại
            }
        }
        return milliAmps(raw, next)
    }

    private fun battery(status: Intent): Battery? {
        val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        val current = batteries.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val onBattery = status.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == 0
        return Battery(
            percent = level * 100 / scale,
            volts = status.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0).takeIf { it > 0 }?.let { it / 1000f },
            // Máy không cho đọc thì trả về 0 hoặc số nhỏ nhất
            milliAmps = current.takeIf { it != 0L && it != Long.MIN_VALUE && it != Int.MIN_VALUE.toLong() }?.let { current(it, onBattery) },
            source = when {
                onBattery -> PowerSource.Battery
                status.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN) in NOT_CHARGING -> PowerSource.Plugged
                else -> PowerSource.Charging
            },
            fault = when (status.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
                BatteryManager.BATTERY_HEALTH_OVERHEAT -> BatteryFault.Hot
                BatteryManager.BATTERY_HEALTH_COLD -> BatteryFault.Cold
                BatteryManager.BATTERY_HEALTH_DEAD,
                BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE,
                BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE,
                -> BatteryFault.Broken
                else -> null
            },
        )
    }

    private companion object {
        /** Mỗi hãng một chỗ. Chỉ file đầu, của Samsung, là đã thử trên máy thật. */
        val GPU_FILES = listOf(
            "sys/kernel/gpu/gpu_busy",
            "sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
            "sys/class/misc/mali0/device/utilization",
            "sys/kernel/ged/hal/gpu_utilization",
        )
        const val MAX_TRAFFIC_GAP_S = 15
        val NOT_CHARGING = setOf(
            BatteryManager.BATTERY_STATUS_FULL,
            BatteryManager.BATTERY_STATUS_NOT_CHARGING,
            BatteryManager.BATTERY_STATUS_DISCHARGING,
        )
    }
}

private fun totalTraffic(): Pair<Long, Long>? {
    val unsupported = TrafficStats.UNSUPPORTED.toLong()
    return (TrafficStats.getTotalRxBytes() to TrafficStats.getTotalTxBytes())
        .takeIf { (received, sent) -> received != unsupported && sent != unsupported }
}

/** Null khi không có file hoặc máy chặn. Đó là chuyện thường, tùy hãng, nên không ghi log. */
private fun File.firstLine(): String? = try {
    bufferedReader().use { it.readLine() }
} catch (_: IOException) {
    null
}

private fun File.number(): Long? = firstLine()?.trim()?.toLongOrNull()
