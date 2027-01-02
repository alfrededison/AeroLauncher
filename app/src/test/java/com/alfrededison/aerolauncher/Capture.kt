package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import org.junit.Assert.assertEquals
import org.robolectric.shadows.ShadowLooper

/** Chụp cả màn hình vào `app/build/screenshots`, để so bằng mắt với `design/screens`. */
fun AndroidComposeTestRule<*, out ComponentActivity>.capture(name: String): Bitmap {
    waitForIdle()
    val view = activity.window.decorView
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    var result = -1
    runOnUiThread {
        PixelCopy.request(activity.window, bitmap, { result = it }, Handler(Looper.getMainLooper()))
    }
    waitForIdle()
    ShadowLooper.idleMainLooper()
    assertEquals(PixelCopy.SUCCESS, result)
    val directory = File("build/screenshots").apply { mkdirs() }
    File(directory, "$name-api${Build.VERSION.SDK_INT}.png").writeBytes(bitmap.toPng())
    return bitmap
}

/**
 * Ghi PNG ở mức nén nhanh nhất, bỏ độ trong suốt vì ảnh chụp luôn đục. Mỗi lượt test chụp hàng trăm ảnh,
 * mà `Bitmap.compress` chậm hơn khoảng 5 lần nên từng chiếm phần lớn thời gian chạy test.
 */
private fun Bitmap.toPng(): ByteArray {
    val colors = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
    val rows = ByteArray((width * 3 + 1) * height)
    var at = 0
    for (y in 0 until height) {
        // Kiểu lọc 1: mỗi điểm chỉ ghi phần chênh so với điểm bên trái, để nén được nhiều hơn
        rows[at++] = 1
        var left = 0
        for (x in 0 until width) {
            val color = colors[y * width + x]
            for (shift in 16 downTo 0 step 8) rows[at++] = ((color shr shift) - (left shr shift)).toByte()
            left = color
        }
    }
    val packed = ByteArrayOutputStream()
    val deflater = Deflater(Deflater.BEST_SPEED)
    DeflaterOutputStream(packed, deflater).use { it.write(rows) }
    // Đóng luồng không giải phóng deflater tự tạo
    deflater.end()

    val file = ByteArrayOutputStream()
    val out = DataOutputStream(file)
    fun chunk(type: String, data: ByteArray) {
        val body = type.toByteArray() + data
        out.writeInt(data.size)
        out.write(body)
        out.writeInt(CRC32().apply { update(body) }.value.toInt())
    }
    out.write("\u0089PNG\r\n\u001A\n".toByteArray(Charsets.ISO_8859_1))
    // 8 bit mỗi kênh, màu RGB
    chunk("IHDR", ByteBuffer.allocate(13).putInt(width).putInt(height).put(8).put(2).array())
    chunk("IDAT", packed.toByteArray())
    chunk("IEND", ByteArray(0))
    return file.toByteArray()
}
