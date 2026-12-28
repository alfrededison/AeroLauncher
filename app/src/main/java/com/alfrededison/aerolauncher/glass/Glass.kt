package com.alfrededison.aerolauncher.glass

import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.wallpaper.BlurredWallpaper

/** Bo góc trên và dưới của một tấm kính. */
data class GlassCorners(val top: Dp, val bottom: Dp = top)

/** Kiểu viền: vòng quanh tấm kính, hoặc chỉ mép trên như taskbar. */
enum class GlassEdge { Rim, TopLine }

/** Chỗ của hình nền trong tọa độ của tấm kính. [scale] khác 1 khi tấm kính bị thu nhỏ. */
data class BackdropPose(val offset: Offset, val scale: Float = 1f)

/**
 * Nền kính lấy từ hình nền đã làm mờ sẵn. [pose] trả về null khi tấm kính đang ở ngoài màn hình.
 * Hàm này chỉ được đọc lúc vẽ, nên vuốt trang không làm Compose dựng lại hay đo lại.
 */
fun Modifier.bakedBackdrop(
    wallpaper: BlurredWallpaper?,
    corners: GlassCorners,
    scrim: () -> Color = { Color.Transparent },
    pose: Density.() -> BackdropPose?,
): Modifier {
    if (wallpaper == null) return this
    return drawWithCache {
        val path = roundRectPath(size.width, size.height, corners, this)
        val shader = BitmapShader(wallpaper.bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val matrix = Matrix()
        onDrawBehind {
            val (offset, scale) = pose() ?: return@onDrawBehind
            matrix.setScale(
                scale * wallpaper.width / wallpaper.bitmap.width,
                scale * wallpaper.height / wallpaper.bitmap.height,
            )
            matrix.postTranslate(offset.x, offset.y)
            shader.setLocalMatrix(matrix)
            val scrimColor = scrim()
            drawIntoCanvas {
                it.nativeCanvas.drawPath(path, paint)
                if (scrimColor.alpha > 0f) {
                    scrimPaint.color = scrimColor.toArgb()
                    it.nativeCanvas.drawPath(path, scrimPaint)
                }
            }
        }
    }
}

/** Các lớp phủ trên nền kính: màu kính, dải màu, vệt sáng, viền. */
fun Modifier.glassCoat(
    style: GlassStyle,
    surface: GlassSurface,
    corners: GlassCorners,
    edge: GlassEdge = GlassEdge.Rim,
): Modifier = drawWithCache {
    val width = size.width
    val height = size.height
    val path = roundRectPath(width, height, corners, this)
    val fills = listOf(
        fillPaint().apply { color = style.tintColor(surface).toArgb() },
        fillPaint().apply {
            shader = cssLinearGradient(Tokens.Glass.SPECTRUM_ANGLE, style.spectrumStops(surface), width, height)
        },
        fillPaint().apply {
            shader = cssLinearGradient(Tokens.Glass.STREAK_ANGLE, style.streakStops(), width, height)
        },
    )
    val line = Tokens.Glass.borderWidth.toPx()
    val outer = fillPaint()
    val inner = fillPaint()
    val topLight = fillPaint()
    val outerRing: Path
    val innerRing: Path
    val topRing: Path?
    when (edge) {
        GlassEdge.Rim -> {
            outer.color = Tokens.Glass.borderOuter.toArgb()
            inner.color = Tokens.Glass.borderInner.toArgb()
            topLight.color = Tokens.Glass.borderInnerTop.toArgb()
            outerRing = ringPath(RectF(-line, -line, width + line, height + line), RectF(0f, 0f, width, height), corners, this)
            innerRing = ringPath(RectF(0f, 0f, width, height), RectF(line, line, width - line, height - line), corners, this)
            // Cùng hình đẩy xuống một nét, phần hở ra là mép sáng ở trên
            topRing = ringPath(RectF(0f, 0f, width, height), RectF(0f, line, width, height), corners, this, sameRadius = true)
        }
        GlassEdge.TopLine -> {
            outer.color = Tokens.Glass.taskbarEdgeOuter.toArgb()
            inner.color = Tokens.Glass.taskbarEdgeInner.toArgb()
            outerRing = Path().apply { addRect(0f, -line, width, 0f, Path.Direction.CW) }
            innerRing = Path().apply { addRect(0f, 0f, width, line, Path.Direction.CW) }
            topRing = null
        }
    }
    onDrawBehind {
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            for (paint in fills) canvas.drawPath(path, paint)
            canvas.drawPath(outerRing, outer)
            canvas.drawPath(innerRing, inner)
            if (topRing != null) canvas.drawPath(topRing, topLight)
        }
    }
}

private fun fillPaint() = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }

private fun radii(corners: GlassCorners, density: Density, grow: Float): FloatArray = with(density) {
    fun radius(corner: Dp) = if (corner > 0.dp) (corner.toPx() + grow).coerceAtLeast(0f) else 0f
    val top = radius(corners.top)
    val bottom = radius(corners.bottom)
    floatArrayOf(top, top, top, top, bottom, bottom, bottom, bottom)
}

private fun roundRectPath(width: Float, height: Float, corners: GlassCorners, density: Density) = Path().apply {
    addRoundRect(RectF(0f, 0f, width, height), radii(corners, density, 0f), Path.Direction.CW)
}

/** Phần nằm giữa [outside] và [inside]. Bo góc theo kiểu CSS: nới ra bao nhiêu, bo thêm bấy nhiêu. */
private fun ringPath(
    outside: RectF,
    inside: RectF,
    corners: GlassCorners,
    density: Density,
    sameRadius: Boolean = false,
) = Path().apply {
    fillType = Path.FillType.EVEN_ODD
    addRoundRect(outside, radii(corners, density, -outside.left), Path.Direction.CW)
    addRoundRect(inside, radii(corners, density, if (sameRadius) 0f else -inside.left), Path.Direction.CW)
}
