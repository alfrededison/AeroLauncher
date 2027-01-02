package com.alfrededison.aerolauncher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Hình nét trắng dùng trong giao diện, chép nguyên từ Main.dc.html. */
object Glyphs {
    const val VIEWPORT = 24f

    /** Đồng hồ, icon của launcher trong bảng thêm widget. */
    const val GAUGE = "M4.5 17a8.5 8.5 0 1 1 15 0M12 14l4-5M12 15.2h.01"
    const val GAUGE_STROKE = 1.85f

    // Menu khi giữ
    val widget = menu("M4 4h7v7H4zM13 4h7v4h-7zM13 11h7v9h-7zM4 14h7v6H4z")
    val plus = menu("M12 5v14M5 12h14")
    val move = menu("M12 3v18M3 12h18M9 6l3-3 3 3M9 18l3 3 3-3M6 9l-3 3 3 3M18 9l3 3-3 3")
    val tune = menu("M3 8h18M3 16h18M9 5v6M15 13v6")
    val pin = menu("M9 3h6l-1 6 3 4H7l3-4zM12 13v8")
    val unpin = menu("M4 4l16 16M9 3h6l-1 6 3 4H7l3-4z")
    val tag = menu("M4 4h8l8 8-8 8-8-8zM8 8h.01")
    val info = menu("M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 11v5M12 8h.01")
    val trash = menu("M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13")
    val go = menu("M5 12h13M13 6l6 6-6 6")
    val back = menu("M19 12H6M11 6l-6 6 6 6")
    val history = menu("M3.5 12a8.5 8.5 0 1 0 2.6-6.1L3.5 8.5M3.5 4v4.5H8M12 7.5V12l3 2")
    val rename = menu("M4 20l1-4.5L15.5 5l3.5 3.5L8.5 19zM13 7.5l3.5 3.5")
    val takeOut = menu("M4 12v8h16v-8M12 15V4M8 8l4-4 4 4")
    val desktops = menu("M3 5h18v11H3zM9 20h6M12 16v4")

    // Nút không tô nền
    val barWidget = line("M4 4h7v7H4zM13 4h7v4h-7zM13 11h7v9h-7zM4 14h7v6H4z", 1.7f)
    val barPlus = line("M12 5v14M5 12h14", 1.7f)
    val barPin = line("M9 3h6l-1 6 3 4H7l3-4zM12 13v8", 1.7f)
    val barTrash = line("M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13", 1.7f)
    val barUndo = line("M9 14L4 9l5-5M4 9h10.5a5.5 5.5 0 0 1 0 11H11", 1.7f)
    val add = line("M12 5v14M5 12h14", 1.6f)
    val close = line("M6 6l12 12M18 6L6 18", 2f)
    val remove = line("M6 6l12 12M18 6L6 18", 2.2f)
    val edit = line("M4 20l1-4.5L15.5 5l3.5 3.5L8.5 19zM13 7.5l3.5 3.5", 2f)
    val home = line("M4 11.5L12 4.5l8 7M6.5 9.8V19.5h11V9.8", 2.1f)
    val up = line("M6 14l6-6 6 6", 1.9f)
    val search = line("M10.5 17a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13zM15.5 15.5L21 21", 1.8f)
    val backspace = line("M8 5h13v14H8l-6-7zM12 9.5l5 5M17 9.5l-5 5", 1.7f)

    val done = line("M5 12.5l4.8 4.8L19.5 7", 2.4f)
    val warning = menu("M12 4l9.5 16.5h-19zM12 10v4.5M12 17.4h.01")

    val sliders = glyph(
        1.7f,
        "M3 8h7.5M18 8h3M3 16h3M13.5 16H21" to 0f,
        "M17.25 8a3 3 0 1 1-6 0a3 3 0 1 1 6 0z" to .3f,
        "M12.75 16a3 3 0 1 1-6 0a3 3 0 1 1 6 0z" to .3f,
    )
    val taskView = glyph(1.6f, "M8 8V4.5h12.5v11H17" to 0f, "M3.5 8.5h13v11h-13z" to .25f)

    private fun menu(path: String) = glyph(1.6f, path to .3f)
    private fun line(path: String, stroke: Float) = glyph(stroke, path to 0f)

    private fun glyph(stroke: Float, vararg paths: Pair<String, Float>): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = VIEWPORT, viewportHeight = VIEWPORT).apply {
            for ((path, fill) in paths) {
                addPath(
                    PathParser().parsePathString(path).toNodes(),
                    fill = if (fill > 0) SolidColor(Color.White.copy(alpha = fill)) else null,
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = stroke,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}

/** Chỉ để trang trí. Tên của nút đặt ở nút bao ngoài. */
@Composable
fun Glyph(glyph: ImageVector, size: Dp, modifier: Modifier = Modifier, tint: Color = Color.White) {
    Image(glyph, contentDescription = null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}
