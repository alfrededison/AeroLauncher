package com.alfrededison.aerolauncher

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chọn desktop mặc định trong màn hình xem tất cả desktop. */
class HomeDesktopScreenTest : AeroScreenBase() {
    @Test
    fun `chon desktop mac dinh`() {
        compose.onNodeWithContentDescription("Xem tất cả desktop").performClick()
        compose.waitForIdle()
        fun home(name: String) = compose.onNodeWithContentDescription("Đặt $name làm desktop mặc định")
        home("Chính").assertIsSelected()
        home("Giải trí").assertIsNotSelected().performClick()
        compose.waitForIdle()
        home("Giải trí").assertIsSelected()
        home("Chính").assertIsNotSelected()
        assertTrue("Chọn thì vẫn ở màn hình này", model.overview)
        capture("23-desktop-mac-dinh")
        compose.runOnUiThread { repeat(6) { model.addDesktop() } }
        compose.waitForIdle()
        capture("23b-chin-desktop")
        compose.onNodeWithText("Xong").performClick()
        compose.runOnUiThread { model.home() }
        compose.waitForIdle()
        assertEquals(2, model.desktop.page)
    }
}
