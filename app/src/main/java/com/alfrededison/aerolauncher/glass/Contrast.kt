package com.alfrededison.aerolauncher.glass

import androidx.compose.ui.graphics.Color
import com.alfrededison.aerolauncher.design.Tokens
import kotlin.math.pow

/** Mười phần trăm sáng nhất được coi là ngoại lệ, ví dụ các nét sáng mảnh trong hình nền. */
private const val BRIGHT_SHARE = .9f
private const val SAMPLE_STEP = 7
private const val TINT_STEPS = 100

/** Độ sáng tương đối theo WCAG mà chín phần mười điểm ảnh không vượt quá. */
internal fun brightAreas(pixels: IntArray): Float {
    val samples = FloatArray((pixels.size + SAMPLE_STEP - 1) / SAMPLE_STEP) { luminance(Color(pixels[it * SAMPLE_STEP])) }
    samples.sort()
    return samples[((samples.size - 1) * BRIGHT_SHARE).toInt()]
}

/** Độ đậm nhỏ nhất của lớp phủ [tint] để chữ trắng đạt [Tokens.Glass.MIN_CONTRAST] trên nền sáng [brightness]. */
internal fun tintAlphaFor(brightness: Float, tint: Color): Float {
    val gray = brightness.toDouble().let { if (it <= .0031308) it * 12.92 else 1.055 * it.pow(1 / 2.4) - .055 }.toFloat()
    fun contrast(alpha: Float): Float {
        fun mix(channel: Float) = channel * alpha + gray * (1 - alpha)
        return 1.05f / (luminance(Color(mix(tint.red), mix(tint.green), mix(tint.blue))) + .05f)
    }
    return (0..TINT_STEPS).map { it / TINT_STEPS.toFloat() }.firstOrNull { contrast(it) >= Tokens.Glass.MIN_CONTRAST } ?: 1f
}

private fun luminance(color: Color): Float {
    fun linear(channel: Float) = if (channel <= .04045f) channel / 12.92f else ((channel + .055f) / 1.055f).pow(2.4f)
    return .2126f * linear(color.red) + .7152f * linear(color.green) + .0722f * linear(color.blue)
}
