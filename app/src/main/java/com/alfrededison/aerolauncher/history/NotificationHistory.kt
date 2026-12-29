package com.alfrededison.aerolauncher.history

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.room.Room
import com.alfrededison.aerolauncher.badges.BadgeOwner
import com.alfrededison.aerolauncher.data.LauncherStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Phần cần ghi lại từ một thông báo. Thông báo đổi nội dung thì mỗi nội dung là một lần ghi. */
data class HistoryNote(val key: String, val owner: BadgeOwner, val time: Long, val title: String, val text: String)

/**
 * Nội dung các thông báo trong [DAYS] ngày qua. Chỉ ghi khi người dùng đã bật, tắt thì xóa hết.
 * Mọi hàm gọi trên luồng chính.
 */
@Stable
class NotificationHistory(
    private val dao: HistoryDao,
    private val store: LauncherStore,
    scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {
    constructor(context: Context, store: LauncherStore, scope: CoroutineScope) : this(
        // Hệ thống không bao giờ sao lưu hay chuyển thư mục này sang máy khác
        Room.databaseBuilder(context, HistoryDatabase::class.java, File(context.noBackupFilesDir, "history.db").path).build().dao(),
        store,
        scope,
    )

    var on by mutableStateOf(false)
        private set

    /** Làm lần lượt, để thông báo tới sát lúc tắt không bị ghi lại sau khi đã xóa. */
    private val jobs = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch {
            on = store.keepsHistory()
            dao.deleteBefore(oldest())
            for (job in jobs) job()
        }
    }

    fun keep(next: Boolean) {
        jobs.trySend {
            on = next
            if (!next) dao.clear()
            store.saveKeepsHistory(next)
        }
    }

    /** Dịch vụ vừa nối lại. [showing] là những gì đang hiện, có thể gồm cả thông báo đã ghi từ trước. */
    fun connect(showing: List<HistoryNote>) = whenOn {
        dao.removedAllExcept(showing.map { it.key })
        showing.sortedBy { it.time }.forEach { add(it) }
    }

    fun posted(note: HistoryNote) = whenOn { add(note) }

    fun removed(key: String) = whenOn { dao.removed(key) }

    /** Mới nhất đứng đầu. */
    fun notes(): Flow<List<NoteRow>> = dao.since(oldest())

    private suspend fun add(note: HistoryNote) {
        dao.deleteBefore(oldest())
        // App hay báo lại y nguyên để cập nhật thứ khác, ví dụ nút bấm
        if (note.time < oldest() || dao.repeats(note.key, note.title, note.text) == true) return
        dao.add(NoteRow(0, note.key, note.owner.packageName, note.owner.user, note.time, note.title, note.text, showing = true))
    }

    private fun whenOn(job: suspend () -> Unit) {
        jobs.trySend { if (on) job() }
    }

    private fun oldest() = now() - KEEP_MS

    companion object {
        const val DAYS = 7
        private const val KEEP_MS = DAYS * 24 * 3_600_000L
    }
}
