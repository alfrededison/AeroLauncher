package com.alfrededison.aerolauncher.badges

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Một app trong một hồ sơ người dùng. Thông báo chỉ cho biết tên gói, không biết thuộc màn hình nào của app. */
data class BadgeOwner(val packageName: String, val user: Long)

@Stable
interface Badges {
    /** Người dùng đã cho đọc thông báo trong cài đặt của máy. */
    val allowed: Boolean

    /** Chỉ gồm các app đang có thông báo. */
    val counts: Map<BadgeOwner, Int>
}

/** Phần cần giữ lại từ một thông báo. Không giữ tiêu đề hay nội dung. */
data class BadgeNote(
    val owner: BadgeOwner,
    val count: Int,
    /** Thông báo gộp, chỉ tóm tắt các thông báo khác của cùng app. */
    val summary: Boolean,
    /** False khi người dùng tắt số trên icon cho app, cho kênh hoặc cho cả máy. */
    val shown: Boolean,
)

/** Thông báo gộp chỉ được tính khi app không có thông báo nào khác, để không đếm hai lần. */
fun badgeCounts(notes: Collection<BadgeNote>): Map<BadgeOwner, Int> =
    notes.filter { it.shown }.groupBy { it.owner }.mapValues { (_, own) ->
        own.filterNot { it.summary }.ifEmpty { own.take(1) }.sumOf { it.count }
    }

/** Số thông báo do [BadgeService] báo về. Mọi hàm gọi trên luồng chính. */
class NotificationBadges(private val context: Context) : Badges {
    private val listener = ComponentName(context, BadgeService::class.java)
    private val notes = mutableMapOf<String, BadgeNote>()
    private var connected = false

    override var allowed by mutableStateOf(false)
        private set
    override var counts by mutableStateOf<Map<BadgeOwner, Int>>(emptyMap())
        private set

    /** Quyền chỉ đổi được ở cài đặt của máy, nên đọc lại mỗi lần quay về launcher. */
    fun refresh() {
        allowed = context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(listener)
        // Có máy không tự nối lại sau khi cập nhật app
        if (allowed && !connected) NotificationListenerService.requestRebind(listener)
    }

    fun connect(current: Map<String, BadgeNote>) {
        connected = true
        notes.clear()
        notes += current
        count()
    }

    fun disconnect() {
        connected = false
        notes.clear()
        count()
    }

    /** [note] là null khi thông báo này không được đếm. */
    fun put(key: String, note: BadgeNote?) {
        if (note == null) notes -= key else notes[key] = note
        count()
    }

    fun updateShown(shown: (key: String) -> Boolean) {
        notes.entries.forEach { it.setValue(it.value.copy(shown = shown(it.key))) }
        count()
    }

    private fun count() {
        counts = badgeCounts(notes.values)
    }
}
