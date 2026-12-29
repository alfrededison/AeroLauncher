package com.alfrededison.aerolauncher.history

import android.app.Notification
import android.os.Process
import android.service.notification.StatusBarNotification
import com.alfrededison.aerolauncher.Sample
import com.alfrededison.aerolauncher.badges.BadgeOwner
import com.alfrededison.aerolauncher.badges.historyNote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper.idleMainLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class NotificationHistoryTest {
    private val context = RuntimeEnvironment.getApplication()
    private val files = CoroutineScope(Dispatchers.IO)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val store = Sample.store(context, files)
    private val day = 24 * 3_600_000L
    private var now = 100 * day
    private var fencePassed = false
    private val dao = Sample.historyDao(context)
    private val fenced = object : HistoryDao by dao {
        override suspend fun removed(key: String) = if (key == FENCE) fencePassed = true else dao.removed(key)
    }
    private val history = NotificationHistory(fenced, store, scope) { now }
    private val chat = BadgeOwner("chat", 0)

    @After
    fun tearDown() {
        scope.cancel()
        files.cancel()
    }

    private fun waitFor(done: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!done() && System.currentTimeMillis() < end) {
            idleMainLooper()
            Thread.sleep(2)
        }
        assertTrue(done())
    }

    /** Lịch sử làm lần lượt, nên việc này xong là mọi việc gọi trước nó cũng xong. Chỉ dùng khi đang bật. */
    private fun settle() {
        fencePassed = false
        history.removed(FENCE)
        waitFor { fencePassed }
    }

    private fun note(text: String, key: String = "a", time: Long = now) = HistoryNote(key, chat, time, "Lan", text)

    private fun texts(): List<String> {
        settle()
        return runBlocking { history.notes().first() }.map { it.text }
    }

    private fun turnOn() {
        history.keep(true)
        waitFor { history.on }
    }

    @Test
    fun `chua bat thi khong ghi, tat thi xoa het`() {
        history.posted(note("trước khi bật"))
        turnOn()
        assertEquals(emptyList<String>(), texts())
        assertTrue(runBlocking { store.keepsHistory() })
        history.posted(note("một"))
        assertEquals(listOf("một"), texts())

        history.keep(false)
        history.posted(note("tới sát lúc tắt"))
        waitFor { !runBlocking { store.keepsHistory() } }
        assertFalse(history.on)
        turnOn()
        assertEquals(emptyList<String>(), texts())
    }

    @Test
    fun `chi giu bay ngay`() {
        turnOn()
        history.posted(note("cũ"))
        now += 6 * day
        history.posted(note("mới"))
        assertEquals(listOf("mới", "cũ"), texts())
        now += day + 1
        assertEquals("Chưa có thông báo mới thì cũng không hiện", listOf("mới"), texts())
        history.connect(listOf(note("treo từ lâu", key = "b", time = now - 8 * day)))
        assertEquals(listOf("mới"), texts())
    }

    @Test
    fun `bao lai y nguyen thi khong ghi hai lan`() {
        turnOn()
        history.posted(note("chào"))
        history.posted(note("chào"))
        assertEquals(listOf("chào"), texts())

        // Tin sau thay tin trước trong cùng một thông báo thì giữ cả hai
        history.posted(note("ăn chưa"))
        history.posted(note("chào"))
        assertEquals(listOf("chào", "ăn chưa", "chào"), texts())

        // Đã gạt đi rồi báo lại thì là lần mới
        history.removed("a")
        history.posted(note("chào"))
        assertEquals(4, texts().size)
    }

    @Test
    fun `dich vu noi lai thi khong ghi lai thong bao cu`() {
        turnOn()
        history.posted(note("một", key = "a"))
        history.posted(note("hai", key = "b"))
        history.connect(listOf(note("một", key = "a"), note("ba", key = "c")))
        assertEquals(listOf("ba", "hai", "một"), texts())

        // Thông báo b bị gạt lúc dịch vụ đang mất kết nối
        history.posted(note("hai", key = "b"))
        assertEquals(listOf("hai", "ba", "hai", "một"), texts())
    }

    private fun read(flags: Int = 0, edit: Notification.Builder.() -> Unit = {}): HistoryNote? {
        val notification = Notification.Builder(context, "k").setContentTitle("Lan").setContentText("ngắn").apply(edit).build()
        notification.flags = notification.flags or flags
        return historyNote(StatusBarNotification("chat", "chat", 1, null, 10, 10, 0, notification, Process.myUserHandle(), 5), 0)
    }

    @Test
    fun `chi ghi thong bao co noi dung va la tin moi`() {
        assertEquals("ngắn", read()!!.text)
        assertEquals(chat, read()!!.owner)
        assertEquals("dài hơn", read { style = Notification.BigTextStyle().bigText("dài hơn") }!!.text)
        assertNull(read { setOngoing(true) })
        assertNull(read(Notification.FLAG_GROUP_SUMMARY))
        assertNull(read { setProgress(100, 5, false) })
        assertNull(read { setContentTitle(null).setContentText(" ") })
    }

    private companion object {
        const val FENCE = "fence"
    }
}
