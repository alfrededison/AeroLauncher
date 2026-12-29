package com.alfrededison.aerolauncher

import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.alfrededison.aerolauncher.apps.PinnedShortcut
import com.alfrededison.aerolauncher.glass.GlassStyle
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Hộp hỏi khi app khác xin thêm lối tắt. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "vi-w412dp-h869dp-480dpi")
class AddShortcutTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Hệ thống tìm màn hình này để biết launcher có nhận lối tắt không. Thiếu thì app khác không cho thêm. */
    @Test
    fun `khai bao voi he thong la nhan loi tat`() {
        val intent = Intent(LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT).setPackage(compose.activity.packageName)
        val found = compose.activity.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.name }
        assertEquals(listOf(AddShortcutActivity::class.java.name), found)
    }

    @Test
    fun `hien ten loi tat, app chu va hai nut`() {
        var added = 0
        var cancelled = 0
        val icon = Sample.apps().first { it.label == "Chrome" }.icon
        compose.setContent {
            AddShortcutDialog(PinnedShortcut("Trình quản lý mật khẩu", icon), "Chrome", GlassStyle(), { cancelled++ }) { added++ }
        }
        compose.onNodeWithText("Trình quản lý mật khẩu").assertIsDisplayed()
        compose.onNodeWithText("Chrome").assertIsDisplayed()
        capture()
        compose.onNodeWithText("Thêm").performClick()
        assertEquals(1, added)
        compose.onNodeWithText("Hủy").performClick()
        compose.onNodeWithText("Chrome").performTouchInput { click() }
        assertEquals("Chạm trong hộp thì không đóng", 1, cancelled)
        compose.onRoot().performTouchInput { click(Offset(centerX, 60f)) }
        assertEquals(2, cancelled)
        assertEquals(1, added)
    }

    private fun capture() {
        compose.waitForIdle()
        val window = compose.activity.window
        val bitmap = Bitmap.createBitmap(window.decorView.width, window.decorView.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { PixelCopy.request(window, bitmap, {}, Handler(Looper.getMainLooper())) }
        compose.waitForIdle()
        ShadowLooper.idleMainLooper()
        val directory = File("build/screenshots").apply { mkdirs() }
        File(directory, "20-them-loi-tat.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
