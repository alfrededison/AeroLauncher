package com.alfrededison.aerolauncher.ui

import android.graphics.BlurMaskFilter
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativePaint
import androidx.compose.ui.unit.Dp
import com.alfrededison.aerolauncher.design.Glow

/** Vẽ [glow] quanh khung bo góc [radius]. Phần nằm dưới khung bị cắt bỏ, để nền trong suốt không bị đục. */
internal fun Modifier.glow(glow: Glow, radius: Dp): Modifier = drawWithCache {
    val spread = glow.spread.toPx()
    val corner = radius.toPx()
    val frame = Path().apply { addRoundRect(RoundRect(size.toRect(), CornerRadius(corner))) }
    val light = Paint().apply {
        color = glow.color
        nativePaint.maskFilter = BlurMaskFilter(maskRadius(glow.blur.toPx()), BlurMaskFilter.Blur.NORMAL)
    }
    onDrawBehind {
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

/** CSS lấy độ lệch chuẩn bằng nửa độ nhòe, còn Android lấy bằng 0,57735 bán kính cộng 0,5. */
private fun maskRadius(blur: Float) = ((blur / 2 - .5f) / .57735f).coerceAtLeast(.1f)
