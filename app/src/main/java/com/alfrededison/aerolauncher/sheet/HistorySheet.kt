package com.alfrededison.aerolauncher.sheet

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.history.NoteRow
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.ui.AppIcon
import com.alfrededison.aerolauncher.ui.SheetHeader
import com.alfrededison.aerolauncher.ui.plate
import com.alfrededison.aerolauncher.ui.press
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

/** Các thông báo đã tới, xếp theo ngày. Chạm một dòng thì mở app đó. */
@Composable
fun HistorySheet(model: LauncherModel, modifier: Modifier = Modifier) {
    val notes by remember { model.history.notes() }.collectAsState(null)
    val zone = remember { ZoneId.systemDefault() }
    val days = remember(notes) { notes.orEmpty().groupBy { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() } }
    Column(
        modifier.padding(
            start = Tokens.StartMenu.padding,
            end = Tokens.StartMenu.padding,
            bottom = Tokens.StartMenu.padding,
        ),
    ) {
        SheetHeader(stringResource(R.string.history_title), stringResource(R.string.close), model::closePanel)
        if (notes?.isEmpty() == true) {
            BasicText(
                stringResource(R.string.history_empty),
                Modifier.padding(Tokens.StartMenu.emptyPadding),
                style = AeroText.row,
            )
        }
        if (days.isNotEmpty()) {
            val list = rememberLazyListState()
            LazyColumn(
                Modifier
                    .weight(1f)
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
                for ((day, own) in days) {
                    item(key = day.toString()) { DayTitle(day, LocalDate.now(zone)) }
                    items(own, key = { it.id }) { Note(model, it) }
                }
            }
        }
    }
}

@Composable
private fun DayTitle(day: LocalDate, today: LocalDate) {
    val locale = LocalConfiguration.current.locales[0]
    BasicText(
        when (day) {
            today -> stringResource(R.string.history_today)
            today.minusDays(1) -> stringResource(R.string.history_yesterday)
            else -> day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale))
        },
        Modifier
            .padding(
                start = Tokens.HistorySheet.rowPadding,
                top = Tokens.HistorySheet.dayTop,
                bottom = Tokens.HistorySheet.dayBottom,
            )
            .semantics { heading() },
        style = AeroText.bodyStrong,
    )
}

@Composable
private fun Note(model: LauncherModel, note: NoteRow) {
    val app = model.appOf(note.owner)
    val label = remember(note.owner, app) { model.labelOf(note.owner) }
    val time = DateFormat.getTimeFormat(LocalContext.current).format(Date(note.time))
    Row(
        Modifier
            .fillMaxWidth()
            .press(enabled = app != null) { app?.let { model.open(it.key) } }
            .padding(Tokens.HistorySheet.rowPadding),
        horizontalArrangement = Arrangement.spacedBy(Tokens.HistorySheet.rowGap),
    ) {
        AppIcon(app?.icon, Tokens.HistorySheet.icon, Tokens.Radius.listIcon)
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Tokens.HistorySheet.rowGap)) {
                BasicText(label, Modifier.weight(1f), style = AeroText.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(time, style = AeroText.small, maxLines = 1)
            }
            if (note.title.isNotEmpty()) {
                BasicText(note.title, style = AeroText.rowStrong, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (note.text.isNotEmpty()) {
                BasicText(note.text, style = AeroText.body, maxLines = Tokens.HistorySheet.MAX_LINES, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
