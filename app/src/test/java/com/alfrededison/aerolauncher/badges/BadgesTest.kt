package com.alfrededison.aerolauncher.badges

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BadgesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val mail = BadgeOwner("mail", 0)
    private val chat = BadgeOwner("chat", 0)

    private fun note(flags: Int = 0, edit: Notification.Builder.() -> Unit = {}): BadgeNote? {
        val notification = Notification.Builder(context, "k").setContentTitle("x").apply(edit).build()
        notification.flags = notification.flags or flags
        val sbn = StatusBarNotification("mail", "mail", 1, null, 10, 10, 0, notification, Process.myUserHandle(), 0)
        return badgeNote(sbn, 0, shown = true)
    }

    @Test
    fun `chi dem thong bao gat bo duoc`() {
        assertEquals(BadgeNote(mail, 1, summary = false, shown = true), note())
        assertEquals(7, note { setNumber(7) }!!.count)
        assertEquals(999, note { setNumber(Int.MAX_VALUE) }!!.count)
        assertEquals(true, note(Notification.FLAG_GROUP_SUMMARY)!!.summary)
        assertNull(note { setOngoing(true) })
        assertNull(note(Notification.FLAG_NO_CLEAR))
        assertNull(note { extras.putParcelable(Notification.EXTRA_MEDIA_SESSION, PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)) })
    }

    @Test
    fun `khong dem thong bao gop hai lan`() {
        fun note(owner: BadgeOwner, count: Int, summary: Boolean = false, shown: Boolean = true) = BadgeNote(owner, count, summary, shown)
        assertEquals(
            mapOf(mail to 5, chat to 1),
            badgeCounts(listOf(note(mail, 1), note(mail, 4), note(mail, 9, summary = true), note(chat, 1, summary = true))),
        )
        assertEquals(emptyMap<BadgeOwner, Int>(), badgeCounts(listOf(note(mail, 1, shown = false))))
        assertEquals("Hồ sơ công việc đếm riêng", 2, badgeCounts(listOf(note(mail, 1), note(mail.copy(user = 10), 1))).size)
    }

    @Test
    fun `them bot thong bao thi so doi theo`() {
        val badges = NotificationBadges(context)
        badges.connect(mapOf("a" to BadgeNote(mail, 1, summary = false, shown = true)))
        badges.put("b", BadgeNote(mail, 2, summary = false, shown = true))
        assertEquals(mapOf(mail to 3), badges.counts)
        badges.updateShown { it != "b" }
        assertEquals(mapOf(mail to 1), badges.counts)
        badges.updateShown { true }
        badges.put("a", null)
        assertEquals(mapOf(mail to 2), badges.counts)
        badges.disconnect()
        assertEquals(emptyMap<BadgeOwner, Int>(), badges.counts)
    }
}
