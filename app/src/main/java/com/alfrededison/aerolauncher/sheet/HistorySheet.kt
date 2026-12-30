package com.alfrededison.aerolauncher.sheet

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.badges.BadgeOwner
import com.alfrededison.aerolauncher.data.HistoryGrouping
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.history.NoteRow
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.ui.AppIcon
import com.alfrededison.aerolauncher.ui.Segment
import com.alfrededison.aerolauncher.ui.SheetHeader
import com.alfrededison.aerolauncher.ui.plate
import com.alfrededison.aerolauncher.ui.press
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

/** Các thông báo đã tới, xem theo ngày hoặc theo app. Chạm một dòng thì mở app đó. */
@Composable
fun HistorySheet(model: LauncherModel, modifier: Modifier = Modifier) {
    val notes by remember { model.historyNotes() }.collectAsState(null)
    val grouping = model.settings.historyGrouping
    Column(
        modifier.padding(
            start = Tokens.StartMenu.padding,
            end = Tokens.StartMenu.padding,
            bottom = Tokens.StartMenu.padding,
        ),
    ) {
        SheetHeader(stringResource(R.string.history_title), stringResource(R.string.close), model::closePanel)
        val shown = notes ?: return@Column
        if (shown.isEmpty()) {
            BasicText(
                stringResource(if (model.badgesAllowed) R.string.history_empty else R.string.history_no_access),
                Modifier.padding(Tokens.StartMenu.emptyPadding),
                style = AeroText.row,
            )
            return@Column
        }
        Row(
            Modifier.padding(bottom = Tokens.HistorySheet.groupingBottom),
            horizontalArrangement = Arrangement.spacedBy(Tokens.SettingsSheet.segmentGap),
        ) {
            for (choice in HistoryGrouping.entries) {
                Segment(stringResource(choice.label), choice == grouping) {
                    model.change(model.settings.copy(historyGrouping = choice))
                }
            }
        }
        // Đổi cách xem thì bắt đầu lại từ đầu danh sách
        key(grouping) { Notes(model, shown, grouping, Modifier.weight(1f)) }
    }
}

@Composable
private fun Notes(model: LauncherModel, notes: List<NoteRow>, grouping: HistoryGrouping, modifier: Modifier) {
    val zone = remember { ZoneId.systemDefault() }
    val today = LocalDate.now(zone)
    val list = rememberLazyListState()
    val days = remember(notes) { notes.groupBy { it.day(zone) } }
    // Mới nhất đứng đầu, nên app vừa báo gần đây nhất cũng đứng đầu
    val owners = remember(notes) { notes.groupBy { it.owner } }
    LazyColumn(
        modifier
            .fillMaxWidth()
            .plate(Tokens.Control.paneFill, Tokens.Radius.listPane, Tokens.Control.paneBorder)
            .clip(RoundedCornerShape(Tokens.Radius.listPane)),
        state = list,
        contentPadding = PaddingValues(Tokens.StartMenu.panePadding),
    ) {
        // Đang ở đầu danh sách thì đứng yên ở đầu, để thông báo vừa tới không bị khuất
        Snapshot.withoutReadObservation {
            if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) list.requestScrollToItem(0)
        }
        when (grouping) {
            HistoryGrouping.Day -> for ((day, own) in days) {
                item(key = day.toString()) { DayTitle(day, today) }
                items(own, key = { it.id }) { DayNote(model, it) }
            }
            HistoryGrouping.App -> for ((owner, own) in owners) {
                item(key = owner.toString()) { AppTitle(model, owner) }
                items(own, key = { it.id }) { AppNote(model, it, it.day(zone), today) }
            }
        }
    }
}

private fun NoteRow.day(zone: ZoneId): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

@Composable
private fun DayTitle(day: LocalDate, today: LocalDate) {
    BasicText(
        dayName(day, today, "EEEEdMMMM"),
        Modifier
            .padding(
                start = Tokens.HistorySheet.rowPadding,
                top = Tokens.HistorySheet.titleTop,
                bottom = Tokens.HistorySheet.titleBottom,
            )
            .semantics { heading() },
        style = AeroText.bodyStrong,
    )
}

@Composable
private fun AppTitle(model: LauncherModel, owner: BadgeOwner) {
    Row(
        Modifier
            .padding(
                start = Tokens.HistorySheet.rowPadding,
                end = Tokens.HistorySheet.rowPadding,
                top = Tokens.HistorySheet.titleTop,
                bottom = Tokens.HistorySheet.titleBottom,
            )
            .semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(Tokens.HistorySheet.rowGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(model.appOf(owner)?.icon, Tokens.HistorySheet.icon, Tokens.Radius.listIcon)
        BasicText(nameOf(model, owner), style = AeroText.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Dòng khi xem theo ngày, có icon và tên app. */
@Composable
private fun DayNote(model: LauncherModel, note: NoteRow) {
    Row(
        Modifier.opens(model, note).padding(Tokens.HistorySheet.rowPadding),
        horizontalArrangement = Arrangement.spacedBy(Tokens.HistorySheet.rowGap),
    ) {
        AppIcon(model.appOf(note.owner)?.icon, Tokens.HistorySheet.icon, Tokens.Radius.listIcon)
        Content(note, nameOf(model, note.owner), timeOf(note))
    }
}

/** Dòng khi xem theo app, thẳng hàng với tên app ở trên. Cùng một app có nhiều ngày nên ghi cả ngày. */
@Composable
private fun AppNote(model: LauncherModel, note: NoteRow, day: LocalDate, today: LocalDate) {
    Box(
        Modifier
            .opens(model, note)
            .padding(Tokens.HistorySheet.rowPadding)
            .padding(start = Tokens.HistorySheet.icon + Tokens.HistorySheet.rowGap),
    ) { Content(note, dayName(day, today, "dMMMM"), timeOf(note)) }
}

@Composable
private fun Content(note: NoteRow, start: String, end: String) {
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(Tokens.HistorySheet.rowGap)) {
            BasicText(start, Modifier.weight(1f), style = AeroText.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(end, style = AeroText.small, maxLines = 1)
        }
        if (note.title.isNotEmpty()) {
            BasicText(note.title, style = AeroText.rowStrong, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (note.text.isNotEmpty()) {
            BasicText(note.text, style = AeroText.body, maxLines = Tokens.HistorySheet.MAX_LINES, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun Modifier.opens(model: LauncherModel, note: NoteRow): Modifier {
    val app = model.appOf(note.owner)
    return fillMaxWidth().press(enabled = app != null) { app?.let { model.open(it.key) } }
}

@Composable
private fun nameOf(model: LauncherModel, owner: BadgeOwner): String {
    val app = model.appOf(owner)
    return remember(owner, app) { model.labelOf(owner) }
}

@Composable
private fun timeOf(note: NoteRow): String = DateFormat.getTimeFormat(LocalContext.current).format(Date(note.time))

/** Hôm nay, hôm qua, hoặc ngày viết theo [skeleton]. */
@Composable
private fun dayName(day: LocalDate, today: LocalDate, skeleton: String): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (day) {
        today -> stringResource(R.string.history_today)
        today.minusDays(1) -> stringResource(R.string.history_yesterday)
        else -> day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale))
    }
}
