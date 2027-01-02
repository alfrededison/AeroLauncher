package com.alfrededison.aerolauncher.taskbar

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.apps.AppEntry
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.TaskbarSize
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.desktop.DesktopGeometry
import com.alfrededison.aerolauncher.desktop.PagePlacer
import com.alfrededison.aerolauncher.desktop.Placement
import com.alfrededison.aerolauncher.glass.GlassCorners
import com.alfrededison.aerolauncher.glass.GlassEdge
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.glass.GlassSurface
import com.alfrededison.aerolauncher.glass.bakedBackdrop
import com.alfrededison.aerolauncher.glass.glassCoat
import com.alfrededison.aerolauncher.model.DropZone
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.model.Panel
import com.alfrededison.aerolauncher.ui.AppIcon
import com.alfrededison.aerolauncher.ui.BarButton
import com.alfrededison.aerolauncher.ui.Glyph
import com.alfrededison.aerolauncher.ui.Glyphs
import com.alfrededison.aerolauncher.ui.bleed
import com.alfrededison.aerolauncher.ui.plate
import com.alfrededison.aerolauncher.ui.plateIf
import com.alfrededison.aerolauncher.ui.press
import com.alfrededison.aerolauncher.ui.pressGlow
import com.alfrededison.aerolauncher.ui.tapOrHold
import com.alfrededison.aerolauncher.wallpaper.Wallpaper

/** Taskbar liền hết chiều ngang. Khi sắp xếp thì đổi thành các nút, khi kéo thì đổi thành vùng thả. */
@Composable
fun Taskbar(
    model: LauncherModel,
    geometry: DesktopGeometry,
    placer: PagePlacer,
    wallpaper: Wallpaper?,
    style: GlassStyle,
    onHaptic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val size = model.settings.taskbarSize
    val corners = GlassCorners(0.dp)
    val dimmed = model.panel != null && model.panel != Panel.Settings
    Row(
        modifier
            .fillMaxWidth()
            .height(size.height)
            .bakedBackdrop(wallpaper?.soft, corners, scrim = { if (dimmed) Tokens.Glass.desktopScrim else Color.Transparent }) {
                placer.backdrop(this, Placement(0f, geometry.taskbarTop(size), 1f))
            }
            .glassCoat(style, GlassSurface.Taskbar, corners, GlassEdge.TopLine)
            .padding(horizontal = Tokens.Taskbar.paddingHorizontal),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            model.lift != null -> DropZones(model)
            // Bảng chọn app và widget khi đang sắp xếp vẫn giữ các nút của chế độ sắp xếp
            model.editing -> EditButtons(model, geometry)
            else -> Tasks(model, geometry, size, onHaptic)
        }
    }
}

@Composable
private fun RowScope.Tasks(
    model: LauncherModel,
    geometry: DesktopGeometry,
    size: TaskbarSize,
    onHaptic: () -> Unit,
) {
    StartButton(size.start, model.panel is Panel.Start, model::toggleStart)
    Spacer(Modifier.width(Tokens.Taskbar.startGap))
    val viewAll = stringResource(R.string.overview_button)
    val viewAllTouch = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(size.taskViewWidth, size.cellHeight)
            .semantics {
                contentDescription = viewAll
                role = Role.Button
                selected = model.overview
            }
            .press(source = viewAllTouch, onClick = model::toggleOverview),
        contentAlignment = Alignment.Center,
    ) {
        // Vùng chạm cao bằng ô app, còn nền sáng thì vuông
        Box(
            Modifier
                .size(size.taskViewWidth)
                .plateIf(model.overview, Tokens.Radius.button, Tokens.Control.fillPressed)
                .pressGlow(viewAllTouch, Tokens.Radius.button),
            contentAlignment = Alignment.Center,
        ) { Glyph(Glyphs.taskView, size.icon * Tokens.Taskbar.TASK_VIEW_GLYPH_RATIO) }
    }
    Box(
        Modifier
            .padding(start = Tokens.Taskbar.separatorStart, end = Tokens.Taskbar.separatorEnd)
            .size(Tokens.Taskbar.separatorWidth, size.height - Tokens.Taskbar.separatorInset)
            .background(Tokens.Taskbar.separator),
    )

    val room = taskRoom(with(LocalDensity.current) { geometry.screen.width.toDp() }, size)
    val gap = taskGap(room, size, taskSlots(room, size))
    val pinned = model.pinnedApps()
    val rest = if (model.settings.showRecents) model.recents else emptyList()

    @Composable
    fun Task(app: AppEntry, recent: Boolean) = TaskButton(
        app,
        size,
        recent,
        model.badge(app.key),
        onOpen = { model.open(app.key) },
        onHold = { at ->
            onHaptic()
            val shift = with(geometry.density) { Tokens.Taskbar.menuOffsetX.toPx() }
            model.holdApp(app.key, Offset(at.x - shift, geometry.taskbarTop(size)))
        },
    )

    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
        for (app in pinned) key(app.key) { Task(app, recent = false) }
    }
    if (pinned.isNotEmpty()) Spacer(Modifier.width(gap))

    val list = rememberLazyListState()
    // App mới mở nhảy lên đầu, nên quay về đầu để thấy nó
    LaunchedEffect(rest.firstOrNull()?.key) { list.scrollToItem(0) }
    LazyRow(
        // Lấn sang khoảng trống hai bên, để số thông báo nhô ra không bị xén
        Modifier.weight(1f).bleed(start = Tokens.Taskbar.cellGap, end = Tokens.Taskbar.paddingHorizontal),
        state = list,
        contentPadding = PaddingValues(start = Tokens.Taskbar.cellGap, end = Tokens.Taskbar.paddingHorizontal),
        horizontalArrangement = Arrangement.spacedBy(gap),
        // Luôn dừng ở đúng mép một icon
        flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Start),
    ) {
        items(rest, key = { it.key.toString() }) { Task(it, recent = true) }
    }
}

/** Chiều ngang còn lại cho các ô app. */
internal fun taskRoom(screen: Dp, size: TaskbarSize): Dp = screen - Tokens.Taskbar.paddingHorizontal * 2 -
    size.start - Tokens.Taskbar.startGap - size.taskViewWidth -
    Tokens.Taskbar.separatorStart - Tokens.Taskbar.separatorWidth - Tokens.Taskbar.separatorEnd

/** Số ô app vừa trong [room], cách nhau ít nhất [Tokens.Taskbar.cellGap]. */
internal fun taskSlots(room: Dp, size: TaskbarSize): Int =
    ((room + Tokens.Taskbar.cellGap) / (size.cellWidth + Tokens.Taskbar.cellGap)).toInt().coerceAtLeast(1)

/** Khoảng cách để [slots] ô vừa khít hết chiều ngang, không đổi khi chưa đủ app. */
internal fun taskGap(room: Dp, size: TaskbarSize, slots: Int): Dp =
    if (slots == 1) Tokens.Taskbar.cellGap else (room - size.cellWidth * slots) / (slots - 1)

@Composable
private fun TaskButton(
    app: AppEntry,
    size: TaskbarSize,
    recent: Boolean,
    badge: Int,
    onOpen: () -> Unit,
    onHold: (Offset) -> Unit,
) {
    val label = if (recent) stringResource(R.string.task_recent, app.label) else app.label
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(size.cellWidth, size.cellHeight)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                role = Role.Button
            }
            .tapOrHold(touch, onOpen, onHold),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(
            app.icon,
            size.icon,
            size.iconRadius,
            Modifier.offset(y = -Tokens.Taskbar.iconLift / 2).pressGlow(touch, size.iconRadius),
            badge,
        )
        // Launcher không biết app ghim đã bị đóng chưa, nên chỉ app không ghim mới có vạch
        if (recent) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = Tokens.Taskbar.recentLineBottom)
                    .size(Tokens.Taskbar.recentLineWidth, Tokens.Taskbar.recentLineHeight)
                    .background(Tokens.Palette.accent, RoundedCornerShape(Tokens.Taskbar.recentLineRadius)),
            )
        }
    }
}

@Composable
private fun RowScope.EditButtons(model: LauncherModel, geometry: DesktopGeometry) {
    // Màn hình hẹp hoặc chữ to thì bỏ hình, nhường chỗ cho nút Hoàn tác
    val density = LocalDensity.current
    val roomy = with(density) { geometry.screen.width.toDp() } / density.fontScale >= Tokens.Edit.roomyWidth
    val glyphs = roomy || !model.canUndoEdit
    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Tokens.Taskbar.editGap)) {
        BarButton(model::openWidgets) {
            if (glyphs) Glyph(Glyphs.barWidget, Tokens.Edit.barGlyph)
            BasicText(stringResource(R.string.edit_widget), style = AeroText.button)
        }
        BarButton({ model.openStart(pick = true) }) {
            if (glyphs) Glyph(Glyphs.barPlus, Tokens.Edit.barGlyph)
            BasicText(stringResource(R.string.edit_app), style = AeroText.button)
        }
    }
    if (model.canUndoEdit) {
        val undo = stringResource(R.string.undo)
        Box(
            Modifier
                .padding(horizontal = Tokens.Taskbar.editGap)
                .size(Tokens.Edit.barButtonHeight)
                .plate(Tokens.Control.fill, Tokens.Radius.largeButton)
                .semantics { contentDescription = undo }
                .press(radius = Tokens.Radius.largeButton, onClick = model::undoEdit),
            contentAlignment = Alignment.Center,
        ) { Glyph(Glyphs.barUndo, Tokens.Edit.barGlyph) }
    }
    BarButton(
        {
            model.closePanel()
            model.stopEditing()
        },
        solid = true,
    ) {
        BasicText(stringResource(R.string.done), style = AeroText.button.copy(color = Tokens.Palette.textOnLight))
    }
}

@Composable
private fun RowScope.DropZones(model: LauncherModel) {
    Row(Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(Tokens.Taskbar.editGap)) {
        if (model.canPinLifted) {
            DropTile(
                Glyphs.barPin,
                stringResource(R.string.drop_pin),
                if (model.dropZone == DropZone.Pin) Tokens.Edit.dropPinActive else Tokens.Edit.dropIdle,
            )
        }
        DropTile(
            Glyphs.barTrash,
            stringResource(if (model.isPulling) R.string.menu_remove_from_folder else R.string.menu_remove),
            if (model.dropZone == DropZone.Remove) Tokens.Edit.dropTrashActive else Tokens.Edit.dropIdle,
        )
    }
}

@Composable
private fun RowScope.DropTile(glyph: ImageVector, label: String, fill: Color) {
    Row(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(vertical = Tokens.Taskbar.editGap)
            .plate(fill, Tokens.Radius.largeButton),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Edit.barButtonGap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(glyph, Tokens.Edit.barGlyph)
        BasicText(label, style = AeroText.body.copy(fontWeight = FontWeight.Medium))
    }
}
