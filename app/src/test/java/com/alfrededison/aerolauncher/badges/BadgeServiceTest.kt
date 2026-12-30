package com.alfrededison.aerolauncher.badges

import android.app.Notification
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.service.notification.StatusBarNotification
import com.alfrededison.aerolauncher.AeroApp
import com.alfrededison.aerolauncher.history.NoteRow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper.idleMainLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BadgeServiceTest {
    private val app = RuntimeEnvironment.getApplication() as AeroApp

    private fun waitFor(done: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!done() && System.currentTimeMillis() < end) {
            idleMainLooper()
            Thread.sleep(2)
        }
        assertTrue(done())
    }

    private fun from(user: UserHandle, text: String): StatusBarNotification {
        val notification = Notification.Builder(app, "k").setContentTitle("Lan").setContentText(text).build()
        return StatusBarNotification("chat", "chat", text.hashCode(), null, 10, 10, 0, notification, user, System.currentTimeMillis())
    }

    private fun notes(): List<NoteRow> = runBlocking { app.history.notes().first() }

    @Test
    fun `chi ghi thong bao tu ho so ma launcher duoc thay`() {
        shadowOf(app.getSystemService(UserManager::class.java)).addProfile(0, WORK, "Công việc", 0)
        val me = Process.myUserHandle()
        val work = UserHandle.getUserHandleForUid(WORK * 100_000)
        // Launcher không có quyền ACCESS_HIDDEN_PROFILES nên hồ sơ này không nằm trong LauncherApps.profiles
        val hidden = UserHandle.getUserHandleForUid(HIDDEN * 100_000)
        app.history.keep(true)
        waitFor { app.history.on }

        val controller = Robolectric.buildService(BadgeService::class.java).create()
        val service = controller.get()
        shadowOf(service).run {
            addActiveNotification(from(hidden, "kín, đang hiện"))
            addActiveNotification(from(work, "việc, đang hiện"))
        }
        service.onListenerConnected()
        val ranking = service.currentRanking
        service.onNotificationPosted(from(hidden, "kín"), ranking)
        service.onNotificationPosted(from(work, "việc"), ranking)
        service.onNotificationPosted(from(me, "tôi"), ranking)
        waitFor { notes().any { it.text == "tôi" } }
        assertEquals(setOf("việc, đang hiện", "việc", "tôi"), notes().map { it.text }.toSet())
        controller.destroy()
    }

    private companion object {
        const val WORK = 10
        const val HIDDEN = 11
    }
}
