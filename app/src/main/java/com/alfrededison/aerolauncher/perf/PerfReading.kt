package com.alfrededison.aerolauncher.perf

import androidx.compose.runtime.Immutable
import com.alfrededison.aerolauncher.design.Tokens
import kotlin.math.roundToInt

/** Một nhân: xung nhịp hiện tại và cao nhất, kHz. */
data class Core(val current: Long, val max: Long) {
    val share get() = (current / max.toFloat()).coerceIn(0f, 1f)
}

/** [percent] là xung nhịp trung bình so với mức cao nhất, không phải phần trăm tải. */
@Immutable
data class Cpu(val percent: Int, val cores: List<Core>) {
    val averageGhz get() = cores.map { it.current }.average() / 1e6

    /** Các nhóm nhân từ yếu đến mạnh. */
    val clusters: List<List<Core>> get() = cores.groupBy { it.max }.toSortedMap().values.toList()
}

/** Byte. */
@Immutable
data class Space(val used: Long, val total: Long) {
    val free get() = total - used
    val share get() = if (total > 0) used / total.toFloat() else 0f
    val percent get() = (share * 100).roundToInt()
}

enum class Limit { None, Light, Strong }

/** [throttle] là mức nóng so với lúc máy giảm tốc nặng, 1 là đã tới mức đó. Null khi máy không cho biết. */
@Immutable
data class Heat(val celsius: Float, val throttle: Float?, val limit: Limit) {
    val level
        get() = when {
            celsius >= Tokens.Performance.HOT_CELSIUS -> HeatLevel.Hot
            celsius >= Tokens.Performance.WARM_CELSIUS -> HeatLevel.Warm
            else -> HeatLevel.Normal
        }
}

enum class HeatLevel { Normal, Warm, Hot }

/** Tốc độ tính bằng byte mỗi giây, null khi mới đo một lần. [received] và [sent] tính từ lúc bật máy. */
@Immutable
data class Network(val down: Float?, val up: Float?, val received: Long, val sent: Long)

/** [Plugged] là đang cắm nhưng không nạp, vì đã đầy hoặc máy giới hạn sạc. */
enum class PowerSource { Battery, Charging, Plugged }

/**
 * Sự cố pin mà Android báo. Không có sự cố không có nghĩa là pin còn bền: Android không cho app biết
 * độ chai, nên không được hiện là pin tốt.
 */
enum class BatteryFault { Hot, Cold, Broken }

@Immutable
data class Battery(
    val percent: Int,
    /** Null khi máy không cho biết. */
    val volts: Float?,
    val milliAmps: Double?,
    val source: PowerSource,
    val fault: BatteryFault?,
) {
    /** Mức đang tiêu thụ. Khi cắm sạc thì dòng điện không phải mức dùng. */
    val watts get() = power.takeIf { source == PowerSource.Battery }

    /** Phần đang nạp vào pin, không tính phần máy dùng thẳng từ củ sạc. */
    val chargeWatts get() = power.takeIf { source == PowerSource.Charging }

    private val power get() = if (milliAmps != null && volts != null) milliAmps / 1000 * volts else null
}

/** Mọi số của một lần đo. Số nào null là máy không cho đọc, khi đó ẩn hẳn, không hiện 0. */
@Immutable
data class PerfReading(
    val cpu: Cpu?,
    val gpu: Int?,
    val ram: Space,
    val heat: Heat?,
    val network: Network?,
    val storage: Space,
    val battery: Battery?,
) {
    val lowRam get() = ram.free < ram.total * Tokens.Performance.LOW_FREE_RAM
}

/** Một điểm trên biểu đồ. [at] tính bằng ms. */
@Immutable
class PerfPoint(val at: Long, private val reading: PerfReading) {
    val cpu get() = reading.cpu?.percent?.toFloat()
    val gpu get() = reading.gpu?.toFloat()
    val ram get() = reading.ram.share * 100
    val ramUsed get() = reading.ram.used
    val celsius get() = reading.heat?.celsius
    val down get() = reading.network?.down
    val up get() = reading.network?.up
    val watts get() = reading.battery?.watts?.toFloat()
    val chargeWatts get() = reading.battery?.chargeWatts?.toFloat()
}

enum class CpuState { Normal, Busy, Over }
