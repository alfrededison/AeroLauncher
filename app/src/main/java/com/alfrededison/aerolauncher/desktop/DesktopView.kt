package com.alfrededison.aerolauncher.desktop

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.GlassCorners
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.glass.GlassSurface
import com.alfrededison.aerolauncher.glass.bakedBackdrop
import com.alfrededison.aerolauncher.glass.glassCoat
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.model.Edge
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.ui.AppIcon
import com.alfrededison.aerolauncher.ui.FolderIcon
import com.alfrededison.aerolauncher.ui.Glyph
import com.alfrededison.aerolauncher.ui.Glyphs
import com.alfrededison.aerolauncher.perf.PerformanceWidget
import com.alfrededison.aerolauncher.ui.plate
import com.alfrededison.aerolauncher.ui.pressGlow
import com.alfrededison.aerolauncher.wallpaper.Wallpaper
import com.alfrededison.aerolauncher.widgets.isBuiltIn

/** Hình nền trôi theo trang. Chỉ đổi thuộc tính của lớp vẽ, không vẽ lại ảnh. */
@Composable
fun WallpaperLayer(state: DesktopState, image: ImageBitmap?, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(Tokens.Palette.wallpaperFallback)
            .graphicsLayer { translationX = -Tokens.Desktop.wallpaperParallax.toPx() * state.wallpaperProgress }
            .drawBehind { if (image != null) drawImage(image) },
    )
}

// Thứ tự chồng nhau trong desktop
private const val Z_FRAME = 1f
private const val Z_GHOST = 1.5f
private const val Z_ITEM = 2f
private const val Z_DRAGGED_FRAME = 3f
private const val Z_SELECTED = 3f
private const val Z_DRAGGED_ITEM = 4f
private const val Z_LIFTED = 6f

/** Mọi desktop cùng các ô của chúng. */
@Composable
fun DesktopPages(
    model: LauncherModel,
    geometry: DesktopGeometry,
    placer: PagePlacer,
    wallpaper: Wallpaper?,
    style: GlassStyle,
) {
    val desktops = model.layout.desktops
    val dragged by remember { derivedStateOf { placer.dragged?.desktop } }
    val items = model.visibleItems
    Box(Modifier.fillMaxSize()) {
        desktops.forEachIndexed { index, desktop ->
            key(desktop.id) {
                PageFrame(
                    placer,
                    geometry,
                    index,
                    desktop.id,
                    current = index == model.desktop.page,
                    editing = model.editing,
                    empty = model.ready && items.none { it.desktop == desktop.id },
                    Modifier.zIndex(if (desktop.id == dragged) Z_DRAGGED_FRAME else Z_FRAME),
                )
            }
        }
        for (target in model.dropTargets) key(target.id) { DropGhost(geometry, target, Modifier.zIndex(Z_GHOST)) }
        val pages = desktops.withIndex().associate { (index, desktop) -> desktop.id to index }
        for (item in items) {
            val page = pages[item.desktop] ?: continue
            key(item.id) { ItemView(model, geometry, placer, wallpaper, style, item, page, dragged == item.desktop) }
        }
    }
}

@Composable
private fun PageFrame(
    placer: PagePlacer,
    geometry: DesktopGeometry,
    index: Int,
    desktop: Long,
    current: Boolean,
    editing: Boolean,
    empty: Boolean,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    Box(
        modifier
            .requiredSizePx(density, Size(geometry.screen.width.toFloat(), geometry.pageHeight))
            .graphicsLayer {
                place(placer.place(index, desktop))
                alpha = if (placer.isVisible(index)) 1f else 0f
            }
            .drawBehind {
                val overview = placer.overview
                if (overview > 0f) overviewFrame(current, overview) else if (editing) gridDots(geometry)
            },
        contentAlignment = Alignment.Center,
    ) {
        if (empty && !editing) {
            BasicText(
                stringResource(R.string.desktop_empty),
                Modifier.width(Tokens.Desktop.emptyTextWidth).graphicsLayer { alpha = 1 - placer.overview },
                style = AeroText.emptyDesktop(density),
            )
        }
    }
}

private fun DrawScope.overviewFrame(current: Boolean, alpha: Float) {
    val radius = Tokens.Overview.frameRadius.toPx()
    drawRoundRect(Tokens.Overview.frameFill, cornerRadius = CornerRadius(radius), alpha = alpha)
    val width = (if (current) Tokens.Overview.currentRing else Tokens.Overview.otherRing).toPx()
    // Trang đang xem có viền bên ngoài, các trang khác viền bên trong
    val inset = if (current) -width / 2 else width / 2
    ring(
        Rect(Offset.Zero, size).deflate(inset),
        radius - inset,
        width,
        if (current) Tokens.Overview.currentRingColor else Tokens.Overview.otherRingColor,
        alpha,
    )
}

private fun DrawScope.gridDots(geometry: DesktopGeometry) {
    val rowStep = geometry.cellHeight * Tokens.Grid.ICON_HALF_ROWS
    for (column in 0..geometry.grid.columns) {
        for (row in 0..geometry.grid.rows / Tokens.Grid.ICON_HALF_ROWS) {
            val center = Offset(geometry.originX + column * geometry.cellWidth, geometry.originY + row * rowStep)
            drawCircle(Tokens.Edit.dot, Tokens.Edit.dotRadius.toPx(), center)
        }
    }
}

/** Khung xanh cho biết chỗ sẽ thả. */
@Composable
private fun DropGhost(geometry: DesktopGeometry, item: DesktopItem, modifier: Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val cell = Rect(
            geometry.cellCorner(item.cell),
            Size(item.cell.width * geometry.cellWidth, item.cell.height * geometry.cellHeight),
        )
        dropGhost(cell)
    }
}

/** Khung xanh trong ô [cell], lùi vào một chút để hai ô cạnh nhau không dính liền. */
internal fun DrawScope.dropGhost(cell: Rect) {
    val frame = cell.deflate(Tokens.Edit.ghostInset.toPx())
    val radius = Tokens.Edit.selectionRadius.toPx()
    val line = Tokens.Edit.selectionWidth.toPx()
    drawRoundRect(Tokens.Edit.ghostFill, frame.topLeft, frame.size, CornerRadius(radius))
    ring(frame.deflate(line / 2), radius - line / 2, line, Tokens.Edit.selection)
}

@Composable
private fun ItemView(
    model: LauncherModel,
    geometry: DesktopGeometry,
    placer: PagePlacer,
    wallpaper: Wallpaper?,
    style: GlassStyle,
    item: DesktopItem,
    page: Int,
    pageDragged: Boolean,
) {
    val density = LocalDensity.current
    val bounds = geometry.bounds(item)
    val inset = bounds.topLeft - geometry.cellCorner(item.cell)
    val lifted by remember(item.id) { derivedStateOf { model.lift?.cornerOf(item.id) != null } }
    val corner = rememberGlide(bounds.topLeft) { model.lift?.cornerOf(item.id)?.let { it + inset } }
    // Đang kéo thì theo ngón tay, không theo trang
    val placement = {
        if (lifted) corner().let { Placement(it.x, it.y, Tokens.Edit.LIFT_SCALE) }
        else placer.place(page, item.desktop).inside(corner())
    }
    val chosen = model.editing && item.id in model.selection && !lifted
    val alone = model.selected == item.id
    val label = model.labelOf(item)
    val isIcon = item.widget == null
    // Đang sắp xếp thì ẩn, vì góc đó là chỗ của nút gỡ
    val badge = if (model.editing) 0 else model.badge(item)
    val spoken = if (badge > 0) pluralStringResource(R.plurals.badge_label, badge, label, badge) else label
    val remove = stringResource(R.string.menu_remove)
    val configure = stringResource(R.string.widget_configure)
    val touch = model.desktop.touchOn(item.id)
    val hidden = page != model.desktop.page || model.overview || model.panel != null || model.openFolder != null
    val configurable = remember(item.content) { item.widget?.let(model.widgets::canConfigure) == true }
    Box(
        Modifier
            .zIndex(
                when {
                    lifted -> Z_LIFTED
                    pageDragged -> Z_DRAGGED_ITEM
                    chosen -> Z_SELECTED
                    else -> Z_ITEM
                },
            )
            .requiredSizePx(density, bounds.size)
            .graphicsLayer {
                place(placement())
                alpha = when {
                    lifted -> Tokens.Edit.LIFT_ALPHA
                    placer.isVisible(page) -> 1f
                    else -> 0f
                }
            }
            .itemSemantics(whole = isIcon) {
                if (hidden) hideFromAccessibility()
                contentDescription = spoken
                if (model.editing) selected = item.id in model.selection
                if (isIcon) role = Role.Button
                // Trình đọc màn hình không giữ để chọn thêm được, nên mỗi lần bấm là thêm hoặc bớt một ô
                if (isIcon || model.editing) {
                    onClick {
                        if (model.editing) model.toggleSelected(item.id) else model.open(item)
                        true
                    }
                }
                customActions = listOfNotNull(
                    CustomAccessibilityAction(configure) {
                        model.configureWidget(item)
                        true
                    }.takeIf { configurable },
                    CustomAccessibilityAction(remove) {
                        model.remove(item.id)
                        true
                    },
                )
            },
    ) {
        val framed = model.editing && !model.overview && !chosen
        when (val content = item.content) {
            is ItemContent.App, is ItemContent.Shortcut -> IconContent(model, label, framed) {
                AppIcon(
                    model.iconOf(content),
                    Tokens.Desktop.icon,
                    Tokens.Radius.desktopIcon,
                    Modifier.pressGlow(touch, Tokens.Radius.desktopIcon),
                    badge,
                )
            }
            is ItemContent.Folder -> IconContent(model, label, framed) {
                FolderIcon(
                    content.contents.map(model::iconOf),
                    Tokens.Desktop.icon,
                    Tokens.Radius.desktopIcon,
                    Modifier.pressGlow(touch, Tokens.Radius.desktopIcon),
                    badge,
                )
            }
            is ItemContent.Widget -> WidgetContent(
                model,
                item,
                content,
                label,
                with(density) { bounds.size.toDpSize() },
                hidden,
                touch,
                Modifier.widgetGlass(wallpaper, style, placer) {
                    if (lifted || placer.isVisible(page)) placement() else null
                },
            )
        }
        if (chosen) Selection(model.desktop, alone, resizable = item.widget != null, configurable)
    }
}

/** Icon là một nút duy nhất, còn widget thì để lộ nội dung bên trong cho trình đọc màn hình. */
private fun Modifier.itemSemantics(whole: Boolean, properties: SemanticsPropertyReceiver.() -> Unit) =
    if (whole) clearAndSetSemantics(properties) else semantics(properties = properties)

@Composable
private fun IconContent(
    model: LauncherModel,
    label: String,
    framed: Boolean,
    icon: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .drawBehind {
                if (!framed) return@drawBehind
                val line = Tokens.Control.borderWidth.toPx()
                val radius = Tokens.Edit.selectionRadius.toPx()
                ring(Rect(Offset.Zero, size).deflate(line / 2), radius - line / 2, line, Tokens.Edit.iconFrame)
            }
            .padding(top = Tokens.Desktop.iconTop),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Tokens.Desktop.iconLabelGap),
    ) {
        icon()
        if (model.settings.showLabels) {
            BasicText(
                label,
                Modifier.fillMaxWidth(),
                style = AeroText.desktopLabel(LocalDensity.current),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WidgetContent(
    model: LauncherModel,
    item: DesktopItem,
    content: ItemContent.Widget,
    label: String,
    size: DpSize,
    hidden: Boolean,
    touch: InteractionSource,
    glass: Modifier,
) {
    val ready = remember(content) { model.isWidgetReady(item) }
    // App tự tô nền thì không vẽ kính nữa, vì chỉ lộ ra ở bốn góc
    val bare = ready && !content.provider.isBuiltIn && content.appWidgetId?.let(model.widgets::paintsBackground) != false
    Box(Modifier.fillMaxSize().then(if (bare) Modifier else glass).pressGlow(touch, Tokens.Radius.widget), contentAlignment = Alignment.Center) {
        if (content.provider.isBuiltIn) {
            PerformanceWidget(model, item.cell, size, Modifier.fillMaxSize(), hidden)
        } else if (ready) {
            model.widgets.Content(
                content,
                size,
                Modifier.fillMaxSize().clip(RoundedCornerShape(Tokens.Radius.widget)),
            )
        } else {
            BasicText(
                stringResource(R.string.widget_rebind, label),
                Modifier.padding(Tokens.StartMenu.padding),
                style = AeroText.body.copy(textAlign = TextAlign.Center),
            )
        }
    }
}

/** Khung kính của một widget. [placement] trả về null khi widget nằm ngoài màn hình. */
private fun Modifier.widgetGlass(
    wallpaper: Wallpaper?,
    style: GlassStyle,
    placer: PagePlacer,
    placement: () -> Placement?,
): Modifier {
    val corners = GlassCorners(Tokens.Radius.widget)
    return bakedBackdrop(
        wallpaper?.soft,
        corners,
        scrim = { Tokens.Overview.scrim.copy(alpha = Tokens.Overview.scrim.alpha * placer.overview) },
    ) { placement()?.let { placer.backdrop(this, it) } }
        .glassCoat(style, GlassSurface.Widget, corners)
}

/** Viền xanh quanh ô đang chọn. Chọn một ô thì có thêm nút gỡ, và nếu là widget thì có 4 tay nắm cùng nút chỉnh sửa. */
@Composable
private fun Selection(desktop: DesktopState, alone: Boolean, resizable: Boolean, configurable: Boolean) {
    Box(
        Modifier.fillMaxSize().drawBehind {
            val bounds = Rect(Offset.Zero, size)
            val line = Tokens.Edit.selectionWidth.toPx()
            ring(bounds.inflate(line / 2), Tokens.Edit.selectionRadius.toPx() + line / 2, line, Tokens.Edit.selection)
            if (alone && resizable) for (edge in Edge.entries) handle(handleCenter(bounds, edge))
        },
    ) {
        if (!alone) return@Box
        CornerButton(Glyphs.remove, Tokens.Edit.remove, desktop.removeTouch, ::removeCenter)
        if (configurable) CornerButton(Glyphs.edit, Tokens.Edit.configure, desktop.configureTouch, ::configureCenter)
    }
}

/** Chỉ để nhìn, còn chạm thì [desktopGestures] nhận và báo qua [touch]. [centerIn] là tâm nút trong khung của ô. */
@Composable
private fun CornerButton(icon: ImageVector, fill: Color, touch: InteractionSource, centerIn: (Rect, Density) -> Offset) {
    Box(
        Modifier
            .layout { measurable, room ->
                val button = measurable.measure(Constraints())
                layout(room.maxWidth, room.maxHeight) {
                    val center = centerIn(Rect(0f, 0f, room.maxWidth.toFloat(), room.maxHeight.toFloat()), this@layout)
                    button.place((center - Offset(button.width / 2f, button.height / 2f)).round())
                }
            }
            .size(Tokens.Edit.removeButton)
            .plate(fill, Tokens.Edit.removeRadius, Tokens.Edit.removeBorder)
            .pressGlow(touch, Tokens.Edit.removeRadius),
        contentAlignment = Alignment.Center,
    ) { Glyph(icon, Tokens.Edit.removeGlyph) }
}

private fun DrawScope.handle(center: Offset) {
    val half = Tokens.Edit.handle.toPx() / 2
    val line = Tokens.Edit.handleRingWidth.toPx()
    val radius = Tokens.Edit.handleRadius.toPx()
    square(center, half + line, radius + line, Tokens.Edit.handleRing)
    square(center, half, radius, Color.White)
}

private fun DrawScope.square(center: Offset, half: Float, radius: Float, color: Color) =
    drawRoundRect(color, center - Offset(half, half), Size(half * 2, half * 2), CornerRadius(radius))

private fun DrawScope.ring(bounds: Rect, radius: Float, width: Float, color: Color, alpha: Float = 1f) =
    drawRoundRect(color, bounds.topLeft, bounds.size, CornerRadius(radius), Stroke(width), alpha)

internal fun GraphicsLayerScope.place(at: Placement) {
    transformOrigin = TransformOrigin(0f, 0f)
    translationX = at.x
    translationY = at.y
    scaleX = at.scale
    scaleY = at.scale
}

private fun Modifier.requiredSizePx(density: Density, size: Size): Modifier =
    requiredSize(with(density) { size.toDpSize() })

@Composable
fun PageIndicator(state: DesktopState, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Tokens.Desktop.indicatorGap)) {
        repeat(state.pageCount) { index ->
            val active = index == state.page
            val width by animateDpAsState(
                if (active) Tokens.Desktop.indicatorActive else Tokens.Desktop.indicatorInactive,
                tween(Tokens.Desktop.INDICATOR_MS),
                label = "indicator",
            )
            Box(
                Modifier
                    .width(width)
                    .height(Tokens.Desktop.indicatorHeight)
                    .background(if (active) Tokens.Palette.text else Tokens.Desktop.indicatorInactiveColor),
            )
        }
    }
}
