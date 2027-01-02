package com.alfrededison.aerolauncher.sheet

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.apps.AppEntry
import com.alfrededison.aerolauncher.data.AppCategory
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.model.SortModel
import com.alfrededison.aerolauncher.ui.AppIcon
import com.alfrededison.aerolauncher.ui.Glyph
import com.alfrededison.aerolauncher.ui.Glyphs
import com.alfrededison.aerolauncher.ui.Grip
import com.alfrededison.aerolauncher.ui.NameField
import com.alfrededison.aerolauncher.ui.PressEnd
import com.alfrededison.aerolauncher.ui.SheetHeader
import com.alfrededison.aerolauncher.ui.SmallButton
import com.alfrededison.aerolauncher.ui.awaitPress
import com.alfrededison.aerolauncher.ui.nextOwned
import com.alfrededison.aerolauncher.ui.plate
import com.alfrededison.aerolauncher.ui.press
import com.alfrededison.aerolauncher.ui.pressGlow
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Bảng xếp nhiều app vào danh mục cùng lúc: chọn app ở lưới trên rồi kéo cả chồng xuống một nhóm bên dưới. */
@Composable
fun SortSheet(model: LauncherModel, onHaptic: () -> Unit, modifier: Modifier = Modifier) {
    val sort = model.sort
    val tiles = remember { mutableMapOf<AppCategory, LayoutCoordinates>() }
    Column(
        modifier.padding(
            start = Tokens.StartMenu.padding,
            end = Tokens.StartMenu.padding,
            bottom = Tokens.StartMenu.padding,
        ),
    ) {
        SheetHeader(stringResource(R.string.sort_title), stringResource(R.string.close), model::closePanel)
        Status(sort)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .plate(Tokens.Control.paneFill, Tokens.Radius.listPane, Tokens.Control.paneBorder)
                .clip(RoundedCornerShape(Tokens.Radius.listPane)),
        ) {
            if (sort.apps.isEmpty()) {
                BasicText(
                    stringResource(if (sort.group == null) R.string.sort_all_done else R.string.sort_group_empty),
                    Modifier.padding(Tokens.StartMenu.emptyPadding),
                    style = AeroText.row,
                )
            } else {
                // Mỗi nhóm có chỗ cuộn riêng, xem nhóm khác thì về đầu
                key(sort.group) { Apps(sort, model.grip, tiles, onHaptic) }
            }
        }
        Hint(sort)
        Groups(sort, tiles)
    }
}

@Composable
private fun Status(sort: SortModel) {
    if (sort.newName != null) {
        Rename(sort)
        return
    }
    val selected = sort.selected.size
    TextRow(
        if (selected > 0) pluralStringResource(R.plurals.sort_selected, selected, selected) else countText(sort, sort.group),
        gap = Tokens.SortSheet.statusGap,
        strong = true,
    ) {
        val group = sort.group
        if (selected == 0 && group != null) {
            val rename = stringResource(R.string.overview_rename, sort.nameOf(group))
            Box(
                Modifier
                    .size(Tokens.SortSheet.rowHeight)
                    .plate(Tokens.Control.fill, Tokens.Radius.button)
                    .semantics { contentDescription = rename }
                    .press(onClick = sort::startRename),
                contentAlignment = Alignment.Center,
            ) { Glyph(Glyphs.edit, Tokens.SortSheet.renameGlyph) }
        }
        if (sort.apps.isNotEmpty()) {
            SmallButton(stringResource(if (selected > 0) R.string.sort_select_none else R.string.sort_select_all), sort::toggleAll)
        }
    }
}

/** Thế chỗ dòng tên nhóm trong lúc đổi tên. Bảng đóng giữa chừng thì ô chữ mất focus nên vẫn lưu. */
@Composable
private fun Rename(sort: SortModel) {
    val label = stringResource(R.string.overview_rename, nameOf(sort, sort.group))
    StatusRow(Tokens.SortSheet.statusGap) {
        NameField(
            sort.newName.orEmpty(),
            Tokens.SortSheet.MAX_NAME_LENGTH,
            AeroText.rowStrong,
            onDone = { sort.finishRename() },
            Modifier.weight(1f).height(Tokens.SortSheet.rowHeight).semantics { contentDescription = label },
            onChange = sort::typeName,
        )
        SmallButton(stringResource(R.string.done), sort::finishRename, strong = true)
    }
}

/** Tên ô nhóm, null là ô Chưa rõ. */
@Composable
private fun nameOf(sort: SortModel, group: AppCategory?) = group?.let(sort::nameOf) ?: stringResource(R.string.sort_unsure)

@Composable
private fun countText(sort: SortModel, group: AppCategory?): String {
    val count = sort.appsIn(group).size
    return pluralStringResource(R.plurals.sort_group_count, count, nameOf(sort, group), count)
}

/** Vừa chuyển xong thì là kết quả kèm nút Hoàn tác, lúc khác là lời nhắc bước tiếp theo. */
@Composable
private fun Hint(sort: SortModel) {
    val move = sort.lastMove
    val text = when {
        move != null -> pluralStringResource(R.plurals.sort_moved, move.before.size, move.before.size, sort.nameOf(move.to))
        sort.apps.isEmpty() -> ""
        sort.lift != null -> stringResource(R.string.sort_hint_drop)
        sort.selected.isNotEmpty() -> stringResource(R.string.sort_hint_drag)
        else -> stringResource(R.string.sort_hint_select)
    }
    TextRow(text, gap = Tokens.SortSheet.hintGap, spoken = move != null) {
        if (move != null) SmallButton(stringResource(R.string.undo), sort::undo, strong = true)
    }
}

/**
 * Dòng chữ có thể kèm một nút ở cuối, cách trên dưới [gap]. Màn hình hẹp hoặc chữ to thì chữ xuống dòng, lấn vào hai khoảng hở đó.
 * [spoken] là trình đọc màn hình đọc ngay khi chữ hiện ra.
 */
@Composable
private fun TextRow(
    text: String,
    gap: Dp,
    strong: Boolean = false,
    spoken: Boolean = false,
    button: @Composable () -> Unit,
) {
    StatusRow(gap) {
        BasicText(
            text,
            Modifier.weight(1f).semantics { if (spoken) liveRegion = LiveRegionMode.Polite },
            style = if (strong) AeroText.rowStrong else AeroText.body,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        button()
    }
}

@Composable
private fun StatusRow(gap: Dp, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(Tokens.SortSheet.rowHeight + gap * 2)
            .padding(start = Tokens.SortSheet.rowStart, end = Tokens.SortSheet.rowEnd),
        horizontalArrangement = Arrangement.spacedBy(Tokens.SortSheet.buttonGap),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

// Lưới app

@Composable
private fun Apps(sort: SortModel, grip: Grip, tiles: Map<AppCategory, LayoutCoordinates>, onHaptic: () -> Unit) {
    // Mở từ menu của một app thì cuộn sẵn tới app đó
    val grid = rememberLazyGridState(sort.apps.indexOfFirst(sort::isSelected).coerceAtLeast(0))
    val targets = AppCategory.entries.filter(sort::accepts)
        .map { it to stringResource(R.string.sort_move_to, sort.nameOf(it)) }
    // Lưới nhận chạm thay cho các ô, nên phải báo cho từng ô biết để sáng lên
    val touches = remember { mutableMapOf<AppKey, MutableInteractionSource>() }
    val touchOn = { app: AppEntry -> touches.getOrPut(app.key) { MutableInteractionSource() } }
    LazyVerticalGrid(
        GridCells.Fixed(Tokens.SortSheet.COLUMNS),
        Modifier.fillMaxSize().sortGestures(sort, grip, grid, tiles, touchOn, onHaptic),
        state = grid,
        contentPadding = PaddingValues(Tokens.SortSheet.panePadding),
        horizontalArrangement = Arrangement.spacedBy(Tokens.SortSheet.cellGap),
        verticalArrangement = Arrangement.spacedBy(Tokens.SortSheet.cellGap),
    ) {
        items(sort.apps, key = { it.key.toString() }) { app -> AppCell(sort, app, touchOn(app), targets) }
    }
}

/** Chạm và kéo do lưới xử lý, ở đây chỉ khai báo cho trình đọc màn hình. */
@Composable
private fun AppCell(sort: SortModel, app: AppEntry, touch: InteractionSource, targets: List<Pair<AppCategory, String>>) {
    val chosen = sort.isSelected(app)
    val frame = if (chosen) {
        val shape = RoundedCornerShape(Tokens.SortSheet.cellRadius)
        Modifier
            .background(Tokens.SortSheet.chosenFill, shape)
            .border(Tokens.SortSheet.chosenBorderWidth, Tokens.SortSheet.chosenBorder, shape)
    } else {
        Modifier
    }
    Column(
        Modifier
            .fillMaxWidth()
            .height(Tokens.SortSheet.cellHeight)
            .alpha(if (chosen && sort.lift != null) Tokens.SortSheet.LIFTED_ALPHA else 1f)
            .then(frame)
            .semantics(mergeDescendants = true) {
                role = Role.Checkbox
                toggleableState = ToggleableState(chosen)
                onClick {
                    sort.toggle(app)
                    true
                }
                customActions = targets.map { (category, label) ->
                    CustomAccessibilityAction(label) {
                        sort.move(app, category)
                        true
                    }
                }
            }
            .padding(top = Tokens.SortSheet.iconTop),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Tokens.SortSheet.labelGap),
    ) {
        Box {
            AppIcon(app.icon, Tokens.SortSheet.icon, Tokens.SortSheet.iconRadius, Modifier.pressGlow(touch, Tokens.SortSheet.iconRadius))
            if (chosen) {
                Mark(
                    Tokens.SortSheet.check,
                    Modifier.align(Alignment.TopEnd).centeredOnCorner(
                        Tokens.SortSheet.check,
                        Tokens.SortSheet.checkX,
                        Tokens.SortSheet.checkY,
                    ),
                ) { Glyph(Glyphs.done, Tokens.SortSheet.checkGlyph, tint = Tokens.Palette.textOnLight) }
            }
        }
        BasicText(
            app.label,
            Modifier.padding(horizontal = Tokens.SortSheet.cellGap),
            style = AeroText.cell,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Đặt tâm của hình cỡ [size] cách góc trên phải một khoảng [x], [y]. */
private fun Modifier.centeredOnCorner(size: Dp, x: Dp, y: Dp) = offset(size / 2 + x, y - size / 2)

/** Hình tròn xanh viền tối: dấu chọn và số lượng. */
@Composable
private fun Mark(size: Dp, modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .size(size)
            .background(Tokens.Palette.accent, CircleShape)
            .border(Tokens.SortSheet.markRingWidth, Tokens.SortSheet.markRing, CircleShape),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * Chạm để chọn, vuốt ngang để quét chọn, giữ để nhấc cả chồng đang chọn. Vuốt dọc thì để lưới tự cuộn.
 * Theo dõi bằng lượt Initial để kịp giành thao tác vuốt ngang trước khi lưới coi đó là cuộn.
 */
@Composable
private fun Modifier.sortGestures(
    sort: SortModel,
    grip: Grip,
    grid: LazyGridState,
    tiles: Map<AppCategory, LayoutCoordinates>,
    touchOn: (AppEntry) -> MutableInteractionSource,
    onHaptic: () -> Unit,
): Modifier {
    val haptic by rememberUpdatedState(onHaptic)
    val view = LocalView.current
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onPlaced { place[0] = it }.pointerInput(sort, grid) {
        val slop = Tokens.Gesture.longPressSlop.toPx()
        val padding = Tokens.SortSheet.panePadding.toPx()
        fun appAt(point: Offset): AppEntry? {
            // Hàng bị khuất một phần vẫn có trong danh sách
            if (point.y < 0 || point.y > size.height) return null
            val at = point - Offset(padding, padding)
            val cell = grid.layoutInfo.visibleItemsInfo.find { Rect(it.offset.toOffset(), it.size.toSize()).contains(at) }
            return cell?.let { sort.apps.find { app -> app.key.toString() == it.key } }
        }

        fun toRoot(point: Offset) = place[0]?.takeIf { it.isAttached }?.localToRoot(point) ?: point

        fun drag(point: Offset) {
            val finger = toRoot(point) + grip.drift
            val before = sort.lift?.over
            sort.moveLift(finger, tiles.entries.find { (_, tile) -> tile.isAttached && tile.boundsInRoot().contains(finger) }?.key)
            val over = sort.lift?.over
            if (over != null && over != before) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // Chạm lúc danh sách còn trôi là để dừng lại, không phải để chọn. Phải đọc sau khi chạm, vì trước đó là lúc vừa cuộn xong
            val gliding = grid.isScrollInProgress
            val app = appAt(down.position)
            val touch = app?.takeIf { !gliding }?.let(touchOn)
            when (val end = awaitPress(down.id, down.position, slop, PointerEventPass.Initial, touch)) {
                PressEnd.Up -> if (!gliding && app != null) sort.toggle(app)
                PressEnd.Held -> if (!gliding && app != null) {
                    haptic()
                    sort.startLift(app, toRoot(down.position))
                    lift(sort, down, ::drag)
                }
                is PressEnd.Moved -> {
                    val moved = end.position - down.position
                    if (abs(moved.x) > abs(moved.y)) sweep(sort, down, end.position, ::appAt)
                }
                PressEnd.Lost -> Unit
            }
        }
    }
}

/** Kéo chồng app tới khi nhấc tay. */
private suspend fun AwaitPointerEventScope.lift(sort: SortModel, down: PointerInputChange, onDrag: (Offset) -> Unit) {
    try {
        while (true) {
            val change = nextOwned(down.id) ?: return
            onDrag(change.position)
            if (change.changedToUpIgnoreConsumed()) {
                sort.dropLift()
                return
            }
        }
    } finally {
        // Bảng đóng hoặc hệ thống lấy mất thao tác giữa chừng
        sort.cancelLift()
    }
}

/** Quét chọn mọi app ngón tay đi qua. App đầu tiên đang được chọn thì cả lượt là bỏ chọn. */
private suspend fun AwaitPointerEventScope.sweep(
    sort: SortModel,
    down: PointerInputChange,
    movedTo: Offset,
    appAt: (Offset) -> AppEntry?,
) {
    currentEvent.changes.forEach { it.consume() }
    val step = Tokens.SortSheet.cellGap.toPx()
    var selecting: Boolean? = null
    var last = down.position
    // Vuốt nhanh thì giữa hai lần báo có thể nhảy qua cả ô, nên dò dọc đường đi
    fun pass(to: Offset) {
        val steps = ceil((to - last).getDistance() / step).toInt().coerceAtLeast(1)
        for (index in 0..steps) {
            val app = appAt(lerp(last, to, index / steps.toFloat())) ?: continue
            val on = selecting ?: !sort.isSelected(app)
            selecting = on
            sort.select(app, on)
        }
        last = to
    }
    pass(movedTo)
    while (true) {
        val change = nextOwned(down.id) ?: return
        pass(change.position)
        if (change.changedToUpIgnoreConsumed()) return
    }
}

// Các nhóm

@Composable
private fun Groups(sort: SortModel, tiles: MutableMap<AppCategory, LayoutCoordinates>) {
    Column(verticalArrangement = Arrangement.spacedBy(Tokens.SortSheet.tileGap)) {
        for (row in SortModel.groups.chunked(Tokens.SortSheet.TILE_COLUMNS)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Tokens.SortSheet.tileGap)) {
                for (group in row) {
                    Tile(sort, group, Modifier.weight(1f).onPlaced { if (group != null) tiles[group] = it })
                }
            }
        }
    }
}

/** Viền và nền của ô nhóm. [grow] là phần nở ra ngoài khi chồng app đang ở trên. */
private class TileLook(val fill: Color, val border: Color, val width: Dp, val grow: Dp = 0.dp)

private fun SortModel.lookOf(group: AppCategory?): TileLook {
    val lift = lift
    return when {
        group == this.group -> TileLook(Tokens.Control.fillSelected, Tokens.SortSheet.viewedBorder, Tokens.SortSheet.viewedBorderWidth)
        lift == null || !accepts(group) -> TileLook(Tokens.Control.paneFill, Tokens.Control.border, Tokens.Control.borderWidth)
        lift.over == group ->
            TileLook(Tokens.SortSheet.overFill, Tokens.Control.solid, Tokens.SortSheet.overBorderWidth, Tokens.SortSheet.overGrow)
        else -> TileLook(Tokens.SortSheet.readyFill, Tokens.SortSheet.readyBorder, Tokens.Control.borderWidth)
    }
}

private fun Modifier.tile(look: TileLook) = drawBehind {
    val line = look.width.toPx()
    val grow = look.grow.toPx()
    fun box(inset: Float, color: Color, stroke: Stroke?) = drawRoundRect(
        color,
        Offset(inset - grow, inset - grow),
        Size(size.width + (grow - inset) * 2, size.height + (grow - inset) * 2),
        CornerRadius(Tokens.Radius.listPane.toPx() - inset),
        stroke ?: Fill,
    )
    box(0f, look.fill, null)
    box(line / 2, look.border, Stroke(line))
}

@Composable
private fun Tile(sort: SortModel, group: AppCategory?, modifier: Modifier) {
    val spoken = countText(sort, group)
    val viewed = group == sort.group
    Column(
        modifier
            .height(Tokens.SortSheet.tileHeight)
            .alpha(if (sort.lift != null && !sort.accepts(group)) Tokens.SortSheet.CLOSED_ALPHA else 1f)
            .tile(sort.lookOf(group))
            .press(role = Role.Tab, radius = Tokens.Radius.listPane) { sort.tapGroup(group) }
            .semantics {
                contentDescription = spoken
                selected = viewed
            }
            .padding(Tokens.SortSheet.tilePadding),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(Tokens.SortSheet.tileIconGap)) {
            BasicText(
                nameOf(sort, group),
                Modifier.weight(1f),
                style = AeroText.bodyStrong,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // Thiếu chỗ thì nhỏ lại, vì cắt đuôi thì Công việc và Công cụ trông như nhau
                autoSize = TextAutoSize.StepBased(Tokens.SortSheet.nameMin, Tokens.Type.body, Tokens.SortSheet.nameStep),
            )
            BasicText("${sort.appsIn(group).size}", style = AeroText.body)
        }
        // Máy hẹp thì bớt icon, không bóp nhỏ icon cuối
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Tokens.SortSheet.tileIconGap), maxLines = 1) {
            for (app in sort.topApps(group)) AppIcon(app.icon, Tokens.SortSheet.tileIcon, Tokens.SortSheet.tileIconRadius)
        }
    }
}

// Chồng app đang kéo

/** Nằm phía trên ngón tay để không bị che, và trên cả taskbar. App được giữ ở trên cùng. */
@Composable
fun SortPile(sort: SortModel) {
    val lift = sort.lift ?: return
    val (front, others) = sort.selected.partition { it.key == lift.front }
    val shown = front + others.asReversed().take(Tokens.SortSheet.PILE_SHOWN - 1)
    val radius = Tokens.SortSheet.iconRadius
    Box(
        Modifier
            .offset {
                val side = Tokens.SortSheet.pileIcon.toPx()
                val corner = sort.finger - Offset(side / 2, side + Tokens.SortSheet.pileAbove.toPx())
                IntOffset(corner.x.roundToInt(), corner.y.roundToInt())
            }
            .size(Tokens.SortSheet.pileIcon)
            .clearAndSetSemantics {},
    ) {
        for (index in shown.indices.reversed()) {
            AppIcon(
                shown[index].icon,
                Tokens.SortSheet.pileIcon,
                radius,
                Modifier
                    .offset(-Tokens.SortSheet.pileStepX * index, Tokens.SortSheet.pileStepY * index)
                    .border(Tokens.Glass.borderWidth, Tokens.Glass.borderOuter, RoundedCornerShape(radius)),
            )
        }
        Mark(
            Tokens.SortSheet.pileCount,
            Modifier.align(Alignment.TopEnd).centeredOnCorner(
                Tokens.SortSheet.pileCount,
                0.dp,
                0.dp,
            ),
        ) { BasicText("${sort.selected.size}", style = AeroText.bodyStrong.copy(color = Tokens.Palette.textOnLight)) }
    }
}
