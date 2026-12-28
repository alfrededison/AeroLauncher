package com.alfrededison.aerolauncher.wallpaper

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.brightAreas
import com.alfrededison.aerolauncher.glass.gaussianBlur
import com.alfrededison.aerolauncher.glass.saturate
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Hình nền đã làm mờ, lưu ở cỡ nhỏ. [width] và [height] là cỡ khi trải ra màn hình, tính bằng px. */
@Immutable
class BlurredWallpaper(val bitmap: Bitmap, val width: Float, val height: Float)

@Immutable
class Wallpaper(
    /** Nền kính của widget và taskbar. */
    val soft: BlurredWallpaper,
    /** Nền kính của các bảng và menu. */
    val softer: BlurredWallpaper,
)

/** Ảnh mờ không còn chi tiết nhỏ, nên giữ ở 1/4 cỡ thật là đủ. */
private const val BLUR_DOWNSCALE = 4

/** Hình nền đã đọc vừa khít màn hình, kèm bản nhỏ để làm mờ lại khi người dùng chỉnh độ mờ. */
class DecodedWallpaper internal constructor(
    internal val sharp: ImageBitmap,
    internal val target: IntSize,
    internal val small: IntArray,
    internal val smallSize: IntSize,
) {
    /** Độ sáng tương đối (0 đến 1) của những vùng sáng trong ảnh, dùng để giữ chữ trắng đọc được. */
    val brightness: Float = brightAreas(small)
}

/** Đọc hình nền vừa khít [target] px. Chạy một lần mỗi khi đổi ảnh hoặc đổi cỡ màn hình, ngoài luồng chính. */
fun decodeWallpaper(source: ImageDecoder.Source, target: IntSize): DecodedWallpaper {
    val sharp = decodeCover(source, target, ImageDecoder.ALLOCATOR_DEFAULT)
    val smallSize = IntSize(
        ceil(target.width / BLUR_DOWNSCALE.toFloat()).toInt(),
        ceil(target.height / BLUR_DOWNSCALE.toFloat()).toInt(),
    )
    val small = decodeCover(source, smallSize, ImageDecoder.ALLOCATOR_SOFTWARE)
    val pixels = IntArray(small.width * small.height)
    small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
    small.recycle()
    return DecodedWallpaper(sharp.asImageBitmap(), target, pixels, smallSize)
}

/** Làm mờ sẵn hai mức, độ lệch chuẩn tính bằng px. Chạy lại khi người dùng chỉnh độ mờ, ngoài luồng chính. */
fun DecodedWallpaper.bake(softSigma: Float, softerSigma: Float) = Wallpaper(blurred(softSigma), blurred(softerSigma))

private fun DecodedWallpaper.blurred(sigma: Float): BlurredWallpaper {
    val pixels = gaussianBlur(small, smallSize.width, smallSize.height, sigma / BLUR_DOWNSCALE)
    saturate(pixels, Tokens.Glass.SATURATION)
    val bitmap = Bitmap.createBitmap(pixels, smallSize.width, smallSize.height, Bitmap.Config.ARGB_8888)
    return BlurredWallpaper(bitmap, target.width.toFloat(), target.height.toFloat())
}

/** Ảnh nhỏ rộng [width] px cho bảng cài đặt. */
fun decodeThumbnail(source: ImageDecoder.Source, width: Int): ImageBitmap =
    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.setTargetSize(width, width * info.size.height / info.size.width)
    }.asImageBitmap()

internal fun decodeCover(source: ImageDecoder.Source, target: IntSize, allocator: Int): Bitmap =
    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val (scaled, crop) = coverCrop(IntSize(info.size.width, info.size.height), target)
        decoder.allocator = allocator
        decoder.setTargetSize(scaled.width, scaled.height)
        decoder.crop = Rect(crop.x, crop.y, crop.x + target.width, crop.y + target.height)
    }

internal data class Corner(val x: Int, val y: Int)

/** Cỡ thu phóng để ảnh phủ kín [target] mà không méo, và góc cắt để lấy phần chính giữa. */
internal fun coverCrop(image: IntSize, target: IntSize): Pair<IntSize, Corner> {
    val scale = max(target.width / image.width.toDouble(), target.height / image.height.toDouble())
    val scaled = IntSize(
        (image.width * scale).roundToInt().coerceAtLeast(target.width),
        (image.height * scale).roundToInt().coerceAtLeast(target.height),
    )
    return scaled to Corner((scaled.width - target.width) / 2, (scaled.height - target.height) / 2)
}
