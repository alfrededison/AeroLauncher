package com.alfrededison.aerolauncher.sheet

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.alfrededison.aerolauncher.model.LauncherModel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Picker { Photo, Backup, Restore }

/** Các màn hình chọn file và ảnh của hệ thống. Mỗi lúc chỉ mở một cái. */
@Stable
class SystemPickers internal constructor() {
    /**
     * Cái đã bấm mà chưa che kín launcher. Máy chậm thì mất vài giây, trong lúc đó launcher vẫn hiện
     * và người dùng cần biết là đã bấm trúng.
     */
    var waiting by mutableStateOf<Picker?>(null)
        internal set
    internal var launch: (Picker) -> Unit = {}

    fun open(picker: Picker) {
        if (waiting != null) return
        waiting = picker
        launch(picker)
    }
}

/** Phải gọi ở chỗ luôn có mặt. Gọi trong bảng cài đặt thì đổi tab hay đóng bảng là mất kết quả. */
@Composable
fun rememberSystemPickers(model: LauncherModel): SystemPickers {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickers = remember { SystemPickers() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { pickers.waiting = null }

    /** Launcher có thể vừa được mở lại sau khi chọn, phải chờ đọc xong bố cục đã lưu. */
    fun picked(uri: Uri?, use: suspend (Uri) -> Unit) {
        pickers.waiting = null
        if (uri == null) return
        scope.launch {
            snapshotFlow { model.ready }.first { it }
            use(uri)
        }
    }

    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        picked(uri) { model.addWallpaper(it) }
    }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_TYPE)) { uri ->
        picked(uri) { model.backupDone(context.write(it, model.backup())) }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        picked(uri) { model.restore(context.read(it)) }
    }
    pickers.launch = {
        when (it) {
            Picker.Photo -> photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            Picker.Backup -> backup.launch(BACKUP_NAME)
            // Nhiều trình quản lý file không nhận ra .json, nên cho chọn mọi loại rồi tự kiểm tra
            Picker.Restore -> restore.launch(arrayOf("*/*"))
        }
    }
    return pickers
}

private const val BACKUP_TYPE = "application/json"
private const val BACKUP_NAME = "aerolauncher.json"

/** File sao lưu thật chỉ vài KB. Lớn hơn mức này thì chắc chắn chọn nhầm. */
private const val MAX_BACKUP_BYTES = 1 shl 20

private suspend fun Context.write(uri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
    try {
        val stream = contentResolver.openOutputStream(uri, "wt") ?: return@withContext false
        stream.use { it.write(text.toByteArray()) }
        true
    } catch (e: IOException) {
        Log.w("AeroBackup", "Không ghi được bản sao lưu", e)
        false
    }
}

private suspend fun Context.read(uri: Uri): String? = withContext(Dispatchers.IO) {
    try {
        contentResolver.openInputStream(uri)?.use { stream ->
            val bytes = ByteArray(MAX_BACKUP_BYTES + 1)
            var size = 0
            while (size < bytes.size) {
                val read = stream.read(bytes, size, bytes.size - size)
                if (read < 0) break
                size += read
            }
            if (size <= MAX_BACKUP_BYTES) String(bytes, 0, size) else null
        }
    } catch (e: IOException) {
        Log.w("AeroBackup", "Không đọc được bản sao lưu", e)
        null
    }
}
