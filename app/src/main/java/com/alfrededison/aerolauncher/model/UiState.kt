package com.alfrededison.aerolauncher.model

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import com.alfrededison.aerolauncher.apps.AppEntry
import com.alfrededison.aerolauncher.apps.AppShortcut
import com.alfrededison.aerolauncher.data.AppCategory
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.layout.Layout

/** Bảng đang mở phía trên taskbar. Mỗi lúc chỉ có một. */
sealed interface Panel {
    /** [pick] là chế độ chạm app để thêm vào desktop. */
    data class Start(val pick: Boolean) : Panel
    data object Widgets : Panel
    data object Settings : Panel

    /** Xếp nhiều app vào danh mục cùng lúc. */
    data object Sort : Panel

    /** Lịch sử thông báo. Chỉ mở sau khi người dùng mở khóa. */
    data object History : Panel

    /** Chi tiết từng số đo, xem [LauncherModel.metric]. */
    data object Performance : Panel
}

enum class SettingsTab { Look, Taskbar, Search, Desktop }

/** Nhóm ở cột phải của menu Start. */
sealed interface StartGroup {
    data object Frequent : StartGroup
    data class Category(val category: AppCategory) : StartGroup
    data object All : StartGroup

    companion object {
        val entries: List<StartGroup> = listOf(Frequent) + AppCategory.entries.map(::Category) + All
    }
}

/** Một dòng trong danh sách app. [best] là kết quả tốt nhất khi đang tìm, [pinned] là app ghim đầu nhóm Hay dùng. */
data class StartRow(
    val app: AppEntry,
    val matched: List<Int> = emptyList(),
    val best: Boolean = false,
    val pinned: Boolean = false,
)

/** Menu hiện khi giữ. [anchor] là chỗ ngón tay, px. */
sealed interface HoldMenu {
    val anchor: Offset

    data class Blank(override val anchor: Offset) : HoldMenu

    /** [itemId] khác null khi giữ icon trên desktop. */
    data class App(
        override val anchor: Offset,
        val key: AppKey,
        val itemId: Long?,
        val shortcuts: List<AppShortcut>,
        val choosingCategory: Boolean = false,
        val inFolder: FolderEntry? = null,
    ) : HoldMenu

    data class Shortcut(
        override val anchor: Offset,
        val itemId: Long,
        val content: ItemContent.Shortcut,
        val inFolder: FolderEntry? = null,
    ) : HoldMenu

    data class Folder(override val anchor: Offset, val itemId: Long, val content: ItemContent.Folder) : HoldMenu
}

/** Một thứ nằm trong thư mục [folder], là id của ô chứa nó. */
data class FolderEntry(val folder: Long, val content: ItemContent)

/** Một thứ đang được kéo để đổi chỗ trong thư mục đang mở. [order] là thứ tự nếu thả ra lúc này. */
data class EntryLift(val entry: FolderEntry, val order: List<ItemContent>)

/** Thứ vừa kéo từ thư mục ra desktop mà chưa thả. [layout] là bố cục trong đó nó đã thành một ô riêng. */
data class PulledEntry(val entry: FolderEntry, val layout: Layout)

/** Các ô đang được kéo cùng nhau. [grabs] là khoảng từ góc ô lưới của từng ô tới ngón tay, px. */
data class Lift(val grabs: Map<Long, Offset>, val finger: Offset) {
    /** Góc của khung chứa cả nhóm. */
    val corner get() = finger - Offset(grabs.values.maxOf { it.x }, grabs.values.maxOf { it.y })

    /** Null khi ô này không được kéo. */
    fun cornerOf(id: Long): Offset? = grabs[id]?.let { finger - it }
}

/** Chỗ ngón tay đang ở khi kéo một ô. */
enum class DropZone {
    Grid,
    Pin,
    Remove,

    /** Giữ yên trên một icon hoặc thư mục khác, thả ra là gom vào thư mục. */
    Folder,
}

/** Cạnh đang kéo để đổi cỡ widget. */
enum class Edge { Left, Top, Right, Bottom }

/** Hình ở đầu thông báo. */
sealed interface NoticeMark {
    /** Thông báo nói về một app. Icon có thể nạp xong sau khi thông báo hiện. */
    class App(val icon: () -> ImageBitmap?) : NoticeMark
    data object Error : NoticeMark
    data object Done : NoticeMark
}

/** Thông báo ngắn. Hết giờ mà không bấm Hoàn tác thì chạy [onExpire]. [removed] là những ô Hoàn tác sẽ trả lại. */
class Notice(
    val text: String,
    val mark: NoticeMark,
    val undo: (() -> Unit)? = null,
    val removed: List<DesktopItem> = emptyList(),
    val onExpire: () -> Unit = {},
)
