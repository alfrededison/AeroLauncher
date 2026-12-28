package com.alfrededison.aerolauncher.glass

import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Làm mờ ảnh ARGB không trong suốt bằng ba lượt trung bình trượt, xấp xỉ Gauss có độ lệch
 * chuẩn [sigma]. Thời gian chạy không phụ thuộc [sigma]. Ngoài mép ảnh thì lặp lại điểm ở mép.
 */
internal fun gaussianBlur(pixels: IntArray, width: Int, height: Int, sigma: Float): IntArray {
    require(pixels.size == width * height)
    var source = pixels.copyOf()
    var target = IntArray(pixels.size)
    for (radius in boxRadii(sigma)) {
        if (radius == 0) continue
        for (y in 0 until height) boxLine(source, target, y * width, 1, width, radius)
        source = target.also { target = source }
        for (x in 0 until width) boxLine(source, target, x, width, height, radius)
        source = target.also { target = source }
    }
    return source
}

/** Bán kính của ba lượt sao cho tổng phương sai gần sigma² nhất. */
internal fun boxRadii(sigma: Float, passes: Int = 3): IntArray {
    val ideal = sqrt(12f * sigma * sigma / passes + 1)
    val lower = ideal.toInt().let { if (it % 2 == 0) it - 1 else it }.coerceAtLeast(1)
    val lowerCount = ((12 * sigma * sigma - passes * lower * lower - 4 * passes * lower - 3 * passes) /
        (-4f * lower - 4)).roundToInt()
    return IntArray(passes) { ((if (it < lowerCount) lower else lower + 2) - 1) / 2 }
}

private fun boxLine(source: IntArray, target: IntArray, start: Int, step: Int, count: Int, radius: Int) {
    val size = 2 * radius + 1
    val half = size / 2
    fun at(i: Int) = source[start + i.coerceIn(0, count - 1) * step]

    var red = 0
    var green = 0
    var blue = 0
    for (i in -radius..radius) {
        val c = at(i)
        red += c shr 16 and 0xFF
        green += c shr 8 and 0xFF
        blue += c and 0xFF
    }
    for (i in 0 until count) {
        target[start + i * step] = OPAQUE or
            ((red + half) / size shl 16) or
            ((green + half) / size shl 8) or
            ((blue + half) / size)
        val incoming = at(i + radius + 1)
        val outgoing = at(i - radius)
        red += (incoming shr 16 and 0xFF) - (outgoing shr 16 and 0xFF)
        green += (incoming shr 8 and 0xFF) - (outgoing shr 8 and 0xFF)
        blue += (incoming and 0xFF) - (outgoing and 0xFF)
    }
}

/** Bão hòa màu như `saturate()` trong CSS, sửa thẳng vào [pixels]. */
internal fun saturate(pixels: IntArray, amount: Float) {
    for (i in pixels.indices) {
        val c = pixels[i]
        val r = c shr 16 and 0xFF
        val g = c shr 8 and 0xFF
        val b = c and 0xFF
        val gray = (.213f * r + .715f * g + .072f * b) * (1 - amount)
        pixels[i] = OPAQUE or
            (channel(gray + r * amount) shl 16) or
            (channel(gray + g * amount) shl 8) or
            channel(gray + b * amount)
    }
}

private fun channel(value: Float) = value.roundToInt().coerceIn(0, 255)

private const val OPAQUE = 0xFF shl 24
