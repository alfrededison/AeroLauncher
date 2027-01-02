package com.alfrededison.aerolauncher.ui

import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens

/**
 * Icon của app trong khung vuông bo góc, viền sáng mảnh. Icon chưa nạp xong thì để khung trống.
 * [badge] là số thông báo, 0 thì không hiện. [glowing] là có quầng sáng bao quanh, dành cho app mới cài.
 */
@Composable
fun AppIcon(
    icon: ImageBitmap?,
    size: Dp,
    radius: Dp,
    modifier: Modifier = Modifier,
    badge: Int = 0,
    glowing: Boolean = false,
) {
    val glow = if (glowing) Modifier.glow(Tokens.NewApp.iconGlow, radius) else Modifier
    val rim = if (glowing) Tokens.NewApp.iconRim else Tokens.Desktop.iconGlyphRim
    Box(
        modifier.size(size).then(glow).drawWithCache {
            val image = icon?.let {
                val bitmap = it.asAndroidBitmap()
                val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                val scale = this.size.width / bitmap.width
                shader.setLocalMatrix(Matrix().apply { setScale(scale, scale) })
                ShaderBrush(shader)
            }
            val corner = CornerRadius(radius.toPx())
            val line = Tokens.Glass.borderWidth.toPx()
            val rimSize = Size(this.size.width - line, this.size.height - line)
            val rimCorner = CornerRadius((radius.toPx() - line / 2).coerceAtLeast(0f))
            onDrawBehind {
                if (image != null) drawRoundRect(image, cornerRadius = corner)
                drawRoundRect(
                    rim,
                    topLeft = Offset(line / 2, line / 2),
                    size = rimSize,
                    cornerRadius = rimCorner,
                    style = Stroke(line),
                )
            }
        },
    ) {
        if (badge > 0) Badge(badge, Modifier.align(Alignment.TopEnd))
    }
}

/** Ô kính chứa vài icon đầu tiên trong thư mục, xếp theo lưới. */
@Composable
fun FolderIcon(icons: List<ImageBitmap?>, size: Dp, radius: Dp, modifier: Modifier = Modifier, badge: Int = 0) {
    val small = size * Tokens.Folder.PREVIEW_ICON
    val gap = Arrangement.spacedBy(size * Tokens.Folder.PREVIEW_GAP)
    Box(modifier.size(size).plate(Tokens.Folder.fill, radius, Tokens.Folder.border)) {
        Column(Modifier.align(Alignment.Center), verticalArrangement = gap) {
            for (row in icons.take(Tokens.Folder.PREVIEW_COUNT).chunked(Tokens.Folder.PREVIEW_COLUMNS)) {
                Row(horizontalArrangement = gap) { for (icon in row) AppIcon(icon, small, small * Tokens.Folder.PREVIEW_RADIUS) }
            }
        }
        if (badge > 0) Badge(badge, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun Badge(count: Int, modifier: Modifier) {
    val label = pluralStringResource(R.plurals.badge_count, count, count)
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier
            .offset(x = Tokens.Badge.overhang, y = -Tokens.Badge.overhang)
            .defaultMinSize(Tokens.Badge.height, Tokens.Badge.height)
            .background(Tokens.Badge.fill, shape)
            .border(Tokens.Glass.borderWidth, Tokens.Badge.border, shape)
            .padding(horizontal = Tokens.Badge.paddingHorizontal)
            .clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(if (count > Tokens.Badge.MAX) "${Tokens.Badge.MAX}+" else "$count", style = AeroText.badge, maxLines = 1)
    }
}
