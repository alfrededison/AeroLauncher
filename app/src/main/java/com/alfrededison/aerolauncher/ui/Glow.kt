package com.alfrededison.aerolauncher.ui

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawModifierNode
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativePaint
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.unit.Dp
import com.alfrededison.aerolauncher.design.Glow
import com.alfrededison.aerolauncher.design.Tokens
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Vẽ [glow] quanh khung bo góc [radius]. Phần nằm dưới khung bị cắt bỏ, để nền trong suốt không bị đục. */
internal fun Modifier.glow(glow: Glow, radius: Dp): Modifier = drawWithCache {
    val halo = halo(glow, radius)
    onDrawBehind { halo(1f) }
}

/** Nét vẽ quầng sáng, nhận độ sáng từ 0 đến 1. */
private fun CacheDrawScope.halo(glow: Glow, radius: Dp): DrawScope.(level: Float) -> Unit {
    val spread = glow.spread.toPx()
    val corner = radius.toPx()
    val frame = Path().apply { addRoundRect(RoundRect(size.toRect(), CornerRadius(corner))) }
    val light = Paint().apply {
        nativePaint.maskFilter = BlurMaskFilter(maskRadius(glow.blur.toPx()), BlurMaskFilter.Blur.NORMAL)
    }
    return { level ->
        light.color = glow.color.copy(alpha = glow.color.alpha * level)
        clipPath(frame, ClipOp.Difference) {
            drawIntoCanvas {
                it.drawRoundRect(
                    -spread,
                    -spread,
                    size.width + spread,
                    size.height + spread,
                    corner + spread,
                    corner + spread,
                    light,
                )
            }
        }
    }
}

/** Nút đang sáng: quầng sáng bên ngoài, lớp sáng mỏng và viền phủ lên trên. */
private fun CacheDrawScope.lit(radius: Dp, level: () -> Float): DrawResult {
    // Hầu hết các nút không bao giờ được bấm, nên tới lúc sáng mới chuẩn bị
    val halo by lazy(LazyThreadSafetyMode.NONE) { halo(Tokens.Press.glow, radius) }
    val corner = CornerRadius(radius.toPx())
    val line = Tokens.Control.borderWidth.toPx()
    val inner = CornerRadius((radius.toPx() - line / 2).coerceAtLeast(0f))
    return onDrawWithContent {
        val now = level()
        if (now <= 0f) {
            drawContent()
            return@onDrawWithContent
        }
        halo(now)
        drawContent()
        drawRoundRect(Tokens.Press.fill, cornerRadius = corner, alpha = now)
        drawRoundRect(
            Tokens.Press.rim,
            Offset(line / 2, line / 2),
            Size(size.width - line, size.height - line),
            inner,
            Stroke(line),
            now,
        )
    }
}

/** Sáng lên theo ngón tay. [radius] là độ bo góc của nút. */
internal data class PressGlow(private val radius: Dp) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressGlowNode(interactionSource, radius)
}

private class PressGlowNode(private val source: InteractionSource, radius: Dp) : DelegatingNode() {
    private val level = Animatable(0f)

    init {
        delegate(CacheDrawModifierNode { lit(radius) { level.value } })
    }

    override fun onAttach() {
        // clickable tới lúc chạm mới dựng nút vẽ này rồi báo nhấn ngay. collectLatest đăng ký nghe trễ một nhịp nên lỡ mất,
        // lúc đó phải nhấc tay nút mới sáng
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            var show: Job? = null
            source.interactions.collect {
                if (it !is PressInteraction && it !is Landed) return@collect
                show?.cancel()
                show = launch { follow(it) }
            }
        }
    }

    private suspend fun follow(touch: Interaction) {
        if (touch is Landed) delay(Tokens.Press.SETTLE_MS)
        // Chạm nhanh thì nhấc tay trước khi kịp sáng, vẫn cho sáng hết mức rồi mới tắt
        if (touch !is PressInteraction.Cancel) level.animateTo(1f, tween(Tokens.Press.RISE_MS))
        if (touch is PressInteraction.Release || touch is PressInteraction.Cancel) level.animateTo(0f, tween(Tokens.Press.FADE_MS))
    }
}

/** Dành cho nút có vùng chạm rộng hơn phần nhìn thấy: [press] nhận chạm, còn phần nhìn thấy sáng lên theo [source]. */
internal fun Modifier.pressGlow(source: InteractionSource, radius: Dp): Modifier = indication(source, PressGlow(radius))

/** Nhấp nháy chậm trong lúc [on], để biết là máy đã nhận và đang làm. */
@Composable
internal fun Modifier.glowWhile(on: Boolean, radius: Dp): Modifier {
    if (!on) return this
    val level by rememberInfiniteTransition(label = "waiting").animateFloat(
        1f,
        Tokens.Press.PULSE_LOW,
        infiniteRepeatable(tween(Tokens.Press.PULSE_MS), RepeatMode.Reverse),
        label = "waiting",
    )
    return drawWithCache { lit(radius) { level } }
}

/** CSS lấy độ lệch chuẩn bằng nửa độ nhòe, còn Android lấy bằng 0,57735 bán kính cộng 0,5. */
private fun maskRadius(blur: Float) = ((blur / 2 - .5f) / .57735f).coerceAtLeast(.1f)
