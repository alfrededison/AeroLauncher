package com.alfrededison.aerolauncher.perf

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alfrededison.aerolauncher.design.Tokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

/** Số đo đang hiện, 60 giây vừa qua và cảnh báo. Chỉ đo trong lúc [run] chạy. Mọi hàm gọi trên luồng chính. */
@Stable
class Performance(private val source: PerfSource, private val now: () -> Long = SystemClock::elapsedRealtime) {
    /** Null khi chưa đo lần nào. */
    var reading by mutableStateOf<PerfReading?>(null)
        private set
    var history by mutableStateOf<List<PerfPoint>>(emptyList())
        private set
    /** Cảnh báo, chỉ hiện khi giữ đủ lâu. */
    var cpuState by mutableStateOf(CpuState.Normal)
        private set
    var gpuBusy by mutableStateOf(false)
        private set

    /** Số đang hiện vượt ngưỡng, quyết định màu. Đổi ngay, không chờ như cảnh báo. */
    var cpuHigh by mutableStateOf(false)
        private set
    var gpuHigh by mutableStateOf(false)
        private set

    private var busy = counter(Tokens.Performance.DEFAULT_RATE, Threshold.CpuBusy)
    private var over = counter(Tokens.Performance.DEFAULT_RATE, Threshold.CpuOver)
    private var gpu = counter(Tokens.Performance.DEFAULT_RATE, Threshold.GpuBusy)

    private var resumedAt = 0L
    private var stoppedAt: Long? = null
    private var touching = false
    private var touchedAt: Long? = null

    private fun counter(rate: Int, threshold: Threshold, active: Boolean = false) = BusyCounter(rate * 1000, threshold, active)

    /** Ngón tay vừa đặt xuống, di chuyển hoặc nhấc lên ở bất cứ đâu trong launcher. */
    fun touched(down: Boolean) {
        touching = down
        touchedAt = now()
    }

    /** Đo cho tới khi bị hủy. [rates] là số giây giữa hai lần đo. */
    suspend fun run(rates: Flow<Int>) {
        resumedAt = now()
        touching = false
        if (stoppedAt?.let { resumedAt - it > Tokens.Performance.GAP_RESET_MS } == true) forget()
        try {
            // Có số ngay, không phải chờ mẫu đầu. Một lần đọc thì nhiễu, nên không đưa vào biểu đồ
            show(source.read(quick = true))
            rates.collectLatest { rate ->
                busy = counter(rate, Threshold.CpuBusy, busy.active)
                over = counter(rate, Threshold.CpuOver, over.active)
                gpu = counter(rate, Threshold.GpuBusy, gpu.active)
                while (true) {
                    val from = now()
                    add(source.read(quick = false), from)
                    delay(rate * 1000 - (now() - from))
                }
            }
        } finally {
            stoppedAt = now()
        }
    }

    private fun forget() {
        history = emptyList()
        busy = counter(Tokens.Performance.DEFAULT_RATE, Threshold.CpuBusy)
        over = counter(Tokens.Performance.DEFAULT_RATE, Threshold.CpuOver)
        gpu = counter(Tokens.Performance.DEFAULT_RATE, Threshold.GpuBusy)
        cpuState = CpuState.Normal
        gpuBusy = false
        cpuHigh = false
        gpuHigh = false
    }

    private fun show(next: PerfReading) {
        reading = next
        cpuHigh = Threshold.CpuBusy.isHigh(cpuHigh, next.cpu?.percent)
        gpuHigh = Threshold.GpuBusy.isHigh(gpuHigh, next.gpu)
    }

    private fun add(next: PerfReading, from: Long) {
        val at = now()
        show(next)
        history = history.filter { at - it.at <= Tokens.Performance.CHART_SECONDS * 1000 } + PerfPoint(at, next)
        val counted = !isNoisy(from)
        val cpu = next.cpu?.percent?.takeIf { counted }
        val isBusy = busy.push(cpu)
        val isOver = over.push(cpu)
        cpuState = if (isOver) CpuState.Over else if (isBusy) CpuState.Busy else CpuState.Normal
        gpuBusy = gpu.push(next.gpu?.takeIf { counted })
    }

    /** Vừa về desktop hoặc đang chạm thì máy bận vì chính launcher. [from] là lúc bắt đầu lấy mẫu. */
    private fun isNoisy(from: Long) = touching ||
        from - resumedAt < Tokens.Performance.SKIP_AFTER_RESUME_MS ||
        touchedAt?.let { from - it < Tokens.Performance.SKIP_AFTER_TOUCH_MS } == true
}
