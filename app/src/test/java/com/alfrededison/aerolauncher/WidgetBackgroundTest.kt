package com.alfrededison.aerolauncher

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.View.MeasureSpec.EXACTLY
import android.view.View.MeasureSpec.makeMeasureSpec
import android.widget.FrameLayout
import android.widget.TextView
import com.alfrededison.aerolauncher.widgets.paintsBackground
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31, 33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetBackgroundTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun widget(width: Int, height: Int, background: Int?, margin: Int = 0): View {
        val text = TextView(context).apply {
            text = "10:15"
            textSize = 48f
            setTextColor(Color.WHITE)
        }
        val plate = FrameLayout(context).apply {
            if (background != null) {
                this.background = GradientDrawable().apply {
                    setColor(background)
                    cornerRadius = 80f
                }
            }
            addView(text)
        }
        return FrameLayout(context).apply {
            setPadding(margin, margin, margin, margin)
            addView(plate)
            measure(makeMeasureSpec(width, EXACTLY), makeMeasureSpec(height, EXACTLY))
            layout(0, 0, width, height)
        }
    }

    @Test
    fun `nhan ra widget tu to nen`() {
        assertTrue(widget(660, 450, 0xFF202020.toInt()).paintsBackground())
        assertTrue("Dẹt, bo tròn hai đầu", widget(430, 92, 0xFF202020.toInt()).paintsBackground())
        assertTrue("Có lề quanh nền", widget(430, 690, 0xFF202020.toInt(), margin = 40).paintsBackground())
        assertTrue("Nền nửa trong", widget(660, 450, 0x80FFFFFF.toInt()).paintsBackground())
    }

    @Test
    fun `chu tren nen trong suot thi khong phai nen`() {
        assertFalse(widget(660, 450, null).paintsBackground())
        assertFalse(widget(660, 200, null).paintsBackground())
        assertFalse(widget(660, 450, 0x14FFFFFF).paintsBackground())
    }
}
