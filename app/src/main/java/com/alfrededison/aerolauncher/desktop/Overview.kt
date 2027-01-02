package com.alfrededison.aerolauncher.desktop

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.Desktop
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.ui.Glyph
import com.alfrededison.aerolauncher.ui.Glyphs
import com.alfrededison.aerolauncher.ui.NameField
import com.alfrededison.aerolauncher.ui.plate
import com.alfrededison.aerolauncher.ui.press
import com.alfrededison.aerolauncher.ui.pressGlow
import com.alfrededison.aerolauncher.ui.pressed
import kotlin.math.roundToInt

/**
 * Phần bấm được của màn hình xem tất cả desktop: tên, nút chọn làm mặc định, nút xóa, nút thêm và kéo đổi thứ tự.
 * Hình thu nhỏ là chính các trang thật do [DesktopPages] vẽ bên dưới.
 */
@Composable
fun Overview(model: LauncherModel, geometry: DesktopGeometry, placer: PagePlacer) {
    val density = LocalDensity.current
    val desktops = model.layout.desktops
    val grid = geometry.overview(overviewSlots(desktops.size))
    var renaming by remember { mutableStateOf<Long?>(null) }
    val dragging = placer.dragged != null

    // Tên ở hàng dưới có thể nằm sau bàn phím
    val keyboard = WindowInsets.ime.getBottom(density)
    val nameBottom = with(density) {
        val index = desktops.indexOfFirst { it.id == renaming }
        if (index < 0) 0f else grid.spot(index).y + grid.thumb.height + (Tokens.Overview.labelGap * 2 + Tokens.Overview.labelHeight).toPx()
    }
    val shift = (nameBottom - (geometry.screen.height - keyboard)).coerceAtLeast(0f)
    SideEffect { placer.overviewShift = shift }

    Box(
        Modifier
            .fillMaxSize()
            // Chặn chạm lọt xuống các ô thật bên dưới
            .pointerInput(Unit) { detectTapGestures { renaming = null } }
            .graphicsLayer {
                alpha = placer.overview
                translationY = -placer.overviewShift
            },
    ) {
        Header(geometry, onDone = model::toggleOverview)
        desktops.forEachIndexed { index, desktop ->
            key(desktop.id) {
                val spot = { placer.spots[desktop.id]?.invoke() ?: grid.spot(index) }
                ThumbTouch(model, placer, geometry, grid, index, desktop, spot)
                if (!dragging) {
                    ThumbName(
                        desktop,
                        current = index == model.desktop.page,
                        editing = renaming == desktop.id,
                        grid,
                        spot,
                        onEdit = { renaming = desktop.id },
                        onDone = {
                            model.renameDesktop(desktop.id, it)
                            if (renaming == desktop.id) renaming = null
                        },
                    )
                    if (desktops.size > 1) {
                        HomeButton(desktop, chosen = index == model.layout.homeIndex, spot) { model.setHome(desktop.id) }
                        DeleteButton(desktop, grid, spot) { model.removeDesktop(desktop.id) }
                    }
                }
            }
        }
        if (desktops.size < Tokens.Desktop.MAX_DESKTOPS && !dragging) {
            AddButton(grid, grid.spot(desktops.size), model::addDesktop)
        }
    }
}

@Composable
private fun BoxScope.Header(geometry: DesktopGeometry, onDone: () -> Unit) {
    Row(
        Modifier
            .align(Alignment.TopStart)
            .offset { IntOffset(0, geometry.originY.roundToInt()) }
            .fillMaxWidth()
            .padding(start = Tokens.Overview.headerStart, end = Tokens.Overview.headerEnd)
            .height(Tokens.Overview.headerHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            stringResource(R.string.overview_title),
            Modifier.weight(1f).semantics { heading() },
            style = AeroText.heading,
        )
        Box(
            Modifier
                .height(Tokens.Control.touch)
                .plate(Tokens.Control.headerFill, Tokens.Radius.largeButton, Tokens.Control.headerBorder)
                .press(radius = Tokens.Radius.largeButton, onClick = onDone)
                .padding(horizontal = Tokens.Overview.buttonPadding),
            contentAlignment = Alignment.Center,
        ) { BasicText(stringResource(R.string.done), style = AeroText.button) }
    }
}

private fun Offset.toIntOffset() = IntOffset(x.roundToInt(), y.roundToInt())

/** Chạm để mở desktop, kéo để đổi thứ tự. */
@Composable
private fun ThumbTouch(
    model: LauncherModel,
    placer: PagePlacer,
    geometry: DesktopGeometry,
    grid: OverviewGrid,
    index: Int,
    desktop: Desktop,
    spot: () -> Offset,
) {
    val label = stringResource(R.string.overview_open, desktop.name)
    val currentIndex by rememberUpdatedState(index)
    val currentGrid by rememberUpdatedState(grid)
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier
            .offset { spot().toIntOffset() }
            .size(with(geometry.density) { grid.thumb.toDpSize() })
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick {
                    model.openDesktop(currentIndex)
                    true
                }
            }
            .pressGlow(touch, Tokens.Radius.pageThumbnail)
            .pointerInput(desktop.id) {
                val slop = Tokens.Gesture.longPressSlop.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    // Ô này dời theo ngón tay, nên cộng thêm chỗ của nó mới ra vị trí trên màn hình
                    val grab = down.position
                    var moved = false
                    touch.pressed(grab) {
                        var tapped = false
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || change.isConsumed) break
                            change.consume()
                            if (!change.pressed) {
                                tapped = !moved
                                break
                            }
                            val finger = spot().toIntOffset().let { Offset(it.x.toFloat(), it.y.toFloat()) } + change.position
                            val corner = finger + model.grip.drift - grab
                            if (!moved && (change.position - grab).getDistance() < slop) continue
                            moved = true
                            placer.dragged = DraggedThumb(desktop.id, corner)
                            model.moveDesktop(desktop.id, currentGrid.nearest(corner, model.layout.desktops.size))
                        }
                        if (tapped) model.openDesktop(currentIndex)
                        tapped
                    }
                    placer.dragged = null
                }
            },
    )
}

@Composable
private fun ThumbName(
    desktop: Desktop,
    current: Boolean,
    editing: Boolean,
    grid: OverviewGrid,
    spot: () -> Offset,
    onEdit: () -> Unit,
    onDone: (String) -> Unit,
) {
    val density = LocalDensity.current
    val place = Modifier
        .offset { (spot() + Offset(0f, grid.thumb.height + Tokens.Overview.labelGap.toPx())).toIntOffset() }
        .size(with(density) { grid.thumb.width.toDp() }, Tokens.Overview.labelHeight)
    if (editing) {
        NameField(desktop.name, Tokens.Desktop.MAX_NAME_LENGTH, AeroText.body.copy(textAlign = TextAlign.Center), onDone, place)
        return
    }
    val rename = stringResource(R.string.overview_rename, desktop.name)
    Box(place.semantics { contentDescription = rename }.press(onClick = onEdit), contentAlignment = Alignment.Center) {
        BasicText(
            desktop.name,
            style = if (current) AeroText.bodyStrong else AeroText.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Chọn desktop mặc định, ở góc đối diện nút xóa. */
@Composable
private fun HomeButton(desktop: Desktop, chosen: Boolean, spot: () -> Offset, onClick: () -> Unit) = CornerButton(
    stringResource(R.string.overview_home, desktop.name),
    Glyphs.home,
    if (chosen) Tokens.Overview.homeChosen else Tokens.Overview.homeIdle,
    { spot() + Offset(-(Tokens.Overview.deleteX + Tokens.Overview.deleteTouch).toPx(), Tokens.Overview.deleteY.toPx()) },
    onClick,
    Modifier.semantics { selected = chosen },
)

@Composable
private fun DeleteButton(desktop: Desktop, grid: OverviewGrid, spot: () -> Offset, onClick: () -> Unit) = CornerButton(
    stringResource(R.string.overview_delete, desktop.name),
    Glyphs.remove,
    Tokens.Edit.remove,
    { spot() + Offset(grid.thumb.width + Tokens.Overview.deleteX.toPx(), Tokens.Overview.deleteY.toPx()) },
    onClick,
)

/** Nút nhỏ ở góc hình thu nhỏ. [corner] là góc trên trái của vùng chạm. */
@Composable
private fun CornerButton(
    label: String,
    glyph: ImageVector,
    fill: Color,
    corner: Density.() -> Offset,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val touch = remember { MutableInteractionSource() }
    Box(
        modifier
            .offset { corner().toIntOffset() }
            .size(Tokens.Overview.deleteTouch)
            .semantics { contentDescription = label }
            .press(source = touch, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(Tokens.Overview.delete)
                .plate(fill, Tokens.Edit.removeRadius, Tokens.Edit.removeBorder)
                .pressGlow(touch, Tokens.Edit.removeRadius),
            contentAlignment = Alignment.Center,
        ) { Glyph(glyph, Tokens.Overview.deleteGlyph) }
    }
}

@Composable
private fun AddButton(grid: OverviewGrid, spot: Offset, onClick: () -> Unit) {
    val density = LocalDensity.current
    Column(
        Modifier
            .offset { spot.toIntOffset() }
            .size(with(density) { grid.thumb.toDpSize() })
            .drawBehind {
                val line = Tokens.Overview.addBorderWidth.toPx()
                val radius = Tokens.Radius.pageThumbnail.toPx()
                val dash = Tokens.Overview.addDash.toPx()
                drawRoundRect(Tokens.Overview.addFill, cornerRadius = CornerRadius(radius))
                drawRoundRect(
                    Tokens.Overview.addBorder,
                    Offset(line / 2, line / 2),
                    Size(size.width - line, size.height - line),
                    CornerRadius(radius - line / 2),
                    Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
                )
            }
            .press(radius = Tokens.Radius.pageThumbnail, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(Tokens.Overview.addGap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Glyph(Glyphs.add, Tokens.Overview.addGlyph)
        BasicText(stringResource(R.string.overview_add), style = AeroText.body.copy(textAlign = TextAlign.Center))
    }
}
