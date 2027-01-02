package com.alfrededison.aerolauncher.desktop

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.model.DropZone
import com.alfrededison.aerolauncher.model.Edge
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.ui.PressEnd
import com.alfrededison.aerolauncher.ui.awaitPress
import com.alfrededison.aerolauncher.ui.nextOwned
import com.alfrededison.aerolauncher.ui.swallowUntilUp
import com.alfrededison.aerolauncher.widgets.isBuiltIn
import kotlin.math.abs
import kotlin.math.roundToInt

/** Thứ nằm dưới ngón tay lúc đặt xuống. */
internal sealed interface Target {
    data object Blank : Target
    data class Item(val item: DesktopItem) : Target
    data class Handle(val item: DesktopItem, val edge: Edge) : Target
    data class RemoveButton(val item: DesktopItem) : Target
    data class ConfigureButton(val item: DesktopItem) : Target
}

/**
 * Mọi thao tác trên desktop, gom về một chỗ: chạm, giữ, vuốt trang, vuốt lên, vuốt xuống, kéo ô, đổi cỡ.
 *
 * Widget là View của app khác và tự nhận chạm. Ở chế độ thường ta chỉ giành lại thao tác khi đã
 * rõ là vuốt ngang hoặc giữ. Ở chế độ sắp xếp thì giành ngay từ đầu, bằng lượt Initial.
 */
@Composable
fun Modifier.desktopGestures(model: LauncherModel, geometry: DesktopGeometry, onHaptic: () -> Unit): Modifier {
    val haptic by rememberUpdatedState(onHaptic)
    return pointerInput(model, geometry) {
        val slop = Tokens.Gesture.longPressSlop.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val editing = model.editing
            val target = model.targetAt(down.position, geometry)
            if (editing) down.consume()
            if (target is Target.Handle) {
                resize(model, geometry, down, target)
                return@awaitEachGesture
            }
            val item = (target as? Target.Item)?.item

            val pass = if (editing) PointerEventPass.Initial else PointerEventPass.Main
            // Widget tự có hiệu ứng riêng. Khi sắp xếp thì ô vừa chạm đã có viền chọn
            val touch = when (target) {
                is Target.RemoveButton -> model.desktop.removeTouch
                is Target.ConfigureButton -> model.desktop.configureTouch
                else -> item?.takeIf { !editing && !model.isWidgetReady(it) }?.let { model.desktop.touchOn(it.id) }
            }
            when (val end = awaitPress(down.id, down.position, slop, pass, touch)) {
                PressEnd.Up -> when {
                    target is Target.RemoveButton -> model.remove(target.item.id)
                    target is Target.ConfigureButton -> model.configureWidget(target.item)
                    editing -> if (item == null) model.select(null) else model.tapItem(item.id)
                    item == null -> Unit
                    item.widget == null -> model.open(item, geometry.bounds(item).toAndroid())
                    !model.isWidgetReady(item) -> model.rebindWidget(item)
                }
                PressEnd.Held -> {
                    if (!editing || item != null) haptic()
                    if (!editing) {
                        model.hold(item, down.position, Tokens.ContextMenu.itemOffsetX.toPx())
                    } else if (item != null) {
                        model.toggleSelected(item.id)
                    }
                    if (item == null) {
                        swallowUntilUp(down.id)
                    } else {
                        awaitMove(down, slop)?.let {
                            // Giữ là để kéo chứ không phải để chọn thêm, nên trả lại nhóm như trước
                            if (editing) model.toggleSelected(item.id)
                            lift(model, geometry, down, it, item, haptic)
                        }
                    }
                }
                is PressEnd.Moved -> if (editing && item != null) {
                    lift(model, geometry, down, end.position, item, haptic)
                } else {
                    swipe(model, down, end.position, onWidget = item?.widget != null && !editing)
                }
                PressEnd.Lost -> Unit
            }
        }
    }
}

private fun LauncherModel.hold(item: DesktopItem?, at: Offset, menuOffset: Float) {
    val app = item?.app
    when {
        item == null -> holdBlank(at)
        app != null -> holdApp(app, at + Offset(menuOffset, 0f), item.id)
        item.shortcut != null -> holdShortcut(item, at + Offset(menuOffset, 0f))
        item.folder != null -> holdFolder(item, at + Offset(menuOffset, 0f))
        else -> startEditing(item.id)
    }
}

internal fun LauncherModel.isWidgetReady(item: DesktopItem): Boolean {
    val widget = item.widget ?: return false
    return widget.provider.isBuiltIn || widget.appWidgetId?.let { widgets.isBound(widget.provider, it) } == true
}

/** Tìm thứ nằm ở [point] trên trang đang xem. */
internal fun LauncherModel.targetAt(point: Offset, geometry: DesktopGeometry): Target {
    val items = layout.itemsOn(currentDesktop.id)
    val chosen = items.find { it.id == selected }?.takeIf { editing }
    if (chosen != null) {
        val bounds = geometry.bounds(chosen)
        val reach = with(geometry.density) { Tokens.Edit.handleTouch.toPx() / 2 }
        val widget = chosen.widget
        val buttons = buildList {
            add(removeCenter(bounds, geometry.density) to Target.RemoveButton(chosen))
            if (widget != null) for (edge in Edge.entries) add(handleCenter(bounds, edge) to Target.Handle(chosen, edge))
            if (widget != null && widgets.canConfigure(widget)) {
                add(configureCenter(bounds, geometry.density) to Target.ConfigureButton(chosen))
            }
        }
        // Ô thấp thì các vùng chạm chồng nhau, lấy nút gần ngón tay nhất
        buttons
            .filter { (center, _) -> abs(point.x - center.x) <= reach && abs(point.y - center.y) <= reach }
            .minByOrNull { (center, _) -> (point - center).getDistanceSquared() }
            ?.let { (_, target) -> return target }
    }
    return items.find { geometry.bounds(it).contains(point) }?.let { Target.Item(it) } ?: Target.Blank
}

internal fun handleCenter(bounds: Rect, edge: Edge): Offset = when (edge) {
    Edge.Left -> bounds.centerLeft
    Edge.Top -> bounds.topCenter
    Edge.Right -> bounds.centerRight
    Edge.Bottom -> bounds.bottomCenter
}

internal fun removeCenter(bounds: Rect, density: Density): Offset = with(density) {
    bounds.topRight + Offset(-Tokens.Edit.removeCenterX.toPx(), Tokens.Edit.removeCenterY.toPx())
}

/** Đối xứng với nút gỡ, ở góc trên trái. */
internal fun configureCenter(bounds: Rect, density: Density): Offset = with(density) {
    bounds.topLeft + Offset(Tokens.Edit.removeCenterX.toPx(), Tokens.Edit.removeCenterY.toPx())
}

private fun Rect.toAndroid() = android.graphics.Rect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())

/** Sau khi giữ, chờ xem người dùng kéo đi hay nhấc tay. Trả về chỗ ngón tay khi bắt đầu kéo. */
internal suspend fun AwaitPointerEventScope.awaitMove(down: PointerInputChange, slop: Float): Offset? {
    while (true) {
        val change = nextOwned(down.id) ?: return null
        if (change.changedToUp()) return null
        if ((change.position - down.position).getDistance() > slop) return change.position
    }
}

internal fun PointerInputChange.changedToUp() = previousPressed && !pressed

private suspend fun AwaitPointerEventScope.lift(
    model: LauncherModel,
    geometry: DesktopGeometry,
    down: PointerInputChange,
    movedTo: Offset,
    item: DesktopItem,
    onHaptic: () -> Unit,
) {
    model.startLift(item.id, down.position)
    carry(model, geometry, down, movedTo, onHaptic)
}

/** Kéo các ô đã nhấc lên tới khi thả. */
internal suspend fun AwaitPointerEventScope.carry(
    model: LauncherModel,
    geometry: DesktopGeometry,
    down: PointerInputChange,
    movedTo: Offset,
    onHaptic: () -> Unit,
) {
    val edge = Tokens.Gesture.dragEdgeWidth.toPx()
    var side = 0
    var flipAt = 0L
    var folder: Long? = null
    var folderAt = 0L
    fun sideOf(x: Float) = if (x < edge) -1 else if (x > geometry.screen.width - edge) 1 else 0
    fun watch(x: Float, time: Long, restart: Boolean) {
        val now = sideOf(x)
        if (now != side || restart) flipAt = time + Tokens.Gesture.DRAG_EDGE_DWELL_MS
        side = now
        // Ở mép thì ưu tiên sang desktop bên cạnh
        val target = model.folderTarget.takeIf { side == 0 }
        if (target != folder) folderAt = time + Tokens.Gesture.FOLDER_DWELL_MS
        folder = target
    }
    val start = movedTo + model.grip.drift
    var x = start.x
    var time = currentEvent.changes.maxOf { it.uptimeMillis }
    model.moveLift(start)
    watch(x, time, restart = false)
    while (true) {
        val wait = when {
            side != 0 -> (flipAt - time).coerceAtLeast(1)
            folder != null && model.dropZone == DropZone.Grid -> (folderAt - time).coerceAtLeast(1)
            else -> Long.MAX_VALUE
        }
        val change = withTimeoutOrNull(wait) { nextOwned(down.id) ?: Ended }
        when (change) {
            // Đứng yên đủ lâu trên một icon khác, hoặc ở mép
            null -> if (side == 0) {
                model.offerFolder()
                // Hoàn tác giữa chừng thì không còn kéo gì nữa
                if (model.dropZone == DropZone.Folder) onHaptic()
                time = folderAt
                folder = null
            } else {
                model.flipLift(side)
                time = flipAt
                watch(x, time, restart = true)
            }
            is PointerInputChange -> {
                val finger = change.position + model.grip.drift
                x = finger.x
                time = change.uptimeMillis
                if (change.changedToUp()) {
                    model.dropLift()
                    return
                }
                model.moveLift(finger)
                watch(x, time, restart = false)
            }
            else -> {
                model.cancelLift()
                return
            }
        }
    }
}

/** Thao tác đã kết thúc hoặc bị lấy mất, phân biệt với hết giờ chờ. */
internal object Ended

private suspend fun AwaitPointerEventScope.resize(
    model: LauncherModel,
    geometry: DesktopGeometry,
    down: PointerInputChange,
    target: Target.Handle,
) {
    while (true) {
        val change = nextOwned(down.id)
        if (change == null || change.changedToUp()) break
        val moved = change.position - down.position
        model.resize(
            target.item,
            target.edge,
            columns = (moved.x / geometry.cellWidth).roundToInt(),
            halfRows = (moved.y / geometry.cellHeight).roundToInt(),
        )
    }
    model.finishResize()
}

/** Vuốt ngang để đổi trang, vuốt lên để mở menu Start, vuốt xuống để mở bảng thông báo. */
private suspend fun AwaitPointerEventScope.swipe(
    model: LauncherModel,
    down: PointerInputChange,
    lockedAt: Offset,
    onWidget: Boolean,
) {
    val desktop = model.desktop
    val first = lockedAt - down.position
    if (abs(first.x) > abs(first.y)) {
        // Lượt Main của sự kiện vừa rồi: giành trước khi widget kịp nhận
        currentEvent.changes.forEach { it.consume() }
        model.select(null)
        val from = desktop.startDrag()
        var dragged = first.x
        while (true) {
            val change = nextOwned(down.id)
            if (change == null) {
                dragged = 0f
                break
            }
            dragged = change.position.x - down.position.x
            desktop.drag(from, (change.position.x - lockedAt.x) / size.width)
            if (change.changedToUp()) break
        }
        desktop.settle(pageAfterDrag(desktop.page, dragged, Tokens.Gesture.pageSwipeDistance.toPx(), desktop.pageCount - 1))
        return
    }
    // Vuốt dọc thì để widget cuộn nếu nó muốn. Widget đang cuộn sẽ tiêu thụ sự kiện
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Main).changes.firstOrNull { it.id == down.id } ?: return
        val up = change.changedToUpIgnoreConsumed()
        // View luôn tiêu thụ lần nhấc tay, nên trên widget điều đó không có nghĩa là bị lấy mất
        if (change.isConsumed && !(up && onWidget)) return
        val moved = change.position - down.position
        if (moved.y > Tokens.Gesture.swipeDownDistance.toPx() && !model.editing) {
            model.openNotifications()
            if (!up) swallowUntilUp(down.id)
            return
        }
        if (!up) continue
        if (moved.y < -Tokens.Gesture.swipeUpDistance.toPx() && !model.editing) model.openStart()
        return
    }
}
