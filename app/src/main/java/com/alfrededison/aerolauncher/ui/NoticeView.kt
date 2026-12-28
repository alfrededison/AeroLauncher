package com.alfrededison.aerolauncher.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.model.Notice

/** Thông báo ngắn ở góc dưới phải, có nút Hoàn tác khi việc vừa làm hoàn tác được. */
@Composable
fun NoticeView(notice: Notice, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val text = AeroText.bodyStrong.copy(color = Tokens.Palette.textOnLight)
    Row(
        modifier
            .heightIn(min = Tokens.Toast.height)
            .plate(Tokens.Toast.fill, Tokens.Toast.radius, Tokens.Toast.border)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = Tokens.Toast.paddingStart, end = Tokens.Toast.paddingEnd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(notice.text, Modifier.weight(1f, fill = false).padding(end = Tokens.Toast.textEnd), style = text)
        if (notice.undo != null) {
            Box(
                Modifier.height(Tokens.Control.touch).press(onClick = onUndo).padding(horizontal = Tokens.Toast.textEnd),
                contentAlignment = Alignment.Center,
            ) { BasicText(stringResource(R.string.undo), style = text.copy(color = Tokens.Toast.undo)) }
        }
    }
}
