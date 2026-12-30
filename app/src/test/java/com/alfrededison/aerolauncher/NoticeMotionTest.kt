package com.alfrededison.aerolauncher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.alfrededison.aerolauncher.glass.BackdropPose
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.model.Notice
import com.alfrededison.aerolauncher.model.NoticeMark
import com.alfrededison.aerolauncher.ui.NoticeHost
import com.alfrededison.aerolauncher.ui.PanelBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Máy tắt hiệu ứng trong cài đặt thì thông báo hiện và ẩn ngay, không trượt và không có ánh sáng chạy. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoticeMotionTest {
    private var scale = 0f

    @get:Rule
    val compose = createComposeRule(object : MotionDurationScale {
        override val scaleFactor get() = scale
    })
    private var notice by mutableStateOf<Notice?>(null)

    @Test
    fun `tat hieu ung thi khong truot`() {
        assertEquals("Đứng yên ngay từ đầu", 1, lefts().size)
        assertEquals("Không có ánh sáng chạy", 1, looks())
    }

    @Test
    fun `bat hieu ung thi truot vao tu ben phai va co anh sang chay`() {
        scale = 1f
        val lefts = lefts()
        assertTrue("$lefts", lefts.size > 5 && lefts == lefts.sortedDescending())
        assertTrue(looks() > 5)
    }

    /** Những vị trí khác nhau của thông báo qua từng khung hình, từ lúc hiện. */
    private fun lefts(): List<Float> {
        val backdrop = PanelBackdrop(null) { BackdropPose(it) }
        compose.setContent { NoticeHost(notice, backdrop, GlassStyle(), 24.dp, {}, {}) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        notice = Notice("Xong", NoticeMark.Done)
        // Đồng hồ không tự chạy thì phải tự báo cho Compose biết trạng thái đã đổi
        Snapshot.sendApplyNotifications()
        val shown = compose.onAllNodesWithText("Xong")
        compose.mainClock.advanceTimeUntil { shown.fetchSemanticsNodes().isNotEmpty() }
        return List(20) {
            compose.mainClock.advanceTimeByFrame()
            shown.fetchSemanticsNodes().single().positionInRoot.x
        }.distinct()
    }

    /** Số hình khác nhau của thông báo trong một giây sau khi đã đứng yên. */
    private fun looks() = List(10) {
        compose.mainClock.advanceTimeBy(100)
        val image = compose.onRoot().captureToImage()
        IntArray(image.width * image.height).also(image::readPixels).contentHashCode()
    }.distinct().size
}
