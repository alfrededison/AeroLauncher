package com.alfrededison.aerolauncher

import android.app.KeyguardManager
import com.alfrededison.aerolauncher.model.Panel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBiometricPrompt
import org.robolectric.shadows.ShadowLooper.idleMainLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MainActivityTest {
    private val app = RuntimeEnvironment.getApplication() as AeroApp
    private val controller = Robolectric.buildActivity(MainActivity::class.java)
    private val activity get() = controller.get()

    private fun lock(secure: Boolean) = shadowOf(app.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(secure)

    private fun succeed() {
        ShadowBiometricPrompt.authenticateCurrentSessionSuccessfully()
        idleMainLooper()
    }

    @Test
    fun `mo khoa moi thay lich su, roi launcher la khoa lai`() {
        controller.setup()
        lock(false)
        assertFalse("Máy chưa có khóa màn hình", activity.unlock())
        lock(true)
        assertTrue(activity.unlock())
        idleMainLooper()
        assertNull(app.model.panel)
        succeed()
        assertEquals(Panel.History, app.model.panel)

        controller.pause().stop()
        assertNull(app.model.panel)
    }

    @Test
    fun `mo khoa xong khi da roi launcher thi khong hien lich su`() {
        controller.setup()
        lock(true)
        activity.unlock()
        // Vừa nhận vân tay thì tắt màn hình: kết quả đã nằm trong hàng đợi, tới sau onStop
        ShadowBiometricPrompt.authenticateCurrentSessionSuccessfully()
        controller.pause().stop()
        idleMainLooper()
        assertNull(app.model.panel)
        controller.restart().resume()
        idleMainLooper()
        assertNull(app.model.panel)

        activity.unlock()
        succeed()
        assertEquals("Lần sau vẫn mở khóa được", Panel.History, app.model.panel)
    }
}
