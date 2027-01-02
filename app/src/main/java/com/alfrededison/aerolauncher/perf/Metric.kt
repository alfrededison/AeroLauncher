package com.alfrededison.aerolauncher.perf

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.Tokens
import java.text.NumberFormat
import java.util.Locale

/** Các mục trong bảng Hiệu năng, theo thứ tự hiện. */
enum class Metric(@param:StringRes val label: Int) {
    Cpu(R.string.perf_cpu),
    Gpu(R.string.perf_gpu),
    Ram(R.string.perf_ram),
    Heat(R.string.perf_heat),
    Network(R.string.perf_network),
    Storage(R.string.perf_storage),
    Battery(R.string.perf_battery),
    ;

    /** Máy có cho đọc số này không. */
    fun isIn(reading: PerfReading) = when (this) {
        Cpu -> reading.cpu != null
        Gpu -> reading.gpu != null
        Ram, Storage -> true
        Heat -> reading.heat != null
        Network -> reading.network != null
        Battery -> reading.battery != null
    }

    /** Số phần trăm, null khi mục này không tính theo phần trăm hoặc máy không cho đọc. */
    fun percentIn(reading: PerfReading): Int? = when (this) {
        Cpu -> reading.cpu?.percent
        Gpu -> reading.gpu
        Ram -> reading.ram.percent
        Storage -> reading.storage.percent
        Battery -> reading.battery?.percent
        Heat, Network -> null
    }
}

/** Mức cảnh báo, quyết định màu của số đo. */
enum class Tone(val color: Color) {
    Normal(Tokens.Performance.normal),
    Warning(Tokens.Performance.warning),
    Hot(Tokens.Performance.hot),
}

/** [color] đổi ngay theo số đang hiện. [mark] là hình cảnh báo, với CPU và GPU phải giữ đủ lâu mới có. */
class Signal(val color: Tone, val mark: Tone = color) {
    companion object {
        val None = Signal(Tone.Normal)
    }
}

val Performance.cpuSignal get() = Signal(busyTone(cpuHigh), busyTone(cpuState != CpuState.Normal))
val Performance.gpuSignal get() = Signal(busyTone(gpuHigh), busyTone(gpuBusy))
val PerfReading.ramSignal get() = Signal(busyTone(lowRam))
val PerfReading.batterySignal get() = Signal(busyTone(battery?.fault != null))

fun signalOf(metric: Metric, performance: Performance, reading: PerfReading): Signal = when (metric) {
    Metric.Cpu -> performance.cpuSignal
    Metric.Gpu -> performance.gpuSignal
    Metric.Ram -> reading.ramSignal
    Metric.Heat -> reading.heat?.let { Signal(it.level.tone) } ?: Signal.None
    Metric.Battery -> reading.batterySignal
    Metric.Network, Metric.Storage -> Signal.None
}

@get:StringRes
val BatteryFault.label
    get() = when (this) {
        BatteryFault.Hot -> R.string.perf_battery_hot
        BatteryFault.Cold -> R.string.perf_battery_cold
        BatteryFault.Broken -> R.string.perf_battery_broken
    }

fun busyTone(busy: Boolean) = if (busy) Tone.Warning else Tone.Normal

val HeatLevel.tone
    get() = when (this) {
        HeatLevel.Normal -> Tone.Normal
        HeatLevel.Warm -> Tone.Warning
        HeatLevel.Hot -> Tone.Hot
    }

val HeatLevel.label
    @StringRes get() = when (this) {
        HeatLevel.Normal -> R.string.perf_normal
        HeatLevel.Warm -> R.string.perf_warm
        HeatLevel.Hot -> R.string.perf_hot
    }

/** Tên đầy đủ khi CPU bận, null khi bình thường. */
val CpuState.warning
    @StringRes get() = when (this) {
        CpuState.Normal -> null
        CpuState.Busy -> R.string.perf_cpu_busy
        CpuState.Over -> R.string.perf_cpu_over
    }

/** Viết số theo ngôn ngữ đang dùng: "6,3" hoặc "6.3". */
class Numbers(locale: Locale) {
    private val formats = List(MAX_DIGITS + 1) { digits ->
        NumberFormat.getInstance(locale).apply {
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }
    }

    fun format(value: Double, digits: Int): String = formats[digits].format(value)
    fun format(value: Float, digits: Int): String = format(value.toDouble(), digits)

    /** Bộ nhớ tính theo 1000 như hãng ghi trên hộp, không phải 1024. */
    fun gb(bytes: Long, digits: Int): String = format(bytes / 1e9, digits)

    /** Từ 10 MB/s thì bỏ số lẻ cho gọn. Chưa đo đủ hai lần thì chưa có tốc độ. */
    fun megabytes(bytes: Float?): String = bytes?.let { it / 1e6 }?.let { format(it, if (it < 9.95) 1 else 0) } ?: "–"

    private companion object {
        const val MAX_DIGITS = 2
    }
}
