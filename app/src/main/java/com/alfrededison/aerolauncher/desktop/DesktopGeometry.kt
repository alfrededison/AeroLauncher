package com.alfrededison.aerolauncher.desktop

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import com.alfrededison.aerolauncher.design.TaskbarSize
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.GridSize
import com.alfrededison.aerolauncher.widgets.CellMetrics
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** Mọi số đo của desktop trên màn hình thật, tính bằng px. */
@Immutable
data class DesktopGeometry(
    val screen: IntSize,
    val statusBar: Int,
    /** Chiều cao thanh 3 nút nằm dưới taskbar, bằng 0 khi vuốt cử chỉ. */
    val navigationBar: Int,
    val density: Density,
) {
    val originX = with(density) { Tokens.Grid.originX.toPx() }
    val originY = with(density) { Tokens.Grid.originY.toPx() }.coerceAtLeast(statusBar.toFloat())
    val cellWidth = (screen.width - 2 * originX) / Tokens.Grid.COLUMNS
    val cellHeight = with(density) { Tokens.Grid.halfRowHeight.toPx() }
    private val inset = with(density) { Tokens.Grid.widgetInset.toPx() }

    /** Cỡ hình nền. Rộng hơn màn hình để trôi nhẹ khi vuốt sang desktop khác. */
    val wallpaper = IntSize(screen.width + with(density) { Tokens.Desktop.wallpaperParallax.roundToPx() }, screen.height)

    /** Tính theo taskbar Lớn, để đổi cỡ taskbar không làm mất ô nào. */
    val pageHeight = taskbarTop(TaskbarSize.Large)
    val grid = GridSize(
        Tokens.Grid.COLUMNS,
        floor((pageHeight - originY) / cellHeight).toInt().coerceAtLeast(Tokens.Grid.ICON_HALF_ROWS),
    )

    val metrics = with(density) {
        CellMetrics(DpSize(cellWidth.toDp(), cellHeight.toDp()), Tokens.Grid.widgetInset, grid.columns, grid.rows)
    }

    fun taskbarTop(size: TaskbarSize): Float =
        screen.height - navigationBar - with(density) { size.height.toPx() }

    /** Góc trên trái của ô lưới, chưa tính lề của widget. */
    fun cellCorner(cell: Cell) = Offset(originX + cell.column * cellWidth, originY + cell.row * cellHeight)

    private fun inset(item: DesktopItem) = if (item.widget != null) inset else 0f

    fun bounds(item: DesktopItem): Rect {
        val inset = inset(item)
        return Rect(
            cellCorner(item.cell) + Offset(inset, inset),
            Size(item.cell.width * cellWidth - inset * 2, item.cell.height * cellHeight - inset * 2),
        )
    }

    /** Ô lưới gần nhất cho một ô đang nằm ở [corner], giữ nguyên cỡ và không ra ngoài lưới. */
    fun nearest(corner: Offset, cell: Cell): Cell = cell.copy(
        column = ((corner.x - originX) / cellWidth).roundToInt().coerceIn(0, grid.columns - cell.width),
        row = ((corner.y - originY) / cellHeight).roundToInt().coerceIn(0, grid.rows - cell.height),
    )

    /** Lưới hình thu nhỏ khi xem tất cả, gồm cả ô "Thêm desktop" nếu có. */
    fun overview(slots: Int): OverviewGrid = with(density) {
        val few = slots <= Tokens.Overview.FEW_SLOTS
        val columns = if (few) Tokens.Overview.COLUMNS_FEW else Tokens.Overview.COLUMNS_MANY
        val rows = (slots + columns - 1) / columns
        val label = (if (few) Tokens.Overview.labelStepFew else Tokens.Overview.labelStepMany).toPx()
        val top = originY + Tokens.Overview.top.toPx()
        // Màn hình thấp hơn bản thiết kế thì thu nhỏ thêm để không chạm taskbar
        // Dưới hàng cuối chỉ cần chỗ cho tên, không cần khoảng cách tới hàng sau
        val lastLabel = (Tokens.Overview.labelGap + Tokens.Overview.labelHeight).toPx()
        val room = (pageHeight - top - lastLabel - label * (rows - 1)) / rows
        val scale = min(if (few) Tokens.Overview.SCALE_FEW else Tokens.Overview.SCALE_MANY, room / pageHeight)
        val thumb = Size(screen.width * scale, pageHeight * scale)
        val gap = (screen.width - thumb.width * columns) / (columns + 1)
        OverviewGrid(columns, scale, thumb, gap, top, thumb.height + label)
    }
}

@Immutable
data class OverviewGrid(
    val columns: Int,
    val scale: Float,
    val thumb: Size,
    private val gap: Float,
    private val top: Float,
    private val step: Float,
) {
    fun spot(index: Int) = Offset(gap + index % columns * (thumb.width + gap), top + index / columns * step)

    fun nearest(corner: Offset, count: Int): Int =
        (0 until count).minBy { (spot(it) - corner).getDistanceSquared() }
}
