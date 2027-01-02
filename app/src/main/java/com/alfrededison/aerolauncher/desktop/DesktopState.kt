package com.alfrededison.aerolauncher.desktop

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.alfrededison.aerolauncher.design.Tokens

/** Trang đang xem và vị trí vuốt giữa các trang. */
@Stable
class DesktopState(pageCount: Int = 1) {
    var pageCount by mutableIntStateOf(pageCount)
        private set
    private val last get() = pageCount - 1

    var page by mutableIntStateOf(0)
        private set

    /** Vị trí theo đơn vị trang: 0 là trang đầu. Vượt ra ngoài khi kéo quá trang đầu hoặc cuối. */
    var position by mutableFloatStateOf(0f)
        private set

    private var dragging by mutableStateOf(false)
    private val touches = mutableMapOf<Long, MutableInteractionSource>()

    /** Báo khi có ngón tay trên ô [item], để ô sáng lên. Mọi ô dùng chung một chỗ nhận chạm nên không tự biết được. */
    fun touchOn(item: Long): MutableInteractionSource = touches.getOrPut(item) { MutableInteractionSource() }

    /** Báo khi có ngón tay trên nút gỡ hay nút chỉnh sửa. Mỗi lúc chỉ một ô có các nút này. */
    val removeTouch = MutableInteractionSource()
    val configureTouch = MutableInteractionSource()

    /** Độ trôi của hình nền, từ 0 ở trang đầu đến 1 ở trang cuối. */
    val wallpaperProgress: Float
        get() = if (last == 0) 0f else (position / last).coerceIn(0f, 1f)

    fun isVisible(index: Int): Boolean = index - position > -1f && index - position < 1f

    /** Bắt đầu kéo từ đúng chỗ trang đang đứng, kể cả khi còn đang trượt dở. */
    fun startDrag(): Float {
        dragging = true
        return unresist(position, last)
    }

    /** [from] là giá trị [startDrag] trả về, [deltaPages] là quãng kéo; kéo sang trái là số âm. */
    fun drag(from: Float, deltaPages: Float) {
        position = resist(from - deltaPages, last)
    }

    /** Trượt tới [target]. Chuyển động do [Settle] chạy. */
    fun settle(target: Int) {
        page = target.coerceIn(0, last)
        dragging = false
    }

    /** Đổi số trang và trang đang xem ngay, không trượt. */
    fun jump(count: Int, target: Int) {
        pageCount = count.coerceAtLeast(1)
        page = target.coerceIn(0, last)
        position = page.toFloat()
        dragging = false
    }

    /** Đổi số trang rồi trượt tới [target]. */
    fun resize(count: Int, target: Int = page) {
        pageCount = count.coerceAtLeast(1)
        settle(target)
    }

    /** Đưa trang về đúng chỗ mỗi khi thả tay hoặc đổi trang. Vuốt tiếp thì chuyển động dở bị ngắt. */
    @Composable
    fun Settle() {
        LaunchedEffect(page, dragging, pageCount) {
            if (dragging || position == page.toFloat()) return@LaunchedEffect
            animate(position, page.toFloat(), animationSpec = pageMotion()) { value, _ ->
                // Hiệu ứng chỉ bị hủy ở lần dựng lại kế tiếp, trong lúc đó không được giành với ngón tay
                if (!dragging) position = value
            }
        }
    }
}

internal val PageEasing = Tokens.Motion.pageEasing.let { (a, b, c, d) -> CubicBezierEasing(a, b, c, d) }

/** Chuyển động dùng chung cho trang, ô dạt chỗ và hình thu nhỏ. */
internal fun <T> pageMotion() = tween<T>(Tokens.Motion.PAGE_MS, easing = PageEasing)

/** Ở trang đầu và cuối, kéo thêm chỉ đi được một phần tư. */
internal fun resist(raw: Float, last: Int): Float = when {
    raw < 0 -> raw * Tokens.Gesture.EDGE_RESISTANCE
    raw > last -> last + (raw - last) * Tokens.Gesture.EDGE_RESISTANCE
    else -> raw
}

internal fun unresist(position: Float, last: Int): Float = when {
    position < 0 -> position / Tokens.Gesture.EDGE_RESISTANCE
    position > last -> last + (position - last) / Tokens.Gesture.EDGE_RESISTANCE
    else -> position
}

/** Trang sẽ dừng lại sau khi kéo [dragPx]. Quá ngưỡng thì sang đúng một trang. */
internal fun pageAfterDrag(page: Int, dragPx: Float, thresholdPx: Float, last: Int): Int = when {
    dragPx < -thresholdPx -> page + 1
    dragPx > thresholdPx -> page - 1
    else -> page
}.coerceIn(0, last)
