package com.alfrededison.aerolauncher.start

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.data.LetterOrder
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.model.StartGroup
import com.alfrededison.aerolauncher.model.StartMenuModel
import com.alfrededison.aerolauncher.model.StartRow
import com.alfrededison.aerolauncher.model.label
import com.alfrededison.aerolauncher.ui.AppIcon
import com.alfrededison.aerolauncher.ui.Glyph
import com.alfrededison.aerolauncher.ui.Glyphs
import com.alfrededison.aerolauncher.ui.bleed
import com.alfrededison.aerolauncher.ui.plate
import com.alfrededison.aerolauncher.ui.plateIf
import com.alfrededison.aerolauncher.ui.press
import com.alfrededison.aerolauncher.ui.tapOrHold

/** Nội dung menu Start. [typing] là khi bàn phím đang mở, lúc đó bảng chữ cái ẩn đi. */
@Composable
fun StartMenu(
    model: LauncherModel,
    pick: Boolean,
    typing: Boolean,
    onHaptic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val menu = model.start
    Column(modifier.padding(Tokens.StartMenu.padding), verticalArrangement = Arrangement.spacedBy(Tokens.StartMenu.gap)) {
        if (pick) {
            Box(
                Modifier.height(Tokens.StartMenu.pickTitleHeight).padding(horizontal = Tokens.StartMenu.padding),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicText(stringResource(R.string.start_pick_title, model.currentDesktop.name), style = AeroText.rowStrong)
            }
        }
        Row(Modifier.weight(1f)) {
            AppList(model, menu, onHaptic, Modifier.weight(1f))
            // Bắt đầu tìm thì cột nhóm rút sang phải, kết quả tràn hết chiều ngang như Windows 7
            AnimatedVisibility(
                visible = !menu.searching,
                enter = expandHorizontally(searchTween(), expandFrom = Alignment.Start) + fadeIn(searchTween()),
                exit = shrinkHorizontally(searchTween(), shrinkTowards = Alignment.Start) + fadeOut(searchTween()),
            ) { Groups(menu, Modifier.padding(start = Tokens.StartMenu.columnGap)) }
        }
        if (!typing) Letters(menu, model.settings.letterOrder)
        SearchBar(menu, onSettings = model::openSettings)
    }
}

private fun <T> searchTween() = tween<T>(Tokens.Motion.SEARCH_MS)

/** Những gì khung danh sách đang hiện. Danh sách đang mờ đi giữ nguyên các dòng cũ của nó. */
private data class Shown(val searching: Boolean, val rows: List<StartRow>) {
    val face = when {
        !searching -> Face.Browse
        rows.isNotEmpty() -> Face.Results
        else -> Face.NoMatch
    }
}

private enum class Face { Browse, Results, NoMatch }

@Composable
private fun AppList(
    model: LauncherModel,
    menu: StartMenuModel,
    onHaptic: () -> Unit,
    modifier: Modifier,
) {
    AnimatedContent(
        Shown(menu.searching, menu.rows),
        modifier
            .fillMaxSize()
            .plate(Tokens.Control.paneFill, Tokens.Radius.listPane, Tokens.Control.paneBorder)
            .clip(RoundedCornerShape(Tokens.Radius.listPane)),
        transitionSpec = { fadeIn(searchTween()) togetherWith fadeOut(searchTween()) using null },
        contentKey = { it.face },
        label = "list",
    ) { shown ->
        when (shown.face) {
            Face.Browse -> Browse(model, menu, shown.rows, onHaptic)
            Face.Results -> Results(model, menu, shown.rows, onHaptic)
            Face.NoMatch -> BasicText(
                stringResource(R.string.start_no_match),
                Modifier.fillMaxSize().padding(Tokens.StartMenu.emptyPadding),
                style = AeroText.row,
            )
        }
    }
}

@Composable
private fun Browse(model: LauncherModel, menu: StartMenuModel, rows: List<StartRow>, onHaptic: () -> Unit) {
    val list = rememberLazyListState()
    LaunchedEffect(menu.group) { list.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(Tokens.StartMenu.panePadding)) {
        itemsIndexed(rows, key = { _, it -> it.app.key.toString() }) { index, row ->
            AppRow(model, row, searching = false, onHaptic, Modifier.lineAbove(!row.pinned && rows.getOrNull(index - 1)?.pinned == true))
        }
    }
}

/** Vạch ngăn app ghim với app hay dùng. */
private fun Modifier.lineAbove(shown: Boolean) = if (!shown) {
    this
} else {
    drawBehind {
        val side = Tokens.StartMenu.rowStart.toPx()
        drawRect(
            Tokens.StartMenu.pinnedLine,
            Offset(side, 0f),
            Size(size.width - side * 2, Tokens.Control.borderWidth.toPx()),
        )
    }
}

/** Kết quả tìm, có tiêu đề kèm số lượng nằm trên cùng. */
@Composable
private fun Results(model: LauncherModel, menu: StartMenuModel, rows: List<StartRow>, onHaptic: () -> Unit) {
    val list = rememberLazyListState()
    // Phải về đầu trước khi danh sách xếp lại. Cuộn sau đó thì các dòng nhảy thẳng tới chỗ mới, không trượt
    DisposableEffect(menu.query) {
        list.requestScrollToItem(0)
        onDispose {}
    }
    val bottomUp = model.settings.bestAtBottom
    LazyColumn(
        Modifier.fillMaxSize(),
        state = list,
        contentPadding = PaddingValues(Tokens.StartMenu.panePadding),
        reverseLayout = bottomUp,
    ) {
        if (!bottomUp) item(key = RESULT_HEADER) { ResultHeader(rows.size, settle()) }
        items(rows, key = { it.app.key.toString() }) { row -> AppRow(model, row, searching = true, onHaptic, settle()) }
        if (bottomUp) item(key = RESULT_HEADER) { ResultHeader(rows.size, settle()) }
    }
}

/** Gõ thêm chữ thì dòng bị loại mờ dần, dòng còn lại trượt về chỗ mới. */
private fun LazyItemScope.settle() = Modifier.animateItem(
    fadeInSpec = tween(Tokens.Motion.ROW_FADE_MS, Tokens.Motion.ROW_ENTER_DELAY_MS, LinearEasing),
    placementSpec = tween(Tokens.Motion.SEARCH_MS, Tokens.Motion.ROW_MOVE_DELAY_MS),
    fadeOutSpec = tween(Tokens.Motion.ROW_FADE_MS, easing = LinearEasing),
)

private const val RESULT_HEADER = "header"

@Composable
private fun ResultHeader(count: Int, modifier: Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(Tokens.StartMenu.resultHeaderHeight)
            .padding(horizontal = Tokens.StartMenu.rowStart),
        horizontalArrangement = Arrangement.spacedBy(Tokens.StartMenu.resultHeaderGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(stringResource(R.string.start_results, count), style = AeroText.small, maxLines = 1)
        Box(Modifier.weight(1f).height(Tokens.Control.borderWidth).background(Tokens.StartMenu.pinnedLine))
    }
}

@Composable
private fun AppRow(
    model: LauncherModel,
    row: StartRow,
    searching: Boolean,
    onHaptic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val app = row.app
    Row(
        modifier
            .fillMaxWidth()
            .height(if (row.best) Tokens.StartMenu.bestRowHeight else Tokens.StartMenu.rowHeight)
            .plateIf(row.best, Tokens.Radius.button, Tokens.StartMenu.rowBest)
            .semantics(mergeDescendants = true) {}
            .tapOrHold(
                onTap = { model.open(app.key) },
                onHold = {
                    onHaptic()
                    model.holdApp(app.key, it)
                },
            )
            .padding(start = Tokens.StartMenu.rowStart, end = Tokens.StartMenu.rowEnd),
        horizontalArrangement = Arrangement.spacedBy(Tokens.StartMenu.rowGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.icon, Tokens.StartMenu.listIcon, Tokens.Radius.listIcon, badge = model.badge(app.key))
        BasicText(
            highlighted(app.label, row.matched),
            Modifier.weight(1f),
            style = AeroText.row,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (searching) BasicText(stringResource(model.categoryOf(app).label), style = AeroText.small)
    }
}

private fun highlighted(name: String, matched: List<Int>) = buildAnnotatedString {
    append(name)
    for (at in matched) {
        addStyle(SpanStyle(Tokens.Palette.matchHighlight, fontWeight = FontWeight.SemiBold), at, at + 1)
    }
}

@Composable
private fun Groups(menu: StartMenuModel, modifier: Modifier) {
    Column(modifier.width(Tokens.StartMenu.categoryWidth)) {
        for (group in StartGroup.entries) {
            val chosen = group == menu.group
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .plateIf(chosen, Tokens.Radius.button)
                    .semantics { selected = chosen }
                    .press(role = Role.Tab) { menu.group = group }
                    .padding(horizontal = Tokens.StartMenu.rowEnd),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicText(
                    stringResource(group.label),
                    style = if (chosen) AeroText.bodyStrong else AeroText.body,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 26 chữ luôn ở một chỗ. Chữ không còn dẫn tới app nào thì mờ đi và không bấm được.
 * Góc dưới phải là nút đổi cách xếp chữ, khi đang tìm thì là nút xóa.
 */
@Composable
private fun Letters(menu: StartMenuModel, order: LetterOrder) {
    val usable = menu.letters
    val columns = order.rows.maxOf { it.length }
    val gap = Tokens.StartMenu.letterGapX / 2
    val height = Modifier.height(Tokens.StartMenu.letterHeight)
    Column(verticalArrangement = Arrangement.spacedBy(Tokens.StartMenu.letterGapY)) {
        order.rows.forEachIndexed { index, letters ->
            // Khe nằm trong từng ô, nên mọi hàng chia theo cùng một cỡ phím
            Row(Modifier.bleed(gap, gap)) {
                val free = (columns - letters.length).toFloat()
                // Bàn phím QWERTY thì hàng ngắn nằm giữa
                val before = if (order == LetterOrder.Qwerty) free / 2 else 0f
                val after = free - before
                if (before > 0) Spacer(Modifier.weight(before))
                for (letter in letters) {
                    val cell = Modifier.weight(1f).padding(horizontal = gap).then(height)
                    LetterKey(letter, usable = letter in usable, onClick = { menu.tapLetter(letter) }, cell)
                }
                if (index == order.rows.lastIndex) {
                    val cell = Modifier.weight(after).padding(horizontal = gap).then(height)
                    if (menu.searching) Backspace(menu::backspace, cell) else OrderKey(order, menu::switchLetterOrder, cell)
                } else if (after > 0) {
                    Spacer(Modifier.weight(after))
                }
            }
        }
    }
}

@Composable
private fun LetterKey(letter: Char, usable: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val fill = if (usable) Tokens.StartMenu.letterFill else Color.Transparent
    Box(
        modifier
            .alpha(if (usable) 1f else Tokens.StartMenu.LETTER_DISABLED_ALPHA)
            .plate(fill, Tokens.Radius.button, if (usable) Tokens.Control.border else Tokens.StartMenu.letterOffBorder)
            .press(enabled = usable, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(letter.uppercase(), style = AeroText.letter)
    }
}

@Composable
private fun Backspace(onClick: () -> Unit, modifier: Modifier) =
    CornerKey(stringResource(R.string.start_backspace), onClick, modifier) {
        Glyph(Glyphs.backspace, Tokens.StartMenu.backspaceGlyph)
    }

/** Đổi giữa ABC và QWERTY. Trên nút là cách xếp sẽ chuyển sang. */
@Composable
private fun OrderKey(order: LetterOrder, onClick: () -> Unit, modifier: Modifier) {
    val (label, name) = when (order) {
        LetterOrder.Abc -> R.string.letters_to_qwerty to R.string.letters_qwerty
        LetterOrder.Qwerty -> R.string.letters_to_abc to R.string.letters_abc
    }
    CornerKey(stringResource(label), onClick, modifier) {
        BasicText(stringResource(name), style = AeroText.keyLabel, maxLines = 1, softWrap = false)
    }
}

/** Nút ở góc bảng chữ cái, nền tối để khác các chữ. */
@Composable
private fun CornerKey(label: String, onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .plate(Tokens.StartMenu.backspaceFill, Tokens.Radius.button)
            .semantics { contentDescription = label }
            .press(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun SearchBar(menu: StartMenuModel, onSettings: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Tokens.StartMenu.columnGap)) {
        val label = stringResource(R.string.start_search)
        val shape = RoundedCornerShape(Tokens.Radius.searchField)
        BasicTextField(
            menu.query,
            onValueChange = menu::type,
            modifier = Modifier
                .weight(1f)
                .height(Tokens.StartMenu.searchHeight)
                .semantics { contentDescription = label }
                .clip(shape)
                .background(Tokens.StartMenu.fieldFill)
                .border(Tokens.Control.borderWidth, Tokens.StartMenu.fieldBorder, shape)
                .drawWithContent {
                    drawContent()
                    val line = Tokens.StartMenu.fieldLine.toPx()
                    drawRect(Tokens.Palette.accent, Offset(0f, size.height - line), Size(size.width, line))
                },
            textStyle = AeroText.field,
            singleLine = true,
            cursorBrush = SolidColor(Tokens.Palette.text),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { menu.openBest() }),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    Box(
                        Modifier.padding(start = Tokens.StartMenu.fieldStart, end = Tokens.StartMenu.fieldEnd),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (menu.query.isEmpty()) {
                            BasicText(
                                stringResource(R.string.start_search_hint),
                                style = AeroText.field.copy(color = Tokens.StartMenu.placeholder),
                                maxLines = 1,
                            )
                        }
                        field()
                    }
                    Glyph(
                        Glyphs.search,
                        Tokens.StartMenu.fieldGlyph,
                        Modifier.align(Alignment.CenterEnd).padding(end = Tokens.StartMenu.fieldGlyphEnd),
                    )
                }
            },
        )
        val settings = stringResource(R.string.settings_title)
        Box(
            Modifier
                .size(Tokens.StartMenu.searchHeight)
                .plate(Tokens.StartMenu.settingsFill, Tokens.Radius.searchField, Tokens.StartMenu.fieldBorder)
                .semantics { contentDescription = settings }
                .press(onClick = onSettings),
            contentAlignment = Alignment.Center,
        ) { Glyph(Glyphs.sliders, Tokens.StartMenu.settingsGlyph) }
    }
}
