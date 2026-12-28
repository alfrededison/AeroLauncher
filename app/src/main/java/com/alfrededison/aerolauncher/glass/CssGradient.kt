package com.alfrededison.aerolauncher.glass

import android.graphics.LinearGradient
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import com.alfrededison.aerolauncher.design.Stop
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hai đầu của `linear-gradient(<angle>)` trong CSS trên khung [width] x [height].
 * Góc 0 hướng lên trên và tăng theo chiều kim đồng hồ.
 */
internal fun cssGradientLine(angleDeg: Float, width: Float, height: Float): Pair<Offset, Offset> {
    val radians = Math.toRadians(angleDeg.toDouble())
    val dx = sin(radians).toFloat()
    val dy = -cos(radians).toFloat()
    val half = (abs(width * dx) + abs(height * dy)) / 2
    val center = Offset(width / 2, height / 2)
    val reach = Offset(dx * half, dy * half)
    return center - reach to center + reach
}

internal fun cssLinearGradient(angleDeg: Float, stops: List<Stop>, width: Float, height: Float): Shader {
    val (from, to) = cssGradientLine(angleDeg, width, height)
    return LinearGradient(
        from.x, from.y, to.x, to.y,
        IntArray(stops.size) { stops[it].color.toArgb() },
        FloatArray(stops.size) { stops[it].at },
        Shader.TileMode.CLAMP,
    )
}
