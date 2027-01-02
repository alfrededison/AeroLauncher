package com.alfrededison.aerolauncher

import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.alfrededison.aerolauncher.ui.Grip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Cửa sổ trượt thêm [by] so với lúc đặt tay. */
internal fun Grip.slide(by: Offset) {
    for ((action, shift) in listOf(MotionEvent.ACTION_DOWN to Offset.Zero, MotionEvent.ACTION_MOVE to by)) {
        val event = MotionEvent.obtain(0, 0, action, 500f, 500f, 0)
        event.offsetLocation(shift.x, shift.y)
        steady(event)
        assertEquals("Chạm vẫn đứng yên", 500f, event.x, .01f)
        event.recycle()
    }
    assertEquals(by, drift)
}

/** Cửa sổ trượt đi trong lúc ngón tay đang đặt: thứ được kéo vẫn phải nằm đúng dưới ngón tay. */
class GripTest : AeroScreenBase() {
    private val slid = Offset(60f, 0f)

    private fun slide() = compose.runOnUiThread { model.grip.slide(slid) }

    @Test
    fun `keo icon`() {
        press(cell(0, 0))
        slide()
        compose.onRoot().performTouchInput { moveTo(cell(0, 2)) }
        assertEquals(cell(0, 2) + slid, model.lift?.finger)
        compose.onRoot().performTouchInput { moveTo(cell(0, 4)) }
        assertEquals(cell(0, 4) + slid, model.lift?.finger)
        compose.onRoot().performTouchInput { cancel() }
    }

    @Test
    fun `keo chong app trong bang sap xep`() {
        openSort()
        press(center("Be"))
        slide()
        val to = center("Tiki")
        compose.onRoot().performTouchInput { moveTo(to) }
        assertEquals(to + slid, model.sort.finger)
        compose.onRoot().performTouchInput { cancel() }
    }

    @Test
    fun `keo doi thu tu desktop`() {
        compose.runOnUiThread { model.toggleOverview() }
        compose.waitForIdle()
        val thumb = compose.onNodeWithContentDescription("Mở desktop Chính")
        val before = thumb.getBoundsInRoot().left
        slide()
        thumb.performTouchInput {
            down(center)
            moveBy(Offset(20.dp(), 0f))
        }
        compose.waitForIdle()
        assertEquals(before.toPx() + 20.dp() + slid.x, thumb.getBoundsInRoot().left.toPx(), 2f)
        thumb.performTouchInput { cancel() }
    }

    @Test
    fun `keo thanh truot trong cai dat`() {
        compose.runOnUiThread { model.openSettings() }
        val slider = compose.onNodeWithContentDescription("Độ trong")
        fun drag(from: Offset, whileDown: () -> Unit = {}): Int {
            slider.performTouchInput { down(from) }
            whileDown()
            slider.performTouchInput {
                moveBy(Offset(20.dp(), 0f))
                moveBy(Offset(10.dp(), 0f))
                up()
            }
            compose.waitForIdle()
            return model.settings.glass.clear
        }
        val at = Offset(40.dp(), 60f)
        val still = drag(at)
        val expected = drag(at + slid)
        assertNotEquals(still, expected)
        assertEquals(expected, drag(at, ::slide))
    }
}
