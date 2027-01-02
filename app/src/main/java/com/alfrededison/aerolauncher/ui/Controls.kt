package com.alfrededison.aerolauncher.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import kotlin.math.roundToInt

/** Nền và viền mảnh của nút trên kính. */
fun Modifier.plate(fill: Color, radius: Dp, border: Color = Tokens.Control.border): Modifier {
    val shape = RoundedCornerShape(radius)
    return background(fill, shape).border(Tokens.Control.borderWidth, border, shape)
}

/** Nền sáng chỉ hiện khi đang chọn. */
fun Modifier.plateIf(on: Boolean, radius: Dp, fill: Color = Tokens.Control.fillSelected): Modifier =
    if (on) plate(fill, radius) else this

/**
 * Nút to trên taskbar khi sắp xếp và trong cài đặt. [solid] là nút chính, nền trắng.
 * [waiting] là đã bấm và đang chờ màn hình của hệ thống mở ra, lúc đó nút nhấp nháy và không nhận thêm lần bấm nào.
 */
@Composable
fun BarButton(onClick: () -> Unit, solid: Boolean = false, waiting: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val opening = stringResource(R.string.opening)
    Row(
        Modifier
            .height(Tokens.Edit.barButtonHeight)
            .plate(if (solid) Tokens.Control.solid else Tokens.Control.fill, Tokens.Radius.largeButton)
            .glowWhile(waiting, Tokens.Radius.largeButton)
            .semantics { if (waiting) stateDescription = opening }
            .press(radius = Tokens.Radius.largeButton) { if (!waiting) onClick() }
            .padding(horizontal = Tokens.Edit.barButtonPadding),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Edit.barButtonGap),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Nút thấp nằm cùng dòng với chữ. [strong] là nút đáng chú ý hơn, chữ đậm. */
@Composable
fun SmallButton(label: String, onClick: () -> Unit, strong: Boolean = false) {
    Box(
        Modifier
            .height(Tokens.SortSheet.rowHeight)
            .plate(Tokens.Control.fill, Tokens.Radius.button)
            .press(onClick = onClick)
            .padding(horizontal = Tokens.SortSheet.buttonPadding),
        contentAlignment = Alignment.Center,
    ) { BasicText(label, style = if (strong) AeroText.bodyStrong else AeroText.smallButton, maxLines = 1) }
}

/** Một lựa chọn trong nhóm chọn một. */
@Composable
fun Segment(label: String, chosen: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(Tokens.Control.touch)
            .plateIf(chosen, Tokens.Radius.largeButton, Tokens.Control.fillPressed)
            .semantics { selected = chosen }
            .press(role = Role.RadioButton, radius = Tokens.Radius.largeButton, onClick = onClick)
            .padding(horizontal = Tokens.SettingsSheet.segmentPadding),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = if (chosen) AeroText.bodyStrong else AeroText.body)
    }
}

/** Công tắc vuông kiểu Windows 7. */
@Composable
fun Switch(on: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val shift by animateDpAsState(
        if (on) Tokens.SettingsSheet.switchWidth - Tokens.SettingsSheet.switchKnob - Tokens.SettingsSheet.switchPadding * 2
        else Tokens.Control.borderWidth * 0,
        tween(Tokens.SettingsSheet.SWITCH_MS),
        label = "switch",
    )
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(Tokens.SettingsSheet.switchWidth, Tokens.Control.touch)
            .semantics {
                contentDescription = label
                toggleableState = ToggleableState(on)
            }
            .press(role = Role.Switch, source = touch) { onChange(!on) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .size(Tokens.SettingsSheet.switchWidth, Tokens.SettingsSheet.switchHeight)
                .plate(if (on) Tokens.Palette.accent else Tokens.SettingsSheet.switchOff, Tokens.SettingsSheet.switchRadius)
                .pressGlow(touch, Tokens.SettingsSheet.switchRadius)
                .padding(Tokens.SettingsSheet.switchPadding),
        ) {
            Box(
                Modifier
                    .offset { IntOffset(shift.roundToPx(), 0) }
                    .size(Tokens.SettingsSheet.switchKnob)
                    .clip(RoundedCornerShape(Tokens.SettingsSheet.switchKnobRadius))
                    .background(if (on) Tokens.Palette.textOnLight else Tokens.Palette.text),
            )
        }
    }
}

/** Thanh trượt từ 0 đến [max]. Chạm hoặc kéo ngang. */
@Composable
fun Slider(value: Int, max: Int, label: String, valueText: String, grip: Grip, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val change by rememberUpdatedState(onChange)
    Box(
        modifier
            .height(Tokens.Control.touch)
            .semantics {
                contentDescription = label
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..max.toFloat())
                setProgress {
                    change(it.roundToInt().coerceIn(0, max))
                    true
                }
            }
            .pointerInput(max) {
                val thumb = Tokens.SettingsSheet.sliderThumb.toPx()
                fun report(x: Float) =
                    change(((x - thumb / 2) / (size.width - thumb) * max).roundToInt().coerceIn(0, max))
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // Kéo dọc thì để bảng cài đặt cuộn
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { move, _ -> move.consume() }
                    if (drag == null) {
                        if (currentEvent.changes.none { it.pressed || it.isConsumed }) report(down.position.x)
                        return@awaitEachGesture
                    }
                    report(drag.position.x + grip.drift.x)
                    horizontalDrag(drag.id) {
                        it.consume()
                        report(it.position.x + grip.drift.x)
                    }
                }
            }
            .drawBehind {
                val thumb = Tokens.SettingsSheet.sliderThumb.toPx()
                val track = Tokens.SettingsSheet.sliderTrack.toPx()
                val radius = CornerRadius(track / 2)
                val x = thumb / 2 + (size.width - thumb) * value / max
                val top = (size.height - track) / 2
                drawRoundRect(Tokens.SettingsSheet.sliderRest, Offset(0f, top), Size(size.width, track), radius)
                drawRoundRect(Tokens.Palette.accent, Offset(0f, top), Size(x, track), radius)
                drawCircle(Tokens.Palette.accent, thumb / 2, Offset(x, size.height / 2))
            },
    )
}

/** Tiêu đề và nút đóng của bảng trượt lên. */
@Composable
fun SheetHeader(title: String, closeLabel: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.height(Tokens.Sheet.headerHeight).padding(start = Tokens.Sheet.headerStart)) {
        BasicText(title, Modifier.weight(1f).align(Alignment.CenterVertically), style = AeroText.title)
        val touch = remember { MutableInteractionSource() }
        val shape = RoundedCornerShape(bottomStart = Tokens.Sheet.closeRadius, bottomEnd = Tokens.Sheet.closeRadius)
        Box(
            Modifier
                .size(Tokens.Sheet.closeWidth, Tokens.Sheet.headerHeight)
                .semantics { contentDescription = closeLabel }
                .press(source = touch, onClick = onClose),
        ) {
            Box(
                Modifier
                    .size(Tokens.Sheet.closeWidth, Tokens.Sheet.closeHeight)
                    .background(Tokens.Sheet.closeFill, shape)
                    .border(Tokens.Control.borderWidth, Tokens.Sheet.closeBorder, shape)
                    .pressGlow(touch, Tokens.Sheet.closeRadius),
                contentAlignment = Alignment.Center,
            ) { Glyph(Glyphs.close, Tokens.Sheet.closeGlyph) }
        }
    }
}
