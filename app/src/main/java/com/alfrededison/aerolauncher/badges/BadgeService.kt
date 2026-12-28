package com.alfrededison.aerolauncher.badges

import android.app.Notification
import android.os.UserManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.alfrededison.aerolauncher.AeroApp

/** Hệ thống chỉ chạy dịch vụ này khi người dùng đã cho phép đọc thông báo. */
class BadgeService : NotificationListenerService() {
    private val badges get() = (application as AeroApp).badges
    private val users by lazy { getSystemService(UserManager::class.java) }

    override fun onListenerConnected() {
        val ranking = currentRanking
        badges.connect(
            activeNotifications.orEmpty().mapNotNull { sbn -> note(sbn, ranking)?.let { sbn.key to it } }.toMap(),
        )
    }

    override fun onListenerDisconnected() = badges.disconnect()

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) =
        badges.put(sbn.key, note(sbn, rankingMap))

    override fun onNotificationRemoved(sbn: StatusBarNotification) = badges.put(sbn.key, null)

    override fun onNotificationRankingUpdate(rankingMap: RankingMap) = badges.updateShown(rankingMap::showsBadge)

    private fun note(sbn: StatusBarNotification, ranking: RankingMap?) =
        badgeNote(sbn, users.getSerialNumberForUser(sbn.user), ranking.showsBadge(sbn.key))
}

private fun NotificationListenerService.RankingMap?.showsBadge(key: String): Boolean {
    val ranking = NotificationListenerService.Ranking()
    return this == null || !getRanking(key, ranking) || ranking.canShowBadge()
}

/** Bỏ qua thông báo thường trực và trình phát nhạc, vì đó không phải tin mới. */
internal fun badgeNote(sbn: StatusBarNotification, user: Long, shown: Boolean): BadgeNote? {
    val notification = sbn.notification
    if (!sbn.isClearable || notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return null
    return BadgeNote(
        BadgeOwner(sbn.packageName, user),
        notification.number.coerceIn(1, MAX_PER_NOTE),
        summary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
        shown = shown,
    )
}

/** Chặn số vô lý do app khai sai. */
private const val MAX_PER_NOTE = 999
