package com.alfrededison.aerolauncher.perf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.ui.Glyphs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun rememberNumbers(): Numbers {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { Numbers(locale) }
}

private val triangle = PathParser().parsePathString("M12 3.5l9.5 17h-19z").toPath()
private val mark = PathParser().parsePathString("M12 9.5v5M12 17.6h.01").toPath()
private val bolt = PathParser().parsePathString("M13.5 2.5L5.5 13.5h5L10 21.5l8.5-11.5h-5.5z").toPath()

/** Hình tam giác cảnh báo. Chỉ để nhìn, lời cảnh báo nằm trong tên của nút bao ngoài. */
@Composable
fun WarningMark(tone: Tone, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        scale(this.size.width / Glyphs.VIEWPORT, pivot = Offset.Zero) {
            drawPath(triangle, tone.color, style = Fill)
            drawPath(triangle, tone.color, style = Stroke(2f, join = StrokeJoin.Round))
            drawPath(mark, Tokens.Performance.iconMark, style = Stroke(2.2f, cap = StrokeCap.Round))
        }
    }
}

/** Tia sét, báo đang sạc. Cùng màu với đường sạc trên biểu đồ. Lời báo cũng nằm trong tên của nút bao ngoài. */
@Composable
fun ChargeMark(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        scale(this.size.width / Glyphs.VIEWPORT, pivot = Offset.Zero) {
            drawPath(bolt, Tone.Warning.color, style = Fill)
            drawPath(bolt, Tone.Warning.color, style = Stroke(1.5f, join = StrokeJoin.Round))
        }
    }
}

/** Mép dưới của vành đồng hồ, so với cỡ đồng hồ. Tên có cảnh báo dài hơn chỗ hở nên phải nằm từ đây trở xuống. */
const val DIAL_ARC_BOTTOM = .85f

/**
 * Đồng hồ tròn hở dưới. Cỡ chữ theo cỡ đồng hồ, không theo cỡ chữ của máy, vì chỗ bên trong có hạn.
 * [below] thì [caption] nằm hẳn dưới vành, không thì nằm trong chỗ hở.
 */
@Composable
fun Dial(
    percent: Int,
    tone: Tone,
    size: Dp,
    number: TextStyle,
    sign: TextStyle,
    below: Boolean,
    caption: @Composable (Modifier) -> Unit,
) {
    Box(contentAlignment = Alignment.TopCenter) {
        DialFace(percent, tone, size, number, sign)
        caption(if (below) Modifier.padding(top = size * DIAL_ARC_BOTTOM) else Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun DialFace(percent: Int, tone: Tone, size: Dp, number: TextStyle, sign: TextStyle) {
    Box(
        Modifier.size(size).drawBehind {
            arc(Tokens.Performance.DIAL_SWEEP, Tokens.Performance.track)
            repeat(TICKS) { index -> tick(index) }
            arc(Tokens.Performance.DIAL_SWEEP * percent.toFloat().coerceIn(Tokens.Performance.DIAL_MIN_PERCENT, 100f) / 100, tone.color)
        },
    ) {
        BasicText(
            withUnit("$percent", "%", sign),
            Modifier.align(NumberPlace),
            style = number,
            maxLines = 1,
        )
    }
}

/** Số nằm cao hơn chính giữa một chút, vì phía dưới còn tên. */
private val NumberPlace = Alignment { size, space, _ ->
    IntOffset((space.width - size.width) / 2, (space.height / 2f - size.height * .54f).toInt())
}

private const val TICKS = 19

private fun DrawScope.arc(sweep: Float, color: Color) {
    val radius = size.width * Tokens.Performance.DIAL_RADIUS
    drawArc(
        color,
        Tokens.Performance.DIAL_START,
        sweep,
        useCenter = false,
        topLeft = center - Offset(radius, radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(size.width * Tokens.Performance.DIAL_STROKE, cap = StrokeCap.Round),
    )
}

private fun DrawScope.tick(index: Int) {
    val angle = Math.toRadians((Tokens.Performance.DIAL_START + Tokens.Performance.DIAL_SWEEP * index / (TICKS - 1)).toDouble())
    val radius = size.width * Tokens.Performance.DIAL_TICK_RADIUS
    val at = center + Offset((cos(angle) * radius).toFloat(), (sin(angle) * radius).toFloat())
    drawCircle(Tokens.Performance.dialTick, size.width * Tokens.Performance.DIAL_TICK / 2, at)
}

/** Số và đơn vị nhỏ hơn đi liền sau nó. */
fun withUnit(number: String, unit: String, style: TextStyle) = buildAnnotatedString {
    append(number)
    withStyle(style.toSpanStyle()) { append(unit) }
}

/** Thanh ngang, đầy từ trái. [share] từ 0 đến 1. */
@Composable
fun PerfBar(share: Float, tone: Tone, height: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(Tokens.Performance.barRadius))
            .background(Tokens.Performance.track)
            .drawBehind {
                drawRoundRect(
                    tone.color,
                    size = Size(size.width * share.coerceIn(0f, 1f), size.height),
                    cornerRadius = CornerRadius(Tokens.Performance.barRadius.toPx()),
                )
            },
    )
}

/** Một đường trên biểu đồ. Điểm nào [value] trả về null thì bỏ qua. */
/** [gaps] là để trống chỗ không có số, không thì nối thẳng qua. */
class ChartLine(val value: (PerfPoint) -> Float?, val tone: Tone, val dashed: Boolean = false, val gaps: Boolean = false)

/** Một đường đã tính xong chỗ, x và y từ 0 tới 1, y tính từ trên xuống. Null là khoảng trống, không vẽ nối qua. */
class Plot(val spots: List<Offset?>, val tone: Tone, val dashed: Boolean = false)

/** Chỗ của [value] trên biểu đồ, theo chiều ngang từ 0 tới 1. */
fun ClosedFloatingPointRange<Float>.spot(x: Float, value: Float) =
    Offset(x, 1 - ((value - start) / (endInclusive - start)).coerceIn(0f, 1f))

/**
 * Các đường của 60 giây vừa qua. Mép phải là lần đo mới nhất, nên khi mới đo thì đường mọc dần từ phải sang.
 * Lần nào không đọc được thì bỏ qua và nối thẳng, trừ đường có [ChartLine.gaps].
 */
fun plotsOf(points: List<PerfPoint>, lines: List<ChartLine>, range: ClosedFloatingPointRange<Float>): List<Plot> {
    val latest = points.lastOrNull()?.at ?: return emptyList()
    return lines.map { line ->
        Plot(
            points.map { point ->
                line.value(point)?.let { range.spot(1 - (latest - point.at) / (Tokens.Performance.CHART_SECONDS * 1000f), it) }
            }.filter { line.gaps || it != null },
            line.tone,
            line.dashed,
        )
    }
}

/** Biểu đồ. Đường đầu tiên có tô nền và chấm tròn. [probe] là điểm đang được chỉ vào, không có thì chấm ở điểm cuối. */
@Composable
fun PerfChart(plots: List<Plot>, modifier: Modifier, probe: Offset? = null) {
    Canvas(modifier) {
        val thin = Tokens.Control.borderWidth.toPx()
        drawLine(Tokens.Performance.chartMidline, Offset(0f, center.y), Offset(size.width, center.y), thin)
        // Vẽ đường phụ trước để đường chính nằm trên
        for (plot in plots.asReversed()) {
            plot.runs().forEach { run -> line(run.map { Offset(it.x * size.width, it.y * size.height) }, plot, plot == plots.first()) }
        }
        val main = plots.firstOrNull() ?: return@Canvas
        val dot = (probe ?: main.spots.lastOrNull { it != null })?.let { Offset(it.x * size.width, it.y * size.height) } ?: return@Canvas
        if (probe != null) drawLine(Tokens.Performance.probeLine, Offset(dot.x, 0f), Offset(dot.x, size.height), thin)
        val radius = Tokens.Performance.chartDot.toPx() / 2
        drawCircle(Tokens.Performance.chartDotRingColor, radius + Tokens.Performance.chartDotRing.toPx(), dot)
        drawCircle((plots.firstOrNull { probe != null && probe in it.spots } ?: main).tone.color, radius, dot)
    }
}

/** Các đoạn liền nhau, cắt ở chỗ trống. */
private fun Plot.runs(): List<List<Offset>> {
    val runs = mutableListOf<MutableList<Offset>>()
    var open = false
    for (spot in spots) {
        if (spot != null) {
            if (!open) runs += mutableListOf<Offset>()
            runs.last() += spot
        }
        open = spot != null
    }
    return runs
}

private fun DrawScope.line(spots: List<Offset>, plot: Plot, filled: Boolean) {
    val path = Path().apply {
        moveTo(spots.first().x, spots.first().y)
        // Đoạn chỉ có một điểm thì vẫn vẽ ra một chấm nhỏ
        (if (spots.size > 1) spots.drop(1) else spots).forEach { lineTo(it.x, it.y) }
    }
    if (filled) {
        val area = Path().apply {
            addPath(path)
            lineTo(spots.last().x, size.height)
            lineTo(spots.first().x, size.height)
            close()
        }
        drawPath(area, plot.tone.color, alpha = Tokens.Performance.CHART_AREA_ALPHA)
    }
    val dash = if (plot.dashed) PathEffect.dashPathEffect(Tokens.Performance.chartDash.map { it.toPx() }.toFloatArray()) else null
    drawPath(
        path,
        plot.tone.color,
        style = Stroke(Tokens.Performance.chartLine.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash),
    )
}
