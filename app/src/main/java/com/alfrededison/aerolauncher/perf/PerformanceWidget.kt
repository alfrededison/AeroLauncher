package com.alfrededison.aerolauncher.perf

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
        gpu = reading.gpu.takeIf { model.settings.perfGpu },
        numbers = rememberNumbers(),
        text = remember(density) { PerfText(density) },
        size = size,
        columns = cell.width,
        hidden = hidden,
        onOpen = model::openPerformance,
    )
    Box(modifier) {
        when (PerfLayout.of(cell.width, cell.height)) {
            PerfLayout.Bars -> scope.Bars()
            PerfLayout.Line -> scope.Line()
            PerfLayout.Small -> scope.Small()
            PerfLayout.Tall -> scope.Tall()
            PerfLayout.Wide -> scope.Wide()
            PerfLayout.Chart -> scope.Chart()
        }
    }
}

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
    /** Null khi máy không cho đọc hoặc người dùng đã tắt. */
    val gpu: Int?,
    val numbers: Numbers,
    val text: PerfText,
    val size: DpSize,
    val columns: Int,
    val hidden: Boolean,
    val onOpen: (Metric) -> Unit,
) {
    val cpuSignal = performance.cpuSignal
    val gpuSignal = performance.gpuSignal
    val ramSignal = reading.ramSignal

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
            Metric.Gpu -> listOfNotNull(name, "$gpu%", if (performance.gpuBusy) stringResource(R.string.perf_gpu_busy) else null)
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
    fun Modifier.opens(metric: Metric): Modifier {
        val spoken = spoken(metric)
        val open by rememberUpdatedState(onOpen)
        return clearAndSetSemantics {
            if (hidden) hideFromAccessibility()
            role = Role.Button
            contentDescription = spoken
            onClick {
                open(metric)
                true
            }
        }.pointerInput(metric) {
            // Không dùng clickable: vuốt lên trong lòng một ô cao vẫn bị nó tính là chạm
            val slop = Tokens.Gesture.longPressSlop.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                if (awaitPress(down.id, down.position, slop, PointerEventPass.Main) == PressEnd.Up) open(metric)
            }
        }
    }
}

// 2 cột, 2 nửa hàng

@Composable
private fun PerfScope.Bars() {
    val names = listOfNotNull(Metric.Cpu.takeIf { reading.cpu != null }, Metric.Ram, Metric.Gpu.takeIf { gpu != null })
    val label = names.maxOf { widthOf(stringResource(it.label), text.barName) } + Tokens.Performance.markGap + Tokens.Performance.markSmall
    val labels = max(Tokens.Performance.barsLabel, label)
    val values = max(Tokens.Performance.barsValue, widthOf(SAMPLE_PERCENT, text.lineStrong))
    // Chữ của máy lớn quá thì bỏ thanh, nhường chỗ cho tên và số
    val bar = size.width - (Tokens.Performance.barsSide + Tokens.Performance.barsGap) * 2 - labels - values >= Tokens.Performance.gapLarge
    // Chữ cao quá thì bỏ GPU, để hai dòng còn lại không bị cắt
    val lines = (size.height - Tokens.Performance.gap * 2) / heightOf(text.lineStrong)
    Column(
        Modifier
            .requiredSize(size)
            .padding(horizontal = Tokens.Performance.barsSide, vertical = Tokens.Performance.gap),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        reading.cpu?.let { BarLine(Metric.Cpu, it.percent, cpuSignal, labels.takeIf { bar }, values) }
        BarLine(Metric.Ram, reading.ram.percent, ramSignal, labels.takeIf { bar }, values)
        if (lines >= names.size) gpu?.let { BarLine(Metric.Gpu, it, gpuSignal, labels.takeIf { bar }, values) }
    }
}

/** [label] và [value] là bề rộng của tên và của số. [label] là null thì không vẽ thanh, tên lấy hết phần còn lại. */
@Composable
private fun PerfScope.BarLine(metric: Metric, percent: Int, signal: Signal, label: Dp?, value: Dp) {
    Row(
        Modifier.fillMaxWidth().opens(metric),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.barsGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Name(stringResource(metric.label), signal.mark, text.barName, if (label != null) Modifier.width(label) else Modifier.weight(1f))
        if (label != null) PerfBar(percent / 100f, signal.color, Tokens.Performance.bar, Modifier.weight(1f))
        BasicText(
            "$percent%",
            Modifier.width(value),
            style = text.lineStrong.copy(textAlign = TextAlign.End),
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
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    Column(modifier.opens(metric), verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gapSmall)) {
        Name(name, mark, text.name)
        Row {
            // Lỡ thiếu chỗ thì phải thấy là bị cắt, để 100% không thành 10
            BasicText(value, Modifier.alignByBaseline(), style = text.value, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

@Composable
private fun PerfScope.HeatFact(heat: Heat, modifier: Modifier = Modifier, aside: String? = null, extra: @Composable ColumnScope.() -> Unit = {}) =
    Fact(Metric.Heat, celsius(heat), modifier, mark = heat.level.tone, aside = aside, extra = extra)

@Composable
private fun PerfScope.NetworkFact(network: Network, modifier: Modifier = Modifier, extra: @Composable ColumnScope.() -> Unit = {}) =
    Fact(Metric.Network, speeds(network), modifier, name = stringResource(R.string.perf_network_unit), extra = extra)

// 3 hoặc 4 cột, 2 nửa hàng

@Composable
private fun PerfScope.Line() {
    val shares = listOfNotNull(Metric.Cpu.takeIf { reading.cpu != null }, Metric.Ram, Metric.Gpu.takeIf { gpu != null })
    val gap = Tokens.Performance.rowGap
    // Phần còn lại cho nhiệt và mạng, sau khi ba số phần trăm đã đủ chỗ. Chật thì bỏ mạng, rồi mới bỏ nhiệt
    val room = size.width - Tokens.Performance.widgetSide * 2 -
        shares.maxOf { widthOf(it, SAMPLE_PERCENT) } * shares.size - gap * (shares.size - 1)
    val heatWidth = if (reading.heat != null) widthOf(Metric.Heat, stringResource(R.string.perf_celsius, SAMPLE_HEAT)) + gap else 0.dp
    // 3 cột không đủ chỗ cho cả năm số
    val network = (columns >= Tokens.Grid.COLUMNS || gpu == null) && heatWidth + networkWidth() + gap <= room
    Row(
        Modifier.requiredSize(size).padding(horizontal = Tokens.Performance.widgetSide),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        reading.cpu?.let { Share(Metric.Cpu, it.percent, cpuSignal, Modifier.weight(1f)) }
        Share(Metric.Ram, reading.ram.percent, ramSignal, Modifier.weight(1f))
        gpu?.let { Share(Metric.Gpu, it, gpuSignal, Modifier.weight(1f)) }
        // Hai số này không có thanh ngang, chừa chỗ của thanh để tên thẳng hàng với các số bên trái
        val level: @Composable ColumnScope.() -> Unit = { Spacer(Modifier.height(Tokens.Performance.barSmall)) }
        if (heatWidth <= room) reading.heat?.let { HeatFact(it, extra = level) }
        if (network) reading.network?.let { NetworkFact(it, extra = level) }
    }
}

@Composable
private fun PerfScope.Share(metric: Metric, percent: Int, signal: Signal, modifier: Modifier) =
    Fact(metric, "$percent%", modifier, mark = signal.mark) {
        PerfBar(percent / 100f, signal.color, Tokens.Performance.barSmall, Modifier.fillMaxWidth())
    }

// Bố cục có đồng hồ

@Composable
private fun PerfScope.Dials(size: Dp, number: Dp, designed: Dp, long: Boolean) {
    // Màn hình hẹp thì đồng hồ nhỏ lại, chữ bên trong nhỏ theo
    val numberSize = number * (size / designed)
    reading.cpu?.let {
        GaugeButton(Metric.Cpu, it.percent, cpuSignal, size, numberSize, if (long) cpuName() else stringResource(R.string.perf_cpu), long)
    }
    GaugeButton(Metric.Ram, reading.ram.percent, ramSignal, size, numberSize, stringResource(R.string.perf_ram), long)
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
    val scale = (if (shown == name) whole else room / widthOf(short, base)).coerceAtMost(1f)
    Box(Modifier.opens(metric)) {
        Dial(percent, signal.color, size, style, sign, below = alert) { place ->
            Name(
                shown,
                mark,
                if (scale < 1f) base.copy(fontSize = base.fontSize * scale, lineHeight = base.lineHeight * scale) else base,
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
    val room = (size.width - Tokens.Performance.gap * 3) / 2
    Column(
        Modifier.requiredSize(size).padding(horizontal = Tokens.Performance.gap, vertical = Tokens.Performance.dialsTop),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.gap)) {
            Dials(
                min(Tokens.Performance.dialSmall, room),
                Tokens.Performance.dialSmallNumber,
                Tokens.Performance.dialSmall,
                long = false,
            )
        }
        BottomLine()
    }
}

/** Dòng dưới của cỡ 2 cột chỉ đủ một chuyện: CPU bận, rồi tới GPU bận, rồi tới nhiệt độ. */
@Composable
private fun PerfScope.BottomLine() {
    val warning = performance.cpuState.warning
    val heat = reading.heat
    when {
        warning != null -> BottomNote(Metric.Cpu, cpuSignal.mark, stringResource(warning))
        gpu != null && performance.gpuBusy -> BottomNote(Metric.Gpu, gpuSignal.mark, stringResource(R.string.perf_gpu_busy))
        heat != null -> BottomNote(
            Metric.Heat,
            heat.level.tone,
            celsius(heat),
            if (gpu != null) "${stringResource(R.string.perf_gpu)} $gpu%" else stringResource(heat.level.label),
        )
    }
}

@Composable
private fun PerfScope.BottomNote(metric: Metric, tone: Tone, strong: String, rest: String? = null) {
    Row(
        Modifier.opens(metric),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.barRadius),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tone != Tone.Normal) WarningMark(tone, Tokens.Performance.markMedium)
        BasicText(strong, Modifier.weight(1f, fill = false), style = text.lineStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Không đủ chỗ thì bỏ hẳn, để GPU 35% không thành GPU 3
        if (rest != null && fits(tone, strong, rest)) BasicText(rest, style = text.line, maxLines = 1)
    }
}

@Composable
private fun PerfScope.fits(tone: Tone, strong: String, rest: String): Boolean {
    val gap = Tokens.Performance.barRadius
    val mark = if (tone != Tone.Normal) Tokens.Performance.markMedium + gap else 0.dp
    return mark + widthOf(strong, text.lineStrong) + gap + widthOf(rest, text.line) <= size.width - Tokens.Performance.gap * 2
}

@Composable
private fun PerfScope.Tall() {
    val wide = (size.width - Tokens.Performance.widgetSide * 2 - Tokens.Performance.gap) / 2
    // Cỡ chữ của máy lớn thì hai dòng số cao lên, đồng hồ nhường chỗ
    val caption = with(LocalDensity.current) { Tokens.Performance.labelLine.toDp() }
    val line = with(LocalDensity.current) { Tokens.Performance.valueLine.toDp() }
    val below = size.height - Tokens.Performance.panePadding - Tokens.Performance.gapMedium - caption - line - Tokens.Performance.gapSmall * 3
    // Dưới vành phải đủ chỗ cho tên có cảnh báo, tính sẵn để đồng hồ không đổi cỡ khi máy bận
    fun dial(high: Dp) = min(high, (high - caption) / DIAL_ARC_BOTTOM)
    val withStorage = dial(below - line - Tokens.Performance.gapSmall * 2)
    // Đồng hồ nhỏ tới mức khó đọc thì bỏ dung lượng
    val showStorage = withStorage >= Tokens.Performance.dialMin
    val room = min(wide, if (showStorage) withStorage else dial(below))
    val width = size.width - (Tokens.Performance.widgetSide + Tokens.Performance.barSmall) * 2
    // Chữ của máy lớn quá thì ba số dính nhau, bỏ mạng
    val columns = listOfNotNull(
        reading.heat?.let { widthOf(Metric.Heat, stringResource(R.string.perf_celsius, SAMPLE_HEAT)) },
        gpu?.let { widthOf(Metric.Gpu, SAMPLE_PERCENT) },
        networkWidth(),
    )
    val network = columns.fold(0.dp, Dp::plus) + Tokens.Performance.gapSmall * 2 * (columns.size - 1) <= width
    Column(
        Modifier.requiredSize(size).padding(
            start = Tokens.Performance.widgetSide,
            top = Tokens.Performance.panePadding,
            end = Tokens.Performance.widgetSide,
            bottom = Tokens.Performance.gapMedium,
        ),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Dials(
                min(Tokens.Performance.dialTall, room),
                Tokens.Performance.dialTallNumber,
                Tokens.Performance.dialTall,
                long = true,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Tokens.Performance.barSmall),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            reading.heat?.let { HeatFact(it) }
            gpu?.let { Fact(Metric.Gpu, "$it%", mark = gpuSignal.mark) }
            if (network) reading.network?.let { NetworkFact(it) }
        }
        if (showStorage) StorageRow(width)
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
    widthOf(stringResource(R.string.perf_speeds, SAMPLE_SPEED, SAMPLE_SPEED), text.value),
)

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
    val sides = Tokens.Performance.dialsSide + Tokens.Performance.gap + Tokens.Performance.gapLarge + Tokens.Performance.widgetSide
    // Thừa chỗ mới có chữ mức nhiệt, vì khi máy nóng đã có hình cảnh báo. Chữ của máy lớn quá thì bỏ mạng
    val note = factsGap(note = true, network = true) >= Tokens.Performance.gap
    val network = note || factsGap(note = false, network = true) >= Tokens.Performance.gapSmall * 2
    // Vẫn chật thì bỏ hai thanh ngang, để cột này không chạm mép
    val bars = factsGap(note, network) >= Tokens.Performance.gapSmall * 2
    val gap = min(factsGap(note, network, bars), if (note) Tokens.Performance.columnGap else Tokens.Performance.gap)
        .coerceAtLeast(Tokens.Performance.gapSmall)
    // Đồng hồ nhường chỗ để dung lượng và mạng không bị cắt. Chừa thêm một chút vì cỡ đồng hồ còn làm tròn
    val longest = max(widthOf(storage(), text.value), if (network) networkWidth() else 0.dp)
    val facts = max(Tokens.Performance.factsMinWidth, longest + Tokens.Performance.gapSmall)
    // Dòng pin nằm dưới hai đồng hồ. Chừa luôn chỗ cho tên có cảnh báo, để đồng hồ không đổi cỡ khi máy bận
    val lines = with(LocalDensity.current) { Tokens.Performance.labelLine.toDp() + Tokens.Performance.valueLine.toDp() }
    val high = size.height - Tokens.Performance.gapMedium * 3 - lines
    val room = min((size.width - sides - facts) / 2, high / DIAL_ARC_BOTTOM)
    val dial = min(Tokens.Performance.dialWide, room)
    // Đồng hồ nhỏ tới mức khó đọc thì thay bằng chữ
    val rows = if (dial < Tokens.Performance.dialMin) textRows(dial * 2 + Tokens.Performance.gap, size.width - sides + Tokens.Performance.gap, network) else null
    Row(
        Modifier.requiredSize(size).padding(start = Tokens.Performance.dialsSide, end = Tokens.Performance.widgetSide),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.gapLarge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gapMedium),
        ) {
            if (rows == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Performance.gap)) {
                    Dials(dial, Tokens.Performance.dialWideNumber, Tokens.Performance.dialWide, long = true)
                }
                BatteryRow(dial * 2 + Tokens.Performance.gap - Tokens.Performance.barSmall * 2)
            } else {
                reading.cpu?.let { ShareRow(Metric.Cpu, it.percent, cpuSignal, rows.width, rows.scale) }
                ShareRow(Metric.Ram, reading.ram.percent, ramSignal, rows.width, rows.scale)
                reading.battery?.let { ShareRow(Metric.Battery, it.percent, reading.batterySignal, rows.width, rows.batteryScale) }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
            reading.heat?.let { heat ->
                HeatFact(heat) { if (note) BasicText(stringResource(heat.level.label), style = text.note, maxLines = 1) }
            }
            if (network) reading.network?.let { NetworkFact(it) }
            gpu?.let { GpuRow(it, bars, rows?.gpuScale ?: 1f) }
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

/**
 * Ba dòng chữ thay cho đồng hồ, rộng [width]. CPU và RAM chung cỡ chữ [scale], GPU ở cột bên kia theo [gpuScale].
 * [total] là dung lượng còn ghi cả tổng.
 */
private class TextRows(val width: Dp, val scale: Float, val batteryScale: Float, val gpuScale: Float, val total: Boolean)

/** [width] là chỗ khi dung lượng ghi cả tổng, [all] là chỗ cho cả hai cột. Tên phải thu nhỏ nhiều thì dung lượng bỏ tổng để nhường. */
@Composable
private fun PerfScope.textRows(width: Dp, all: Dp, network: Boolean): TextRows {
    val names = max(widthOf(stringResource(R.string.perf_cpu), text.name), widthOf(stringResource(R.string.perf_ram), text.name))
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
    val longest = if (reading.battery != null) max(names, battery) else names
    if ((width - percent - mark) / longest >= MIN_NAME_SCALE) return whole
    val facts = listOfNotNull(
        widthOf(storageUsed(), text.value),
        networkWidth().takeIf { network },
        reading.heat?.let { widthOf(Metric.Heat, stringResource(R.string.perf_celsius, SAMPLE_HEAT)) },
        // GPU thu nhỏ tên được, nên không lấy quá nửa chỗ của CPU và RAM
        gpu?.let { min(graphics + mark + percent, all / 2) },
    ).max() + Tokens.Performance.gapSmall
    return rows(max(width, min(all - facts, percent + mark + longest)), total = false)
}

/** Tên và phần trăm trên một dòng rộng [width]. Tên thu nhỏ theo [scale]. */
@Composable
private fun PerfScope.ShareRow(metric: Metric, percent: Int, signal: Signal, width: Dp, scale: Float) {
    Row(Modifier.width(width).opens(metric), verticalAlignment = Alignment.CenterVertically) {
        Name(stringResource(metric.label), signal.mark, text.name.scaled(scale), Modifier.weight(1f))
        BasicText("$percent%", style = text.value, maxLines = 1)
    }
}

private fun TextStyle.scaled(scale: Float) = copy(fontSize = fontSize * scale.coerceIn(.5f, 1f))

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

/** Khoảng trống giữa các số ở cột bên phải, cả trên và dưới cột, khi có [note] là chữ mức nhiệt, [network] và [bars] là thanh ngang. */
@Composable
private fun PerfScope.factsGap(note: Boolean, network: Boolean, bars: Boolean = true): Dp = with(LocalDensity.current) {
    val small = Tokens.Performance.gapSmall
    val value = Tokens.Performance.valueLine.toDp()
    val fact = Tokens.Performance.labelLine.toDp() + small + value
    val heights = listOfNotNull(
        reading.heat?.let { if (note) fact + small + Tokens.Performance.shortLine.toDp() else fact },
        reading.network?.let { fact }.takeIf { network },
        gpu?.let { if (bars) value + small + Tokens.Performance.barSmall else value },
        if (bars) fact + small + Tokens.Performance.barTop + Tokens.Performance.barSmall else fact,
    )
    (size.height - heights.fold(0.dp, Dp::plus)) / (heights.size + 1)
}

/** Tên và số chung một dòng, [bar] là có thanh ở dưới. Tên thu nhỏ theo [scale]. */
@Composable
private fun PerfScope.GpuRow(percent: Int, bar: Boolean, scale: Float) {
    Column(Modifier.fillMaxWidth().opens(Metric.Gpu), verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gapSmall)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Name(stringResource(R.string.perf_gpu), gpuSignal.mark, text.name.scaled(scale), Modifier.weight(1f))
            BasicText("$percent%", style = text.value, maxLines = 1)
        }
        if (bar) PerfBar(percent / 100f, gpuSignal.color, Tokens.Performance.barSmall, Modifier.fillMaxWidth())
    }
}

// Từ 3 cột, 7 nửa hàng

@Composable
private fun PerfScope.Chart() {
    val width = size.width - Tokens.Performance.widgetSide * 2 - Tokens.Performance.gapLarge
    // Hai cột bằng nhau, trừ khi dung lượng cần rộng hơn
    val first = max(width / 2, widthOf(storage(), text.value) + Tokens.Performance.gapSmall)
    // Nhiệt độ ngắn nên nhường chỗ được cho mạng. Vẫn không đủ thì bỏ mạng
    val heat = widthOf(Metric.Heat, stringResource(R.string.perf_celsius, SAMPLE_HEAT))
    val beforeNetwork = width - networkWidth()
    val network = reading.network != null && beforeNetwork >= heat
    val beforeGpu = width - widthOf(Metric.Gpu, SAMPLE_PERCENT)
    // Pin không đủ chỗ cạnh dung lượng thì lên cạnh nhiệt độ, nếu chỗ đó không có mạng
    val beforeBattery = width - widthOf(Metric.Battery, SAMPLE_PERCENT)
    val batteryBelow = first <= beforeBattery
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
        val cpu = reading.cpu
        // Máy không cho đọc CPU thì biểu đồ vẽ RAM
        if (cpu != null) {
            val sub = when (performance.cpuState) {
                CpuState.Normal -> R.string.perf_clock_60s
                CpuState.Busy -> R.string.perf_busy
                CpuState.Over -> R.string.perf_over
            }
            History(Metric.Cpu, cpu.percent, cpuSignal, stringResource(sub), Modifier.weight(1f)) { it.cpu }
        } else {
            History(Metric.Ram, reading.ram.percent, ramSignal, null, Modifier.weight(1f)) { it.ram }
        }
        Memory(wide, min(first, beforeGpu), beforeGpu)
        val heatRoom = min(first, if (network) beforeNetwork else beforeBattery)
        Pair(
            heatRoom,
            { place -> reading.heat?.let { HeatFact(it, place, if (wide) levelIn(heatRoom, it) else null) } },
            { place -> if (network) reading.network?.let { NetworkFact(it, place) } else if (!batteryBelow) BatteryFact(place, 0.dp) },
        )
        Pair(
            first,
            { place -> Fact(Metric.Storage, storage(), place) },
            { place -> if (batteryBelow) BatteryFact(place, width - first) },
        )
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

/** RAM và GPU. Cột RAM rộng [first], cần thì lấn sang GPU nhưng không quá [most]. */
@Composable
private fun PerfScope.Memory(wide: Boolean, first: Dp, most: Dp) {
    val used = numbers.gb(reading.ram.used, 1)
    val total = numbers.gb(reading.ram.total, 1)
    val both = stringResource(R.string.perf_gb_of, used, total)
    if (gpu == null) {
        Column(Modifier.opens(Metric.Ram), verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gap)) {
            Row {
                Name(stringResource(R.string.perf_ram), ramSignal.mark, text.value, Modifier.weight(1f))
                BasicText(both, style = text.row, maxLines = 1)
            }
            PerfBar(reading.ram.share, ramSignal.color, Tokens.Performance.bar, Modifier.fillMaxWidth())
        }
        return
    }
    val bar = Modifier.padding(top = Tokens.Performance.barTop).fillMaxWidth()
    // Theo số rộng nhất có thể, để tổng RAM không lúc hiện lúc ẩn khi số đang dùng đổi. Số 4 là chữ số rộng nhất.
    // Số đang dùng không vượt tổng, nên khi tổng có hàng chục thì giữ nguyên hàng chục
    val tens = total.getOrNull(1)?.isDigit() == true
    val widest = total.mapIndexed { index, char -> if (char.isDigit() && !(tens && index == 0)) '4' else char }.joinToString("")
    val need = widthOf(stringResource(R.string.perf_gb_of, widest, total), text.value)
    val fits = need <= most
    Pair(
        if (wide && fits) max(first, need) else first,
        { place ->
            Fact(Metric.Ram, if (wide && fits) both else stringResource(R.string.perf_gb, used), place, mark = ramSignal.mark) {
                PerfBar(reading.ram.share, ramSignal.color, Tokens.Performance.bar, bar)
            }
        },
        { place ->
            Fact(Metric.Gpu, "$gpu%", place, mark = gpuSignal.mark) {
                PerfBar(gpu / 100f, gpuSignal.color, Tokens.Performance.bar, bar)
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

/** Số lớn và biểu đồ. Thấp quá thì bỏ biểu đồ, cùng với [sub] nếu đó không phải là lời cảnh báo. */
@Composable
private fun PerfScope.History(metric: Metric, percent: Int, signal: Signal, sub: String?, modifier: Modifier, value: (PerfPoint) -> Float?) {
    val alert = signal.mark != Tone.Normal
    val names = heightOf(text.value) + if (sub != null) heightOf(text.name) else 0.dp
    val header = max(names, heightOf(text.big)) + Tokens.Performance.gap
    BoxWithConstraints(modifier.opens(metric)) {
        val chart = maxHeight - header >= Tokens.Performance.chartMin
        Column(verticalArrangement = Arrangement.spacedBy(Tokens.Performance.gap)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    BasicText(stringResource(metric.label), style = text.value)
                    if (sub != null && (chart || alert)) {
                        Name(sub, signal.mark, if (alert) text.name.copy(fontWeight = FontWeight.SemiBold) else text.name, markFirst = true)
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
