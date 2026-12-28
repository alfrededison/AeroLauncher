package com.alfrededison.aerolauncher.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/** Vẽ lấn ra ngoài chỗ được chia ở hai bên. Dùng cho hàng cuộn ngang, để các ô trôi tới sát mép. */
internal fun Modifier.bleed(start: Dp, end: Dp) = layout { measurable, constraints ->
    val before = start.roundToPx()
    val placeable = measurable.measure(
        Constraints(
            minWidth = constraints.maxWidth + before + end.roundToPx(),
            maxWidth = constraints.maxWidth + before + end.roundToPx(),
            minHeight = constraints.minHeight,
            maxHeight = constraints.maxHeight,
        ),
    )
    layout(constraints.maxWidth, placeable.height) { placeable.place(-before, 0) }
}
