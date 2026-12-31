package com.alfrededison.aerolauncher.perf

import com.alfrededison.aerolauncher.design.Tokens
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Bật khi giữ từ [on] phần trăm, tắt khi giữ dưới [off]. */
data class Threshold(val on: Int, val off: Int) {
    /** Đổi ngay theo [value], không chờ giữ. Vẫn có khoảng đệm để không nhấp nháy khi số lượn quanh mức [on]. */
    fun isHigh(was: Boolean, value: Int?): Boolean = value != null && value >= if (was) off else on

    companion object {
        val CpuBusy = Threshold(Tokens.Performance.CPU_BUSY_ON, Tokens.Performance.CPU_BUSY_OFF)
        val CpuOver = Threshold(Tokens.Performance.CPU_OVER_ON, Tokens.Performance.CPU_OVER_OFF)
        val GpuBusy = Threshold(Tokens.Performance.GPU_BUSY_ON, Tokens.Performance.GPU_BUSY_OFF)
    }
}

/**
 * Báo bận khi số đo giữ ở mức cao đủ lâu, và chỉ thôi báo khi đã thấp đủ lâu.
 * Bản tham chiếu: `perf/overload.js`.
 */
class BusyCounter(rateMs: Int, private val threshold: Threshold, active: Boolean = false) {
    var active = active
        private set

    /** Số mẫu liền nhau cần có. */
    private val need = maxOf(2, ceil(Tokens.Performance.HOLD_MS / rateMs.toDouble()).toInt())
    private var above = 0
    private var below = 0

    /** [value] là null khi không đọc được hoặc đang bỏ qua, khi đó đếm lại từ đầu. */
    fun push(value: Int?): Boolean {
        above = if (value != null && value >= threshold.on) above + 1 else 0
        below = if (value != null && value < threshold.off) below + 1 else 0
        if (above >= need) active = true
        if (below >= need) active = false
        return active
    }
}

/** Trung bình xung nhịp của các nhân so với mức cao nhất. Nhân không đọc được thì bỏ qua. */
fun clockPercent(current: List<Long>, max: List<Long>): Int? {
    val shares = current.zip(max).filter { (now, top) -> now > 0 && top > 0 }.map { (now, top) -> minOf(1.0, now / top.toDouble()) }
    return if (shares.isEmpty()) null else (shares.sum() * 100 / shares.size).roundToInt()
}

/** Có máy Samsung trả mA thay vì µA. Dấu không đáng tin nên bỏ. */
fun milliAmps(raw: Long): Double = abs(raw).let { if (it < MAX_MILLIAMPS) it.toDouble() else it / 1000.0 }

private const val MAX_MILLIAMPS = 10_000

enum class CurrentUnit { MilliAmps, MicroAmps }

/** Đổi [raw] ra mA. Chưa biết [unit] thì đoán theo độ lớn. */
fun milliAmps(raw: Long, unit: CurrentUnit?): Double = when (unit) {
    CurrentUnit.MilliAmps -> abs(raw).toDouble()
    CurrentUnit.MicroAmps -> abs(raw) / 1000.0
    null -> milliAmps(raw)
}

/**
 * Đơn vị của máy, sau khi thấy thêm [raw]. [known] là điều đã biết.
 *
 * Từ 50.000 thì chỉ có thể là µA, vì không máy nào có dòng 50 A. Đang dùng pin mà số nhỏ thì là mA, vì lúc
 * đo màn hình đang sáng, không thể chỉ tốn vài mA. Ngay sau khi rút sạc số có thể chưa kịp đổi, nên điều
 * thứ hai không đè được điều thứ nhất.
 */
fun currentUnit(raw: Long, onBattery: Boolean, known: CurrentUnit?): CurrentUnit? = when {
    known == CurrentUnit.MicroAmps || abs(raw) >= SURELY_MICROAMPS -> CurrentUnit.MicroAmps
    onBattery && abs(raw) < MAX_MILLIAMPS -> CurrentUnit.MilliAmps
    else -> known
}

private const val SURELY_MICROAMPS = 50_000

/** Đọc `35%`, `35 %` hoặc `35`. Null khi không hiểu. */
fun gpuPercent(text: String?): Int? = Regex("\\d+").find(text.orEmpty())?.value?.toIntOrNull()?.takeIf { it <= 100 }
