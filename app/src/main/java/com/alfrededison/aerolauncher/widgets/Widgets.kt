package com.alfrededison.aerolauncher.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.ItemContent
import kotlinx.coroutines.flow.Flow

/** Cỡ một ô lưới trên máy thật, để đổi cỡ widget từ dp sang ô. */
data class CellMetrics(val cell: DpSize, val inset: Dp, val columns: Int, val rows: Int)

/** Cỡ nhỏ nhất của một widget: số cột và số nửa hàng. */
data class ResizeLimits(val minWidth: Int, val minHeight: Int)

/** Một widget có thể thêm. [width] là số cột, [height] là số nửa hàng. */
class WidgetChoice(val provider: AppKey, val label: String, val width: Int, val height: Int)

/** Một app có widget. [id] phân biệt cả gói lẫn hồ sơ, vì một gói có thể nằm ở nhiều hồ sơ. */
class WidgetOwner(val id: String, val label: String, val icon: ImageBitmap?, val choices: List<WidgetChoice>)

/** Widget của các app đang cài. */
interface Widgets {
    /** Phát mỗi khi có app thêm, bỏ hoặc sửa widget. */
    val changes: Flow<Unit>

    suspend fun owners(metrics: CellMetrics): List<WidgetOwner>

    fun limits(widget: ItemContent.Widget, metrics: CellMetrics): ResizeLimits

    /** Widget có tự tô nền không, null khi chưa vẽ xong lần đầu. Đọc trong Compose thì tự cập nhật. */
    fun paintsBackground(appWidgetId: Int): Boolean?

    /** App có màn hình cài đặt riêng cho widget này không. */
    fun canConfigure(widget: ItemContent.Widget): Boolean

    fun label(widget: ItemContent.Widget): String?

    /** App chủ của widget còn trên máy không. */
    fun isInstalled(provider: AppKey): Boolean

    /** [appWidgetId] còn dùng được cho đúng [provider] không. */
    fun isBound(provider: AppKey, appWidgetId: Int): Boolean

    fun delete(appWidgetId: Int)

    /** Xóa các widget đã cấp mà không còn nằm trên desktop nào. */
    fun deleteAllExcept(appWidgetIds: Set<Int>)

    /** Widget thật, cỡ [size]. Chỉ gọi khi đã có `appWidgetId`. */
    @Composable
    fun Content(widget: ItemContent.Widget, size: DpSize, modifier: Modifier)

    /** Ảnh xem trước trong bảng thêm widget. */
    @Composable
    fun Preview(choice: WidgetChoice, size: DpSize, modifier: Modifier)
}
