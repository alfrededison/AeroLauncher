package com.alfrededison.aerolauncher.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.data.AppCategory
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.desktop.DesktopGeometry
import com.alfrededison.aerolauncher.glass.GlassCorners
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.glass.GlassSurface
import com.alfrededison.aerolauncher.layout.PinPlace
import com.alfrededison.aerolauncher.model.FolderEntry
import com.alfrededison.aerolauncher.model.HoldMenu
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.ui.AppIcon
import com.alfrededison.aerolauncher.ui.FolderIcon
import com.alfrededison.aerolauncher.ui.Glyph
import com.alfrededison.aerolauncher.ui.Glyphs
import com.alfrededison.aerolauncher.ui.GlassPanel
import com.alfrededison.aerolauncher.ui.PanelBackdrop
import com.alfrededison.aerolauncher.ui.PanelEntrance
import com.alfrededison.aerolauncher.ui.press
import kotlin.math.roundToInt

/** Một dòng trong menu. [separated] là có vạch ngăn phía trên. */
private class MenuRow(val label: String, val glyph: ImageVector, val separated: Boolean = false, val onClick: () -> Unit)

/** Phần đầu của menu: đang giữ thứ gì. */
private class MenuHead(val title: String, val note: String?, val icon: @Composable () -> Unit)

/** Menu hiện cạnh ngón tay khi giữ vào chỗ trống hoặc giữ một app. */
@Composable
fun HoldMenuView(
    model: LauncherModel,
    menu: HoldMenu,
    geometry: DesktopGeometry,
    backdrop: PanelBackdrop,
    style: GlassStyle,
) {
    val rows = when (menu) {
        is HoldMenu.Blank -> blankRows(model)
        is HoldMenu.App -> if (menu.choosingCategory) categoryRows(model, menu) else appRows(model, menu)
        is HoldMenu.Shortcut -> shortcutRows(model, menu)
        is HoldMenu.Folder -> folderRows(model, menu)
    }
    val head = when (menu) {
        is HoldMenu.Blank -> null
        is HoldMenu.App -> model.app(menu.key)?.let { MenuHead(it.label, model.nameOf(model.categoryOf(it))) { HeadIcon(it.icon) } }
        is HoldMenu.Shortcut ->
            MenuHead(model.labelOf(menu.content), model.app(menu.content.key.owner)?.label) { HeadIcon(model.iconOf(menu.content)) }
        is HoldMenu.Folder -> {
            val count = menu.content.contents.size
            MenuHead(menu.content.name, pluralStringResource(R.plurals.folder_count, count, count)) {
                FolderIcon(menu.content.contents.map(model::iconOf), Tokens.ContextMenu.headIcon, Tokens.Radius.listIcon)
            }
        }
    }
    val height = Tokens.ContextMenu.rowHeight * rows.size + Tokens.ContextMenu.padding * 2 +
        if (head != null) Tokens.ContextMenu.headHeight else Tokens.ContextMenu.padding * 0
    Box(
        Modifier
            .fillMaxSize()
            .background(Tokens.Glass.contextMenuScrim)
            .pointerInput(Unit) { detectTapGestures { model.closeHoldMenu() } }
            .clearAndSetSemantics {},
    )
    GlassPanel(
        backdrop,
        style,
        GlassSurface.ContextMenu,
        GlassCorners(Tokens.Radius.contextMenu),
        PanelEntrance.Pop,
        Modifier
            .offset { menuCorner(menu.anchor, height, geometry, model.settings.taskbarSize.let(geometry::taskbarTop)) }
            .width(Tokens.ContextMenu.width)
            .height(height),
        scrim = Tokens.Glass.contextMenuScrim,
    ) {
        Column(Modifier.padding(Tokens.ContextMenu.padding)) {
            if (head != null) {
                Row(
                    Modifier.height(Tokens.ContextMenu.headHeight).padding(horizontal = Tokens.ContextMenu.rowPadding),
                    horizontalArrangement = Arrangement.spacedBy(Tokens.ContextMenu.headGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    head.icon()
                    Column {
                        BasicText(head.title, style = AeroText.rowStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (head.note != null) {
                            BasicText(head.note, style = AeroText.tiny, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            for (row in rows) MenuRowView(row)
        }
    }
}

@Composable
private fun HeadIcon(icon: ImageBitmap?) = AppIcon(icon, Tokens.ContextMenu.headIcon, Tokens.Radius.listIcon)

/** Góc trên trái của menu. Thiếu chỗ bên dưới thì lật lên trên ngón tay. */
private fun Density.menuCorner(
    anchor: Offset,
    height: Dp,
    geometry: DesktopGeometry,
    taskbarTop: Float,
): IntOffset {
    val margin = Tokens.ContextMenu.screenMargin.toPx()
    val x = anchor.x.coerceIn(margin, geometry.screen.width - Tokens.ContextMenu.width.toPx() - margin)
    val bottom = taskbarTop - Tokens.ContextMenu.taskbarGap.toPx()
    val top = Tokens.ContextMenu.minTop.toPx()
    val y = when {
        anchor.y + height.toPx() <= bottom -> anchor.y
        anchor.y - height.toPx() >= top -> minOf(anchor.y, bottom) - height.toPx()
        // Không vừa cả trên lẫn dưới thì ép vào giữa màn hình
        else -> (bottom - height.toPx()).coerceAtLeast(top)
    }
    return IntOffset(x.roundToInt(), y.roundToInt())
}

@Composable
private fun MenuRowView(row: MenuRow) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(Tokens.ContextMenu.rowHeight)
            .drawBehind {
                if (row.separated) {
                    drawRect(Tokens.ContextMenu.separator, size = Size(size.width, Tokens.Control.borderWidth.toPx()))
                }
            }
            .press(onClick = row.onClick)
            .padding(start = Tokens.ContextMenu.rowPadding, end = Tokens.ContextMenu.rowEnd),
        horizontalArrangement = Arrangement.spacedBy(Tokens.ContextMenu.rowGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(row.glyph, Tokens.ContextMenu.glyph)
        BasicText(row.label, style = AeroText.row, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun blankRows(model: LauncherModel) = listOf(
    MenuRow(stringResource(R.string.menu_add_widget), Glyphs.widget) { model.openWidgets() },
    MenuRow(stringResource(R.string.menu_add_app), Glyphs.plus) { model.openStart(pick = true) },
    MenuRow(stringResource(R.string.menu_arrange), Glyphs.move) { model.startEditing() },
    MenuRow(stringResource(R.string.overview_title), Glyphs.desktops) { model.toggleOverview() },
    MenuRow(stringResource(R.string.menu_personalize), Glyphs.tune, separated = true) { model.openSettings() },
)

@Composable
private fun appRows(model: LauncherModel, menu: HoldMenu.App): List<MenuRow> {
    val shortcuts = menu.shortcuts.map { MenuRow(it.label, Glyphs.go) { model.open(it) } }
    val item = menu.itemId
    val entry = menu.inFolder
    return shortcuts + listOfNotNull(
        if (model.isPinned(menu.key)) {
            MenuRow(stringResource(R.string.menu_unpin), Glyphs.unpin, separated = true) { model.unpin(menu.key) }
        } else {
            MenuRow(stringResource(R.string.menu_pin), Glyphs.pin, separated = true) { model.pin(menu.key) }
        },
        if (model.isPinned(menu.key, PinPlace.Start)) {
            MenuRow(stringResource(R.string.menu_unpin_start), Glyphs.unpin) { model.unpin(menu.key, PinPlace.Start) }
        } else {
            MenuRow(stringResource(R.string.menu_pin_start), Glyphs.pin) { model.pin(menu.key, PinPlace.Start) }
        },
        entry?.let { takeOutRow(model, it) },
        when {
            entry != null -> removeEntryRow(model, entry)
            item != null -> MenuRow(stringResource(R.string.menu_remove), Glyphs.trash) { model.remove(item) }
            else -> MenuRow(stringResource(R.string.menu_add_to_desktop), Glyphs.plus) { model.addApp(menu.key) }
        },
        MenuRow(stringResource(R.string.menu_category), Glyphs.tag) { model.chooseCategory(true) },
        MenuRow(stringResource(R.string.menu_info), Glyphs.info) { model.openInfo(menu.key) },
    )
}

@Composable
private fun takeOutRow(model: LauncherModel, entry: FolderEntry) =
    MenuRow(stringResource(R.string.menu_take_out), Glyphs.takeOut) { model.takeOut(entry) }

@Composable
private fun removeEntryRow(model: LauncherModel, entry: FolderEntry) =
    MenuRow(stringResource(R.string.menu_remove_from_folder), Glyphs.trash) { model.removeEntry(entry) }

@Composable
private fun folderRows(model: LauncherModel, menu: HoldMenu.Folder) = listOf(
    MenuRow(stringResource(R.string.menu_rename), Glyphs.rename) { model.openFolder(menu.itemId, renaming = true) },
    MenuRow(stringResource(R.string.menu_remove), Glyphs.trash) { model.remove(menu.itemId) },
)

@Composable
private fun shortcutRows(model: LauncherModel, menu: HoldMenu.Shortcut) = listOfNotNull(
    menu.inFolder?.let { takeOutRow(model, it) },
    menu.inFolder?.let { removeEntryRow(model, it) }
        ?: MenuRow(stringResource(R.string.menu_remove), Glyphs.trash) { model.remove(menu.itemId) },
    model.app(menu.content.key.owner)?.let { app ->
        MenuRow(stringResource(R.string.menu_info), Glyphs.info) { model.openInfo(app.key) }
    },
)

@Composable
private fun categoryRows(model: LauncherModel, menu: HoldMenu.App): List<MenuRow> {
    val current = model.app(menu.key)?.let(model::categoryOf)
    val back = MenuRow(stringResource(R.string.menu_back), Glyphs.back) { model.chooseCategory(false) }
    return listOf(back) + AppCategory.entries.mapIndexed { index, category ->
        val name = model.nameOf(category)
        MenuRow(
            if (category == current) stringResource(R.string.menu_category_current, name) else name,
            Glyphs.tag,
            separated = index == 0,
        ) { model.setCategory(menu.key, category) }
    } + MenuRow(stringResource(R.string.menu_sort_many), Glyphs.tag, separated = true) { model.openSort(menu.key) }
}
