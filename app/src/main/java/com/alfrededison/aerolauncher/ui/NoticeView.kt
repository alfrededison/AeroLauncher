package com.alfrededison.aerolauncher.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.desktop.PageEasing
import com.alfrededison.aerolauncher.glass.GlassCorners
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.glass.GlassSurface
import com.alfrededison.aerolauncher.glass.bakedBackdrop
import com.alfrededison.aerolauncher.glass.glassCoat
import com.alfrededison.aerolauncher.model.Notice
import com.alfrededison.aerolauncher.model.NoticeMark
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

private val Corners = GlassCorners(Tokens.Toast.radius)

/**
 * Chỗ cố định của mọi thông báo, ngay dưới thanh trạng thái cao [statusBar]. Thông báo trượt vào từ mép phải.
 * Hết giờ, bấm Hoàn tác hoặc có thông báo mới thì trượt trở ra, bị vuốt thì bay ra bên được vuốt.
 * Máy tắt hiệu ứng thì Compose tự nhảy thẳng tới cuối chuyển động.
 */
@Composable
fun NoticeHost(
    notice: Notice?,
    backdrop: PanelBackdrop,
    style: GlassStyle,
    statusBar: Dp,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        notice,
        modifier.fillMaxWidth(),
        // Phần trượt do từng thông báo tự làm, vì nền kính phải tính theo chỗ đang trượt tới
        transitionSpec = { EnterTransition.None togetherWith ExitTransition.None using null },
        contentAlignment = Alignment.TopEnd,
        label = "notice",
    ) { shown ->
        val hidden = transition.animateFloat(
            {
                if (targetState == EnterExitState.Visible) {
                    tween(Tokens.Motion.NOTICE_ENTER_MS, easing = PageEasing)
                } else {
                    tween(Tokens.Motion.NOTICE_EXIT_MS, easing = FastOutLinearInEasing)
                }
            },
            label = "slide",
        ) { if (it == EnterExitState.Visible) 0f else 1f }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopEnd) {
            if (shown != null) {
                NoticeView(
                    shown,
                    backdrop,
                    style,
                    hidden,
                    // Đang đi ra thì không nhận chạm, vì lúc đó Hoàn tác là của thông báo khác
                    active = shown === notice,
                    onUndo,
                    onDismiss,
                    Modifier.padding(
                        top = statusBar + Tokens.Toast.top,
                        start = Tokens.Toast.margin,
                        end = Tokens.Toast.margin,
                    ),
                )
            }
        }
    }
}

/**
 * Thanh kính có ánh sáng chạy ngang, có nút Hoàn tác khi việc vừa làm hoàn tác được. Vuốt trái hay phải để bỏ.
 * [hidden] từ 0 khi đứng yên tới 1 khi khuất hẳn ngoài mép màn hình.
 */
@Composable
private fun NoticeView(
    notice: Notice,
    backdrop: PanelBackdrop,
    style: GlassStyle,
    hidden: State<Float>,
    active: Boolean,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier,
) {
    var drag by remember { mutableFloatStateOf(0f) }
    // Chỉ khi bị vuốt sang trái thì mới đi ra bên trái
    var leavesLeft by remember { mutableStateOf(false) }
    var place by remember { mutableStateOf(Rect.Zero) }
    val light = rememberLight()
    val density = LocalDensity.current
    val enough = with(density) { Tokens.Toast.dismissDistance.toPx() }
    // Lề hai bên bằng nhau, nên trượt hết quãng này thì vừa ra khỏi màn hình ở bên phải
    val margin = with(density) { Tokens.Toast.margin.toPx() }
    fun shift() = drag + hidden.value * if (leavesLeft) -place.right else place.width + margin
    Row(
        modifier
            .onPlaced { place = Rect(it.positionInRoot(), it.size.toSize()) }
            .graphicsLayer { translationX = shift() }
            .bakedBackdrop(backdrop.wallpaper, Corners) { backdrop.pose(this, place.topLeft + Offset(shift(), 0f)) }
            .glassCoat(style, GlassSurface.Notice, Corners)
            .runningLight(light)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                dismiss {
                    onDismiss()
                    true
                }
            }
            .draggable(
                rememberDraggableState { drag += it },
                Orientation.Horizontal,
                enabled = active,
                onDragStopped = {
                    if (abs(drag) >= enough) {
                        leavesLeft = drag < 0
                        onDismiss()
                    } else {
                        animate(drag, 0f) { value, _ -> drag = value }
                    }
                },
            )
            .heightIn(min = Tokens.Toast.height)
            .padding(horizontal = Tokens.Toast.paddingHorizontal, vertical = Tokens.Toast.paddingVertical),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Tokens.Toast.icon), contentAlignment = Alignment.Center) {
            when (val mark = notice.mark) {
                is NoticeMark.App -> AppIcon(mark.icon(), Tokens.Toast.icon, Tokens.Radius.listIcon)
                NoticeMark.Error -> Glyph(Glyphs.warning, Tokens.Toast.glyph, tint = Tokens.Toast.error)
                NoticeMark.Done -> Glyph(Glyphs.done, Tokens.Toast.glyph, tint = Tokens.Toast.done)
            }
        }
        BasicText(
            notice.text,
            Modifier
                .weight(1f, fill = false)
                .padding(start = Tokens.Toast.iconGap, top = Tokens.Toast.textPadding, bottom = Tokens.Toast.textPadding),
            style = AeroText.bodyStrong,
        )
        if (notice.undo != null) UndoButton(active, onUndo)
    }
}

/** Nền trắng chữ tối như nút Xong, để ánh sáng chạy phía sau không làm mờ nút. Vùng chạm cao hơn phần nhìn thấy. */
@Composable
private fun UndoButton(active: Boolean, onUndo: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier
            .padding(start = Tokens.Toast.undoGap)
            .height(Tokens.Control.touch)
            .press(enabled = active, source = touch, onClick = onUndo),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .heightIn(min = Tokens.Toast.undoHeight)
                .plate(Tokens.Control.solid, Tokens.Radius.button)
                .pressGlow(touch, Tokens.Radius.button)
                .padding(horizontal = Tokens.Toast.undoPadding),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                stringResource(R.string.undo),
                style = AeroText.bodyStrong.copy(color = Tokens.Palette.textOnLight),
                maxLines = 1,
            )
        }
    }
}

/**
 * Chỗ của ánh sáng, từ 0 khi còn ngoài mép trái tới 1 khi ra hẳn mép phải, lặp lại mãi.
 * Máy tắt hiệu ứng thì không có ánh sáng.
 */
@Composable
private fun rememberLight(): State<Float> {
    val light = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        val rest = Tokens.Motion.NOTICE_LIGHT_REST_MS
        animate(
            0f,
            1f,
            animationSpec = infiniteRepeatable(
                tween(Tokens.Motion.NOTICE_LIGHT_MS, delayMillis = rest, easing = LinearEasing),
                // Lượt đầu chạy ngay, không nghỉ
                initialStartOffset = StartOffset(rest, StartOffsetType.FastForward),
            ),
        ) { value, _ -> light.floatValue = value }
    }
    return light
}

/** Ánh sáng nằm trên kính, dưới chữ. [light] chỉ đọc lúc vẽ. */
private fun Modifier.runningLight(light: State<Float>) = drawWithCache {
    val reach = maxOf(size.width * Tokens.Toast.LIGHT_REACH, Tokens.Toast.lightMinReach.toPx())
    val radius = CornerRadius(Tokens.Toast.radius.toPx())
    val color = Tokens.Toast.light
    val faint = color.copy(alpha = color.alpha * .4f)
    val none = color.copy(alpha = 0f)
    val core = Tokens.Toast.lightCore
    val band = Brush.horizontalGradient(0f to none, .25f to faint, .5f to color, .75f to faint, 1f to none, endX = reach * 2)
    val glow = Brush.radialGradient(
        0f to core,
        .45f to core.copy(alpha = core.alpha * .4f),
        1f to core.copy(alpha = 0f),
        center = Offset.Zero,
        radius = 1f,
    )
    val body = Path().apply { addRoundRect(RoundRect(size.toRect(), radius)) }
    onDrawBehind {
        if (light.value == 0f) return@onDrawBehind
        val center = -reach + (size.width + reach * 2) * light.value
        clipPath(body) {
            translate(left = center - reach) { drawRect(band, size = Size(reach * 2, size.height)) }
            withTransform({
                translate(center, size.height / 2)
                scale(reach * .75f, size.height * .85f, Offset.Zero)
            }) { drawRect(glow, Offset(-1f, -1f), Size(2f, 2f)) }
        }
    }
}
