package com.alfrededison.aerolauncher.perf

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.os.SystemClock
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.AppKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Ghi CPU và GPU trong lúc dùng app mở từ launcher. Launcher lúc đó ở nền, không giữ máy thức và không có thông báo nào.
 * Chỉ biết app do launcher mở: chuyển app qua màn Gần đây thì phần sau vẫn tính cho app đầu.
 * Mọi hàm gọi trên luồng chính.
 */
class SessionRecorder(
    private val source: PerfSource,
    private val inUse: Flow<Boolean>,
    private val scope: CoroutineScope,
    private val now: () -> Long = SystemClock::elapsedRealtime,
    /** Giờ trên đồng hồ, chỉ dùng để ghi giờ mở và giờ thoát. */
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var opened: AppEvent? = null
    private var job: Job? = null
    private val events = mutableListOf<AppEvent>()
    private val samples = mutableListOf<LoadSample>()

    /** Launcher vừa mở [app]. Chưa ghi gì cho tới khi launcher khuất hẳn. */
    fun opened(app: AppKey) {
        opened = AppEvent(now(), app)
    }

    /** Bắt đầu ghi cho app vừa mở. Launcher khuất vì lý do khác, như tắt màn hình, thì không ghi. */
    fun start() {
        val first = opened ?: return
        if (job != null) return
        events += first
        job = scope.launch {
            inUse.collectLatest { on ->
                // Tắt màn hình là hết một lần dùng, để giờ nằm trong túi hay lúc xem màn khóa không tính là đang dùng app
                val next = first.app.takeIf { on }
                if (events.last().app != next) events += AppEvent(now(), next)
                while (on) {
                    val from = now()
                    samples += LoadSample(from, source.load())
                    delay(Tokens.Performance.SESSION_SAMPLE_MS - (now() - from))
                }
            }
        }
    }

    /** Launcher hiện lại. Trả về những lần dùng vừa ghi được, theo thời gian. */
    fun finish(): List<Session> {
        opened = null
        val running = job ?: return emptyList()
        running.cancel()
        job = null
        events += AppEvent(now(), null)
        val shift = clock() - now()
        val done = sessions(samples, events).map { it.copy(from = it.from + shift, to = it.to + shift) }
        events.clear()
        samples.clear()
        return done
    }
}

/** Màn hình đang sáng và đã mở khóa. */
fun deviceInUse(context: Context): Flow<Boolean> = callbackFlow {
    val keyguard = context.getSystemService(KeyguardManager::class.java)
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(
                when (intent.action) {
                    Intent.ACTION_USER_PRESENT -> true
                    // Máy không đặt khóa, hoặc bật lại trước khi kịp khóa, thì không có USER_PRESENT
                    Intent.ACTION_SCREEN_ON -> !keyguard.isKeyguardLocked
                    else -> false
                },
            )
        }
    }
    context.registerReceiver(
        receiver,
        IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        },
    )
    trySend(context.getSystemService(PowerManager::class.java).isInteractive && !keyguard.isKeyguardLocked)
    awaitClose { context.unregisterReceiver(receiver) }
}.conflate().distinctUntilChanged()
