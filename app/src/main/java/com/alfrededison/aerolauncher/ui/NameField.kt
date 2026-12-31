package com.alfrededison.aerolauncher.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import com.alfrededison.aerolauncher.design.Tokens

/** Ô đổi tên, hiện ra là gõ được ngay và chọn sẵn cả tên cũ. [name] chỉ dùng lúc đầu. Rời khỏi ô cũng gọi [onDone]. */
@Composable
fun NameField(
    name: String,
    maxLength: Int,
    style: TextStyle,
    onDone: (String) -> Unit,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit = {},
) {
    var value by remember { mutableStateOf(TextFieldValue(name, TextRange(0, name.length))) }
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BasicTextField(
        value,
        onValueChange = {
            if (it.text.length <= maxLength) {
                value = it
                onChange(it.text)
            }
        },
        modifier = modifier
            .plate(Tokens.Overview.nameFill, Tokens.Overview.nameRadius)
            .focusRequester(focus)
            .onFocusChanged {
                if (focused && !it.isFocused) onDone(value.text)
                focused = it.isFocused
            },
        textStyle = style,
        singleLine = true,
        cursorBrush = SolidColor(Tokens.Palette.text),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone(value.text) }),
        decorationBox = { field ->
            Box(
                Modifier.padding(horizontal = Tokens.Overview.namePadding),
                contentAlignment = if (style.textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart,
            ) { field() }
        },
    )
}
