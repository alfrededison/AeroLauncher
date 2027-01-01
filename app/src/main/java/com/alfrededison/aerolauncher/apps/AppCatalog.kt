package com.alfrededison.aerolauncher.apps

import android.graphics.Rect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.alfrededison.aerolauncher.data.AppCategory
import com.alfrededison.aerolauncher.data.IconStyle
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.ShortcutKey
import com.alfrededison.aerolauncher.search.SearchName
import kotlinx.coroutines.flow.StateFlow

/** Một app hiện trong launcher. [icon] được nạp sau, nên lúc đầu có thể còn trống. */
@Stable
class AppEntry(
    val key: AppKey,
    label: String,
    /** Đoán từ thông tin của app, dùng khi người dùng chưa tự chọn danh mục. Null là không đoán được. */
    val guessedCategory: AppCategory?,
    /** Lúc cài lần đầu. Cập nhật app thì không đổi, gỡ rồi cài lại thì tính lại. 0 là không biết. */
    val firstInstallTime: Long,
) {
    val name = SearchName(label)
    val label: String get() = name.display

    /** Ảnh vuông, chưa cắt góc. */
    var icon by mutableStateOf<ImageBitmap?>(null)
}

/** Một mục trong menu của app, do chính app khai báo. */
class AppShortcut(val key: AppKey, val id: String, val label: String)

/** Tên và icon hiện tại của một lối tắt đã ghim. [icon] trống khi app không cho icon hoặc không vẽ được. */
class PinnedShortcut(val label: String, val icon: ImageBitmap?)

/** Vì sao một lối tắt đã ghim không mở được. */
enum class ShortcutTrouble {
    /** Hệ thống không còn giữ lối tắt, phải thêm lại từ app. */
    Gone,

    /** Lối tắt còn đó nhưng bị tắt: do app chủ, do app cập nhật, hoặc do không khôi phục được sau khi chuyển máy. */
    Disabled,
}

/** Danh sách app trên máy và các thao tác với app. */
interface AppCatalog {
    /** Null khi chưa đọc xong lần đầu. Tự cập nhật khi cài, gỡ hoặc nâng cấp app. */
    val apps: StateFlow<List<AppEntry>?>

    var iconStyle: IconStyle

    /** Bắt đầu đọc danh sách. Đặt [iconStyle] trước, để không phải vẽ icon hai lần. */
    fun start()

    /** False khi app đã bị gỡ hoặc bị tắt, khác với app chỉ tạm thời không dùng được. */
    fun isInstalled(key: AppKey): Boolean

    /** [source] là chỗ của icon trên màn hình, để hiệu ứng mở app bắt đầu từ đó. */
    fun launch(key: AppKey, source: Rect?): Boolean

    fun openInfo(key: AppKey)

    /** Máy có app Chăm sóc thiết bị của Samsung không. */
    val hasDeviceCare: Boolean

    fun openDeviceCare()

    /** Rỗng khi launcher chưa được đặt làm mặc định, vì hệ thống chưa cho đọc. */
    suspend fun shortcuts(key: AppKey): List<AppShortcut>

    fun launch(shortcut: AppShortcut, source: Rect?): Boolean

    /** Hỏi hệ thống vì sao [shortcut] không mở được. Null khi không rõ. */
    fun troubleWith(shortcut: ShortcutKey): ShortcutTrouble?

    /** Các lối tắt mà hệ thống ghi nhận là launcher này đang ghim. Tự cập nhật khi app đổi tên hoặc icon. */
    val pinnedShortcuts: StateFlow<Map<ShortcutKey, PinnedShortcut>>

    /** Ghim lại những lối tắt đã mất ghim, nếu app còn cung cấp, rồi đọc lại [pinnedShortcuts]. */
    fun pin(shortcuts: Collection<ShortcutKey>)

    /** Báo hệ thống là không dùng các lối tắt này nữa. */
    fun unpin(shortcuts: Collection<ShortcutKey>)

    fun unpinAllExcept(shortcuts: Set<ShortcutKey>)

    /** App đặt sẵn trên desktop đầu tiên. */
    fun defaultShortcuts(): List<AppKey>

    /** App ghim sẵn trên taskbar. */
    fun defaultPins(): List<AppKey>
}
