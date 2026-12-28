package com.alfrededison.aerolauncher.desktop

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DesktopStateTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `keo tiep khi trang con dang truot thi di tu cho dang dung`() {
        val state = DesktopState(pageCount = 3)
        compose.setContent { state.Settle() }
        compose.mainClock.autoAdvance = false

        change { state.settle(1) }
        // Vài khung hình đầu để dựng lại rồi hiệu ứng mới bắt đầu
        compose.mainClock.advanceTimeUntil { state.position > 0f }
        compose.mainClock.advanceTimeBy(60)
        val caught = state.position
        assertTrue("Đang trượt dở: $caught", caught > 0f && caught < 1f)

        change {
            state.drag(state.startDrag(), 0f)
            assertEquals(caught, state.position, 1e-5f)
        }
        compose.mainClock.advanceTimeBy(500)
        assertEquals("Đang giữ tay thì đứng yên", caught, state.position, 1e-5f)
        change { state.settle(2) }
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(2f, state.position, 0f)
    }

    /** Đồng hồ không tự chạy thì phải tự báo cho Compose biết trạng thái đã đổi. */
    private fun change(action: () -> Unit) {
        action()
        Snapshot.sendApplyNotifications()
    }

    @Test
    fun `them va xoa trang khong truot tu cho cu`() {
        val state = DesktopState(pageCount = 3)
        state.jump(3, 2)
        assertEquals(1f, state.wallpaperProgress, 0f)
        state.jump(2, 5)
        assertEquals(1, state.page)
        assertEquals(1f, state.position, 0f)
        state.jump(1, 0)
        assertEquals("Một trang thì hình nền đứng yên", 0f, state.wallpaperProgress, 0f)
    }
}
