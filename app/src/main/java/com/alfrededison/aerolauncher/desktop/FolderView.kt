package com.alfrededison.aerolauncher.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.GlassCorners
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.glass.GlassSurface
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.model.FolderEntry
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.ui.AppIcon
import com.alfrededison.aerolauncher.ui.GlassPanel
import com.alfrededison.aerolauncher.ui.NameField
import com.alfrededison.aerolauncher.ui.PanelBackdrop
import com.alfrededison.aerolauncher.ui.PanelEntrance
import com.alfrededison.aerolauncher.ui.PressEnd
import com.alfrededison.aerolauncher.ui.awaitPress
import com.alfrededison.aerolauncher.ui.nextOwned
import com.alfrededison.aerolauncher.ui.press
import com.alfrededison.aerolauncher.ui.pressGlow

/** Chỗ của các phần trong thư mục, để biết ngón tay đang ở đâu. */
private class FolderPlaces(val grid: LazyGridState) {
    var root: LayoutCoordinates? = null
    var panel: LayoutCoordinates? = null
    var cells: LayoutCoordinates? = null
    private val touches = mutableMapOf<ItemContent, MutableInteractionSource>()

    /** Góc trên trái của thứ đang kéo. */
    var corner by mutableStateOf(Offset.Zero)

    /** Lưới đang tự cuộn lên (-1) hay xuống (1) vì ngón tay ở gần mép. */
    var scrolling by mutableIntStateOf(0)

    fun touchOn(content: ItemContent) = touches.getOrPut(content) { MutableInteractionSource() }

    private fun bounds(place: LayoutCoordinates?): Rect? {
        val root = root?.takeIf { it.isAttached } ?: return null
        return place?.takeIf { it.isAttached }?.let { root.localBoundingBoxOf(it, clipBounds = false) }
    }

    fun holds(finger: Offset) = bounds(panel)?.contains(finger) == true

    fun gridBounds() = bounds(cells)

    /** Ô dưới [finger] và khung của nó trên màn hình. */
    fun entryAt(finger: Offset, contents: List<ItemContent>): Pair<ItemContent, Rect>? {
        val area = gridBounds()?.takeIf { it.contains(finger) } ?: return null
        val cell = cellAt(finger - area.topLeft) ?: return null
        val content = contents.getOrNull(cell.index) ?: return null
        return content to cell.bounds().translate(area.topLeft)
    }

    /** Vị trí trong thư mục ứng với [finger]. Ngoài lưới thì lấy chỗ gần nhất, sau thứ cuối cùng thì là cuối. */
    fun indexAt(finger: Offset): Int? {
        val area = gridBounds() ?: return null
        val at = finger - area.topLeft
        val inside = Offset(at.x.coerceIn(0f, area.width - 1), at.y.coerceIn(0f, area.height - 1))
        cellAt(inside)?.let { return it.index }
        val last = grid.layoutInfo.visibleItemsInfo.lastOrNull() ?: return null
        return last.index.takeIf { it == grid.layoutInfo.totalItemsCount - 1 && inside.y >= last.offset.y }
    }

    private fun cellAt(point: Offset) = grid.layoutInfo.visibleItemsInfo.find { it.bounds().contains(point) }

    private fun LazyGridItemInfo.bounds() = Rect(offset.toOffset(), size.toSize())
}

/**
 * Thư mục đang mở, nằm giữa màn hình phía trên taskbar. Chạm ra ngoài thì đóng.
 * [item] là null khi thư mục đã đóng mà ngón tay còn đang kéo một thứ từ trong đó ra desktop.
 */
@Composable
fun BoxScope.FolderView(
    model: LauncherModel,
    item: DesktopItem?,
    geometry: DesktopGeometry,
    backdrop: PanelBackdrop,
    style: GlassStyle,
    onHaptic: () -> Unit,
) {
    val grid = rememberLazyGridState()
    val places = remember(grid) { FolderPlaces(grid) }
    Box(
        Modifier
            .fillMaxSize()
            .onPlaced { places.root = it }
            .folderGestures(model, geometry, places, onHaptic),
    ) {
        if (item?.folder == null) return@Box
        Box(
            Modifier
                .fillMaxSize()
                .background(Tokens.Glass.desktopScrim)
                .pointerInput(Unit) { detectTapGestures { model.closeFolder() } }
                .clearAndSetSemantics {},
        )
        FolderPanel(model, item, geometry, backdrop, style, places, onHaptic)
        model.entryLift?.let { LiftedEntry(model, it.entry.content, places) }
    }
    AutoScroll(model, places)
}

@Composable
private fun BoxScope.FolderPanel(
    model: LauncherModel,
    item: DesktopItem,
    geometry: DesktopGeometry,
    backdrop: PanelBackdrop,
    style: GlassStyle,
    places: FolderPlaces,
    onHaptic: () -> Unit,
) {
    val folder = item.folder ?: return
    val lift = model.entryLift
    val contents = lift?.order ?: folder.contents
    val taskbar = with(geometry.density) { (geometry.screen.height - geometry.taskbarTop(model.settings.taskbarSize)).toDp() }
    GlassPanel(
        backdrop,
        style,
        GlassSurface.ContextMenu,
        GlassCorners(Tokens.Radius.startMenuTop),
        PanelEntrance.Pop,
        Modifier
            .align(Alignment.Center)
            .padding(start = Tokens.Folder.margin, end = Tokens.Folder.margin, bottom = taskbar)
            .widthIn(max = Tokens.Folder.width)
            .fillMaxWidth()
            .onPlaced { places.panel = it },
        scrim = Tokens.Glass.desktopScrim,
    ) {
        Column(Modifier.padding(Tokens.Folder.padding)) {
            FolderTitle(model, folder)
            LazyVerticalGrid(
                GridCells.Fixed(Tokens.Folder.COLUMNS),
                Modifier
                    .heightIn(max = Tokens.Folder.cellHeight * Tokens.Folder.MAX_ROWS)
                    .onPlaced { places.cells = it },
                state = places.grid,
            ) {
                itemsIndexed(contents, key = { _, content -> content.toString() }) { index, content ->
                    EntryButton(
                        model,
                        FolderEntry(item.id, content),
                        index,
                        contents.lastIndex,
                        places.touchOn(content),
                        lifted = content == lift?.entry?.content,
                        onHaptic,
                        Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                    )
                }
            }
        }
    }
}

/** Tên thư mục, chạm vào thì đổi tên tại chỗ. */
@Composable
private fun FolderTitle(model: LauncherModel, folder: ItemContent.Folder) {
    val rename = stringResource(R.string.overview_rename, folder.name)
    val place = Modifier.fillMaxWidth().height(Tokens.Folder.titleHeight)
    if (model.folderName != null) {
        NameField(
            folder.name,
            Tokens.Folder.MAX_NAME_LENGTH,
            AeroText.title,
            onDone = { model.finishFolderName() },
            place.semantics { contentDescription = rename },
            onChange = model::typeFolderName,
        )
        return
    }
    Box(
        place
            .semantics { contentDescription = rename }
            .press(onClick = model::startFolderName)
            .padding(horizontal = Tokens.Folder.titleStart),
        contentAlignment = Alignment.CenterStart,
    ) { BasicText(folder.name, style = AeroText.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** Chạm, giữ và kéo do [folderGestures] xử lý, ở đây chỉ khai báo cho trình đọc màn hình. */
@Composable
private fun EntryButton(
    model: LauncherModel,
    entry: FolderEntry,
    index: Int,
    last: Int,
    touch: InteractionSource,
    lifted: Boolean,
    onHaptic: () -> Unit,
    modifier: Modifier,
) {
    val content = entry.content
    val label = model.labelOf(content)
    val badge = model.badgeOf(content)
    val spoken = if (badge > 0) pluralStringResource(R.plurals.badge_label, badge, label, badge) else label
    val earlier = stringResource(R.string.folder_move_earlier)
    val later = stringResource(R.string.folder_move_later)
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun move(label: String, to: Int) = CustomAccessibilityAction(label) {
        model.moveEntry(entry, to)
        true
    }
    Box(
        modifier
            .onPlaced { place[0] = it }
            .fillMaxWidth()
            .height(Tokens.Folder.cellHeight)
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
                role = Role.Button
                onClick {
                    model.open(content)
                    true
                }
                onLongClick {
                    place[0]?.takeIf { it.isAttached }?.let {
                        onHaptic()
                        model.holdEntry(entry, it.localToRoot(it.size.toSize().center))
                    }
                    true
                }
                customActions = listOfNotNull(
                    move(earlier, index - 1).takeIf { index > 0 },
                    move(later, index + 1).takeIf { index < last },
                )
            }
            .drawBehind { if (lifted) dropGhost(size.toRect()) },
    ) {
        // Thứ đang kéo đã được vẽ dưới ngón tay
        if (!lifted) EntryFace(model, content, badge, Modifier.pressGlow(touch, Tokens.Radius.desktopIcon))
    }
}

private fun LauncherModel.badgeOf(content: ItemContent) = (content as? ItemContent.App)?.let { badge(it.key) } ?: 0

@Composable
private fun EntryFace(model: LauncherModel, content: ItemContent, badge: Int, icon: Modifier = Modifier) {
    Column(
        Modifier.fillMaxWidth().padding(top = Tokens.Desktop.iconTop),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Tokens.Desktop.iconLabelGap),
    ) {
        AppIcon(model.iconOf(content), Tokens.Desktop.icon, Tokens.Radius.desktopIcon, icon, badge)
        BasicText(
            model.labelOf(content),
            Modifier.fillMaxWidth().clearAndSetSemantics {},
            style = AeroText.cell.copy(textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Thứ đang kéo, đi theo ngón tay phía trên bảng. */
@Composable
private fun LiftedEntry(model: LauncherModel, content: ItemContent, places: FolderPlaces) {
    val width = with(LocalDensity.current) { ((places.gridBounds()?.width ?: return) / Tokens.Folder.COLUMNS).toDp() }
    Box(
        Modifier
            .size(width, Tokens.Folder.cellHeight)
            .graphicsLayer {
                place(Placement(places.corner.x, places.corner.y, Tokens.Edit.LIFT_SCALE))
                alpha = Tokens.Edit.LIFT_ALPHA
            }
            .clearAndSetSemantics {},
    ) { EntryFace(model, content, badge = 0) }
}

/** Cuộn lưới trong lúc thứ đang kéo nằm gần mép trên hoặc mép dưới. */
@Composable
private fun AutoScroll(model: LauncherModel, places: FolderPlaces) {
    val direction = places.scrolling
    if (direction == 0 || model.entryLift == null) return
    val speed = with(LocalDensity.current) { Tokens.Folder.scrollSpeed.toPx() }
    LaunchedEffect(direction) {
        var last = withFrameNanos { it }
        while (if (direction > 0) places.grid.canScrollForward else places.grid.canScrollBackward) {
            val now = withFrameNanos { it }
            // Không mở một lượt cuộn riêng, vì đổi chỗ các ô giữa chừng sẽ làm lượt đó dừng lại
            places.grid.dispatchRawDelta(direction * speed * (now - last) / NANOS_PER_SECOND)
            last = now
        }
    }
}

private const val NANOS_PER_SECOND = 1e9f

/**
 * Chạm để mở, giữ để hiện menu, giữ rồi kéo để đổi chỗ hoặc đưa ra desktop. Vuốt thì để lưới tự cuộn.
 * Nhận ở lớp ngoài cùng chứ không ở từng ô, vì khi kéo ra ngoài thì cả bảng lẫn ô không còn nữa.
 */
@Composable
private fun Modifier.folderGestures(
    model: LauncherModel,
    geometry: DesktopGeometry,
    places: FolderPlaces,
    onHaptic: () -> Unit,
): Modifier {
    val haptic by rememberUpdatedState(onHaptic)
    return pointerInput(model, geometry, places) {
        val slop = Tokens.Gesture.longPressSlop.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // Chạm lúc lưới còn trôi là để dừng lại
            if (places.grid.isScrollInProgress) return@awaitEachGesture
            val folder = model.openFolder ?: return@awaitEachGesture
            val (content, bounds) = places.entryAt(down.position, folder.contents) ?: return@awaitEachGesture
            when (awaitPress(down.id, down.position, slop, PointerEventPass.Initial, places.touchOn(content))) {
                PressEnd.Up -> model.open(content)
                PressEnd.Held -> {
                    haptic()
                    val entry = FolderEntry(folder.id, content)
                    model.holdEntry(entry, down.position)
                    awaitMove(down, slop)?.let { dragEntry(model, geometry, places, down, it, entry, bounds, haptic) }
                }
                is PressEnd.Moved, PressEnd.Lost -> Unit
            }
        }
    }
}

/** Kéo [entry], lúc đầu nằm trong khung [from]. Ra khỏi bảng thì thành kéo một ô trên desktop. */
private suspend fun AwaitPointerEventScope.dragEntry(
    model: LauncherModel,
    geometry: DesktopGeometry,
    places: FolderPlaces,
    down: PointerInputChange,
    movedTo: Offset,
    entry: FolderEntry,
    from: Rect,
    onHaptic: () -> Unit,
) {
    val grab = down.position - from.topLeft
    val edge = Tokens.Folder.scrollEdge.toPx()
    var finger = movedTo + model.grip.drift
    fun follow() {
        places.corner = finger - grab
        val grid = places.grid
        val area = places.gridBounds() ?: return
        places.scrolling = when {
            finger.y < area.top + edge && grid.canScrollBackward -> -1
            finger.y > area.bottom - edge && grid.canScrollForward -> 1
            else -> 0
        }
        val to = places.indexAt(finger) ?: return
        // Lưới giữ ô đầu tiên đứng yên trên màn hình, nên dời chính ô đó thì cả lưới nhảy theo
        if (model.moveEntryLift(to)) grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
    }
    model.startEntryLift(entry)
    try {
        var up = false
        while (up || places.holds(finger)) {
            if (up) return model.dropEntryLift()
            follow()
            val wait = if (places.scrolling == 0) Long.MAX_VALUE else SCROLL_CHECK_MS
            when (val change = withTimeoutOrNull(wait) { nextOwned(down.id) ?: Ended }) {
                // Lưới tự cuộn thì dưới ngón tay đã là ô khác
                null -> Unit
                is PointerInputChange -> {
                    finger = change.position + model.grip.drift
                    up = change.changedToUp()
                }
                else -> return
            }
        }
        // Ô trên desktop rộng khác ô trong thư mục, dời đi để icon vẫn ở đúng dưới ngón tay
        model.pullEntry(finger, finger - grab - Offset((geometry.cellWidth - from.width) / 2, 0f))
        carry(model, geometry, down, finger - model.grip.drift, onHaptic)
    } finally {
        places.scrolling = 0
        // Thư mục đóng hoặc hệ thống lấy mất thao tác giữa chừng
        model.cancelEntryLift()
        if (model.isPulling) model.cancelLift()
    }
}

/** Đang tự cuộn thì bấy lâu xem lại một lần ngón tay ở trên ô nào. */
private const val SCROLL_CHECK_MS = 50L
