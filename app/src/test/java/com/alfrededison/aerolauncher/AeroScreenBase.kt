package com.alfrededison.aerolauncher

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.alfrededison.aerolauncher.history.NotificationHistory
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.model.Panel
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * Dựng màn hình ở đúng khung thiết kế 412 x 869 dp, 3x, trên cả hai đời Android của máy thử.
 * Bài thử chia ra nhiều class theo từng phần của màn hình, vì Gradle chỉ chạy song song được giữa các class.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31, 33], qualifiers = "vi-w412dp-h869dp-480dpi")
abstract class AeroScreenBase {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    protected val catalog = FakeCatalog()
    protected val widgets = FakeWidgets()
    protected val badges = FakeBadges()
    protected var now = 0L
    protected var fontScale by mutableFloatStateOf(1f)
    private val files = CoroutineScope(Dispatchers.IO)
    private val scope = CoroutineScope(Dispatchers.Main)
    protected lateinit var history: NotificationHistory
    protected lateinit var model: LauncherModel
    protected val start get() = compose.onNodeWithContentDescription("Mở danh sách app")

    @Before
    fun setUp() {
        now = System.currentTimeMillis()
        val store = Sample.store(compose.activity, files)
        runBlocking {
            store.saveLayout(Sample.layout)
            store.saveUsages(Sample.usages(now))
        }
        history = NotificationHistory(Sample.historyDao(compose.activity), store, scope) { now }
        model = LauncherModel(compose.activity, catalog, widgets, badges, history, store, scope) { now }
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) { AeroScreen(model, Dispatchers.Unconfined) }
        }
        waitFor { model.ready }
        compose.waitForIdle()
    }

    @After
    fun tearDown() {
        scope.cancel()
        files.cancel()
    }

    // Trợ giúp

    protected fun textLayout(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNode(hasText(text) and !hasClickAction(), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    protected fun endsInDots(text: String) = textLayout(text).run { isLineEllipsized(lineCount - 1) }

    protected fun top(text: String) = compose.onNodeWithText(text).getBoundsInRoot().top

    protected fun leftOf(letter: Char) = letter(letter).getBoundsInRoot().left

    protected val unsure = listOf(
        "Be", "CapCut", "Claude", "Đồng hồ", "File của bạn", "Ghi chú", "Lazada", "Máy tính", "Thời tiết", "Tiki", "Vietmap",
    )

    protected fun openSort(unsure: Collection<String> = this.unsure) {
        compose.runOnUiThread {
            catalog.apps.value = Sample.apps(unsure = unsure)
            model.openSort()
        }
        compose.waitForIdle()
    }

    protected fun left(name: String) = compose.onNodeWithText(name).getBoundsInRoot().left

    protected fun Int.dp() = this * DENSITY
    protected fun androidx.compose.ui.unit.Dp.toPx() = value * DENSITY

    /** Giữa một ô icon trên lưới. */
    protected fun cell(column: Int, halfRow: Int) = Offset((6 + column * 100 + 50).dp(), (42 + halfRow * 52 + 40).dp())

    protected fun item(app: String) = model.layout.items.first { it.app == Sample.key(app) }

    protected fun tab(name: String) = compose.onNode(
        hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab),
    )

    protected fun letter(letter: Char) = compose.onNode(hasText("$letter") and hasClickAction())

    protected fun center(text: String) = center(compose.onNodeWithText(text).getBoundsInRoot())

    protected fun center(it: DpRect) = Offset((it.left + it.right).toPx() / 2, (it.top + it.bottom).toPx() / 2)

    /** Đi từng khung hình, để màn hình kịp vẽ lại giữa các khung như trên máy thật. */
    protected fun frames(count: Int) = repeat(count) {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    /** Đặt tay và giữ đủ lâu, chưa nhấc. */
    protected fun press(at: Offset) {
        compose.onRoot().performTouchInput { down(at) }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    protected fun swipe(end: TouchInjectionScope.() -> Unit = { up() }, drag: TouchInjectionScope.() -> Unit) {
        compose.onRoot().performTouchInput {
            down(Offset(centerX, 700.dp()))
            drag()
            end()
        }
        compose.waitForIdle()
    }

    protected fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** Chờ cả việc đọc và ghi ở luồng khác. */
    protected fun waitFor(done: () -> Boolean) = compose.waitUntil(5_000) {
        ShadowLooper.idleMainLooper()
        done()
    }

    protected fun assertMenu(open: Boolean) {
        compose.waitForIdle()
        assertEquals(open, model.panel is Panel.Start)
        assertEquals(open, compose.onAllNodesWithText("A").fetchSemanticsNodes().isNotEmpty())
        start.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, if (open) "Đang mở" else "Đang đóng"))
    }

    protected fun capture(name: String): Bitmap {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        var result = -1
        compose.runOnUiThread {
            PixelCopy.request(compose.activity.window, bitmap, { result = it }, Handler(Looper.getMainLooper()))
        }
        compose.waitForIdle()
        ShadowLooper.idleMainLooper()
        assertEquals(PixelCopy.SUCCESS, result)
        val directory = File("build/screenshots").apply { mkdirs() }
        File(directory, "$name-api${android.os.Build.VERSION.SDK_INT}.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return bitmap
    }

    private companion object {
        const val DENSITY = 3f
    }
}
