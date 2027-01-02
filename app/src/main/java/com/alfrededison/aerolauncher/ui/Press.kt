package com.alfrededison.aerolauncher.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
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
import androidx.compose.ui.unit.Dp
import com.alfrededison.aerolauncher.design.Tokens

/**
 * Bấm được, và sáng lên khi bấm. [radius] là độ bo góc của nút.
 * Truyền [source] khi phần nhìn thấy nhỏ hơn vùng chạm, lúc đó phần nhìn thấy tự sáng bằng [pressGlow].
 */
fun Modifier.press(
    enabled: Boolean = true,
    role: Role = Role.Button,
    radius: Dp = Tokens.Radius.button,
    source: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier = clickable(source, if (source == null) PressGlow(radius) else null, enabled = enabled, role = role, onClick = onClick)

/** Chạm thì [onTap], giữ thì [onHold] với chỗ ngón tay trên màn hình. Cuộn danh sách vẫn được. [source] báo khi có ngón tay. */
@Composable
fun Modifier.tapOrHold(source: MutableInteractionSource, onTap: () -> Unit, onHold: (Offset) -> Unit): Modifier {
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
        .pointerInput(source) {
            val slop = Tokens.Gesture.longPressSlop.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                when (awaitPress(down.id, down.position, slop, PointerEventPass.Main, source)) {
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

/** Ngón tay vừa đặt xuống, chưa biết là chạm hay cuộn. */
internal data object Landed : Interaction

/** Báo là có ngón tay đặt ở [at] trong lúc [isTap] chạy. [isTap] trả về true nếu đó là một lần chạm. */
internal inline fun MutableInteractionSource.pressed(at: Offset, isTap: () -> Boolean) {
    val press = PressInteraction.Press(at)
    tryEmit(Landed)
    var tapped = false
    try {
        tapped = isTap()
    } finally {
        tryEmit(if (tapped) PressInteraction.Release(press) else PressInteraction.Cancel(press))
    }
}

/** Như [awaitPress] bên dưới, và báo cho [source], nếu có, để nút sáng lên trong lúc chờ. */
internal suspend fun AwaitPointerEventScope.awaitPress(
    id: PointerId,
    from: Offset,
    slop: Float,
    pass: PointerEventPass,
    source: MutableInteractionSource?,
): PressEnd {
    if (source == null) return awaitPress(id, from, slop, pass)
    var end: PressEnd = PressEnd.Lost
    source.pressed(from) {
        end = awaitPress(id, from, slop, pass)
        end == PressEnd.Up
    }
    return end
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
