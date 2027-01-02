package com.alfrededison.aerolauncher.perf

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.ui.PressEnd
import com.alfrededison.aerolauncher.ui.awaitPress
import com.alfrededison.aerolauncher.ui.pressGlow

/** Bố cục theo cỡ ô: số cột và số nửa hàng. */
enum class PerfLayout {
    Bars, Line, Small, Tall, Wide, Chart;

    companion object {
        fun of(columns: Int, halfRows: Int) = when {
            halfRows <= 2 -> if (columns >= 3) Line else Bars
            halfRows == 3 || columns <= 2 -> Small
            halfRows >= 7 -> Chart
            columns == 3 -> Tall
            else -> Wide
        }
    }
}

/**
 * Widget Hiệu năng, launcher tự vẽ. Chạm một số thì mở bảng Hiệu năng ở đúng mục đó.
 * [size] là cỡ thật của ô. [hidden] là lúc trình đọc màn hình không nên thấy.
 */
@Composable
fun PerformanceWidget(model: LauncherModel, cell: Cell, size: DpSize, modifier: Modifier, hidden: Boolean) {
    val reading = model.performance.reading ?: return
    val density = LocalDensity.current
    val scope = PerfScope(
        reading = reading,
        performance = model.performance,
        shown = widgetOrder.filter { it.isIn(reading) && it !in model.settings.perfHidden },
        numbers = rememberNumbers(),
        text = remember(density) { PerfText(density) },
        size = size,
        columns = cell.width,
        hidden = hidden,
        onOpen = model::openPerformance,
    )
    Box(modifier) {
        if (scope.shown.isEmpty()) scope.Empty() else when (PerfLayout.of(cell.width, cell.height)) {
            PerfLayout.Bars -> scope.Bars(MAX_SHORT_BARS)
            PerfLayout.Line -> scope.Line()
            PerfLayout.Small -> scope.Small()
            PerfLayout.Tall -> scope.Tall()
            PerfLayout.Wide -> scope.Wide()
            PerfLayout.Chart -> scope.Chart()
        }
    }
}

/** Thứ tự chọn số để hiện. Không đủ chỗ thì số đứng sau bị bỏ. */
private val widgetOrder = listOf(Metric.Cpu, Metric.Ram, Metric.Gpu, Metric.Heat, Metric.Network, Metric.Battery, Metric.Storage)

/** Kiểu chữ của widget. Nền là hình nền nên chữ có bóng tối mờ quanh nó. */
private class PerfText(private val density: Density) {
    private val shadow = Shadow(
        Tokens.Performance.textShadow,
        Offset.Zero,
        with(density) { Tokens.Performance.TEXT_SHADOW_BLUR.dp.toPx() },
    )

    val name = AeroText.tiny.copy(
        color = Tokens.Performance.textSecondary,
        lineHeight = Tokens.Performance.labelLine,
        shadow = shadow,
    )
    val note = name.copy(lineHeight = Tokens.Performance.shortLine)
    val dialNameSmall = name.copy(color = Tokens.Palette.text, fontWeight = FontWeight.Medium)
    val value = AeroText.rowStrong.copy(lineHeight = Tokens.Performance.valueLine, shadow = shadow)
    val aside = AeroText.small.copy(color = Tokens.Palette.text, fontWeight = FontWeight.Normal, shadow = shadow)
    val row = AeroText.row.copy(lineHeight = Tokens.Performance.valueLine, shadow = shadow)
    val line = AeroText.small.copy(color = Tokens.Palette.text, shadow = shadow)
    val lineStrong = line.copy(fontWeight = FontWeight.SemiBold)
    val barName = line.copy(fontWeight = FontWeight.Medium)
    val dialName = barName.copy(lineHeight = Tokens.Performance.labelLine)
    val big = AeroText.row.copy(
        fontSize = Tokens.Performance.bigNumber,
        lineHeight = Tokens.Performance.bigNumber,
        fontWeight = FontWeight.Light,
        letterSpacing = (-1).sp,
        shadow = shadow,
    )
    val bigSign = TextStyle(fontSize = Tokens.Type.heading, letterSpacing = 0.sp)

    fun dialNumber(size: Dp) = AeroText.rowStrong.copy(
        fontSize = fixed(size),
        lineHeight = fixed(size),
        letterSpacing = (-.5f).sp,
        shadow = shadow,
    )

    fun dialSign(size: Dp) = TextStyle(fontSize = fixed(size * Tokens.Performance.DIAL_PERCENT), fontWeight = FontWeight.Medium)

    /** Cỡ chữ không đổi theo cài đặt cỡ chữ của máy. */
    private fun fixed(size: Dp): TextUnit = with(density) { size.toSp() }
}

private class PerfScope(
    val reading: PerfReading,
    val performance: Performance,
    /** Các số máy cho đọc và người dùng không tắt, theo [widgetOrder]. */
    val shown: List<Metric>,
    val numbers: Numbers,
    val text: PerfText,
    val size: DpSize,
    val columns: Int,
    val hidden: Boolean,
    val onOpen: (Metric) -> Unit,
) {
    /** Các số phần trăm, hiện được bằng đồng hồ hoặc thanh ngang. */
    val shares = shown.filter { it.percentIn(reading) != null }

    fun percent(metric: Metric) = metric.percentIn(reading) ?: 0

    fun signal(metric: Metric) = signalOf(metric, performance, reading)

    /** Tên CPU, kèm cảnh báo khi bận. */
    @Composable
    fun cpuName() = stringResource(performance.cpuState.warning ?: R.string.perf_cpu)

    @Composable
    fun celsius(heat: Heat) = stringResource(R.string.perf_celsius, numbers.format(heat.celsius, 1))

    @Composable
    fun speeds(network: Network) =
        stringResource(R.string.perf_speeds, numbers.megabytes(network.down), numbers.megabytes(network.up))

    /** Lời đọc cho từng số: tên, giá trị rồi cảnh báo. */
    @Composable
    fun spoken(metric: Metric): String {
        val name = stringResource(metric.label)
        return when (metric) {
            Metric.Cpu -> listOfNotNull(name, reading.cpu?.let { "${it.percent}%" }, performance.cpuState.warning?.let { stringResource(it) })
            Metric.Gpu -> listOfNotNull(name, "${reading.gpu}%", if (performance.gpuBusy) stringResource(R.string.perf_gpu_busy) else null)
            Metric.Ram -> listOfNotNull(
                name,
                "${reading.ram.percent}%",
                if (reading.lowRam) stringResource(R.string.perf_ram_low) else null,
            )
            Metric.Heat -> listOfNotNull(name, reading.heat?.let { celsius(it) }, reading.heat?.let { stringResource(it.level.label) })
            Metric.Network -> listOf(
                stringResource(R.string.perf_download),
                stringResource(R.string.perf_mbs, numbers.megabytes(reading.network?.down)),
                stringResource(R.string.perf_upload),
                stringResource(R.string.perf_mbs, numbers.megabytes(reading.network?.up)),
            )
            Metric.Storage -> listOf(name, storage())
            Metric.Battery -> listOfNotNull(
                name,
                reading.battery?.let { "${it.percent}%" },
                reading.battery?.chargeWatts?.let { stringResource(R.string.perf_charging_power, numbers.format(it, 1)) },
                reading.battery?.fault?.let { stringResource(it.label) },
            )
        }.joinToString()
    }

    @Composable
    fun storage() = stringResource(R.string.perf_gb_of, numbers.gb(reading.storage.used, 0), numbers.gb(reading.storage.total, 0))

    @Composable
    fun storageUsed() = stringResource(R.string.perf_gb, numbers.gb(reading.storage.used, 0))

    @Composable
    fun Modifier.opens(metric: Metric, spoken: String = spoken(metric)): Modifier {
        val open by rememberUpdatedState(onOpen)
        val touch = remember { MutableInteractionSource() }
        return clearAndSetSemantics {
            if (hidden) hideFromAccessibility()
            role = Role.Button
            contentDescription = spoken
            onClick {
                open(metric)
                true
            }
        }.pressGlow(touch, Tokens.Radius.button).pointerInput(metric) {
            // Không dùng clickable: vuốt lên trong lòng một ô cao vẫn bị nó tính là chạm
            val slop = Tokens.Gesture.longPressSlop.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                if (awaitPress(down.id, down.position, slop, PointerEventPass.Main, touch) == PressEnd.Up) open(metric)
            }
        }
    }
}

/** Không còn số nào để hiện. Vẫn phải mở được bảng, vì chỉ ở đó mới bật lại được. */
@Composable
private fun PerfScope.Empty() {
    val words = stringResource(R.string.perf_choose)
    Box(Modifier.requiredSize(size).opens(Metric.Cpu, words).padding(Tokens.Performance.barsSide), contentAlignment = Alignment.Center) {
        BasicText(words, style = text.line.copy(textAlign = TextAlign.Center))
    }
}

// 2 cột, 2 nửa hàng. Cỡ lớn hơn cũng dùng khi không đủ số phần trăm để vẽ đồng hồ

private const val MAX_SHORT_BARS = 3

/** Mỗi số một dòng, nhiều nhất [most] dòng. */
@Composable
private fun PerfScope.Bars(most: Int = shown.size) {
    // Chữ cao quá thì bỏ dòng cuối, để các dòng còn lại không bị cắt
    val rows = shown.take(barLines().coerceAtLeast(MIN_BARS).coerceAtMost(most))
    val mark = Tokens.Performance.markGap + Tokens.Performance.markSmall
    val room = size.width - Tokens.Performance.barsSide * 2
    val bars = rows.filter { it in shares }
    val label = bars.maxOfOrNull { widthOf(stringResource(it.label), text.barName) + mark } ?: 0.dp
    val labels = max(Tokens.Performance.barsLabel, label)
    val whole = max(Tokens.Performance.barsValue, widthOf(SAMPLE_PERCENT, text.lineStrong))
    // Chữ của máy lớn quá thì bỏ thanh, nhường chỗ cho tên và số
    val bar = room - Tokens.Performance.barsGap * 2 - labels - whole >= Tokens.Performance.gapLarge
    // Tên phải thu quá nửa thì số cũng nhỏ lại một chút
    val values = if (bar) whole else (room - Tokens.Performance.barsGap - label / 2).coerceIn(whole * MIN_NAME_SCALE * MIN_NAME_SCALE, whole)
    Column(
        Modifier
            .requiredSize(size)
            .padding(horizontal = Tokens.Performance.barsSide, vertical = Tokens.Performance.gap),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        for (metric in rows) {
            when (metric) {
                Metric.Heat -> reading.heat?.let { WordLine(metric, stringResource(metric.label), celsius(it), sampleHeat(), room) }
                Metric.Network -> NetworkLine(room)
                else -> BarLine(metric, percent(metric), signal(metric), labels.takeIf { bar }, values)
            }
        }
    }
}

private const val MIN_BARS = 2

/** Số dòng [Bars] xếp vừa. */
@Composable
private fun PerfScope.barLines() = ((size.height - Tokens.Performance.gap * 2) / heightOf(text.lineStrong)).toInt()

/** Kiểu chữ để [name] vừa trong [room], hoặc null khi phải thu quá nhỏ. */
@Composable
private fun PerfScope.fitting(name: String, room: Dp): TextStyle? =
    shrunk(text.barName, name, room).takeIf { room / widthOf(name, text.barName) >= MIN_NAME_SCALE }

/** [style], thu nhỏ nếu cần để [words] vừa trong [room]. */
@Composable
private fun shrunk(style: TextStyle, words: String, room: Dp): TextStyle {
    val measurer = rememberTextMeasurer()
    return style.scaled(with(LocalDensity.current) { scaleFor(room.toPx()) { measurer.measure(words, style.scaled(it), maxLines = 1).size.width } })
}

/** Tỉ lệ thu chữ để [width] vừa trong [most]. Chữ không hẹp đều theo cỡ, nên phải đo lại: thừa một điểm ảnh là chữ cuối thành dấu ba chấm. */
private fun scaleFor(most: Float, width: (Float) -> Int): Float {
    val full = width(1f)
    if (full <= most) return 1f
    var scale = most / full
    while (scale > MIN_SCALE && width(scale) >= most) scale -= .01f
    return scale
}

/** Mạng trên một dòng rộng [room]. Chật thì bỏ đơn vị, rồi mới bỏ tên. */
@Composable
private fun PerfScope.NetworkLine(room: Dp) {
    val network = reading.network ?: return
    val unit = stringResource(R.string.perf_network_unit)
    val whole = widthOf(unit, text.barName) + Tokens.Performance.barsGap + widthOf(sampleSpeeds(), text.lineStrong) <= room
    WordLine(Metric.Network, if (whole) unit else stringResource(R.string.perf_network), speeds(network), sampleSpeeds(), room)
}

/** Tên bên trái, giá trị bên phải, không có thanh. Dòng rộng [room] không đủ cho cả tên và [sample] là giá trị mẫu thì bỏ tên. */
@Composable
private fun PerfScope.WordLine(metric: Metric, name: String, value: String, sample: String, room: Dp) {
    val mark = signal(metric).mark
    val marks = if (metric == Metric.Heat) Tokens.Performance.markGap + Tokens.Performance.markSmall else 0.dp
    val rest = room - Tokens.Performance.barsGap - marks
    val style = fitting(name, rest - widthOf(sample, text.lineStrong))
    Row(
        Modifier.fillMaxWidth().opens(metric),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.barsGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Name(if (style != null) name else "", mark, style ?: text.barName, Modifier.weight(1f))
        BasicText(value, style = shrunk(text.lineStrong, sample, rest), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** [label] và [value] là bề rộng của tên và của số. [label] là null thì không vẽ thanh, tên lấy hết phần còn lại. */
@Composable
private fun PerfScope.BarLine(metric: Metric, percent: Int, signal: Signal, label: Dp?, value: Dp) {
    val name = stringResource(metric.label)
    val room = label ?: (size.width - Tokens.Performance.barsSide * 2 - Tokens.Performance.barsGap - value)
    val mark = if (signal.mark != Tone.Normal) Tokens.Performance.markGap + Tokens.Performance.markSmall else 0.dp
    val style = shrunk(text.barName, name, room - mark)
    Row(
        Modifier.fillMaxWidth().opens(metric),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.barsGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Name(name, signal.mark, style, if (label != null) Modifier.width(label) else Modifier.weight(1f))
        if (label != null) PerfBar(percent / 100f, signal.color, Tokens.Performance.bar, Modifier.weight(1f))
        BasicText(
            "$percent%",
            Modifier.width(value),
            style = shrunk(text.lineStrong, SAMPLE_PERCENT, value).copy(textAlign = TextAlign.End),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Tên số đo, có hình cảnh báo khi [mark] khác bình thường. */
@Composable
private fun Name(name: String, mark: Tone, style: TextStyle, modifier: Modifier = Modifier, markFirst: Boolean = false) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.markGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (markFirst && mark != Tone.Normal) WarningMark(mark, Tokens.Performance.markSmall)
        BasicText(name, Modifier.weight(1f, fill = false), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!markFirst && mark != Tone.Normal) WarningMark(mark, Tokens.Performance.markSmall)
    }
}

/** Tên ở trên, giá trị ở dưới, rồi tới phần thêm như thanh ngang. */
@Composable
private fun PerfScope.Fact(
    metric: Metric,
    value: String,
    modifier: Modifier = Modifier,
    name: String = stringResource(metric.label),
    mark: Tone = Tone.Normal,
    aside: String? = null,
    /** Có tia sét trước [aside]. */
    charging: Boolean = false,
    valueStyle: TextStyle = text.value,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    Column(modifier.opens(metric), verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gapSmall)) {
        Name(name, mark, text.name)
        Row {
            // Lỡ thiếu chỗ thì phải thấy là bị cắt, để 100% không thành 10
            BasicText(value, Modifier.alignByBaseline(), style = valueStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (aside != null) {
                if (charging) {
                    ChargeMark(
                        Tokens.Performance.markSmall,
                        Modifier.padding(start = Tokens.Performance.chargeGap).align(Alignment.CenterVertically),
                    )
                }
                BasicText(
                    if (charging) aside else " $aside",
                    Modifier.weight(1f, fill = false).alignByBaseline(),
                    style = text.aside,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        extra()
    }
}

/** Nhiệt độ. Có [room] thì thu chữ cho vừa. */
@Composable
private fun PerfScope.HeatFact(
    heat: Heat,
    modifier: Modifier = Modifier,
    aside: String? = null,
    room: Dp = Dp.Infinity,
    extra: @Composable ColumnScope.() -> Unit = {},
) = Fact(
    Metric.Heat,
    celsius(heat),
    modifier,
    mark = heat.level.tone,
    aside = aside,
    valueStyle = shrunk(text.value, sampleHeat(), room),
    extra = extra,
)

@Composable
private fun PerfScope.NetworkFact(network: Network, modifier: Modifier = Modifier, extra: @Composable ColumnScope.() -> Unit = {}) =
    Fact(Metric.Network, speeds(network), modifier, name = stringResource(R.string.perf_network_unit), extra = extra)

// 3 hoặc 4 cột, 2 nửa hàng

@Composable
private fun PerfScope.Line() {
    val gap = Tokens.Performance.rowGap
    val room = size.width - Tokens.Performance.widgetSide * 2
    val heat = widthOf(Metric.Heat, sampleHeat())
    val network = networkWidth()
    val share = shares.associateWith { widthOf(it, SAMPLE_PERCENT) }
    // 3 cột không đủ chỗ cho cả năm số. CPU, RAM và GPU thì luôn giữ
    val most = if (columns >= Tokens.Grid.COLUMNS) MAX_LINE else MAX_LINE - 1
    val kept = shown.take(most).fitting(always = { it in mainShares }) { metrics ->
        // Các số có thanh rộng bằng nhau
        val bars = metrics.mapNotNull(share::get)
        val widths = (bars.maxOrNull() ?: 0.dp) * bars.size +
            (if (Metric.Heat in metrics) heat else 0.dp) + if (Metric.Network in metrics) network else 0.dp
        widths + gap * (metrics.size - 1) <= room
    }
    // Xếp ngang mà thiếu số thì xếp từng dòng
    if (kept.size < minOf(shown.size, MAX_SHORT_BARS)) return Bars(MAX_SHORT_BARS)
    val (bars, words) = kept.partition { it in shares }
    Row(
        Modifier.requiredSize(size).padding(horizontal = Tokens.Performance.widgetSide),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (metric in bars) Share(metric, percent(metric), signal(metric), Modifier.weight(1f))
        // Hai số này không có thanh ngang, chừa chỗ của thanh để tên thẳng hàng với các số bên trái
        val level: @Composable ColumnScope.() -> Unit = { if (bars.isNotEmpty()) Spacer(Modifier.height(Tokens.Performance.barSmall)) }
        val place = if (bars.isEmpty()) Modifier.weight(1f) else Modifier
        if (Metric.Heat in words) reading.heat?.let { HeatFact(it, place, extra = level) }
        if (Metric.Network in words) reading.network?.let { NetworkFact(it, place, extra = level) }
    }
}

private const val MAX_LINE = 5
private val mainShares = setOf(Metric.Cpu, Metric.Ram, Metric.Gpu)

/** Bỏ dần các số ở cuối tới khi [fits], nhưng không bỏ số đầu tiên hoặc số nào [always]. */
private fun List<Metric>.fitting(always: (Metric) -> Boolean, fits: (List<Metric>) -> Boolean): List<Metric> {
    var kept = this
    while (kept.size > 1 && !always(kept.last()) && !fits(kept)) kept = kept.dropLast(1)
    return kept
}

@Composable
private fun PerfScope.Share(metric: Metric, percent: Int, signal: Signal, modifier: Modifier) =
    Fact(metric, "$percent%", modifier, mark = signal.mark) {
        PerfBar(percent / 100f, signal.color, Tokens.Performance.barSmall, Modifier.fillMaxWidth())
    }

// Bố cục có đồng hồ

/** Hai số phần trăm đầu tiên được vẽ bằng đồng hồ. */
private const val DIALS = 2

@Composable
private fun PerfScope.Dials(metrics: List<Metric>, size: Dp, number: Dp, designed: Dp, long: Boolean) {
    // Màn hình hẹp thì đồng hồ nhỏ lại, chữ bên trong nhỏ theo
    val numberSize = number * (size / designed)
    for (metric in metrics) {
        val name = if (long && metric == Metric.Cpu) cpuName() else stringResource(metric.label)
        GaugeButton(metric, percent(metric), signal(metric), size, numberSize, name, long)
    }
}

@Composable
private fun PerfScope.GaugeButton(metric: Metric, percent: Int, signal: Signal, size: Dp, number: Dp, name: String, long: Boolean) {
    val style = remember(text, number) { text.dialNumber(number) }
    val sign = remember(text, number) { text.dialSign(number) }
    // Cỡ nhỏ báo CPU bận ở dòng dưới, nên đồng hồ CPU không cần thêm hình
    val mark = if (long || metric != Metric.Cpu) signal.mark else Tone.Normal
    val alert = mark != Tone.Normal
    val base = if (long) text.dialName else text.dialNameSmall
    val room = if (alert) size - Tokens.Performance.markGap - Tokens.Performance.markSmall else size * DIAL_NAME_ROOM
    // Nằm dưới vành thì tên dài được lấn sang khoảng trống hai bên, vì tên của đồng hồ bên cạnh ngắn
    val wide = if (alert) room + Tokens.Performance.gap * 2 else room
    // Tên dài mà phải thu quá nhỏ mới vừa thì dùng tên ngắn, hình cảnh báo vẫn còn
    val short = stringResource(metric.label)
    val whole = wide / widthOf(name, base)
    val shown = if (whole >= MIN_NAME_SCALE) name else short
    val fitted = shrunk(base, shown, if (shown == name) wide else room)
    val scale = fitted.fontSize.value / base.fontSize.value
    Box(Modifier.opens(metric)) {
        Dial(percent, signal.color, size, style, sign, below = alert) { place ->
            Name(
                shown,
                mark,
                if (scale < 1f) fitted.copy(lineHeight = base.lineHeight * scale) else base,
                when {
                    alert -> place.width(size).wrapContentWidth().requiredWidthIn(max = size + Tokens.Performance.gap * 2)
                    long -> place.padding(bottom = Tokens.Performance.dialLabelBottom)
                    else -> place.padding(bottom = Tokens.Performance.gapSmall)
                },
                markFirst = true,
            )
        }
    }
}

/** Bề rộng dành cho tên trong chỗ hở của vành, so với cỡ đồng hồ. */
private const val DIAL_NAME_ROOM = .42f
private const val MIN_NAME_SCALE = .8f

@Composable
private fun PerfScope.Small() {
    val dials = shares.take(DIALS)
    val rest = (shown - dials.toSet()).sortedBy { it != Metric.Heat }
    // Dòng dưới không đủ chỗ cho các số không có đồng hồ thì liệt kê từng dòng, để không bỏ sót
    if (dials.isEmpty() || (dials.size < DIALS && rest.size > 1)) return Bars()
    val room = (size.width - Tokens.Performance.gap * 3) / 2
    Column(
        Modifier.requiredSize(size).padding(horizontal = Tokens.Performance.gap, vertical = Tokens.Performance.dialsTop),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.gap)) {
            Dials(
                dials,
                min(Tokens.Performance.dialSmall, room),
                Tokens.Performance.dialSmallNumber,
                Tokens.Performance.dialSmall,
                long = false,
            )
        }
        BottomLine(rest)
    }
}

/** Dòng dưới hai đồng hồ: CPU bận, rồi tới GPU bận, không thì các số trong [rest] là các số không có đồng hồ. */
@Composable
private fun PerfScope.BottomLine(rest: List<Metric>) {
    val warning = performance.cpuState.warning?.takeIf { Metric.Cpu in shown }
    val room = size.width - Tokens.Performance.gap * 2
    val fit = bottomFit(rest, room)
    Row(horizontalArrangement = Arrangement.spacedBy(fit.gap), verticalAlignment = Alignment.CenterVertically) {
        if (warning != null) return@Row BottomWarning(Metric.Cpu, stringResource(warning), room)
        if (Metric.Gpu in rest && performance.gpuBusy) return@Row BottomWarning(Metric.Gpu, stringResource(R.string.perf_gpu_busy), room)
        // Chỉ có một số thì còn chỗ để ghi thêm đơn vị hoặc mức nhiệt
        val alone = rest.singleOrNull()
        val unit = alone == Metric.Network && widthOf(stringResource(R.string.perf_mbs, sampleSpeeds()), text.lineStrong) <= room
        val level = if (alone == Metric.Heat) reading.heat?.let { stringResource(it.level.label) } else null
        fit.metrics.forEachIndexed { index, metric ->
            val words = if (fit.named) bottomWords(metric) else "${percent(metric)}%"
            val style = bottomStyle(index).scaled(fit.scale)
            BottomNote(
                metric,
                if (unit) stringResource(R.string.perf_mbs, words) else words,
                style,
                if (index == 0) Modifier.weight(1f, fill = false) else Modifier,
                level?.takeIf { bottomMark(metric) + widthOf(sampleHeat(), style) + Tokens.Performance.barRadius + widthOf(it, text.line) <= room },
            )
        }
    }
}

/** Chữ ở dòng dưới khi có cảnh báo không nhỏ hơn mức này của cỡ thiết kế. */
private const val MIN_ALERT_SCALE = .7f

/** Các số ở dòng dưới, cỡ chữ và khoảng cách để chúng vừa một dòng. Chật quá thì chỉ ghi số, không có [named] là tên. */
private class BottomFit(val metrics: List<Metric>, val scale: Float, val gap: Dp, val named: Boolean)

/**
 * Cỡ 2 cột nhiều nhất hai số. Số nào không vừa thì thử số sau.
 * Chọn số theo lúc rộng nhất, tức là có hình cảnh báo và 100%, để không số nào biến mất đúng lúc có cảnh báo.
 * Lúc đó chỉ khoảng cách rồi cỡ chữ co lại.
 */
@Composable
private fun PerfScope.bottomFit(rest: List<Metric>, room: Dp): BottomFit {
    val wide = columns > DIALS
    val least = Tokens.Performance.barRadius
    val usual = if (wide) Tokens.Performance.gapMedium else least
    val reserved = Tokens.Performance.markMedium + least
    // Chữ của máy lớn thì được thu nhiều hơn
    val smallest = MIN_ALERT_SCALE / LocalDensity.current.fontScale.coerceAtLeast(1f)
    var kept = emptyList<Metric>()
    var worst = 0.dp
    var normal = 0.dp
    for (metric in rest) {
        if (!wide && kept.size == 2) break
        val style = bottomStyle(kept.size)
        val mark = if (metric == Metric.Heat || metric == Metric.Battery) reserved else 0.dp
        val worstNext = worst + widthOf(bottomWidest(metric), style) * smallest + mark + least
        val normalNext = normal + widthOf(bottomUsual(metric), style)
        // Lúc thường thì hai số đầu được thu chữ một chút, từ số thứ ba phải vừa mà không cần thu
        val scale = if (kept.size < 2) MIN_NAME_SCALE else 1f
        val gaps = (if (wide) Tokens.Performance.gap else least) * kept.size
        val fits = worstNext - least <= room && normalNext * scale + gaps <= room
        if (kept.isNotEmpty() && !fits) continue
        kept = kept + metric
        worst = worstNext
        normal = normalNext
    }
    val named = kept.size != 1 || kept.single() !in shares || widthOf(bottomWidest(kept.single()), text.lineStrong) * MIN_NAME_SCALE <= room
    // Số hay đổi thì tính theo số mẫu, để chữ không lúc to lúc nhỏ
    val lines = kept.mapIndexed { index, metric ->
        bottomStyle(index) to if (named) listOf(bottomUsual(metric), bottomWords(metric)) else listOf(SAMPLE_PERCENT)
    }
    val marks = kept.fold(0.dp) { sum, metric -> sum + bottomMark(metric) }
    val gaps = (kept.size - 1).coerceAtLeast(0)
    val measurer = rememberTextMeasurer()
    return with(LocalDensity.current) {
        fun width(scale: Float) = lines.sumOf { (style, words) -> words.maxOf { measurer.measure(it, style.scaled(scale), maxLines = 1).size.width } }
        val left = room - marks
        val scale = scaleFor((left - least * gaps).toPx(), ::width)
        val gap = if (gaps == 0) usual else ((left - width(scale).toDp()) / gaps).coerceIn(least, usual)
        BottomFit(kept, scale, gap, named)
    }
}

/** Số đầu dòng đậm hơn. */
private fun PerfScope.bottomStyle(index: Int) = if (index == 0) text.lineStrong else text.line

@Composable
private fun PerfScope.BottomWarning(metric: Metric, words: String, room: Dp) =
    BottomNote(metric, words, shrunk(text.lineStrong, words, room - bottomMark(metric)))

@Composable
private fun PerfScope.bottomWords(metric: Metric): String = when (metric) {
    Metric.Heat -> reading.heat?.let { celsius(it) }.orEmpty()
    Metric.Network -> reading.network?.let { speeds(it) }.orEmpty()
    else -> "${stringResource(metric.label)} ${percent(metric)}%"
}

/** Chữ thường gặp của [metric], để các số không đổi chỗ khi giá trị đổi. */
@Composable
private fun PerfScope.bottomUsual(metric: Metric) = when (metric) {
    Metric.Heat -> sampleHeat()
    Metric.Network -> sampleSpeeds()
    else -> "${stringResource(metric.label)} $SAMPLE_USUAL_PERCENT"
}

/** Chữ dài nhất của [metric]. */
@Composable
private fun PerfScope.bottomWidest(metric: Metric) =
    if (metric in shares) "${stringResource(metric.label)} $SAMPLE_PERCENT" else bottomUsual(metric)

/** Chỗ cho hình cảnh báo của [metric], nếu có. */
private fun PerfScope.bottomMark(metric: Metric) =
    if (signal(metric).mark != Tone.Normal) Tokens.Performance.markMedium + Tokens.Performance.barRadius else 0.dp

@Composable
private fun PerfScope.BottomNote(metric: Metric, words: String, style: TextStyle, modifier: Modifier = Modifier, aside: String? = null) {
    val tone = signal(metric).mark
    Row(
        modifier.opens(metric),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.barRadius),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tone != Tone.Normal) WarningMark(tone, Tokens.Performance.markMedium)
        BasicText(words, Modifier.weight(1f, fill = false), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (aside != null) BasicText(aside, style = text.line, maxLines = 1)
    }
}

@Composable
private fun PerfScope.Tall() {
    val dials = shares.take(DIALS)
    if (dials.isEmpty()) return Bars()
    val rest = shown - dials.toSet()
    val wide = (size.width - Tokens.Performance.widgetSide * 2 - Tokens.Performance.gap) / 2
    val width = size.width - (Tokens.Performance.widgetSide + Tokens.Performance.barSmall) * 2
    val widths = mapOf(
        Metric.Heat to widthOf(Metric.Heat, sampleHeat()),
        Metric.Gpu to widthOf(Metric.Gpu, SAMPLE_PERCENT),
        Metric.Network to networkWidth(),
        Metric.Battery to widthOf(Metric.Battery, SAMPLE_PERCENT),
    )
    // Chữ của máy lớn quá thì các số dính nhau, nên bỏ số không vừa. Nhiệt và GPU thì luôn giữ
    fun factsWithout(last: Metric?): List<Metric> {
        var facts = emptyList<Metric>()
        for (metric in widths.keys) {
            if (metric !in rest || metric == last || facts.size == MAX_TALL_FACTS) continue
            val next = facts + metric
            val whole = next.fold(0.dp) { sum, it -> sum + widths.getValue(it) } + Tokens.Performance.gapSmall * 2 * (next.size - 1) <= width
            if (whole || facts.isEmpty() || metric == Metric.Gpu) facts = next
        }
        return facts
    }
    // Cỡ chữ của máy lớn thì hai dòng số cao lên, đồng hồ nhường chỗ
    val caption = with(LocalDensity.current) { Tokens.Performance.labelLine.toDp() }
    val line = with(LocalDensity.current) { Tokens.Performance.valueLine.toDp() }
    val inner = size.height - Tokens.Performance.panePadding - Tokens.Performance.gapMedium - Tokens.Performance.gapSmall
    // Dưới vành phải đủ chỗ cho tên có cảnh báo, tính sẵn để đồng hồ không đổi cỡ khi máy bận
    fun dial(facts: List<Metric>, last: Boolean): Dp {
        val high = inner - (if (facts.isEmpty()) 0.dp else caption + line + Tokens.Performance.gapSmall * 2) -
            if (last) line + Tokens.Performance.gapSmall * 2 else 0.dp
        return min(high, (high - caption) / DIAL_ARC_BOTTOM)
    }
    // Dòng cuối là số nào để hiện được nhiều số nhất, ưu tiên dung lượng rồi tới pin. Mạng thì chỉ khi hàng trên không đủ chỗ.
    // Đồng hồ nhỏ tới mức khó đọc thì bỏ dòng cuối
    val last = listOf(Metric.Storage, Metric.Battery, null, Metric.Network)
        .filter { it == null || (it in rest && dial(factsWithout(it), last = true) >= Tokens.Performance.dialMin) }
        .maxBy { factsWithout(it).size + if (it != null) 1 else 0 }
    val facts = factsWithout(last)
    val room = min(wide, dial(facts, last != null))
    Column(
        Modifier.requiredSize(size).padding(
            start = Tokens.Performance.widgetSide,
            top = Tokens.Performance.panePadding,
            end = Tokens.Performance.widgetSide,
            bottom = Tokens.Performance.gapMedium,
        ),
        verticalArrangement = if (facts.isEmpty() && last == null) Arrangement.Center else Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Dials(
                dials,
                min(Tokens.Performance.dialTall, room),
                Tokens.Performance.dialTallNumber,
                Tokens.Performance.dialTall,
                long = true,
            )
        }
        if (facts.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Tokens.Performance.barSmall),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                for (metric in facts) ShortFact(metric)
            }
        }
        if (last == Metric.Storage) {
            StorageRow(width)
        } else if (last != null) {
            Box(Modifier.padding(horizontal = Tokens.Performance.barSmall)) {
                if (last == Metric.Battery) BatteryRow(width) else NetworkLine(width)
            }
        }
    }
}

private const val MAX_TALL_FACTS = 3

/** Tên và giá trị của [metric], không có thanh. */
@Composable
private fun PerfScope.ShortFact(metric: Metric) {
    when (metric) {
        Metric.Heat -> reading.heat?.let { HeatFact(it) }
        Metric.Network -> reading.network?.let { NetworkFact(it) }
        else -> Fact(metric, "${percent(metric)}%", mark = signal(metric).mark)
    }
}

/** Dung lượng trên một dòng rộng [width]. Chật thì bỏ thanh, rồi mới bỏ tên, còn số thì luôn hiện đủ. */
@Composable
private fun PerfScope.StorageRow(width: Dp) {
    val name = stringResource(R.string.perf_storage)
    val value = storage()
    val both = widthOf(name, text.name) + Tokens.Performance.gap + widthOf(value, text.value)
    val named = both <= width
    Row(
        Modifier.padding(horizontal = Tokens.Performance.barSmall).width(width).opens(Metric.Storage),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (named) BasicText(name, style = text.name, maxLines = 1)
        if (!named || both + Tokens.Performance.gap + Tokens.Performance.gapLarge <= width) {
            PerfBar(reading.storage.share, Tone.Normal, Tokens.Performance.barSmall, Modifier.weight(1f))
        } else {
            Spacer(Modifier.weight(1f))
        }
        BasicText(value, style = text.value, maxLines = 1)
    }
}

// Số dài nhất thường gặp
private const val SAMPLE_HEAT = "44,4"
private const val SAMPLE_PERCENT = "100%"
private const val SAMPLE_USUAL_PERCENT = "44%"
private const val SAMPLE_SPEED = "444"

/** Bề rộng của số [metric] khi giá trị là [value] và cạnh tên có hình cảnh báo. */
@Composable
private fun PerfScope.widthOf(metric: Metric, value: String): Dp {
    val name = widthOf(stringResource(metric.label), text.name) + Tokens.Performance.markGap + Tokens.Performance.markSmall
    return max(name, widthOf(value, text.value))
}

/** Bề rộng của mạng, tính theo số mẫu để nó không lúc ẩn lúc hiện khi tốc độ đổi. */
@Composable
private fun PerfScope.networkWidth(): Dp = max(
    widthOf(stringResource(R.string.perf_network_unit), text.name),
    widthOf(sampleSpeeds(), text.value),
)

@Composable
private fun sampleSpeeds() = stringResource(R.string.perf_speeds, SAMPLE_SPEED, SAMPLE_SPEED)

@Composable
private fun sampleHeat() = stringResource(R.string.perf_celsius, SAMPLE_HEAT)

/** Bề rộng của nhiệt độ, kèm chữ mức nhiệt dài nhất ở dưới nếu có [note]. */
@Composable
private fun PerfScope.heatWidth(note: Boolean): Dp {
    val number = widthOf(Metric.Heat, sampleHeat())
    return if (note) max(number, HeatLevel.entries.maxOf { widthOf(stringResource(it.label), text.note) }) else number
}

/** Chiều cao một dòng chữ. */
@Composable
private fun heightOf(style: TextStyle): Dp {
    val height = rememberTextMeasurer().measure(SAMPLE_PERCENT, style, maxLines = 1).size.height
    return with(LocalDensity.current) { height.toDp() }
}

/** Bề rộng của [words] khi viết trên một dòng. */
@Composable
private fun widthOf(words: String, style: TextStyle): Dp {
    val width = rememberTextMeasurer().measure(words, style, maxLines = 1).size.width
    return with(LocalDensity.current) { width.toDp() }
}

@Composable
private fun PerfScope.Wide() {
    val dials = shares.take(DIALS)
    if (dials.isEmpty()) return Bars()
    // Pin nằm dưới hai đồng hồ, các số còn lại ở cột bên phải
    val battery = Metric.Battery in shown && Metric.Battery !in dials
    val facts = shown - dials.toSet() - Metric.Battery
    val sides = Tokens.Performance.dialsSide + Tokens.Performance.gap + Tokens.Performance.gapLarge + Tokens.Performance.widgetSide
    // Thừa chỗ mới có chữ mức nhiệt, vì khi máy nóng đã có hình cảnh báo. Chữ của máy lớn quá thì bỏ mạng
    val note = factsGap(facts, note = true) >= Tokens.Performance.gap
    val network = Metric.Network in facts && (note || factsGap(facts, note = false) >= Tokens.Performance.gapSmall * 2)
    val kept = if (network) facts else facts - Metric.Network
    // Vẫn chật thì bỏ hai thanh ngang, để cột này không chạm mép
    val bars = factsGap(kept, note) >= Tokens.Performance.gapSmall * 2
    val gap = min(factsGap(kept, note, bars), if (note) Tokens.Performance.columnGap else Tokens.Performance.gap)
        .coerceAtLeast(Tokens.Performance.gapSmall)
    val graphics = widthOf(stringResource(R.string.perf_gpu), text.name)
    val beside = Tokens.Performance.markGap * 2 + Tokens.Performance.markSmall + widthOf(SAMPLE_PERCENT, text.value)
    // Đồng hồ nhường chỗ để dung lượng và mạng không bị cắt. Chừa thêm một chút vì cỡ đồng hồ còn làm tròn
    val longest = kept.maxOfOrNull {
        when (it) {
            Metric.Storage -> widthOf(storage(), text.value)
            Metric.Network -> networkWidth()
            Metric.Heat -> heatWidth(note)
            // Tên GPU thu nhỏ được, nhưng cạnh hình cảnh báo và 100% thì vẫn phải đọc được
            else -> graphics * GPU_NAME + beside
        }
    } ?: 0.dp
    val factsWidth = if (kept.isEmpty()) 0.dp else max(Tokens.Performance.factsMinWidth, longest + Tokens.Performance.gapSmall)
    // Dòng pin nằm dưới hai đồng hồ. Chừa luôn chỗ cho tên có cảnh báo, để đồng hồ không đổi cỡ khi máy bận
    val lines = with(LocalDensity.current) { Tokens.Performance.labelLine.toDp() + Tokens.Performance.valueLine.toDp() }
    val high = size.height - Tokens.Performance.gapMedium * 3 - lines
    val room = min((size.width - sides - factsWidth) / 2, high / DIAL_ARC_BOTTOM)
    val dial = min(Tokens.Performance.dialWide, room)
    // Đồng hồ nhỏ tới mức khó đọc thì thay bằng chữ
    val rows = if (dial < Tokens.Performance.dialMin) {
        textRows(dials, kept, battery, dial * 2 + Tokens.Performance.gap, size.width - sides + Tokens.Performance.gap)
    } else {
        null
    }
    val column = size.width - sides + Tokens.Performance.gap - (dial * 2 + Tokens.Performance.gap)
    val gpuScale = rows?.gpuScale ?: ((column - beside) / graphics)
    // Ít số thì liệt kê từng dòng, đỡ hơn là thu nhỏ tên
    if (rows != null && rows.scale < MIN_NAME_SCALE && shown.size <= barLines()) return Bars()
    Row(
        Modifier.requiredSize(size).padding(start = Tokens.Performance.dialsSide, end = Tokens.Performance.widgetSide),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.gapLarge, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gapMedium),
        ) {
            if (rows == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.gap)) {
                    Dials(dials, dial, Tokens.Performance.dialWideNumber, Tokens.Performance.dialWide, long = true)
                }
                if (battery) BatteryRow(dial * 2 + Tokens.Performance.gap - Tokens.Performance.barSmall * 2)
            } else {
                for (metric in dials) ShareRow(metric, percent(metric), signal(metric), rows.width, rows.scale)
                if (battery) ShareRow(Metric.Battery, percent(Metric.Battery), reading.batterySignal, rows.width, rows.batteryScale)
            }
        }
        if (kept.isEmpty()) return@Row
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
            if (Metric.Heat in kept) {
                reading.heat?.let { heat ->
                    HeatFact(heat) { if (note) BasicText(stringResource(heat.level.label), style = text.note, maxLines = 1) }
                }
            }
            if (network) reading.network?.let { NetworkFact(it) }
            if (Metric.Gpu in kept) GpuRow(percent(Metric.Gpu), bars, gpuScale)
            if (Metric.Storage in kept) {
                Fact(Metric.Storage, if (rows?.total == false) storageUsed() else storage(), Modifier.fillMaxWidth()) {
                    if (bars) {
                        PerfBar(
                            reading.storage.share,
                            Tone.Normal,
                            Tokens.Performance.barSmall,
                            Modifier.padding(top = Tokens.Performance.barTop).fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Các dòng chữ thay cho đồng hồ, rộng [width]. Hai số của đồng hồ chung cỡ chữ [scale], GPU ở cột bên kia theo [gpuScale].
 * [total] là dung lượng còn ghi cả tổng.
 */
private class TextRows(val width: Dp, val scale: Float, val batteryScale: Float, val gpuScale: Float, val total: Boolean)

/**
 * [facts] là các số ở cột bên kia, [below] là có pin ở dưới [dials]. [width] là chỗ khi dung lượng ghi cả tổng,
 * [all] là chỗ cho cả hai cột. Tên phải thu nhỏ nhiều thì dung lượng bỏ tổng để nhường.
 */
@Composable
private fun PerfScope.textRows(dials: List<Metric>, facts: List<Metric>, below: Boolean, width: Dp, all: Dp): TextRows {
    val names = dials.maxOf { widthOf(stringResource(it.label), text.name) }
    val battery = widthOf(stringResource(R.string.perf_battery), text.name)
    val graphics = widthOf(stringResource(R.string.perf_gpu), text.name)
    val percent = Tokens.Performance.markGap + widthOf(SAMPLE_PERCENT, text.value)
    // Chừa sẵn chỗ cho hình cảnh báo, để tên không đổi cỡ khi máy bận
    val mark = Tokens.Performance.markGap + Tokens.Performance.markSmall
    val batteryMark = if (reading.batterySignal.mark != Tone.Normal) mark else 0.dp
    fun rows(width: Dp, total: Boolean): TextRows {
        val scale = ((width - percent - mark) / names).coerceAtMost(1f)
        val batteryScale = ((width - percent - batteryMark) / battery).coerceAtMost(scale)
        return TextRows(width, scale, batteryScale, (all - width - percent - mark) / graphics, total)
    }

    val whole = rows(width, total = true)
    // Bố cục luôn tính như pin đang có cảnh báo, để không đổi khi có cảnh báo thật
    val longest = if (below) max(names, battery) else names
    if ((width - percent - mark) / longest >= MIN_NAME_SCALE) return whole
    val other = facts.maxOfOrNull {
        when (it) {
            Metric.Storage -> widthOf(storageUsed(), text.value)
            Metric.Network -> networkWidth()
            // GPU thu nhỏ tên được, nên không lấy quá nửa chỗ của hai số bên trái
            Metric.Gpu -> min(graphics + mark + percent, all / 2)
            else -> heatWidth(note = false)
        }
    } ?: 0.dp
    return rows(max(width, min(all - other - Tokens.Performance.gapSmall, percent + mark + longest)), total = false)
}

/** Tên và phần trăm trên một dòng rộng [width]. Tên thu nhỏ theo [scale]. */
@Composable
private fun PerfScope.ShareRow(metric: Metric, percent: Int, signal: Signal, width: Dp, scale: Float) {
    Row(Modifier.width(width).opens(metric), verticalAlignment = Alignment.CenterVertically) {
        Name(stringResource(metric.label), signal.mark, text.name.scaled(if (scale < 1f) scale - ROUNDING else 1f), Modifier.weight(1f))
        BasicText("$percent%", style = text.value, maxLines = 1)
    }
}

private const val MIN_SCALE = .4f

/** Bớt thêm chừng này khi thu chữ theo tỉ lệ tính sẵn, vì chữ không hẹp đều theo cỡ. */
private const val ROUNDING = .02f

private fun TextStyle.scaled(scale: Float) = copy(fontSize = fontSize * scale.coerceIn(MIN_SCALE, 1f))

/** Pin trên một dòng rộng [width]. Chật thì bỏ số watt, rồi tới thanh. */
@Composable
private fun PerfScope.BatteryRow(width: Dp) {
    val battery = reading.battery ?: return
    val signal = reading.batterySignal
    val gap = Tokens.Performance.gap
    val name = stringResource(R.string.perf_battery)
    val mark = if (signal.mark != Tone.Normal) Tokens.Performance.markGap + Tokens.Performance.markSmall else 0.dp
    val least = widthOf(name, text.name) + mark + gap + widthOf(SAMPLE_PERCENT, text.value)
    // Chỗ còn lại sau khi có thanh ngắn nhất
    val spare = width - least - gap - Tokens.Performance.gapLarge
    if (spare < 0.dp) {
        val room = width - mark - Tokens.Performance.markGap - widthOf("${battery.percent}%", text.value)
        ShareRow(Metric.Battery, battery.percent, signal, width, room / widthOf(name, text.name))
        return
    }
    val power = (battery.watts ?: battery.chargeWatts)?.let { stringResource(R.string.perf_watts, numbers.format(it, 1)) }
    // Theo số mẫu để thanh không dài ngắn liên tục khi số watt đổi. Từ 100 W thì số dài hơn mẫu
    val bolt = if (battery.chargeWatts != null) Tokens.Performance.markSmall else 0.dp
    val sample = widthOf(stringResource(R.string.perf_watts, SAMPLE_HEAT), text.aside)
    val powerWidth = Tokens.Performance.chargeGap + bolt + if (power != null) max(sample, widthOf(power, text.aside)) else sample
    Row(Modifier.width(width).opens(Metric.Battery), verticalAlignment = Alignment.CenterVertically) {
        Name(name, signal.mark, text.name)
        PerfBar(
            battery.percent / 100f,
            signal.color,
            Tokens.Performance.barSmall,
            Modifier.padding(horizontal = gap).weight(1f),
        )
        BasicText("${battery.percent}%", style = text.value, maxLines = 1)
        if (power != null && powerWidth <= spare) {
            Row(Modifier.width(powerWidth), Arrangement.End, Alignment.CenterVertically) {
                if (battery.chargeWatts != null) ChargeMark(Tokens.Performance.markSmall)
                BasicText(power, style = text.aside, maxLines = 1)
            }
        }
    }
}

/** Tên GPU ở cỡ 4 cột được thu tới mức này. */
private const val GPU_NAME = .6f

/** Khoảng trống giữa các số [facts] ở cột bên phải, cả trên và dưới cột, khi có [note] là chữ mức nhiệt và [bars] là thanh ngang. */
@Composable
private fun PerfScope.factsGap(facts: List<Metric>, note: Boolean, bars: Boolean = true): Dp = with(LocalDensity.current) {
    val small = Tokens.Performance.gapSmall
    val value = Tokens.Performance.valueLine.toDp()
    val fact = Tokens.Performance.labelLine.toDp() + small + value
    val heights = facts.map {
        when (it) {
            Metric.Heat -> if (note) fact + small + Tokens.Performance.shortLine.toDp() else fact
            Metric.Gpu -> if (bars) value + small + Tokens.Performance.barSmall else value
            Metric.Storage -> if (bars) fact + small + Tokens.Performance.barTop + Tokens.Performance.barSmall else fact
            else -> fact
        }
    }
    (size.height - heights.fold(0.dp, Dp::plus)) / (heights.size + 1)
}

/** Tên và số chung một dòng, [bar] là có thanh ở dưới. Tên thu nhỏ theo [scale]. */
@Composable
private fun PerfScope.GpuRow(percent: Int, bar: Boolean, scale: Float) {
    val signal = signal(Metric.Gpu)
    Column(Modifier.fillMaxWidth().opens(Metric.Gpu), verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gapSmall)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Name(stringResource(R.string.perf_gpu), signal.mark, text.name.scaled(if (scale < 1f) scale - ROUNDING else 1f), Modifier.weight(1f))
            BasicText("$percent%", style = text.value, maxLines = 1)
        }
        if (bar) PerfBar(percent / 100f, signal.color, Tokens.Performance.barSmall, Modifier.fillMaxWidth())
    }
}

// Từ 3 cột, 7 nửa hàng

@Composable
private fun PerfScope.Chart() {
    val charted = shown.firstOrNull { it in mainShares } ?: return Bars()
    val width = size.width - Tokens.Performance.widgetSide * 2 - Tokens.Performance.gapLarge
    val storageWidth = widthOf(storage(), text.value) + Tokens.Performance.gapSmall
    // Hai cột bằng nhau, trừ khi dung lượng cần rộng hơn
    val first = if (Metric.Storage in shown) max(width / 2, storageWidth) else width / 2
    val widths = mapOf(
        // Nhiệt độ ngắn nên nhường chỗ được cho mạng
        Metric.Heat to widthOf(Metric.Heat, sampleHeat()),
        Metric.Network to networkWidth(),
        Metric.Storage to storageWidth,
        Metric.Battery to widthOf(Metric.Battery, SAMPLE_PERCENT),
    )
    fun fit(left: Metric, right: Metric) = widths.getValue(left) + widths.getValue(right) <= width
    // Không có CPU thì biểu đồ vẽ RAM, rồi tới GPU
    val sub = when {
        charted == Metric.Ram -> ramIn(subWidth())
        charted == Metric.Gpu -> if (performance.gpuBusy) stringResource(R.string.perf_busy) else null
        performance.cpuState == CpuState.Busy -> stringResource(R.string.perf_busy)
        performance.cpuState == CpuState.Over -> stringResource(R.string.perf_over)
        else -> stringResource(R.string.perf_clock_60s)
    }
    val ram = Metric.Ram in shown && charted != Metric.Ram
    val gpu = Metric.Gpu in shown && charted != Metric.Gpu
    val rows = chartRows(memory = if (ram && gpu) 2 else if (ram || gpu) 1 else 0, widths.keys.filter { it in shown }, ::fit)
    Column(
        Modifier.requiredSize(size).padding(
            start = Tokens.Performance.widgetSide,
            top = Tokens.Performance.widgetSide,
            end = Tokens.Performance.widgetSide,
            bottom = Tokens.Performance.panePadding,
        ),
        verticalArrangement = Arrangement.spacedBy(Tokens.Performance.rowGap),
    ) {
        val wide = columns >= Tokens.Grid.COLUMNS
        History(charted, percent(charted), signal(charted), sub, Modifier.weight(1f)) {
            when (charted) {
                Metric.Cpu -> it.cpu
                Metric.Gpu -> it.gpu
                else -> it.ram
            }
        }
        val beforeGpu = width - widthOf(Metric.Gpu, SAMPLE_PERCENT)
        when {
            ram -> Memory(wide, min(first, beforeGpu), beforeGpu, gpu)
            gpu -> WholeRow(Metric.Gpu, "${percent(Metric.Gpu)}%", percent(Metric.Gpu) / 100f)
        }
        for ((left, right) in rows) {
            val room = min(max(first, widths.getValue(left)), width - (right?.let(widths::getValue) ?: 0.dp))
            Pair(
                room,
                { place -> ChartFact(left, place, room, wide) },
                { place -> if (right != null) ChartFact(right, place, width - room, wide) },
            )
        }
    }
}

/**
 * Các hàng dưới biểu đồ. Cao quá thì bỏ mạng trước, rồi tới số cuối, để số lớn ở trên không bị ép mất.
 * [memory] là số ô ở hàng RAM và GPU.
 */
@Composable
private fun PerfScope.chartRows(memory: Int, metrics: List<Metric>, fit: (Metric, Metric) -> Boolean): List<Pair<Metric, Metric?>> {
    val name = heightOf(text.name)
    val value = heightOf(text.value)
    val fact = name + Tokens.Performance.gapSmall + value
    val above = when (memory) {
        0 -> 0.dp
        1 -> max(value, heightOf(text.row)) + Tokens.Performance.gap + Tokens.Performance.bar + Tokens.Performance.rowGap
        else -> fact + Tokens.Performance.gapSmall + Tokens.Performance.barTop + Tokens.Performance.bar + Tokens.Performance.rowGap
    }
    val room = size.height - Tokens.Performance.widgetSide - Tokens.Performance.panePadding - max(heightOf(text.big), name + value) - above
    val most = (room / (fact + Tokens.Performance.rowGap)).toInt().coerceAtLeast(MIN_CHART_ROWS)
    var kept = metrics
    while (pairs(kept, fit).size > most) kept = kept - if (Metric.Network in kept) Metric.Network else kept.last()
    return pairs(kept, fit)
}

/** Hai hàng thì ở cỡ chữ nào cũng còn đủ chỗ cho số lớn. */
private const val MIN_CHART_ROWS = 2

/**
 * Xếp các số thành từng hàng hai ô. Nhiệt và bộ nhớ đứng đầu hàng, mạng đi với nhiệt, pin đi với bộ nhớ.
 * Hai số không [fit] chung một hàng thì bỏ mạng, còn pin lên hàng của nhiệt.
 */
private fun pairs(metrics: List<Metric>, fit: (Metric, Metric) -> Boolean): List<Pair<Metric, Metric?>> {
    if (Metric.Heat !in metrics || Metric.Storage !in metrics) {
        // Thiếu một số đầu hàng thì dồn các số còn lại lên, số nào không vừa thì xuống hàng riêng
        val left = metrics.firstOrNull() ?: return emptyList()
        val right = metrics.drop(1).firstOrNull { fit(left, it) }
        return listOf(left to right) + pairs(metrics.filter { it != left && it != right }, fit)
    }
    val network = Metric.Network.takeIf { it in metrics && fit(Metric.Heat, it) }
    val battery = Metric.Battery.takeIf { it in metrics }
    val below = battery?.takeIf { fit(Metric.Storage, it) }
    val above = network ?: battery.takeIf { below == null }
    if (above == null && below == null && fit(Metric.Heat, Metric.Storage)) return listOf(Metric.Heat to Metric.Storage)
    return listOf(Metric.Heat to above, Metric.Storage to below)
}

/** Một trong bốn số dưới biểu đồ, [room] là chỗ dành cho nó. */
@Composable
private fun PerfScope.ChartFact(metric: Metric, modifier: Modifier, room: Dp, wide: Boolean) {
    when (metric) {
        Metric.Heat -> reading.heat?.let { HeatFact(it, modifier, if (wide) levelIn(room, it) else null, room) }
        Metric.Network -> reading.network?.let { NetworkFact(it, modifier) }
        Metric.Storage -> Fact(metric, storage(), modifier)
        else -> BatteryFact(modifier, room)
    }
}

/** Chữ mức nhiệt, hoặc null khi [room] không đủ chỗ cho nó cạnh nhiệt độ. */
@Composable
private fun PerfScope.levelIn(room: Dp, heat: Heat): String? {
    val number = widthOf(stringResource(R.string.perf_celsius, SAMPLE_HEAT), text.value)
    return stringResource(heat.level.label).takeIf { number + widthOf(" $it", text.aside) <= room }
}

/** Pin, kèm số watt nếu [room] đủ chỗ cho cả hai. Có tia sét là đang nạp vào. */
@Composable
private fun PerfScope.BatteryFact(modifier: Modifier, room: Dp) {
    val battery = reading.battery ?: return
    val percent = "${battery.percent}%"
    val charging = battery.chargeWatts != null
    val bolt = if (charging) Tokens.Performance.chargeGap + Tokens.Performance.markSmall else 0.dp
    val watts = (battery.watts ?: battery.chargeWatts)?.let { stringResource(R.string.perf_watts, numbers.format(it, 1)) }
        ?.takeIf { widthOf(percent, text.value) + bolt + widthOf(" $it", text.aside) <= room }
    Fact(Metric.Battery, percent, modifier, mark = reading.batterySignal.mark, aside = watts, charging = charging)
}

/** Tên, giá trị rồi thanh ngang dài hết widget. */
@Composable
private fun PerfScope.WholeRow(metric: Metric, value: String, share: Float) {
    val signal = signal(metric)
    val name = stringResource(metric.label)
    // Chừa sẵn chỗ cho hình cảnh báo, và tính theo số rộng nhất, để chữ không đổi cỡ
    val named = widthOf(name, text.value) + Tokens.Performance.markGap * 2 + Tokens.Performance.markSmall
    val sample = if (metric == Metric.Ram) sampleRam() else SAMPLE_PERCENT
    Column(Modifier.opens(metric), verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gap)) {
        Row {
            Name(name, signal.mark, text.value, Modifier.weight(1f))
            BasicText(value, style = shrunk(text.row, sample, size.width - Tokens.Performance.widgetSide * 2 - named), maxLines = 1)
        }
        PerfBar(share, signal.color, Tokens.Performance.bar, Modifier.fillMaxWidth())
    }
}

/** RAM đang dùng trên tổng, theo số rộng nhất có thể, để tổng không lúc hiện lúc ẩn khi số đang dùng đổi. */
@Composable
private fun PerfScope.sampleRam(): String {
    val total = numbers.gb(reading.ram.total, 1)
    // Số 4 là chữ số rộng nhất. Số đang dùng không vượt tổng, nên khi tổng có hàng chục thì giữ nguyên hàng chục
    val tens = total.getOrNull(1)?.isDigit() == true
    val widest = total.mapIndexed { index, char -> if (char.isDigit() && !(tens && index == 0)) '4' else char }.joinToString("")
    return stringResource(R.string.perf_gb_of, widest, total)
}

/** RAM đang dùng ở dưới tên, kèm tổng nếu [room] đủ chỗ. */
@Composable
private fun PerfScope.ramIn(room: Dp): String {
    val used = numbers.gb(reading.ram.used, 1)
    val mark = Tokens.Performance.markGap + Tokens.Performance.markSmall
    val whole = mark + widthOf(sampleRam(), text.name.copy(fontWeight = FontWeight.SemiBold)) <= room
    return if (whole) stringResource(R.string.perf_gb_of, used, numbers.gb(reading.ram.total, 1)) else stringResource(R.string.perf_gb, used)
}

/** RAM, kèm GPU nếu có [gpu]. Cột RAM rộng [first], cần thì lấn sang GPU nhưng không quá [most]. */
@Composable
private fun PerfScope.Memory(wide: Boolean, first: Dp, most: Dp, gpu: Boolean) {
    val used = numbers.gb(reading.ram.used, 1)
    val total = numbers.gb(reading.ram.total, 1)
    val both = stringResource(R.string.perf_gb_of, used, total)
    if (!gpu) return WholeRow(Metric.Ram, both, reading.ram.share)
    val ram = signal(Metric.Ram)
    val graphics = signal(Metric.Gpu)
    val percent = percent(Metric.Gpu)
    val bar = Modifier.padding(top = Tokens.Performance.barTop).fillMaxWidth()
    val need = widthOf(sampleRam(), text.value)
    val fits = need <= most
    Pair(
        if (wide && fits) max(first, need) else first,
        { place ->
            Fact(Metric.Ram, if (wide && fits) both else stringResource(R.string.perf_gb, used), place, mark = ram.mark) {
                PerfBar(reading.ram.share, ram.color, Tokens.Performance.bar, bar)
            }
        },
        { place ->
            Fact(Metric.Gpu, "$percent%", place, mark = graphics.mark) {
                PerfBar(percent / 100f, graphics.color, Tokens.Performance.bar, bar)
            }
        },
    )
}

/** Hai số cạnh nhau, số đầu rộng [width], số sau lấy phần còn lại. */
@Composable
private fun Pair(width: Dp, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.gapLarge)) {
        Box(Modifier.width(width)) { first(Modifier.fillMaxWidth()) }
        Box(Modifier.weight(1f)) { second(Modifier.fillMaxWidth()) }
    }
}

/** Chỗ cho chữ ở dưới tên, bên trái số lớn. */
@Composable
private fun PerfScope.subWidth(): Dp {
    val sign = widthOf("%", text.big.merge(text.bigSign))
    return size.width - Tokens.Performance.widgetSide * 2 - widthOf("100", text.big) - sign
}

/** Số lớn và biểu đồ. Thấp quá thì bỏ biểu đồ, cùng với [sub] nếu đó không phải là lời cảnh báo. */
@Composable
private fun PerfScope.History(metric: Metric, percent: Int, signal: Signal, sub: String?, modifier: Modifier, value: (PerfPoint) -> Float?) {
    val alert = signal.mark != Tone.Normal
    val style = if (alert) text.name.copy(fontWeight = FontWeight.SemiBold) else text.name
    val room = subWidth() - if (alert) Tokens.Performance.markGap + Tokens.Performance.markSmall else 0.dp
    // Lời cảnh báo thì phải đọc được, còn chú thích dài quá thì thôi
    val words = sub?.takeIf { alert || widthOf(it, style) * MIN_NAME_SCALE <= room }
    val names = heightOf(text.value) + if (words != null) heightOf(text.name) else 0.dp
    val header = max(names, heightOf(text.big)) + Tokens.Performance.gap
    BoxWithConstraints(modifier.opens(metric)) {
        val chart = maxHeight - header >= Tokens.Performance.chartMin
        Column(verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gap)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    BasicText(stringResource(metric.label), style = text.value)
                    if (words != null && (chart || alert)) {
                        Name(words, signal.mark, shrunk(style, words, room), markFirst = true)
                    }
                }
                BasicText(withUnit("$percent", "%", text.bigSign), style = text.big, maxLines = 1)
            }
            if (chart) {
                PerfChart(
                    plotsOf(performance.history, listOf(ChartLine(value, signal.color)), 0f..100f),
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Tokens.Performance.track, RoundedCornerShape(Tokens.Performance.chartRadius))
                        .padding(horizontal = Tokens.Performance.chartPaddingX, vertical = Tokens.Performance.chartPaddingY),
                )
            }
        }
    }
}
