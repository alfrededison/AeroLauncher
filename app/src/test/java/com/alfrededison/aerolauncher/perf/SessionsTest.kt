package com.alfrededison.aerolauncher.perf

import android.app.KeyguardManager
import android.content.Intent
import android.os.PowerManager
import com.alfrededison.aerolauncher.FakePerf
import com.alfrededison.aerolauncher.layout.AppKey
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper.idleMainLooper

/** Quy tắc chia mẫu dùng cùng bộ mẫu với `perf/sessions.js`, và việc ghi trong lúc ở app khác. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SessionsTest {
    private val perf = FakePerf()
    private val screen = MutableStateFlow(true)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val recorder = SessionRecorder(perf, screen, scope)
    private val game = AppKey("game", "Main", 0)

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `chia mau giong ban tham chieu`() {
        val cases = JSONObject(File("../perf/sessions.vectors.json").readText()).getJSONArray("cases")
        assertTrue(cases.length() > 0)
        for (index in 0 until cases.length()) {
            val case = cases.getJSONObject(index)
            val samples = case.objects("samples").map { LoadSample(it.getLong("t"), Load(it.number("cpu"), it.number("gpu"))) }
            val events = case.objects("events").map { AppEvent(it.getLong("t"), if (it.isNull("app")) null else AppKey(it.getString("app"), "", 0)) }
            val got = sessions(samples, events)
            val want = case.objects("want")
            assertEquals(case.getString("name"), want.size, got.size)
            want.zip(got).forEach { (expected, session) ->
                assertEquals(expected.getString("app"), session.app.packageName)
                assertEquals(expected.getLong("from") to expected.getLong("to"), session.from to session.to)
                assertEquals(expected.stats("cpu"), session.cpu)
                assertEquals(expected.stats("gpu"), session.gpu)
                assertEquals(expected.getBoolean("partial"), session.partial)
                assertEquals(60, session.cpuPoints.size)
                // Mẫu đầu ở giây thứ 3, nên các ô trước đó phải trống chứ không phải 0
                assertNull(session.cpuPoints.first())
                assertEquals(session.cpu?.average, session.cpuPoints.filterNotNull().distinct().single())
            }
        }
    }

    private fun JSONObject.objects(key: String) = getJSONArray(key).let { List(it.length(), it::getJSONObject) }
    private fun JSONObject.number(key: String) = if (isNull(key)) null else getInt(key)
    private fun JSONObject.stats(key: String) = optJSONObject(key)?.let { Stats(it.getInt("avg"), it.getInt("max")) }

    @Test
    fun `ghi tu luc launcher khuat toi luc hien lai`() {
        perf.background = { Load(if (it == 4) 90 else 50, null) }
        recorder.opened(game)
        idleMainLooper(1, TimeUnit.SECONDS)
        assertEquals("Launcher còn hiện thì chưa ghi", 0, perf.loads)
        recorder.start()
        idleMainLooper(32, TimeUnit.SECONDS)
        val session = recorder.finish().single()
        assertEquals(11, perf.loads)
        assertEquals(game, session.app)
        assertEquals(33_000, session.to - session.from)
        assertEquals("Giờ trên đồng hồ", System.currentTimeMillis().toDouble(), session.to.toDouble(), 5_000.0)
        assertEquals(Stats(54, 90), session.cpu)
        assertNull(session.gpu)
        assertFalse(session.partial)
        idleMainLooper(30, TimeUnit.SECONDS)
        assertEquals("Về launcher là ngừng", 11, perf.loads)
    }

    @Test
    fun `tat man hinh la het mot lan dung`() {
        recorder.opened(game)
        recorder.start()
        idleMainLooper(20, TimeUnit.SECONDS)
        screen.value = false
        idleMainLooper(1, TimeUnit.HOURS)
        val loads = perf.loads
        assertEquals("Màn hình tắt thì không đọc", 7, loads)
        screen.value = true
        idleMainLooper(15, TimeUnit.SECONDS)
        val all = recorder.finish()
        assertEquals(listOf(20_000L, 15_000L), all.map { it.to - it.from })
        assertTrue(all.none { it.partial })
    }

    @Test
    fun `launcher khuat ma khong mo app thi khong ghi`() {
        recorder.start()
        recorder.opened(game)
        // Mở app rồi về ngay, sau đó tắt màn hình
        assertTrue(recorder.finish().isEmpty())
        recorder.start()
        idleMainLooper(30, TimeUnit.SECONDS)
        assertEquals(0, perf.loads)
        assertTrue(recorder.finish().isEmpty())
    }

    @Test
    fun `lan dung ngan van ve lien, cho may chan thi dut`() {
        fun curve(length: Long, samples: List<Long>) = sessions(
            samples.map { LoadSample(it, Load(50, null)) },
            listOf(AppEvent(0, game), AppEvent(length, null)),
        ).single().curve(Metric.Cpu)

        // Mỗi mẫu trễ một chút như khi đo thật
        fun every3s(from: Long, to: Long) = (from..to step 3_040).toList()
        for (seconds in listOf(12L, 30L, 60L, 179L, 185L, 600L)) {
            val curve = curve(seconds * 1000, every3s(700, seconds * 1000 - 1))
            assertTrue("$seconds giây", curve.none { it == null })
            assertTrue("$seconds giây", curve.size >= minOf(60, seconds.toInt() / 4))
        }
        assertEquals("Ngừng 20 giây", 1, curve(60_000, every3s(0, 20_000) + every3s(40_000, 59_000)).count { it == null })
        assertEquals("Ngừng 2 phút", 1, curve(600_000, every3s(0, 200_000) + every3s(320_000, 599_000)).count { it == null })
        assertTrue(curve(60_000, every3s(0, 59_000)).none { it?.percent != 50 })
    }

    @Test
    fun `chi tinh khi man hinh sang va da mo khoa`() {
        val context = RuntimeEnvironment.getApplication()
        val keyguard = shadowOf(context.getSystemService(KeyguardManager::class.java))
        shadowOf(context.getSystemService(PowerManager::class.java)).turnScreenOn(true)
        val seen = mutableListOf<Boolean>()
        fun send(action: String) {
            context.sendBroadcast(Intent(action))
            idleMainLooper()
        }
        val before = shadowOf(context).registeredReceivers.size
        val job = scope.launch { deviceInUse(context).collect { seen += it } }
        idleMainLooper()
        send(Intent.ACTION_SCREEN_OFF)
        send(Intent.ACTION_SCREEN_ON)
        assertEquals("Máy không khóa", listOf(true, false, true), seen)

        keyguard.setKeyguardLocked(true)
        send(Intent.ACTION_SCREEN_OFF)
        send(Intent.ACTION_SCREEN_ON)
        send(Intent.ACTION_SCREEN_OFF)
        assertEquals("Chỉ xem màn khóa thì không tính", listOf(true, false, true, false), seen)
        send(Intent.ACTION_SCREEN_ON)
        send(Intent.ACTION_USER_PRESENT)
        assertEquals(listOf(true, false, true, false, true), seen)

        job.cancel()
        idleMainLooper()
        assertEquals("Ngừng ghi thì bỏ theo dõi", before, shadowOf(context).registeredReceivers.size)
    }
}
