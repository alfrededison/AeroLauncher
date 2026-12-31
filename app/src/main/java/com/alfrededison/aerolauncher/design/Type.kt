package com.alfrededison.aerolauncher.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.alfrededison.aerolauncher.R

val BeVietnamPro = FontFamily(
    Font(R.font.be_vietnam_pro_light, FontWeight.Light),
    Font(R.font.be_vietnam_pro_regular, FontWeight.Normal),
    Font(R.font.be_vietnam_pro_medium, FontWeight.Medium),
    Font(R.font.be_vietnam_pro_semibold, FontWeight.SemiBold),
)

object AeroText {
    val heading = style(Tokens.Type.heading, FontWeight.SemiBold)
    val title = style(Tokens.Type.title, FontWeight.SemiBold)
    val field = style(Tokens.Type.title)
    val letter = style(Tokens.Type.letter, FontWeight.Medium)
    val row = style(Tokens.Type.row)
    val rowStrong = style(Tokens.Type.row, FontWeight.SemiBold)
    val button = style(Tokens.Type.row, FontWeight.Medium)
    val body = style(Tokens.Type.body)
    val smallButton = style(Tokens.Type.body, FontWeight.Medium)
    val bodyStrong = style(Tokens.Type.body, FontWeight.SemiBold)
    val small = style(Tokens.Type.small).copy(color = Tokens.Palette.textSecondary)
    val note = small.copy(lineHeight = Tokens.Type.noteLine)
    val tiny = style(Tokens.Type.label).copy(color = Tokens.Palette.textSecondary)
    val keyLabel = style(Tokens.Type.label, FontWeight.Medium)
    val newLabel = keyLabel.copy(color = Tokens.NewApp.label)

    /** Tên dưới icon trong bảng sắp xếp danh mục. */
    val cell = style(Tokens.Type.small).copy(lineHeight = Tokens.Type.labelLine)
    val badge = style(Tokens.Type.badge, FontWeight.SemiBold)

    /** Tên dưới icon nằm thẳng trên hình nền, nên cần viền tối quanh chữ. */
    fun desktopLabel(density: Density) = style(Tokens.Type.label, FontWeight.Medium).copy(
        lineHeight = Tokens.Type.labelLine,
        textAlign = TextAlign.Center,
        shadow = shadow(density),
    )

    fun emptyDesktop(density: Density) = field.copy(
        lineHeight = Tokens.Type.emptyLine,
        textAlign = TextAlign.Center,
        shadow = shadow(density),
    )

    private fun shadow(density: Density) = with(density) {
        Shadow(
            Tokens.Desktop.labelShadow,
            Offset(0f, Tokens.Desktop.LABEL_SHADOW_Y.dp.toPx()),
            Tokens.Desktop.LABEL_SHADOW_BLUR.dp.toPx(),
        )
    }

    private fun style(size: TextUnit, weight: FontWeight = FontWeight.Normal) = TextStyle(
        color = Tokens.Palette.text,
        fontFamily = BeVietnamPro,
        fontWeight = weight,
        fontSize = size,
    )
}
