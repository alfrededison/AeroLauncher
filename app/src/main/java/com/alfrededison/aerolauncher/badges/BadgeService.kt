package com.alfrededison.aerolauncher.badges

import android.app.Notification
import android.content.pm.LauncherApps
import android.os.UserManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.alfrededison.aerolauncher.AeroApp
import com.alfrededison.aerolauncher.history.HistoryNote

/** Hệ thống chỉ chạy dịch vụ này khi người dùng đã cho phép đọc thông báo. */
class BadgeService : NotificationListenerService() {
    private val badges get() = (application as AeroApp).badges
    private val history get() = (application as AeroApp).history
    private val users by lazy { getSystemService(UserManager::class.java) }
    private val launcherApps by lazy { getSystemService(LauncherApps::class.java) }

    override fun onListenerConnected() {
        val ranking = currentRanking
        val showing = activeNotifications.orEmpty()
        badges.connect(showing.mapNotNull { sbn -> note(sbn, ranking)?.let { sbn.key to it } }.toMap())
        history.connect(showing.mapNotNull(::noteToKeep))
    }

    override fun onListenerDisconnected() = badges.disconnect()

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        badges.put(sbn.key, note(sbn, rankingMap))
        noteToKeep(sbn)?.let(history::posted)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        badges.put(sbn.key, null)
        history.removed(sbn.key)
    }

    override fun onNotificationRankingUpdate(rankingMap: RankingMap) = badges.updateShown(rankingMap::showsBadge)

    private fun note(sbn: StatusBarNotification, ranking: RankingMap?) =
        badgeNote(sbn, userOf(sbn), ranking.showsBadge(sbn.key))

    /** Không ghi gì từ Không gian riêng tư, vì khóa không gian đó rồi vẫn xem được ở đây. Launcher không được thấy hồ sơ này. */
    private fun noteToKeep(sbn: StatusBarNotification) =
        historyNote(sbn, userOf(sbn))?.takeIf { sbn.user in launcherApps.profiles }

    private fun userOf(sbn: StatusBarNotification) = users.getSerialNumberForUser(sbn.user)
}

private fun NotificationListenerService.RankingMap?.showsBadge(key: String): Boolean {
    val ranking = NotificationListenerService.Ranking()
    return this == null || !getRanking(key, ranking) || ranking.canShowBadge()
}

/** Thông báo thường trực và trình phát nhạc không phải tin mới. */
private val StatusBarNotification.isNews
    get() = isClearable && !notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)

private val Notification.isSummary get() = flags and Notification.FLAG_GROUP_SUMMARY != 0

internal fun badgeNote(sbn: StatusBarNotification, user: Long, shown: Boolean): BadgeNote? {
    val notification = sbn.notification
    if (!sbn.isNews) return null
    return BadgeNote(
        BadgeOwner(sbn.packageName, user),
        notification.number.coerceIn(1, MAX_PER_NOTE),
        summary = notification.isSummary,
        shown = shown,
    )
}

/** Bỏ thêm thông báo gộp, vì chỉ nhắc lại các thông báo khác, và thanh tiến độ, vì đổi liên tục. */
internal fun historyNote(sbn: StatusBarNotification, user: Long): HistoryNote? {
    val extras = sbn.notification.extras
    if (!sbn.isNews || sbn.notification.isSummary || extras.getInt(Notification.EXTRA_PROGRESS_MAX) > 0) return null
    fun read(key: String) = extras.getCharSequence(key)?.toString()?.trim().orEmpty().take(MAX_HISTORY_TEXT)
    val title = read(Notification.EXTRA_TITLE)
    val text = read(Notification.EXTRA_BIG_TEXT).ifEmpty { read(Notification.EXTRA_TEXT) }
    if (title.isEmpty() && text.isEmpty()) return null
    return HistoryNote(sbn.key, BadgeOwner(sbn.packageName, user), sbn.postTime, title, text)
}

private const val MAX_HISTORY_TEXT = 2000

/** Chặn số vô lý do app khai sai. */
private const val MAX_PER_NOTE = 999
