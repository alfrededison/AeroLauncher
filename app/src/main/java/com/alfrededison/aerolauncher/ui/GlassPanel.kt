package com.alfrededison.aerolauncher.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.BackdropPose
import com.alfrededison.aerolauncher.glass.GlassCorners
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.glass.GlassSurface
import com.alfrededison.aerolauncher.glass.bakedBackdrop
import com.alfrededison.aerolauncher.glass.glassCoat
import com.alfrededison.aerolauncher.wallpaper.BlurredWallpaper

/** Cách một bảng xuất hiện: trồi lên [distance] và rõ dần. */
class PanelEntrance(val distance: Dp, val millis: Int, val easing: Easing) {
    companion object {
        val Rise = PanelEntrance(
            Tokens.StartMenu.riseDistance,
            Tokens.Motion.START_MENU_ENTER_MS,
            Tokens.StartMenu.riseEasing.let { (a, b, c, d) -> CubicBezierEasing(a, b, c, d) },
        )
        val Pop = PanelEntrance(
            Tokens.ContextMenu.popDistance,
            Tokens.ContextMenu.POP_MS,
            LinearOutSlowInEasing,
        )
    }
}

/** Nền của các bảng: hình nền đã làm mờ sẵn, và chỗ của nó khi nhìn từ một điểm trên màn hình. */
class PanelBackdrop(val wallpaper: BlurredWallpaper?, val pose: Density.(Offset) -> BackdropPose)

/**
 * Bảng kính nằm trên desktop: menu Start, thêm widget, cài đặt, menu khi giữ.
 *
 * Nền chỉ có hình nền mờ sẵn, không có icon và widget phía sau. Đo trên Note10+ (60 Hz), làm mờ
 * trực tiếp cả desktop khi mở menu trễ 22% số khung, nền mờ sẵn trễ 10%.
 */
@Composable
fun GlassPanel(
    backdrop: PanelBackdrop,
    style: GlassStyle,
    surface: GlassSurface,
    corners: GlassCorners,
    entrance: PanelEntrance,
    modifier: Modifier = Modifier,
    /** Lớp tối nằm giữa desktop và bảng, phải tính cả vào nền kính. */
    scrim: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit,
) {
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        animate(0f, 1f, animationSpec = tween(entrance.millis, easing = entrance.easing)) { value, _ -> progress = value }
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            // Chạm vào khoảng trống trong bảng thì không lọt xuống dưới
            .pointerInput(Unit) { detectTapGestures {} }
            .onPlaced { origin = it.positionInRoot() }
            .graphicsLayer {
                alpha = progress
                translationY = entrance.distance.toPx() * (1 - progress)
            }
            .bakedBackdrop(backdrop.wallpaper, corners, scrim = { scrim }) { backdrop.pose(this, origin) }
            .glassCoat(style, surface, corners),
        propagateMinConstraints = true,
        content = content,
    )
}
