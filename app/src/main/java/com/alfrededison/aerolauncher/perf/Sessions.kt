package com.alfrededison.aerolauncher.perf

import androidx.compose.runtime.Immutable
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.AppKey
import kotlin.math.roundToInt

/** Phần trăm CPU và GPU của một lần đọc, null khi máy không cho đọc. */
data class Load(val cpu: Int?, val gpu: Int?)

class LoadSample(val at: Long, val load: Load)

/** Từ lúc [at] thì [app] ở trước mặt. Null là launcher đang hiện hoặc màn hình đã tắt. */
class AppEvent(val at: Long, val app: AppKey?)

data class Stats(val average: Int, val max: Int)

/** Số đo của cả máy trong một lần dùng [app], không phải của riêng app đó. [from] và [to] tính bằng ms. */
@Immutable
data class Session(
    val app: AppKey,
    val from: Long,
    val to: Long,
    val cpu: Stats?,
    val gpu: Stats?,
    /** Ghi được dưới nửa thời gian, vì máy đã chặn launcher giữa chừng. */
    val partial: Boolean,
    /** Trung bình của từng đoạn, chia đều từ đầu tới cuối. Null là đoạn không ghi được. */
    val cpuPoints: List<Int?>,
    val gpuPoints: List<Int?>,
) {
    /** Chỉ có CPU và GPU. */
    fun stats(metric: Metric) = if (metric == Metric.Gpu) gpu else cpu

    fun points(metric: Metric) = if (metric == Metric.Gpu) gpuPoints else cpuPoints

    /** Một điểm trên biểu đồ: ở đoạn thứ [index], cao [percent]. */
    data class Point(val index: Int, val percent: Int)

    /**
     * Các điểm để vẽ, null là chỗ đứt vì máy chặn launcher. Lần dùng dưới ba phút thì mỗi đoạn ngắn hơn
     * khoảng cách giữa hai mẫu, nên đoạn trống xen giữa là chuyện thường, vẫn nối liền.
     */
    fun curve(metric: Metric): List<Point?> {
        val recorded = points(metric).mapIndexedNotNull { index, percent -> percent?.let { Point(index, it) } }
        return recorded.flatMapIndexed { order, point ->
            val empty = if (order == 0) 0 else point.index - recorded[order - 1].index - 1
            val broken = empty * (to - from) > Tokens.Performance.SESSION_SAMPLE_MS * 2 * Tokens.Performance.SESSION_POINTS
            if (broken) listOf(null, point) else listOf(point)
        }
    }

    val minutes get() = ((to - from) / 60_000f).roundToInt().coerceAtLeast(1)
}

private fun List<Int>.stats() = if (isEmpty()) null else Stats(average().roundToInt(), max())

/** Gán các mẫu đo cho từng lần dùng app. [events] xếp theo thời gian. Bản tham chiếu: `perf/sessions.js`. */
fun sessions(samples: List<LoadSample>, events: List<AppEvent>): List<Session> =
    events.zipWithNext().mapNotNull { (start, end) ->
        val app = start.app ?: return@mapNotNull null
        val length = end.at - start.at
        if (length < Tokens.Performance.MIN_SESSION_MS) return@mapNotNull null
        val mine = samples.filter { it.at >= start.at && it.at < end.at }
        if (mine.isEmpty()) return@mapNotNull null
        val parts = mine.groupBy { ((it.at - start.at) * Tokens.Performance.SESSION_POINTS / length).toInt() }
        fun points(value: (Load) -> Int?) =
            List(Tokens.Performance.SESSION_POINTS) { index -> parts[index].orEmpty().mapNotNull { value(it.load) }.stats()?.average }
        Session(
            app,
            start.at,
            end.at,
            mine.mapNotNull { it.load.cpu }.stats(),
            mine.mapNotNull { it.load.gpu }.stats(),
            partial = mine.size * Tokens.Performance.SESSION_SAMPLE_MS * 2 < length,
            points(Load::cpu),
            points(Load::gpu),
        )
    }
