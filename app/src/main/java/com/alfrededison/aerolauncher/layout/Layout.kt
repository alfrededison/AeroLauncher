package com.alfrededison.aerolauncher.layout

import com.alfrededison.aerolauncher.design.Tokens
import kotlin.math.abs

/** Một app trong một hồ sơ người dùng (cá nhân, công việc, Secure Folder). */
data class AppKey(val packageName: String, val className: String, val user: Long)

/** Một lối tắt mà app khác ghim ra desktop, ví dụ một thiết bị trong SmartThings. */
data class ShortcutKey(val packageName: String, val id: String, val user: Long) {
    /** App chủ của lối tắt. Lối tắt không gắn với màn hình nào nên để trống tên lớp. */
    val owner get() = AppKey(packageName, "", user)
}

/** Vị trí và cỡ trên lưới. [row] và [height] tính bằng nửa hàng. */
data class Cell(val column: Int, val row: Int, val width: Int, val height: Int) {
    fun overlaps(other: Cell) = column < other.column + other.width && other.column < column + width &&
        row < other.row + other.height && other.row < row + height
}

/** Khung nhỏ nhất chứa hết các ô. */
fun List<Cell>.frame(): Cell {
    val column = minOf { it.column }
    val row = minOf { it.row }
    return Cell(column, row, maxOf { it.column + it.width } - column, maxOf { it.row + it.height } - row)
}

data class GridSize(val columns: Int, val rows: Int) {
    fun holds(cell: Cell) = cell.column >= 0 && cell.row >= 0 &&
        cell.column + cell.width <= columns && cell.row + cell.height <= rows
}

sealed interface ItemContent {
    data class App(val key: AppKey) : ItemContent

    /** [label] là tên lúc ghim, dùng khi chưa đọc được tên hiện tại từ hệ thống. */
    data class Shortcut(val key: ShortcutKey, val label: String) : ItemContent

    /** [appWidgetId] là null khi widget chưa được gắn, ví dụ sau khi khôi phục bố cục. */
    data class Widget(val provider: AppKey, val appWidgetId: Int?) : ItemContent

    /** Thư mục gom ít nhất hai app hoặc lối tắt, không lồng nhau. */
    data class Folder(val name: String, val contents: List<ItemContent>) : ItemContent
}

data class DesktopItem(val id: Long, val desktop: Long, val cell: Cell, val content: ItemContent) {
    val widget get() = content as? ItemContent.Widget
    val app get() = (content as? ItemContent.App)?.key
    val shortcut get() = content as? ItemContent.Shortcut
    val folder get() = content as? ItemContent.Folder

    /** Những thứ nằm trong ô: mọi thứ trong thư mục, hoặc chính nội dung của ô. */
    val contents get() = folder?.contents ?: listOf(content)

    /**
     * Ô này sau khi chỉ còn chứa [contents]. Từ hai thứ trở lên thì là thư mục, tên mới là [name] nếu trước đó
     * chưa phải thư mục. Còn một thứ thì thành icon thường, không còn gì thì null.
     */
    fun holding(contents: List<ItemContent>, name: String = ""): DesktopItem? = when (contents.size) {
        0 -> null
        1 -> copy(content = contents.single())
        else -> copy(content = ItemContent.Folder(folder?.name ?: name, contents))
    }
}

data class Desktop(val id: Long, val name: String)

/** Toàn bộ những gì người dùng tự sắp xếp. */
data class Layout(
    val desktops: List<Desktop>,
    val items: List<DesktopItem>,
    /** App ghim trên taskbar. */
    val pins: List<AppKey>,
    /** App ghim đầu menu Start. */
    val startPins: List<AppKey> = emptyList(),
    /** Desktop mặc định. Null là chưa chọn, khi đó lấy desktop đầu. */
    val home: Long? = null,
) {
    val homeIndex get() = desktops.indexOfFirst { it.id == home }.coerceAtLeast(0)

    fun itemsOn(desktop: Long) = items.filter { it.desktop == desktop }

    fun pinsAt(place: PinPlace) = when (place) {
        PinPlace.Taskbar -> pins
        PinPlace.Start -> startPins
    }

    fun withPins(place: PinPlace, keys: List<AppKey>) = when (place) {
        PinPlace.Taskbar -> copy(pins = keys)
        PinPlace.Start -> copy(startPins = keys)
    }

    /** Bản cũ cho ghim taskbar nhiều hơn. App thừa ra chuyển sang menu Start nếu còn chỗ. */
    fun fitPins(): Layout {
        val taskbar = pins.distinct()
        return copy(
            pins = taskbar.take(PinPlace.Taskbar.limit),
            startPins = (startPins + taskbar.drop(PinPlace.Taskbar.limit)).distinct().take(PinPlace.Start.limit),
        )
    }
}

/** Chỗ ghim app. */
enum class PinPlace(val limit: Int) {
    Taskbar(Tokens.Taskbar.MAX_PINNED),
    Start(Tokens.StartMenu.MAX_PINNED),
}

/** Chỗ trống gần [wanted] nhất. Khoảng cách tính bằng số nửa hàng, cộng 2 lần số cột. */
fun freeSpot(taken: List<Cell>, wanted: Cell, grid: GridSize): Cell? {
    var best: Cell? = null
    var bestDistance = Int.MAX_VALUE
    for (row in 0..grid.rows - wanted.height) for (column in 0..grid.columns - wanted.width) {
        val at = wanted.copy(column = column, row = row)
        val distance = abs(row - wanted.row) + abs(column - wanted.column) * 2
        if (distance < bestDistance && taken.none(at::overlaps)) {
            best = at
            bestDistance = distance
        }
    }
    return best
}

/**
 * Đặt các ô [moved] vào chỗ mới trên cùng một desktop, các ô bị đè dạt sang chỗ trống gần nhất, ô lớn trước.
 * Trả về null khi có ô không còn chỗ. Bản tham chiếu: `layout/arrange.js`.
 */
fun arrange(items: List<DesktopItem>, moved: List<DesktopItem>, grid: GridSize): List<DesktopItem>? {
    val placed = moved.associateByTo(mutableMapOf()) { it.id }
    val (pushed, still) = items
        .filter { it.id !in placed && it.desktop == moved.first().desktop }
        .partition { item -> moved.any { it.cell.overlaps(item.cell) } }
    val taken = (moved + still).mapTo(mutableListOf()) { it.cell }
    for (item in pushed.sortedByDescending { it.cell.width * it.cell.height }) {
        val spot = freeSpot(taken, item.cell, grid) ?: return null
        placed[item.id] = item.copy(cell = spot)
        taken += spot
    }
    return items.map { placed[it.id] ?: it }
}

/** Tên của desktop thêm mới, và id lấy từ [newId]. */
class DesktopFactory(private val newId: () -> Long, private val name: (Int) -> String) {
    fun create(existing: Int) = Desktop(newId(), name(existing + 1))
}

/**
 * Xếp [item] vào chỗ trống đầu tiên, bắt đầu từ desktop thứ [from] rồi tới các desktop sau.
 * Không còn chỗ thì tạo desktop mới. Trả về null khi đã đủ số desktop.
 */
fun Layout.place(item: DesktopItem, from: Int, grid: GridSize, factory: DesktopFactory): Pair<Layout, DesktopItem>? {
    val wanted = item.cell.copy(
        column = item.cell.column.coerceAtLeast(0),
        row = item.cell.row.coerceAtLeast(0),
        width = item.cell.width.coerceIn(1, grid.columns),
        height = item.cell.height.coerceIn(1, grid.rows),
    )
    for (step in desktops.indices) {
        val desktop = desktops[(from + step) % desktops.size]
        val spot = freeSpot(itemsOn(desktop.id).map { it.cell }, wanted, grid) ?: continue
        val placed = item.copy(desktop = desktop.id, cell = spot)
        return copy(items = items + placed) to placed
    }
    if (desktops.size >= Tokens.Desktop.MAX_DESKTOPS) return null
    val desktop = factory.create(desktops.size)
    val placed = item.copy(desktop = desktop.id, cell = wanted.copy(column = 0, row = 0))
    return copy(desktops = desktops + desktop, items = items + placed) to placed
}

/** Dời những ô nằm ngoài lưới, khi màn hình đổi cỡ hoặc bố cục được khôi phục từ máy khác. */
fun Layout.fitTo(grid: GridSize, factory: DesktopFactory): Layout {
    val (inside, outside) = items.partition { grid.holds(it.cell) }
    return outside.fold(copy(items = inside)) { layout, item ->
        val from = layout.desktops.indexOfFirst { it.id == item.desktop }.coerceAtLeast(0)
        layout.place(item, from, grid, factory)?.first ?: layout
    }
}
