package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.history.NotificationHistory
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.Desktop
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.layout.Layout
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.perf.Metric
import com.alfrededison.aerolauncher.perf.PerfReading
import com.alfrededison.aerolauncher.perf.Performance
import java.util.concurrent.TimeUnit
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * Dựng launcher chỉ có widget Hiệu năng, để so với `design/screens/18` tới `35`.
 * Bài thử chia ra nhiều class vì Gradle chỉ chạy song song được giữa các class.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31, 33], qualifiers = "vi-w412dp-h869dp-480dpi")
abstract class PerformanceScreenBase {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    protected val catalog = FakeCatalog()
    protected val perf = FakePerf()
    protected val performance = Performance(perf)
    private val files = CoroutineScope(Dispatchers.IO)
    private val scope = CoroutineScope(Dispatchers.Main)
    protected lateinit var model: LauncherModel
    protected var fontScale by mutableFloatStateOf(1f)
    protected lateinit var measurer: TextMeasurer

    @After
    fun tearDown() {
        scope.cancel()
        files.cancel()
    }

    protected fun widget(id: Long, column: Int, row: Int, width: Int, height: Int) = DesktopItem(
        id,
        PAGE,
        Cell(column, row, width, height),
        ItemContent.Widget(AppKey("com.alfrededison.aerolauncher", "builtin.performance", 0), null),
    )

    protected val allSizes = listOf(
        widget(1, 0, 0, 4, 4),
        widget(2, 0, 4, 3, 4),
        widget(3, 0, 8, 4, 2),
        widget(4, 0, 10, 2, 3),
        widget(5, 2, 10, 2, 2),
    )

    /** Mở launcher chỉ có [items], rồi đo trong [seconds] giây. */
    protected fun show(items: List<DesktopItem>, seconds: Int = 3, reading: (Int) -> PerfReading = { Sample.reading() }) {
        perf.next = reading
        val now = System.currentTimeMillis()
        val store = Sample.store(compose.activity, files)
        runBlocking {
            store.saveLayout(Layout(listOf(Desktop(PAGE, "Máy"), Desktop(20, "Khác")), items, emptyList()))
            store.saveUsages(Sample.usages(now))
        }
        val history = NotificationHistory(Sample.historyDao(compose.activity), store, scope) { now }
        model = LauncherModel(compose.activity, catalog, FakeWidgets(), FakeBadges(), history, store, scope, performance) { now }
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                measurer = rememberTextMeasurer()
                AeroScreen(model, Dispatchers.Unconfined)
            }
        }
        compose.waitUntil(5_000) {
            ShadowLooper.idleMainLooper()
            model.ready
        }
        wait(seconds)
    }

    protected fun wait(seconds: Int) = repeat(seconds) {
        // Đồng hồ của máy và đồng hồ của Compose chạy riêng, phải đẩy cả hai
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
    }

    protected fun capture(name: String): Bitmap = compose.capture(name)

    protected fun open(metric: Metric) {
        compose.runOnUiThread { model.openPerformance(metric) }
        compose.waitForIdle()
    }

    protected fun wave(index: Int, middle: Int, reach: Int) = middle + (sin(index * .9) * reach).toInt()

    protected fun Bitmap.whiteIn(place: Rect) = (place.top.toInt() until place.bottom.toInt()).sumOf { y ->
        (place.left.toInt() until place.right.toInt()).count { x -> getPixel(x, y).isWhite }
    }

    /** Số điểm trắng của [text] khi vẽ đủ bằng [style], mặc định là kiểu chữ của giá trị. */
    protected fun whiteOf(text: String, style: TextStyle = AeroText.rowStrong): Int {
        val layout = measurer.measure(text, style)
        val image = ImageBitmap(layout.size.width, layout.size.height)
        TextPainter.paint(Canvas(image), layout)
        val pixels = image.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        return (0 until pixels.height).sumOf { y -> (0 until pixels.width).count { x -> pixels.getPixel(x, y).isWhite } }
    }

    private val Int.isWhite get() = Color.alpha(this) > 245 && Color.red(this) > 245 && Color.green(this) > 245 && Color.blue(this) > 245

    protected fun choose(chosen: Set<Metric>) {
        compose.runOnUiThread { model.change(model.settings.copy(perfHidden = Metric.entries.toSet() - chosen)) }
        compose.waitForIdle()
    }

    /** Chữ sáng ngoài cùng bên phải thấp như dấu chấm. */
    protected fun Bitmap.endsInDots(place: Rect): Boolean {
        fun rows(x: Int) = (place.top.toInt() until place.bottom.toInt()).filter { y ->
            getPixel(x, y).let { Color.red(it) > 205 && Color.green(it) > 205 && Color.blue(it) > 215 }
        }
        val last = (place.left.toInt() until place.right.toInt()).last { rows(it).isNotEmpty() }
        val seen = (last - 4.dp().toInt()..last).flatMap(::rows)
        return seen.max() - seen.min() < 4.dp()
    }

    /** Các hàng có nét chấm than của hình cảnh báo. */
    protected fun Bitmap.marksIn(place: Rect): List<Int> {
        val color = Tokens.Performance.iconMark.toArgb()
        return (place.top.toInt() until place.bottom.toInt()).filter { y ->
            (place.left.toInt() until place.right.toInt()).any { x -> getPixel(x, y) == color }
        }
    }

    protected fun Int.dp() = this * 3f
    protected fun Float.dp() = this * 3f

    private companion object {
        const val PAGE = 10L
    }
}
