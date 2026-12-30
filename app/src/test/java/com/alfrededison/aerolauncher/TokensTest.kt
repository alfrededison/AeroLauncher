package com.alfrededison.aerolauncher

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import com.alfrededison.aerolauncher.data.LetterOrder
import com.alfrededison.aerolauncher.design.Stop
import com.alfrededison.aerolauncher.design.TaskbarSize
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.glass.GlassSurface
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Số trong code phải khớp với `design/tokens.json`. */
class TokensTest {
    private val json = JSONObject(File("../design/tokens.json").readText())
    private val style = GlassStyle()

    @Test
    fun `mau chu va mau nen`() {
        val color = json.getJSONObject("color")
        assertColor(color.getString("text"), 1.0, Tokens.Palette.text)
        assertColor(color.getString("textOnLight"), 1.0, Tokens.Palette.textOnLight)
        assertColor(color.getString("wallpaperFallback"), 1.0, Tokens.Palette.wallpaperFallback)
        val colors = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/values/colors.xml")).getElementsByTagName("color")
        assertEquals(color.getString("wallpaperFallback"), colors.item(0).textContent)
    }

    @Test
    fun `kinh o muc mac dinh`() {
        val glass = json.getJSONObject("glass")
        assertEquals(glass.getDouble("saturation"), Tokens.Glass.SATURATION.toDouble(), EPSILON)
        for ((key, surface) in listOf(
            "widget" to GlassSurface.Widget,
            "taskbar" to GlassSurface.Taskbar,
            "startMenu" to GlassSurface.StartMenu,
        )) {
            val expected = glass.getJSONObject(key)
            assertEquals(key, expected.getInt("blur"), style.blurDp(surface))
            assertColor(glass.getString("tint"), expected.getDouble("tintAlpha"), style.tintColor(surface))
            assertEquals(expected.getDouble("spectrumAngle"), Tokens.Glass.SPECTRUM_ANGLE.toDouble(), EPSILON)
            assertStops(expected.getJSONArray("spectrum"), null, style.spectrumStops(surface))
        }
        val streak = glass.getJSONObject("streak")
        assertEquals(streak.getDouble("angle"), Tokens.Glass.STREAK_ANGLE.toDouble(), EPSILON)
        assertStops(streak.getJSONArray("stops"), streak.getString("color"), style.streakStops())
        glass.getJSONObject("startMenu").getJSONObject("desktopScrim").let {
            assertColor(it.getString("color"), it.getDouble("alpha"), Tokens.Glass.desktopScrim)
        }
        assertEquals(
            glass.getJSONObject("startMenu").getDouble("listPaneWhiteAlpha"),
            Tokens.Control.paneFill.alpha.toDouble(),
            ALPHA_EPSILON,
        )
        val border = glass.getJSONObject("border")
        for ((key, color) in listOf(
            "inner" to Tokens.Glass.borderInner,
            "innerTopHighlight" to Tokens.Glass.borderInnerTop,
            "outer" to Tokens.Glass.borderOuter,
        )) {
            val expected = border.getJSONObject(key)
            assertColor(expected.getString("color"), expected.getDouble("alpha"), color)
            assertDp(expected, "width", Tokens.Glass.borderWidth)
        }
    }

    @Test
    fun `kich thuoc`() {
        val radius = json.getJSONObject("radius")
        assertDp(radius, "widget", Tokens.Radius.widget)
        assertDp(radius, "startMenuTop", Tokens.Radius.startMenuTop)
        assertDp(radius, "button", Tokens.Radius.button)
        assertDp(radius, "listPane", Tokens.Radius.listPane)

        val desktop = json.getJSONObject("desktop")
        assertDp(desktop, "wallpaperParallax", Tokens.Desktop.wallpaperParallax)
        val indicator = desktop.getJSONObject("pageIndicator")
        assertDp(indicator, "height", Tokens.Desktop.indicatorHeight)
        assertDp(indicator, "active", Tokens.Desktop.indicatorActive)
        assertDp(indicator, "inactive", Tokens.Desktop.indicatorInactive)
        assertDp(indicator, "gap", Tokens.Desktop.indicatorGap)
        assertDp(indicator, "aboveTaskbar", Tokens.Desktop.indicatorAboveTaskbar)
        val grid = desktop.getJSONObject("grid")
        assertDp(grid, "cellWidth", Tokens.Grid.cellWidth)
        assertDp(grid, "halfRowHeight", Tokens.Grid.halfRowHeight)
        assertDp(grid, "originX", Tokens.Grid.originX)
        assertDp(grid, "originY", Tokens.Grid.originY)
        assertDp(grid, "widgetInset", Tokens.Grid.widgetInset)

        val taskbar = json.getJSONObject("taskbar")
        assertEquals(taskbar.getString("defaultSize"), Tokens.Taskbar.defaultSize.name.lowercase())
        val sizes = taskbar.getJSONObject("sizes")
        assertEquals(sizes.keys().asSequence().toSet(), TaskbarSize.entries.map { it.name.lowercase() }.toSet())
        for (size in TaskbarSize.entries) {
            val expected = sizes.getJSONObject(size.name.lowercase())
            assertDp(expected, "height", size.height)
            assertDp(expected, "start", size.start)
            assertDp(expected, "taskViewWidth", size.taskViewWidth)
            assertDp(expected, "cellWidth", size.cellWidth)
            assertDp(expected, "cellHeight", size.cellHeight)
            assertDp(expected, "icon", size.icon)
            assertDp(expected, "iconRadius", size.iconRadius)
        }
        assertDp(taskbar, "paddingHorizontal", Tokens.Taskbar.paddingHorizontal)
        assertDp(taskbar.getJSONObject("cell"), "gap", Tokens.Taskbar.cellGap)
        val line = taskbar.getJSONObject("recentLine")
        assertDp(line, "width", Tokens.Taskbar.recentLineWidth)
        assertDp(line, "height", Tokens.Taskbar.recentLineHeight)
        assertDp(line, "bottom", Tokens.Taskbar.recentLineBottom)

        val menu = json.getJSONObject("startMenu")
        assertDp(menu, "marginHorizontal", Tokens.StartMenu.marginHorizontal)
        assertDp(menu, "padding", Tokens.StartMenu.padding)
        assertDp(menu, "height", Tokens.StartMenu.height)
        assertDp(menu, "rowHeight", Tokens.StartMenu.rowHeight)
        assertDp(menu, "bestRowHeight", Tokens.StartMenu.bestRowHeight)
        assertDp(menu, "listIcon", Tokens.StartMenu.listIcon)
        assertDp(menu, "categoryWidth", Tokens.StartMenu.categoryWidth)
        assertDp(menu, "searchHeight", Tokens.StartMenu.searchHeight)
        val letter = menu.getJSONObject("letterKey")
        assertDp(letter, "height", Tokens.StartMenu.letterHeight)
        assertDp(letter, "gapX", Tokens.StartMenu.letterGapX)
        assertDp(letter, "gapY", Tokens.StartMenu.letterGapY)
        assertEquals(letter.getInt("columns"), Tokens.StartMenu.LETTER_COLUMNS)
        assertEquals(letter.getInt("rows"), LetterOrder.Abc.rows.size)
        assertEquals(letter.getDouble("disabledAlpha"), Tokens.StartMenu.LETTER_DISABLED_ALPHA.toDouble(), EPSILON)

        val hold = json.getJSONObject("menu")
        assertDp(hold, "width", Tokens.ContextMenu.width)
        assertDp(hold, "rowHeight", Tokens.ContextMenu.rowHeight)
        assertDp(hold, "headHeight", Tokens.ContextMenu.headHeight)
        assertDp(hold, "radius", Tokens.Radius.contextMenu)
        assertEquals(hold.getInt("blur"), style.blurDp(GlassSurface.ContextMenu))
        assertEquals(hold.getDouble("tintAlpha"), style.tintColor(GlassSurface.ContextMenu).alpha.toDouble(), ALPHA_EPSILON)

        val edit = json.getJSONObject("edit")
        assertDp(edit, "handle", Tokens.Edit.handle)
        assertDp(edit, "handleTouch", Tokens.Edit.handleTouch)
        assertColor(edit.getString("selection"), 1.0, Tokens.Edit.selection)
        assertColor(edit.getString("handleRing"), 1.0, Tokens.Edit.handleRing)
        assertColor(edit.getString("remove"), 1.0, Tokens.Edit.remove)
    }

    @Test
    fun `nguoi dung chon mau kinh`() {
        val options = json.getJSONObject("userSettings").getJSONObject("tint").getJSONArray("options")
        assertEquals(options.length(), Tokens.Glass.tints.size)
        Tokens.Glass.tints.forEachIndexed { i, tint -> assertColor(options.getString(i), 1.0, tint) }
    }

    @Test
    fun `nut Start`() {
        val start = json.getJSONObject("taskbar").getJSONObject("start")
        assertDp(start, "ring", Tokens.Start.ring)
        assertEquals(start.getDouble("ringStartAngle"), Tokens.Start.RING_START_ANGLE.toDouble(), EPSILON)
        val ring = start.getJSONArray("ringColors")
        assertEquals(ring.length(), Tokens.Start.ringColors.size)
        Tokens.Start.ringColors.forEachIndexed { i, color -> assertColor(ring.getString(i), 1.0, color) }
        val center = start.getJSONArray("fillCenter")
        assertEquals(center.getDouble(0), Tokens.Start.FILL_CENTER_X.toDouble(), EPSILON)
        assertEquals(center.getDouble(1), Tokens.Start.FILL_CENTER_Y.toDouble(), EPSILON)
        assertStops(start.getJSONArray("fill"), null, Tokens.Start.fill)
        assertStops(start.getJSONArray("fillOpen"), null, Tokens.Start.fillOpen)
    }

    @Test
    fun `chuyen dong va cu chi`() {
        val motion = json.getJSONObject("motion")
        assertEquals(motion.getInt("startMenuEnterMs"), Tokens.Motion.START_MENU_ENTER_MS)
        assertEquals(motion.getInt("pageMs"), Tokens.Motion.PAGE_MS)
        val easing = motion.getJSONArray("pageEasing")
        assertEquals(easing.length(), Tokens.Motion.pageEasing.size)
        Tokens.Motion.pageEasing.forEachIndexed { i, value -> assertEquals(easing.getDouble(i), value.toDouble(), EPSILON) }

        val gesture = json.getJSONObject("gesture")
        assertDp(gesture, "pageSwipeDistance", Tokens.Gesture.pageSwipeDistance)
        assertDp(gesture, "swipeUpDistance", Tokens.Gesture.swipeUpDistance)
        assertDp(gesture, "longPressSlop", Tokens.Gesture.longPressSlop)
        assertDp(gesture, "dragEdgeWidth", Tokens.Gesture.dragEdgeWidth)
        assertEquals(gesture.getLong("longPressMs"), Tokens.Gesture.LONG_PRESS_MS)
        assertEquals(gesture.getLong("dragEdgeDwellMs"), Tokens.Gesture.DRAG_EDGE_DWELL_MS)
        assertEquals(gesture.getLong("undoMs"), Tokens.Toast.UNDO_MS)
        assertEquals(gesture.getDouble("edgeResistance"), Tokens.Gesture.EDGE_RESISTANCE.toDouble(), EPSILON)
    }

    @Test
    fun `kinh thong bao dua tren menu khi giu`() {
        for (chosen in listOf(style, GlassStyle(clear = 0, tint = Tokens.Glass.tints.last(), minTintAlpha = .9f))) {
            assertColor("#0E1F4C", .845, chosen.tintColor(GlassSurface.Notice))
        }
        assertEquals(style.blurDp(GlassSurface.ContextMenu), style.blurDp(GlassSurface.Notice))
        val menu = style.spectrumStops(GlassSurface.ContextMenu)
        style.spectrumStops(GlassSurface.Notice).forEachIndexed { i, stop ->
            assertEquals(menu[i].color.alpha * 1.5, stop.color.alpha.toDouble(), 2.5 / 255)
        }
    }

    @Test
    fun `nguoi dung chinh kinh`() {
        assertEquals(.73, GlassStyle(clear = 0).tintColor(GlassSurface.Widget).alpha.toDouble(), ALPHA_EPSILON)
        assertEquals(.9, GlassStyle(clear = 0).tintColor(GlassSurface.StartMenu).alpha.toDouble(), ALPHA_EPSILON)
        assertEquals(0f, GlassStyle(shine = 0).streakStops().maxOf { it.color.alpha })
        assertEquals(.3, GlassStyle(shine = 100).streakStops().first().color.alpha.toDouble(), ALPHA_EPSILON)
        assertEquals(23, GlassStyle(blur = 10).blurDp(GlassSurface.StartMenu))
    }

    private fun assertDp(parent: JSONObject, key: String, actual: Dp) =
        assertEquals(key, parent.getDouble(key), actual.value.toDouble(), EPSILON)

    private fun assertColor(hex: String, alpha: Double, actual: Color) {
        assertEquals(hex, hex.removePrefix("#").toInt(16), actual.toArgb() and 0xFFFFFF)
        assertEquals("$hex alpha", alpha, actual.alpha.toDouble(), ALPHA_EPSILON)
    }

    private fun assertStops(expected: JSONArray, color: String?, actual: List<Stop>) {
        assertEquals(expected.length(), actual.size)
        actual.forEachIndexed { i, stop ->
            val item = expected.getJSONObject(i)
            assertEquals(item.getDouble("at"), stop.at.toDouble(), EPSILON)
            assertColor(color ?: item.getString("color"), item.getDouble("alpha"), stop.color)
        }
    }

    private companion object {
        const val EPSILON = 1e-5

        /** Compose lưu độ trong 8 bit. */
        const val ALPHA_EPSILON = .5 / 255 + 1e-6
    }
}
