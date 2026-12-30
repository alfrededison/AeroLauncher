package com.alfrededison.aerolauncher.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.alfrededison.aerolauncher.design.Tokens

/** Bấm được, không có hiệu ứng gợn sóng. */
fun Modifier.press(enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier =
    clickable(interactionSource = null, indication = null, enabled = enabled, role = role, onClick = onClick)

/** Chạm thì [onTap], giữ thì [onHold] với chỗ ngón tay trên màn hình. Cuộn danh sách vẫn được. */
@Composable
fun Modifier.tapOrHold(onTap: () -> Unit, onHold: (Offset) -> Unit): Modifier {
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onPlaced { place[0] = it }
        .semantics {
            role = Role.Button
            onClick {
                tap()
                true
            }
            onLongClick {
                place[0]?.let { hold(it.localToRoot(Offset(it.size.width / 2f, it.size.height / 2f))) }
                true
            }
        }
        .pointerInput(Unit) {
            val slop = Tokens.Gesture.longPressSlop.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                when (val end = awaitPress(down.id, down.position, slop, PointerEventPass.Main)) {
                    PressEnd.Up -> tap()
                    PressEnd.Held -> {
                        place[0]?.let { hold(it.localToRoot(down.position)) }
                        swallowUntilUp(down.id)
                    }
                    is PressEnd.Moved, PressEnd.Lost -> Unit
                }
            }
        }
}

internal sealed interface PressEnd {
    data object Up : PressEnd
    data object Held : PressEnd

    /** Đã đi quá quãng cho phép. */
    data class Moved(val position: Offset) : PressEnd

    /** Thành phần khác hoặc hệ thống đã lấy thao tác này. */
    data object Lost : PressEnd
}

/** Chờ xem một lần đặt tay là chạm, giữ hay kéo. */
internal suspend fun AwaitPointerEventScope.awaitPress(
    id: PointerId,
    from: Offset,
    slop: Float,
    pass: PointerEventPass,
): PressEnd = withTimeoutOrNull(Tokens.Gesture.LONG_PRESS_MS) {
    var end: PressEnd? = null
    while (end == null) {
        val change = awaitPointerEvent(pass).changes.firstOrNull { it.id == id }
        end = when {
            change == null -> PressEnd.Lost
            // Lần chạm đầu có thể đã được widget nhận, điều đó không có nghĩa là mất thao tác
            !change.previousPressed -> null
            change.isConsumed -> PressEnd.Lost
            change.changedToUpIgnoreConsumed() -> PressEnd.Up
            (change.position - from).getDistance() > slop -> PressEnd.Moved(change.position)
            else -> null
        }
    }
    end
} ?: PressEnd.Held

/** Giành lấy sự kiện tiếp theo của ngón tay này. Null khi thao tác kết thúc hoặc bị lấy mất. */
internal suspend fun AwaitPointerEventScope.nextOwned(id: PointerId): PointerInputChange? {
    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == id } ?: return null
    // Hệ thống lấy mất thao tác thì Compose báo nhấc tay đã bị tiêu thụ sẵn
    if (change.isConsumed) return null
    change.consume()
    return change
}

internal suspend fun AwaitPointerEventScope.swallowUntilUp(id: PointerId) {
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == id } ?: return
        change.consume()
        if (!change.pressed) return
    }
}
