package com.alfrededison.aerolauncher.widgets

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.cssLinearGradient
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.GridSize
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.ui.Glyphs
import kotlin.math.roundToInt

private const val PERFORMANCE = "builtin.performance"

/**
 * Widget do launcher tự vẽ, không qua `AppWidgetHost`. `appWidgetId` của nó luôn là null, nên phải hỏi
 * chỗ này trước khi coi null là widget đã mất liên kết.
 */
val AppKey.isBuiltIn: Boolean get() = className == PERFORMANCE

/** Widget của các app cộng thêm widget dựng sẵn. */
class WidgetsWithBuiltIn(private val context: Context, private val apps: Widgets) : Widgets by apps {
    private val performance = AppKey(context.packageName, PERFORMANCE, user = 0)
    private val icon by lazy(::drawIcon)

    override suspend fun owners(metrics: CellMetrics): List<WidgetOwner> {
        fun choice(label: Int, size: GridSize) =
            WidgetChoice(performance, context.getString(label), size.columns, minOf(size.rows, metrics.rows))
        val own = WidgetOwner(
            id = performance.toString(),
            label = context.getString(R.string.app_name),
            icon = icon,
            choices = listOf(
                choice(R.string.perf_title, Tokens.Performance.startNormal),
                choice(R.string.perf_compact, Tokens.Performance.startCompact),
                choice(R.string.perf_chart, Tokens.Performance.startChart),
            ),
        )
        return listOf(own) + apps.owners(metrics)
    }

    override fun limits(widget: ItemContent.Widget, metrics: CellMetrics): ResizeLimits =
        if (widget.provider.isBuiltIn) {
            Tokens.Performance.minSize.let { ResizeLimits(it.columns, it.rows) }
        } else {
            apps.limits(widget, metrics)
        }

    override fun canConfigure(widget: ItemContent.Widget) = !widget.provider.isBuiltIn && apps.canConfigure(widget)

    override fun label(widget: ItemContent.Widget): String? =
        if (widget.provider.isBuiltIn) context.getString(R.string.perf_title) else apps.label(widget)

    override fun isInstalled(provider: AppKey) = provider.isBuiltIn || apps.isInstalled(provider)

    private fun drawIcon(): ImageBitmap {
        val density = Density(context)
        val side = with(density) { Tokens.WidgetSheet.ownerIcon.toPx() }.roundToInt()
        val image = ImageBitmap(side, side)
        val size = Size(side.toFloat(), side.toFloat())
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), size) {
            drawRect(ShaderBrush(cssLinearGradient(Tokens.Performance.TILE_ANGLE, Tokens.Performance.tile, size.width, size.height)))
            val glyph = size.width * Tokens.Performance.TILE_GLYPH
            translate((size.width - glyph) / 2, (size.height - glyph) / 2) {
                scale(glyph / Glyphs.VIEWPORT, pivot = Offset.Zero) {
                    val path = PathParser().parsePathString(Glyphs.GAUGE).toPath()
                    drawPath(path, Color.White, style = Stroke(Glyphs.GAUGE_STROKE, cap = StrokeCap.Round))
                }
            }
        }
        return image
    }
}
