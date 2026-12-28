package com.alfrededison.aerolauncher.glass

import androidx.compose.ui.graphics.Color
import com.alfrededison.aerolauncher.design.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    @Test
    fun `nen toi thi giu nguyen, nen sang thi phu dam hon`() {
        val tint = Tokens.Glass.tint
        assertEquals(0f, tintAlphaFor(.18f, tint), 0f)
        val some = tintAlphaFor(.24f, tint)
        val more = tintAlphaFor(.8f, tint)
        assertTrue("$some, $more", some > 0f && more > some && more < 1f)
        assertEquals(more, GlassStyle(minTintAlpha = more).tintColor(GlassSurface.Widget).alpha, .01f)
    }

    @Test
    fun `bo qua muoi phan tram sang nhat`() {
        fun pixels(white: Int) = IntArray(1000) { if (it < white) -1 else 0xFF000000.toInt() }
        assertEquals(0f, brightAreas(pixels(50)), 1e-4f)
        assertEquals(1f, brightAreas(pixels(200)), 1e-4f)
        assertEquals(1f, brightAreas(intArrayOf(Color.White.value.toInt() or -1)), 1e-4f)
    }
}
