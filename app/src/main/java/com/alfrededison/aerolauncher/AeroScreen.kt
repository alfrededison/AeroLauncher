package com.alfrededison.aerolauncher

import android.util.Log
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.desktop.DesktopGeometry
import com.alfrededison.aerolauncher.desktop.DesktopPages
import com.alfrededison.aerolauncher.desktop.FolderView
import com.alfrededison.aerolauncher.desktop.Overview
import com.alfrededison.aerolauncher.desktop.PageIndicator
import com.alfrededison.aerolauncher.desktop.Placement
import com.alfrededison.aerolauncher.desktop.WallpaperLayer
import com.alfrededison.aerolauncher.desktop.desktopGestures
import com.alfrededison.aerolauncher.desktop.rememberPagePlacer
import com.alfrededison.aerolauncher.glass.GlassCorners
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.glass.GlassSurface
import com.alfrededison.aerolauncher.glass.tintAlphaFor
import com.alfrededison.aerolauncher.menu.HoldMenuView
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.model.Panel
import com.alfrededison.aerolauncher.sheet.HistorySheet
import com.alfrededison.aerolauncher.sheet.PerformanceSheet
import com.alfrededison.aerolauncher.sheet.SettingsSheet
import com.alfrededison.aerolauncher.sheet.SortPile
import com.alfrededison.aerolauncher.sheet.SortSheet
import com.alfrededison.aerolauncher.sheet.SystemPickers
import com.alfrededison.aerolauncher.sheet.WidgetSheet
import com.alfrededison.aerolauncher.sheet.performanceSheetHeight
import com.alfrededison.aerolauncher.sheet.rememberSystemPickers
import com.alfrededison.aerolauncher.start.StartMenu
import com.alfrededison.aerolauncher.taskbar.Taskbar
import com.alfrededison.aerolauncher.ui.GlassPanel
import com.alfrededison.aerolauncher.ui.NoticeHost
import com.alfrededison.aerolauncher.ui.PanelBackdrop
import com.alfrededison.aerolauncher.ui.PanelEntrance
import com.alfrededison.aerolauncher.wallpaper.DecodedWallpaper
import com.alfrededison.aerolauncher.wallpaper.Wallpaper
import com.alfrededison.aerolauncher.wallpaper.bake
import com.alfrededison.aerolauncher.wallpaper.decodeWallpaper
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Cả màn hình launcher, từ hình nền tới thông báo. */
@Composable
fun AeroScreen(model: LauncherModel, wallpaperDispatcher: CoroutineDispatcher = Dispatchers.Default) {
    // Nút Back không được thoát launcher, nên luôn nhận
    BackHandler { model.back() }
    model.desktop.Settle()
    MeasurePerformance(model)
    val pickers = rememberSystemPickers(model)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val view = LocalView.current
        val geometry = DesktopGeometry(
            IntSize(constraints.maxWidth, constraints.maxHeight),
            WindowInsets.statusBars.getTop(density),
            // Vuốt cử chỉ: bằng 0, taskbar sát đáy. Điều hướng 3 nút: taskbar nằm trên thanh điều hướng
            WindowInsets.tappableElement.getBottom(density),
            density,
        ).let { remember(it) { it } }
        SideEffect { model.measured(geometry) }

        val decoded = rememberDecodedWallpaper(model, geometry.wallpaper, wallpaperDispatcher)
        val glass = model.settings.glass
        val style = remember(glass, decoded) {
            if (decoded == null) glass else glass.copy(minTintAlpha = tintAlphaFor(decoded.brightness, glass.tint))
        }
        val wallpaper = rememberBakedWallpaper(decoded, glass, wallpaperDispatcher)
        val placer = rememberPagePlacer(model, geometry)
        val backdrop = remember(wallpaper, placer) {
            PanelBackdrop(wallpaper?.softer) { placer.backdrop(this, Placement(it.x, it.y, 1f)) }
        }
        val taskbar = model.settings.taskbarSize
        val hold = { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS).let {} }

        Box(Modifier.fillMaxSize().watchTouches(model.performance::touched)) {
            Box(Modifier.fillMaxSize().desktopGestures(model, geometry, hold)) {
                WallpaperLayer(model.desktop, decoded?.sharp)
                Box(Modifier.fillMaxSize().drawBehind { drawRect(Tokens.Overview.scrim, alpha = placer.overview) })
                DesktopPages(model, geometry, placer, wallpaper, style)
            }
            if (model.overview) Overview(model, geometry, placer)

            val aboveNavigation = with(density) { geometry.navigationBar.toDp() }
            if (!model.overview && model.panel == null) {
                PageIndicator(
                    model.desktop,
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = aboveNavigation + taskbar.height + Tokens.Desktop.indicatorAboveTaskbar),
                )
            }

            model.panel?.let {
                PanelLayer(model, pickers, it, geometry, style, backdrop, hold)
            }

            Taskbar(
                model,
                geometry,
                placer,
                wallpaper,
                style,
                hold,
                Modifier.align(Alignment.BottomCenter).padding(bottom = aboveNavigation),
            )
            if (model.panel == Panel.Sort) SortPile(model.sort)
        }

        // Kéo app ra ngoài thì thư mục đóng, nhưng nơi nhận ngón tay phải còn tới lúc thả
        val folder = model.openFolder
        if (folder != null || model.isPulling) FolderView(model, folder, geometry, backdrop, style, hold)
        model.holdMenu?.let { HoldMenuView(model, it, geometry, backdrop, style) }
        NoticeHost(
            model.notice,
            backdrop,
            style,
            statusBar = with(density) { geometry.statusBar.toDp() },
            onUndo = model::undo,
            onDismiss = model::dismissNotice,
            Modifier.align(Alignment.TopEnd),
        )
    }
}

/** Chỉ đo khi có số đang hiện và launcher ở trước mặt. Tắt màn hình hay sang app khác thì ngừng. */
@Composable
private fun MeasurePerformance(model: LauncherModel) {
    if (!model.showsPerformance) return
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.performance.run(snapshotFlow { model.settings.perfRate })
        }
    }
}

/** Báo mỗi lần chạm ở bất cứ đâu, không giành thao tác của ai. */
private fun Modifier.watchTouches(onTouch: (down: Boolean) -> Unit) = pointerInput(onTouch) {
    awaitPointerEventScope {
        while (true) onTouch(awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed })
    }
}

/** Bảng đang mở và lớp tối phía sau nó. Bảng luôn nằm ngay trên taskbar hoặc trên bàn phím. */
@Composable
private fun BoxScope.PanelLayer(
    model: LauncherModel,
    pickers: SystemPickers,
    panel: Panel,
    geometry: DesktopGeometry,
    style: GlassStyle,
    backdrop: PanelBackdrop,
    onHaptic: () -> Unit,
) {
    val density = LocalDensity.current
    // Bảng cài đặt không phủ tối, để thấy thay đổi ngay trên desktop
    val scrim = if (panel == Panel.Settings) Color.Transparent else Tokens.Glass.desktopScrim
    if (panel != Panel.Settings) {
        Box(
            Modifier
                .fillMaxSize()
                .background(scrim)
                .pointerInput(Unit) { detectTapGestures { model.closePanel() } }
                .clearAndSetSemantics {},
        )
    }
    val keyboard = WindowInsets.ime.getBottom(density)
    val typing = panel is Panel.Start && keyboard > 0
    val taskbar = geometry.screen.height - geometry.taskbarTop(model.settings.taskbarSize)
    val floor = if (typing) maxOf(taskbar, keyboard.toFloat()) else taskbar
    val room = with(density) { (geometry.screen.height - geometry.statusBar - floor).toDp() }
    GlassPanel(
        backdrop,
        style,
        GlassSurface.StartMenu,
        GlassCorners(top = Tokens.Radius.startMenuTop, bottom = 0.dp),
        PanelEntrance.Rise,
        Modifier
            .align(Alignment.BottomCenter)
            .padding(horizontal = Tokens.StartMenu.marginHorizontal)
            .padding(bottom = with(density) { floor.toDp() })
            .fillMaxWidth()
            .panelHeight(model, panel, typing, room),
        scrim,
    ) {
        when (panel) {
            is Panel.Start -> StartMenu(model, panel.pick, typing, onHaptic)
            Panel.Widgets -> WidgetSheet(model, geometry.metrics, style)
            Panel.Settings -> SettingsSheet(model, pickers)
            Panel.Sort -> SortSheet(model, onHaptic)
            Panel.History -> HistorySheet(model)
            Panel.Performance -> PerformanceSheet(model)
        }
    }
}

private fun Modifier.panelHeight(model: LauncherModel, panel: Panel, typing: Boolean, room: Dp): Modifier = when (panel) {
    // Khi tìm cũng giữ nguyên cỡ, kết quả hiện ngay trong khung như menu Start của Windows 7
    is Panel.Start -> height(
        min(
            room,
            when {
                typing -> Tokens.StartMenu.keyboardHeight
                panel.pick -> Tokens.StartMenu.pickHeight
                else -> Tokens.StartMenu.height
            },
        ),
    )
    Panel.Widgets, Panel.History -> height(min(room, Tokens.WidgetSheet.height))
    Panel.Settings -> heightIn(max = room)
    Panel.Sort -> height(min(room, Tokens.SortSheet.height))
    Panel.Performance -> height(min(room, performanceSheetHeight(model)))
}

@Composable
private fun rememberDecodedWallpaper(model: LauncherModel, target: IntSize, dispatcher: CoroutineDispatcher): DecodedWallpaper? {
    val settings = model.settings
    val image by produceState<DecodedWallpaper?>(null, model.settingsLoaded, settings.wallpaper, settings.ownWallpaper, target) {
        if (!model.settingsLoaded) return@produceState
        value = withContext(dispatcher) {
            try {
                model.wallpaperSource()?.let { decodeWallpaper(it, target) }
            } catch (e: IOException) {
                Log.w("AeroWallpaper", "Không đọc được hình nền", e)
                null
            } ?: decodeWallpaper(model.wallpaperSource(R.drawable.wallpaper_dai), target)
        }
    }
    return image
}

@Composable
private fun rememberBakedWallpaper(image: DecodedWallpaper?, glass: GlassStyle, dispatcher: CoroutineDispatcher): Wallpaper? {
    val density = LocalDensity.current
    fun sigma(surface: GlassSurface) = with(density) { glass.blurDp(surface).dp.toPx() }
    val soft = sigma(GlassSurface.Widget)
    val softer = sigma(GlassSurface.StartMenu)
    val wallpaper by produceState<Wallpaper?>(null, image, soft, softer) {
        if (image != null) value = withContext(dispatcher) { image.bake(soft, softer) }
    }
    return wallpaper
}
