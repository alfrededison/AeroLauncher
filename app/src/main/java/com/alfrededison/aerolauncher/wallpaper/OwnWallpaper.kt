package com.alfrededison.aerolauncher.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.compose.ui.unit.IntSize
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Ảnh nền người dùng tự chọn. Launcher giữ một bản đã cắt vừa màn hình, nên không cần quyền đọc ảnh
 * và ảnh gốc bị xóa thì hình nền vẫn còn.
 */
class OwnWallpaper(private val context: Context, private val background: CoroutineDispatcher) {
    private val folder = File(context.filesDir, "wallpaper")

    fun file(name: String) = File(folder, name)

    /** Chép ảnh ở [uri], cắt lấy phần giữa vừa [target] px. Trả về tên file mới, null khi không đọc được. */
    suspend fun import(uri: Uri, target: IntSize): String? = withContext(background) {
        // Mỗi lần một tên mới, để chỗ đang hiện biết là ảnh đã đổi
        val next = file("${System.currentTimeMillis()}.webp")
        try {
            val image = decodeCover(
                ImageDecoder.createSource(context.contentResolver, uri),
                target,
                ImageDecoder.ALLOCATOR_SOFTWARE,
            )
            folder.mkdirs()
            next.outputStream().use { image.compress(Bitmap.CompressFormat.WEBP_LOSSY, QUALITY, it) }
            image.recycle()
            next.name
        } catch (e: IOException) {
            failed(next, e)
        } catch (e: SecurityException) {
            failed(next, e)
        }
    }

    private fun failed(file: File, cause: Exception): String? {
        Log.w("AeroWallpaper", "Không đọc được ảnh đã chọn", cause)
        file.delete()
        return null
    }

    suspend fun delete(name: String) {
        withContext(background) { file(name).delete() }
    }

    /** Dọn các file không nằm trong [names]. Trả về những ảnh trong [names] còn trên máy. */
    suspend fun tidy(names: List<String>): List<String> = withContext(background) {
        val (known, strays) = folder.listFiles().orEmpty().partition { it.name in names }
        strays.forEach { it.delete() }
        val left = known.map { it.name }.toSet()
        names.filter { it in left }
    }

    private companion object {
        const val QUALITY = 92
    }
}
