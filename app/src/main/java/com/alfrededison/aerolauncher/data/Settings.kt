package com.alfrededison.aerolauncher.data

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.TaskbarSize
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.GlassStyle

enum class IconStyle { Original, Glass }

/** Cách xếp bảng chữ cái trong menu Start. */
enum class LetterOrder(val rows: List<String>) {
    Abc(('a'..'z').chunked(Tokens.StartMenu.LETTER_COLUMNS) { it.joinToString("") }),
    Qwerty(listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")),
}

/** Cách gom các dòng trong lịch sử thông báo. */
enum class HistoryGrouping(@param:StringRes val label: Int) {
    Day(R.string.history_by_day),
    App(R.string.history_by_app),
}

enum class WallpaperChoice(
    /** Null là ảnh của người dùng, xem [Settings.ownWallpaper]. */
    @param:DrawableRes val image: Int?,
    @param:StringRes val label: Int,
) {
    Dai(R.drawable.wallpaper_dai, R.string.wallpaper_dai),
    Bien(R.drawable.wallpaper_bien, R.string.wallpaper_bien),
    Chieu(R.drawable.wallpaper_chieu, R.string.wallpaper_chieu),
    Own(null, R.string.wallpaper_own),
}

/** Những gì người dùng chỉnh trong bảng Cài đặt launcher. */
@Immutable
data class Settings(
    val glass: GlassStyle = GlassStyle(),
    val iconStyle: IconStyle = IconStyle.Original,
    val wallpaper: WallpaperChoice = WallpaperChoice.Dai,
    /** Tên file các ảnh nền người dùng đã thêm, theo thứ tự thêm. */
    val ownWallpapers: List<String> = emptyList(),
    /** Ảnh đang dùng trong [ownWallpapers] khi [wallpaper] là [WallpaperChoice.Own]. */
    val ownWallpaper: String? = null,
    val taskbarSize: TaskbarSize = Tokens.Taskbar.defaultSize,
    val showRecents: Boolean = true,
    /** Tự mở khi bấm chữ mà chỉ còn một app. */
    val autoOpen: Boolean = false,
    /** Kết quả tốt nhất nằm dưới cùng, sát ngón cái. */
    val bestAtBottom: Boolean = true,
    val letterOrder: LetterOrder = LetterOrder.Abc,
    /** Làm nổi app mới cài trong menu Start. */
    val highlightNew: Boolean = true,
    /** Tên người dùng đặt lại. Danh mục không có ở đây thì dùng tên gốc. */
    val categoryNames: Map<AppCategory, String> = emptyMap(),
    val showLabels: Boolean = true,
    /** Chỉ có tác dụng khi máy đã cho đọc thông báo. */
    val showBadges: Boolean = true,
    val historyGrouping: HistoryGrouping = HistoryGrouping.Day,
    /** Số giây giữa hai lần đo hiệu năng, một trong [Tokens.Performance.rates]. */
    val perfRate: Int = Tokens.Performance.DEFAULT_RATE,
    /** Hiện GPU trên mọi widget Hiệu năng. Máy không cho đọc GPU thì không có tác dụng. */
    val perfGpu: Boolean = true,
    /** Ghi hiệu năng trong lúc dùng app khác. Tốn thêm pin nên người dùng phải tự bật. */
    val perfLog: Boolean = false,
)
