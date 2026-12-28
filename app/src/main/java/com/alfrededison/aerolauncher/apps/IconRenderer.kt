package com.alfrededison.aerolauncher.apps

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import com.alfrededison.aerolauncher.data.IconStyle
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.cssLinearGradient
import kotlin.math.roundToInt

/** Icon thích ứng rộng 108 phần, phần nhìn thấy chỉ là 72 phần ở giữa. */
private const val ADAPTIVE_SCALE = 108f / 72f

/** Vẽ icon của app thành ảnh vuông [size] px, tràn mép. Việc bo góc để lúc hiện lên màn hình. */
internal fun renderIcon(icon: Drawable, style: IconStyle, size: Int): ImageBitmap {
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    when (style) {
        IconStyle.Original -> if (icon is AdaptiveIconDrawable) {
            icon.background?.drawScaled(canvas, size, ADAPTIVE_SCALE)
            icon.foreground?.drawScaled(canvas, size, ADAPTIVE_SCALE)
        } else {
            canvas.drawColor(Color.WHITE)
            icon.drawScaled(canvas, size, Tokens.Icon.LEGACY_SCALE)
        }
        IconStyle.Glass -> {
            val tile = Paint().apply {
                shader = cssLinearGradient(Tokens.Icon.GLASS_ANGLE, Tokens.Icon.glass, size.toFloat(), size.toFloat())
            }
            canvas.drawPaint(tile)
            val mono = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                (icon as? AdaptiveIconDrawable)?.monochrome
            } else {
                null
            }
            when {
                mono != null -> mono.mutate().apply { setTint(Color.WHITE) }.drawScaled(canvas, size, ADAPTIVE_SCALE)
                icon is AdaptiveIconDrawable -> icon.foreground?.drawScaled(canvas, size, ADAPTIVE_SCALE)
                else -> icon.drawScaled(canvas, size, Tokens.Icon.LEGACY_SCALE)
            }
        }
    }
    return bitmap.asImageBitmap()
}

private fun Drawable.drawScaled(canvas: Canvas, size: Int, scale: Float) {
    val margin = (size * (1 - scale) / 2).roundToInt()
    setBounds(margin, margin, size - margin, size - margin)
    draw(canvas)
}
