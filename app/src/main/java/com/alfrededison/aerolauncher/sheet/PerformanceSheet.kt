package com.alfrededison.aerolauncher.sheet

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.apps.AppEntry
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.model.AppSession
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.perf.BatteryHealth
import com.alfrededison.aerolauncher.perf.ChartLine
import com.alfrededison.aerolauncher.perf.Core
import com.alfrededison.aerolauncher.perf.CpuState
import com.alfrededison.aerolauncher.perf.HeatLevel
import com.alfrededison.aerolauncher.perf.Limit
import com.alfrededison.aerolauncher.perf.Metric
import com.alfrededison.aerolauncher.perf.Numbers
import com.alfrededison.aerolauncher.perf.PerfBar
import com.alfrededison.aerolauncher.perf.PerfChart
import com.alfrededison.aerolauncher.perf.PerfPoint
import com.alfrededison.aerolauncher.perf.PerfReading
import com.alfrededison.aerolauncher.perf.Performance
import com.alfrededison.aerolauncher.perf.Plot
import com.alfrededison.aerolauncher.perf.Session
import com.alfrededison.aerolauncher.perf.Signal
import com.alfrededison.aerolauncher.perf.Tone
import com.alfrededison.aerolauncher.perf.WarningMark
import com.alfrededison.aerolauncher.perf.cpuSignal
import com.alfrededison.aerolauncher.perf.gpuSignal
import com.alfrededison.aerolauncher.perf.label
import com.alfrededison.aerolauncher.perf.plotsOf
import com.alfrededison.aerolauncher.perf.ramSignal
import com.alfrededison.aerolauncher.perf.rememberNumbers
import com.alfrededison.aerolauncher.perf.spot
import com.alfrededison.aerolauncher.perf.tone
import com.alfrededison.aerolauncher.perf.withUnit
import com.alfrededison.aerolauncher.ui.AppIcon
import com.alfrededison.aerolauncher.ui.Segment
import com.alfrededison.aerolauncher.ui.SheetHeader
import com.alfrededison.aerolauncher.ui.Switch
import com.alfrededison.aerolauncher.ui.plate
import com.alfrededison.aerolauncher.ui.plateIf
import com.alfrededison.aerolauncher.ui.press
import kotlin.math.abs
import kotlin.math.roundToInt

/** Mục đang bận thì bảng cao hơn, để đủ chỗ cho danh sách app vừa mở. */
fun performanceSheetHeight(model: LauncherModel): Dp {
    val performance = model.performance
    val reading = performance.reading ?: return Tokens.Performance.sheetHeight
    val metric = shownMetric(model, reading)
    return when {
        model.byApp && metric.hasHistory -> Tokens.Performance.sheetByApp
        !needsApps(metric, performance, reading) -> Tokens.Performance.sheetHeight
        metric == Metric.Gpu -> Tokens.Performance.sheetGpuWithApps
        else -> Tokens.Performance.sheetWithApps
    }
}

/** Máy không cho đọc mục đang chọn thì lấy mục đầu tiên đọc được. */
private fun shownMetric(model: LauncherModel, reading: PerfReading) =
    model.metric.takeIf { it.isIn(reading) } ?: Metric.entries.first { it.isIn(reading) }

/** Các số đo ghi được trong lúc dùng app. */
private val Metric.hasHistory get() = this == Metric.Cpu || this == Metric.Gpu

private fun needsApps(metric: Metric, performance: Performance, reading: PerfReading) =
    metric in listOf(Metric.Cpu, Metric.Gpu, Metric.Ram) && signalOf(metric, performance, reading).mark != Tone.Normal

private fun signalOf(metric: Metric, performance: Performance, reading: PerfReading): Signal = when (metric) {
    Metric.Cpu -> performance.cpuSignal
    Metric.Gpu -> performance.gpuSignal
    Metric.Ram -> reading.ramSignal
    Metric.Heat -> reading.heat?.let { Signal(it.level.tone) } ?: Signal.None
    Metric.Network, Metric.Storage, Metric.Battery -> Signal.None
}

/** Bảng Hiệu năng: cột trái là các số đo, bên phải là chi tiết của số đang chọn. */
@Composable
fun PerformanceSheet(model: LauncherModel, modifier: Modifier = Modifier) {
    val numbers = rememberNumbers()
    Column(
        modifier.padding(
            start = Tokens.StartMenu.padding,
            end = Tokens.StartMenu.padding,
            bottom = Tokens.StartMenu.padding,
        ),
    ) {
        SheetHeader(stringResource(R.string.perf_title), stringResource(R.string.close), model::closePanel)
        val reading = model.performance.reading
        val metric = reading?.let { shownMetric(model, it) }
        val byApp = model.byApp && metric?.hasHistory == true
        if (reading == null || metric == null) {
            Spacer(Modifier.weight(1f))
        } else {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Tokens.Sheet.gap)) {
                val group = stringResource(R.string.perf_metrics)
                Column(
                    Modifier
                        .width(Tokens.Performance.navWidth)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .semantics { contentDescription = group },
                    verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gapSmall),
                ) {
                    Metric.entries.filter { it.isIn(reading) }.forEach { item ->
                        NavRow(
                            stringResource(item.label),
                            shortValue(item, reading, numbers),
                            signalOf(item, model.performance, reading).mark,
                            chosen = item == metric,
                        ) { model.metric = item }
                    }
                }
                key(metric, byApp) {
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .plate(Tokens.Control.paneFill, Tokens.Radius.listPane, Tokens.Control.paneBorder)
                            .clip(RoundedCornerShape(Tokens.Radius.listPane))
                            .verticalScroll(rememberScrollState())
                            .padding(Tokens.Performance.panePadding),
                        verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gapMedium),
                    ) { if (byApp) HistoryPane(model, metric) else NowPane(model, metric, reading, numbers) }
                }
            }
        }
        if (byApp) LogRow(model) else RateRow(model)
    }
}

@Composable
private fun NavRow(name: String, value: String, mark: Tone, chosen: Boolean, onClick: () -> Unit) {
    val alert = stringResource(R.string.perf_alert)
    Column(
        Modifier
            .fillMaxWidth()
            .height(Tokens.Performance.navRow)
            .plateIf(chosen, Tokens.Radius.largeButton, Tokens.Control.fillPressed)
            .semantics { selected = chosen }
            .press(role = Role.Tab, onClick = onClick)
            .padding(horizontal = Tokens.Performance.gapMedium),
        verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gapSmall, Alignment.CenterVertically),
    ) {
        BasicText(name, style = if (chosen) AeroText.bodyStrong else AeroText.body, maxLines = 1)
        Row(
            horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.markGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(value, style = PerfStyle.sub, maxLines = 1)
            if (mark != Tone.Normal) {
                WarningMark(mark, Tokens.Performance.markSmall, Modifier.semantics { contentDescription = alert })
            }
        }
    }
}

@Composable
private fun shortValue(metric: Metric, reading: PerfReading, numbers: Numbers): String = when (metric) {
    Metric.Cpu -> "${reading.cpu?.percent}%"
    Metric.Gpu -> "${reading.gpu}%"
    Metric.Ram -> "${reading.ram.percent}%"
    Metric.Heat -> stringResource(R.string.perf_degrees, numbers.format(reading.heat?.celsius ?: 0f, 1))
    Metric.Network -> stringResource(R.string.perf_down, numbers.megabytes(reading.network?.down))
    Metric.Storage -> "${reading.storage.percent}%"
    Metric.Battery -> "${reading.battery?.percent}%"
}

private object PerfStyle {
    val sub = AeroText.small.copy(color = Tokens.Performance.textSecondary, lineHeight = Tokens.Performance.subLine)
    val tiny = AeroText.tiny.copy(color = Tokens.Performance.textSecondary, lineHeight = Tokens.Performance.labelLine)
    val note = tiny.copy(lineHeight = Tokens.Performance.noteLine)
    val big = AeroText.row.copy(
        fontSize = Tokens.Performance.bigNumber,
        lineHeight = Tokens.Performance.bigLine,
        fontWeight = FontWeight.Light,
        letterSpacing = (-1).sp,
    )
    val unit = TextStyle(fontSize = Tokens.Performance.bigUnit, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
}

/** Nội dung một mục. Mục nào không có phần nào thì để trống phần đó. */
private class Detail(
    val number: String,
    val unit: String,
    val sub: String,
    val state: String? = null,
    val chart: ChartSpec? = null,
    /** Từ 0 đến 1. */
    val bar: Float? = null,
    val facts: List<Pair<String, String>> = emptyList(),
    val note: String = "",
)

private class ChartSpec(
    val lines: List<ChartLine>,
    val range: ClosedFloatingPointRange<Float>,
    val top: String,
    val format: (PerfPoint) -> String,
)

@Composable
private fun detailOf(metric: Metric, performance: Performance, reading: PerfReading, numbers: Numbers): Detail {
    val signal = signalOf(metric, performance, reading)
    val alert = signal.mark != Tone.Normal
    val normal = listOf(stringResource(R.string.perf_state) to stringResource(R.string.perf_normal))
    fun percents(value: (PerfPoint) -> Float?) =
        ChartSpec(listOf(ChartLine(value, signal.color)), 0f..100f, "100%") { "${value(it)?.roundToInt()}%" }
    return when (metric) {
        Metric.Cpu -> Detail(
            "${reading.cpu?.percent}",
            "%",
            stringResource(R.string.perf_clock_average, numbers.format(reading.cpu?.averageGhz ?: 0.0, 2)),
            when (performance.cpuState) {
                CpuState.Normal -> null
                CpuState.Busy -> stringResource(R.string.perf_busy)
                CpuState.Over -> stringResource(R.string.perf_over)
            },
            percents { it.cpu },
            facts = normal,
            note = stringResource(R.string.perf_cpu_note),
        )
        Metric.Gpu -> Detail(
            "${reading.gpu}",
            "%",
            stringResource(R.string.perf_gpu_sub),
            if (alert) stringResource(R.string.perf_gpu_odd) else null,
            percents { it.gpu },
            facts = normal,
            note = stringResource(R.string.perf_gpu_note),
        )
        Metric.Ram -> {
            val total = numbers.gb(reading.ram.total, 1)
            val gb = stringResource(R.string.perf_gb)
            Detail(
                numbers.gb(reading.ram.used, 1),
                " GB",
                stringResource(R.string.perf_used_of, total),
                if (alert) stringResource(R.string.perf_ram_low) else null,
                ChartSpec(listOf(ChartLine({ it.ram }, signal.color)), 0f..100f, "100%") { gb.format(numbers.gb(it.ramUsed, 1)) },
                facts = listOf(
                    stringResource(R.string.perf_free) to gb.format(numbers.gb(reading.ram.free, 1)),
                    stringResource(R.string.perf_low_mark) to
                        gb.format(numbers.gb((reading.ram.total * Tokens.Performance.LOW_FREE_RAM).toLong(), 1)),
                ),
                note = stringResource(R.string.perf_ram_note),
            )
        }
        Metric.Heat -> heatDetail(performance, reading, numbers)
        Metric.Network -> networkDetail(performance, reading, numbers)
        Metric.Storage -> Detail(
            numbers.gb(reading.storage.used, 0),
            " GB",
            stringResource(R.string.perf_storage_used_of, numbers.gb(reading.storage.total, 0)),
            bar = reading.storage.share,
            facts = listOf(
                stringResource(R.string.perf_free) to stringResource(R.string.perf_gb, numbers.gb(reading.storage.free, 0)),
            ),
            note = stringResource(R.string.perf_storage_note),
        )
        Metric.Battery -> batteryDetail(reading, numbers)
    }
}

@Composable
private fun heatDetail(performance: Performance, reading: PerfReading, numbers: Numbers): Detail {
    val heat = checkNotNull(reading.heat)
    val hot = heat.level == HeatLevel.Hot
    val celsius = stringResource(R.string.perf_celsius)
    val limit = when (heat.limit) {
        Limit.None -> R.string.perf_limit_none
        Limit.Light -> R.string.perf_limit_light
        Limit.Strong -> R.string.perf_limit_strong
    }
    return Detail(
        numbers.format(heat.celsius, 1),
        " °C",
        stringResource(R.string.perf_battery_heat),
        // Nóng chưa chắc máy đã giảm tốc, chỉ nói vậy khi chính máy báo
        stringResource(if (hot && heat.limit != Limit.None) R.string.perf_hot_long else heat.level.label),
        ChartSpec(
            listOf(ChartLine({ it.celsius }, signalOf(Metric.Heat, performance, reading).color)),
            Tokens.Performance.MIN_CELSIUS..Tokens.Performance.MAX_CELSIUS,
            stringResource(R.string.perf_degrees, numbers.format(Tokens.Performance.MAX_CELSIUS, 0)),
        ) { celsius.format(numbers.format(it.celsius ?: 0f, 1)) },
        facts = listOfNotNull(
            heat.throttle?.let { stringResource(R.string.perf_throttle) to "${(it * 100).roundToInt()}%" },
            stringResource(R.string.perf_limits) to stringResource(limit),
        ),
        note = stringResource(if (hot) R.string.perf_heat_note_hot else R.string.perf_heat_note),
    )
}

@Composable
private fun networkDetail(performance: Performance, reading: PerfReading, numbers: Numbers): Detail {
    val network = checkNotNull(reading.network)
    val top = chartTop(performance.history.maxOfOrNull { maxOf(it.down ?: 0f, it.up ?: 0f) } ?: 0f)
    val speed = stringResource(R.string.perf_mbs)
    return Detail(
        numbers.megabytes(network.down),
        " MB/s",
        stringResource(R.string.perf_net_sub, numbers.megabytes(network.up)),
        chart = ChartSpec(
            listOf(ChartLine({ it.down }, Tone.Normal), ChartLine({ it.up }, Tone.Warning, dashed = true)),
            0f..top * 1e6f,
            speed.format("$top"),
        ) { "↓ ${numbers.megabytes(it.down)}  ↑ ${speed.format(numbers.megabytes(it.up))}" },
        facts = listOf(
            stringResource(R.string.perf_received) to stringResource(R.string.perf_gb, numbers.gb(network.received, 1)),
            stringResource(R.string.perf_sent) to stringResource(R.string.perf_gb, numbers.gb(network.sent, 1)),
        ),
        note = stringResource(R.string.perf_net_note),
    )
}

/** Mức cao nhất của biểu đồ mạng, MB/s: số tròn 1, 2, 5, 10... vừa đủ chứa [bytes]. */
internal fun chartTop(bytes: Float): Int {
    var step = 1
    while (true) {
        for (top in listOf(step, step * 2, step * 5)) if (bytes <= top * 1e6f || top >= MAX_CHART_TOP) return top
        step *= 10
    }
}

private const val MAX_CHART_TOP = 10_000

@Composable
private fun batteryDetail(reading: PerfReading, numbers: Numbers): Detail {
    val battery = checkNotNull(reading.battery)
    val health = when (battery.health) {
        BatteryHealth.Good -> R.string.perf_health_good
        BatteryHealth.Hot -> R.string.perf_health_hot
        BatteryHealth.Cold -> R.string.perf_health_cold
        BatteryHealth.Poor -> R.string.perf_health_poor
        null -> null
    }
    return Detail(
        "${battery.percent}",
        "%",
        when {
            battery.charging -> stringResource(R.string.perf_charging)
            else -> battery.watts?.let { stringResource(R.string.perf_power, numbers.format(it, 1)) }.orEmpty()
        },
        bar = battery.percent / 100f,
        facts = listOfNotNull(
            stringResource(R.string.perf_voltage) to stringResource(R.string.perf_volts, numbers.format(battery.volts, 2)),
            battery.milliAmps?.let {
                stringResource(R.string.perf_current) to stringResource(R.string.perf_milliamps, numbers.format(it, 0))
            },
            health?.let { stringResource(R.string.perf_battery_health) to stringResource(it) },
        ),
        note = stringResource(R.string.perf_battery_note),
    )
}

/** Số lớn ở đầu mục. Mục nào có lịch sử thì có thêm chỗ chọn xem lúc này hay theo app. */
@Composable
private fun BigNumber(model: LauncherModel, metric: Metric, number: AnnotatedString?) {
    val text = @Composable { if (number != null) BasicText(number, style = PerfStyle.big, maxLines = 1) else Spacer(Modifier) }
    if (!metric.hasHistory) return text()
    BoxWithConstraints {
        if (isRoomy(maxWidth)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                text()
                ViewSwitch(model)
            }
        } else {
            Column {
                ViewSwitch(model)
                text()
            }
        }
    }
}

/**
 * Đủ chỗ cho hai phần nằm cạnh nhau, như trên khung thiết kế. Tính theo cỡ chữ của máy chứ không theo chữ đang hiện,
 * để số từ 9 lên 10 thì mọi thứ không nhảy chỗ.
 */
@Composable
private fun isRoomy(width: Dp) = width >= Tokens.Performance.roomyPane * LocalDensity.current.fontScale

@Composable
private fun ViewSwitch(model: LauncherModel) {
    val group = stringResource(R.string.perf_view)
    Row(Modifier.semantics { contentDescription = group }) {
        ViewChoice(R.string.perf_view_now, chosen = !model.byApp) { model.byApp = false }
        ViewChoice(R.string.perf_view_apps, chosen = model.byApp) { model.byApp = true }
    }
}

@Composable
private fun ViewChoice(@StringRes label: Int, chosen: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(Tokens.Performance.viewSwitch)
            .semantics { selected = chosen }
            .press(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            stringResource(label),
            Modifier
                .plateIf(chosen, Tokens.Radius.largeButton, Tokens.Control.fillPressed)
                .padding(horizontal = Tokens.Performance.viewPadding, vertical = Tokens.Performance.infoPaddingY),
            style = PerfStyle.sub.copy(
                color = Tokens.Palette.text,
                fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun NowPane(model: LauncherModel, metric: Metric, reading: PerfReading, numbers: Numbers) {
    val performance = model.performance
    val mark = signalOf(metric, performance, reading).mark
    val withApps = needsApps(metric, performance, reading)
    val detail = detailOf(metric, performance, reading, numbers)
    Column {
        BigNumber(model, metric, withUnit(detail.number, detail.unit, PerfStyle.unit))
        if (detail.sub.isNotEmpty()) BasicText(detail.sub, style = PerfStyle.sub)
        if (detail.state != null) {
            Row(
                Modifier.padding(top = Tokens.Performance.stateTop),
                horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.stateGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (mark != Tone.Normal) WarningMark(mark, Tokens.Performance.markLarge)
                BasicText(detail.state, style = AeroText.bodyStrong)
            }
        }
    }
    detail.chart?.let {
        ChartBox(performance.history, it, if (withApps) Tokens.Performance.sheetChartWithApps else Tokens.Performance.sheetChart)
    }
    detail.bar?.let { PerfBar(it, Tone.Normal, Tokens.Performance.barSheet, Modifier.fillMaxWidth()) }
    if (metric == Metric.Gpu) GpuToggle(model)
    if (withApps) {
        RecentApps(model, metric)
    } else {
        if (metric == Metric.Cpu) reading.cpu?.let { Cores(it.clusters) }
        Column {
            detail.facts.forEach { (name, value) ->
                Row(Modifier.heightIn(min = Tokens.Performance.factRow), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(name, Modifier.weight(1f), style = AeroText.body)
                    BasicText(value, style = AeroText.bodyStrong, maxLines = 1)
                }
            }
        }
        BasicText(detail.note, style = PerfStyle.note)
    }
}

/** Biểu đồ 60 giây vừa qua. */
@Composable
private fun ChartBox(points: List<PerfPoint>, spec: ChartSpec, height: Dp) {
    val now = stringResource(R.string.perf_now)
    val ago = stringResource(R.string.perf_ago)
    val main = spec.lines.first()
    Column(verticalArrangement = Arrangement.spacedBy(Tokens.Performance.markGap)) {
        ChartFrame(plotsOf(points, spec.lines, spec.range), spec.top, height, stringResource(R.string.perf_60s_ago), now) { x ->
            // Chỗ ngón tay đứng yên nhưng biểu đồ vẫn trôi khi đang giữ
            val latest = points.lastOrNull() ?: return@ChartFrame null
            val at = latest.at - ((1 - x) * Tokens.Performance.CHART_SECONDS * 1000).toLong()
            val point = points.filter { main.value(it) != null }.minByOrNull { abs(it.at - at) } ?: return@ChartFrame null
            val seconds = ((latest.at - point.at) / 1000f).roundToInt()
            val value = spec.format(point)
            Probe(
                spec.range.spot(1 - (latest.at - point.at) / (Tokens.Performance.CHART_SECONDS * 1000f), main.value(point) ?: 0f),
                if (seconds == 0) "$now: $value" else ago.format(seconds, value),
            )
        }
        if (spec.lines.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.gapLarge)) {
                Legend(stringResource(R.string.perf_download), spec.lines[0])
                Legend(stringResource(R.string.perf_upload), spec.lines[1])
            }
        }
    }
}

/** Điểm đang chỉ vào và chữ hiện phía trên biểu đồ. */
private class Probe(val spot: Offset, val tip: String)

/** Khung biểu đồ. Đặt ngón tay lên thì xem được số ở từng lúc, [probeAt] nhận chỗ ngón tay theo bề ngang, từ 0 tới 1. */
@Composable
private fun ChartFrame(plots: List<Plot>, top: String, height: Dp, from: String, to: String, probeAt: (Float) -> Probe?) {
    var finger by remember { mutableStateOf<Float?>(null) }
    val probe = finger?.let(probeAt)
    Column(verticalArrangement = Arrangement.spacedBy(Tokens.Performance.markGap)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .background(Tokens.Performance.track, RoundedCornerShape(Tokens.Performance.chartRadius))
                .pointerInput(Unit) {
                    val side = Tokens.Performance.chartPaddingX.toPx()
                    fun share(x: Float) = ((x - side) / (size.width - side * 2)).coerceIn(0f, 1f)
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        finger = share(down.position.x)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            finger = share(change.position.x)
                        }
                        finger = null
                    }
                },
        ) {
            BasicText(
                top,
                Modifier
                    .padding(start = Tokens.Performance.chartPaddingX, top = Tokens.Performance.markGap)
                    .clearAndSetSemantics {},
                style = PerfStyle.tiny,
            )
            PerfChart(
                plots,
                Modifier.fillMaxSize().padding(
                    start = Tokens.Performance.chartPaddingX,
                    top = Tokens.Performance.chartSheetTop,
                    end = Tokens.Performance.chartPaddingX,
                    bottom = Tokens.Performance.dialsTop,
                ),
                probe?.spot,
            )
            if (probe != null) {
                BasicText(
                    probe.tip,
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = -Tokens.Performance.tipLift)
                        .background(Tokens.Performance.tipFill, RoundedCornerShape(Tokens.Performance.tipRadius))
                        .padding(horizontal = Tokens.Performance.columnGap, vertical = Tokens.Performance.markGap),
                    style = PerfStyle.sub.copy(color = Tokens.Palette.textOnLight, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
        Row {
            BasicText(from, Modifier.weight(1f), style = PerfStyle.tiny)
            BasicText(to, style = PerfStyle.tiny)
        }
    }
}

/** Lần dùng gần nhất của từng app, và biểu đồ của app đang chọn. */
@Composable
private fun HistoryPane(model: LauncherModel, metric: Metric) {
    val uses = model.lastSessions(metric)
    val chosen = uses.firstOrNull { it.app.key == model.historyApp } ?: uses.firstOrNull()
    val stats = chosen?.session?.stats(metric)
    Column {
        BigNumber(model, metric, stats?.let { withUnit("${it.average}", "%", PerfStyle.unit) })
        if (stats != null) {
            val sub = stringResource(R.string.perf_app_sub, chosen.app.label, "${stats.max}%")
            val partial = stringResource(R.string.perf_log_partial)
            BasicText(if (chosen.session.partial) "$sub, $partial" else sub, style = PerfStyle.sub)
        }
    }
    if (chosen == null) {
        BasicText(stringResource(if (model.settings.perfLog) R.string.perf_log_empty else R.string.perf_log_off), style = AeroText.body)
    } else {
        key(chosen.app.key) { SessionChart(chosen.session, metric) }
        Column {
            BasicText(
                stringResource(R.string.perf_last_use),
                Modifier.padding(bottom = Tokens.Performance.barRadius),
                style = AeroText.bodyStrong,
            )
            uses.forEach { use -> key(use.app.key) { UseRow(use, metric, chosen = use == chosen) { model.historyApp = use.app.key } } }
        }
    }
    BasicText(stringResource(R.string.perf_log_note), style = PerfStyle.note)
}

@Composable
private fun SessionChart(session: Session, metric: Metric) {
    val context = LocalContext.current
    fun clock(at: Long, extra: Int = 0) = DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_TIME or extra)
    // Lần dùng của hôm trước thì phải có ngày mới biết là lúc nào
    val day = if (DateUtils.isToday(session.from)) 0 else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NUMERIC_DATE or DateUtils.FORMAT_NO_YEAR
    val afterSeconds = stringResource(R.string.perf_after_seconds)
    val afterMinutes = stringResource(R.string.perf_after)
    val curve = session.curve(metric)
    val end = Tokens.Performance.SESSION_POINTS - 1
    fun spot(point: Session.Point) = (0f..100f).spot(point.index / end.toFloat(), point.percent.toFloat())
    ChartFrame(
        listOf(Plot(curve.map { it?.let(::spot) }, Tone.Normal)),
        "100%",
        Tokens.Performance.sheetChartWithApps,
        clock(session.from, day),
        clock(session.to),
    ) { x ->
        curve.filterNotNull().minByOrNull { abs(it.index - x * end) }?.let { point ->
            val seconds = (session.to - session.from) * point.index / end / 1000
            val value = "${point.percent}%"
            Probe(spot(point), if (seconds < 60) afterSeconds.format(seconds, value) else afterMinutes.format(seconds / 60, value))
        }
    }
}

@Composable
private fun UseRow(use: AppSession, metric: Metric, chosen: Boolean, onClick: () -> Unit) {
    val average = use.session.stats(metric)?.average ?: return
    Row(
        Modifier
            .widerBy(Tokens.Performance.historyRowOut)
            .height(Tokens.Performance.historyRow)
            .plateIf(chosen, Tokens.Radius.largeButton, Tokens.Control.fillPressed)
            .semantics { selected = chosen }
            .press(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Tokens.Performance.historyRowOut),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.barsGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(use.app.icon, Tokens.Performance.appIcon, Tokens.Radius.listIcon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Tokens.Performance.barRadius)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.gap)) {
                Row(Modifier.weight(1f).alignByBaseline(), horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.gap)) {
                    BasicText(
                        use.app.label,
                        Modifier.weight(1f, fill = false).alignByBaseline(),
                        style = AeroText.body,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    BasicText(
                        stringResource(R.string.perf_minutes, use.session.minutes),
                        Modifier.alignByBaseline(),
                        style = PerfStyle.tiny,
                        maxLines = 1,
                    )
                }
                BasicText("$average%", Modifier.alignByBaseline(), style = AeroText.bodyStrong, maxLines = 1)
            }
            PerfBar(average / 100f, Tone.Normal, Tokens.Performance.barSmall, Modifier.fillMaxWidth())
        }
    }
}

/** Rộng hơn chỗ được cho [out] ở mỗi bên, để nền khi chọn trùm ra ngoài mà chữ vẫn thẳng hàng. */
private fun Modifier.widerBy(out: Dp) = layout { measurable, constraints ->
    val side = out.roundToPx()
    val width = constraints.maxWidth + side * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-side, 0) }
}

@Composable
private fun Legend(name: String, line: ChartLine) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.stateGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(Tokens.Performance.gapLarge).height(Tokens.Performance.chartLine).drawBehind {
                val dash = Tokens.Performance.chartDash.map { it.toPx() }.toFloatArray()
                val effect = if (line.dashed) PathEffect.dashPathEffect(dash) else null
                drawLine(line.tone.color, Offset(0f, center.y), Offset(size.width, center.y), size.height, pathEffect = effect)
            },
        )
        BasicText(name, style = PerfStyle.sub.copy(color = Tokens.Palette.text))
    }
}

@Composable
private fun GpuToggle(model: LauncherModel) {
    val label = stringResource(R.string.perf_gpu_show)
    Row(Modifier.heightIn(min = Tokens.SettingsSheet.toggleRow), verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, Modifier.weight(1f).clearAndSetSemantics {}, style = AeroText.row)
        Switch(model.settings.perfGpu, label) { model.change(model.settings.copy(perfGpu = it)) }
    }
}

/** Xung nhịp từng nhân, xếp theo nhóm từ yếu tới mạnh. */
@Composable
private fun Cores(clusters: List<List<Core>>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.coreGroupGap)) {
        clusters.forEachIndexed { index, cores ->
            // Hai nhóm thì gọi là nhỏ và mạnh. Chỉ một nhóm thì không có gì để so, gọi là mạnh
            val name = when (index) {
                clusters.lastIndex -> R.string.perf_cores_big
                0 -> R.string.perf_cores_small
                else -> R.string.perf_cores_medium
            }
            Column(Modifier.weight(cores.size.toFloat()), verticalArrangement = Arrangement.spacedBy(Tokens.Performance.barRadius)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.coreGap)) {
                    cores.forEach { core -> CoreBar(core, Modifier.weight(1f, fill = false)) }
                }
                BasicText(stringResource(name, cores.size), style = PerfStyle.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CoreBar(core: Core, modifier: Modifier) {
    val shape = RoundedCornerShape(topStart = Tokens.Performance.coreRadius, topEnd = Tokens.Performance.coreRadius)
    Box(
        modifier
            .widthIn(max = Tokens.Performance.coreMaxWidth)
            .fillMaxWidth()
            .height(Tokens.Performance.coreHeight)
            .clip(shape)
            .background(Tokens.Performance.track)
            .drawBehind {
                val filled = size.height * core.share
                drawRect(Tokens.Performance.normal, Offset(0f, size.height - filled), Size(size.width, filled))
            },
    )
}

/**
 * Android không cho biết app nào đang làm máy bận, nên chỉ gọi là app vừa mở.
 * Cũng không dừng thẳng được: máy thử SM-N976N, Android 12, bỏ qua killBackgroundProcesses với app khác,
 * nên mỗi dòng mở Thông tin app để người dùng bấm Buộc dừng.
 */
@Composable
private fun RecentApps(model: LauncherModel, metric: Metric) {
    val apps = model.lastOpened
    Column {
        if (apps.isNotEmpty()) {
            BasicText(
                stringResource(R.string.perf_recent_apps),
                Modifier.padding(bottom = Tokens.Performance.barRadius),
                style = AeroText.bodyStrong,
            )
            BoxWithConstraints {
                val roomy = isRoomy(maxWidth)
                Column { apps.forEach { app -> key(app.key) { RecentApp(model, metric, app, roomy) } } }
            }
            BasicText(
                stringResource(R.string.perf_info_note),
                Modifier.padding(top = Tokens.Performance.barRadius, bottom = Tokens.Performance.chartPaddingX),
                style = PerfStyle.note,
            )
        }
        if (model.hasDeviceCare) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(Tokens.Control.touch)
                    .plate(Tokens.Control.fillPressed, Tokens.Radius.largeButton)
                    .press(onClick = model::openDeviceCare),
                contentAlignment = Alignment.Center,
            ) { BasicText(stringResource(R.string.perf_device_care), style = AeroText.bodyStrong) }
        }
    }
}

@Composable
private fun RecentApp(model: LauncherModel, metric: Metric, app: AppEntry, roomy: Boolean) {
    val last = if (metric.hasHistory) model.lastSessions(metric).firstOrNull { it.app.key == app.key }?.session else null
    val cost = last?.stats(metric)?.let {
        stringResource(R.string.perf_app_cost, stringResource(metric.label), "${it.average}%", last.minutes)
    }
    val info = listOfNotNull("${stringResource(R.string.menu_info)} ${app.label}", cost).joinToString()
    Row(
        Modifier
            .fillMaxWidth()
            .height(Tokens.Performance.appRow)
            .semantics { contentDescription = info }
            .press { model.openInfo(app.key) },
        horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.barsGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.icon, Tokens.Performance.appIcon, Tokens.Radius.listIcon)
        Column(Modifier.weight(1f)) {
            BasicText(app.label, style = AeroText.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (cost != null && roomy) BasicText(cost, style = PerfStyle.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BasicText(
            stringResource(R.string.perf_info),
            Modifier
                .padding(end = Tokens.Performance.gapSmall)
                .plate(Tokens.Control.fillPressed, Tokens.Radius.largeButton)
                .padding(horizontal = Tokens.Performance.infoPaddingX, vertical = Tokens.Performance.infoPaddingY),
            style = AeroText.bodyStrong,
            maxLines = 1,
        )
    }
}

@Composable
private fun RateRow(model: LauncherModel) {
    Row(
        Modifier
            .padding(start = Tokens.Performance.gapMedium, top = Tokens.Sheet.gap)
            .height(Tokens.Performance.footer),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            stringResource(R.string.perf_rate),
            Modifier.weight(1f),
            style = AeroText.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Tokens.SettingsSheet.segmentGap)) {
            Tokens.Performance.rates.forEach { rate ->
                Segment(stringResource(R.string.perf_seconds, rate), chosen = model.settings.perfRate == rate) {
                    model.change(model.settings.copy(perfRate = rate))
                }
            }
        }
    }
}

@Composable
private fun LogRow(model: LauncherModel) {
    val label = stringResource(R.string.perf_log)
    Row(
        Modifier
            .padding(start = Tokens.Performance.gapMedium, top = Tokens.Sheet.gap, end = Tokens.Performance.gap)
            .height(Tokens.Performance.footer),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(label, Modifier.weight(1f).clearAndSetSemantics {}, style = AeroText.row, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Switch(model.settings.perfLog, label) { model.change(model.settings.copy(perfLog = it)) }
    }
}
