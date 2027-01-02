package com.alfrededison.aerolauncher.taskbar

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.ui.press
import kotlin.math.hypot
import kotlin.math.max

@Composable
fun StartButton(size: Dp, open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.start_button)
    val state = stringResource(if (open) R.string.menu_open else R.string.menu_closed)
    Box(
        modifier
            .size(size)
            .semantics {
                contentDescription = label
                stateDescription = state
            }
            .press(radius = size / 2, onClick = onClick)
            .drawWithCache { startOrb(open) },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_start_glyph), contentDescription = null, Modifier.size(size * Tokens.Start.GLYPH_RATIO))
    }
}

/** Kính tròn, lòng sáng từ đáy, viền dải màu. */
private fun CacheDrawScope.startOrb(open: Boolean): DrawResult {
    val inset = Tokens.Start.ring.toPx()
    val inner = size.width - 2 * inset
    // Như radial-gradient trong CSS: bán kính đo tới góc xa nhất của khung
    val centerX = inner * Tokens.Start.FILL_CENTER_X
    val centerY = inner * Tokens.Start.FILL_CENTER_Y
    val radius = hypot(max(centerX, inner - centerX), max(centerY, inner - centerY))
    val stops = (if (open) Tokens.Start.fillOpen else Tokens.Start.fill).map { it.at to it.color }.toTypedArray()
    val fill = Brush.radialGradient(*stops, center = Offset(inset + centerX, inset + centerY), radius = radius)
    val rainbow = Brush.sweepGradient(Tokens.Start.ringColors)
    return onDrawBehind {
        if (open) {
            val width = Tokens.Start.outerRingOpen.toPx()
            ring(size.width / 2 + width, width, Tokens.Start.outerRingOpenColor)
        }
        // Góc 0 của CSS ở trên cùng, của sweepGradient ở bên phải
        rotate(Tokens.Start.RING_START_ANGLE - 90f) { drawCircle(rainbow) }
        drawCircle(fill, inner / 2)
        ring(
            inner / 2,
            Tokens.Start.innerRing.toPx(),
            if (open) Tokens.Start.innerRingOpenColor else Tokens.Start.innerRingColor,
        )
    }
}

/** Vòng dày [width] nằm sát bên trong bán kính [radius]. */
private fun DrawScope.ring(radius: Float, width: Float, color: Color) =
    drawCircle(color, radius - width / 2, style = Stroke(width))
