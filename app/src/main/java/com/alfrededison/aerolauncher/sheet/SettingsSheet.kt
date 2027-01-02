package com.alfrededison.aerolauncher.sheet

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.alfrededison.aerolauncher.BuildConfig
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.apps.AppEntry
import com.alfrededison.aerolauncher.data.IconStyle
import com.alfrededison.aerolauncher.data.WallpaperChoice
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.TaskbarSize
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.history.NotificationHistory
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.model.SettingsTab
import com.alfrededison.aerolauncher.ui.AppIcon
import com.alfrededison.aerolauncher.ui.BarButton
import com.alfrededison.aerolauncher.ui.Glyph
import com.alfrededison.aerolauncher.ui.Glyphs
import com.alfrededison.aerolauncher.ui.Grip
import com.alfrededison.aerolauncher.ui.Segment
import com.alfrededison.aerolauncher.ui.SheetHeader
import com.alfrededison.aerolauncher.ui.Slider
import com.alfrededison.aerolauncher.ui.Switch
import com.alfrededison.aerolauncher.ui.bleed
import com.alfrededison.aerolauncher.ui.plate
import com.alfrededison.aerolauncher.ui.press
import com.alfrededison.aerolauncher.wallpaper.decodeThumbnail
import java.io.IOException
import kotlin.math.ceil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Bảng cài đặt ở nửa dưới màn hình. Thay đổi hiện ngay trên desktop phía sau. */
@Composable
fun SettingsSheet(model: LauncherModel, modifier: Modifier = Modifier) {
    Column(modifier.padding(bottom = Tokens.SettingsSheet.bottomPadding)) {
        SheetHeader(
            stringResource(R.string.settings_title),
            stringResource(R.string.close),
            model::closePanel,
            Modifier.padding(end = Tokens.StartMenu.padding),
        )
        Tabs(model.settingsTab) { model.settingsTab = it }
        Column(
            Modifier
                .height(Tokens.SettingsSheet.contentHeight)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = Tokens.SettingsSheet.contentSide,
                    end = Tokens.SettingsSheet.contentSide,
                    top = Tokens.SettingsSheet.contentTop,
                ),
        ) {
            when (model.settingsTab) {
                SettingsTab.Look -> LookTab(model)
                SettingsTab.Taskbar -> TaskbarTab(model)
                SettingsTab.Search -> SearchTab(model)
                SettingsTab.Desktop -> DesktopTab(model)
            }
        }
    }
}

private val SettingsTab.label: Int
    @StringRes get() = when (this) {
        SettingsTab.Look -> R.string.settings_look
        SettingsTab.Taskbar -> R.string.settings_taskbar
        SettingsTab.Search -> R.string.settings_search
        SettingsTab.Desktop -> R.string.desktop
    }

@Composable
private fun Tabs(current: SettingsTab, onChange: (SettingsTab) -> Unit) {
    Row(
        Modifier.padding(horizontal = Tokens.StartMenu.padding).drawBehind {
            val line = Tokens.Control.borderWidth.toPx()
            drawRect(Tokens.SettingsSheet.tabBorder, Offset(0f, size.height - line), Size(size.width, line))
        },
    ) {
        for (tab in SettingsTab.entries) {
            val chosen = tab == current
            Box(
                Modifier
                    .weight(1f)
                    .height(Tokens.SettingsSheet.tabHeight)
                    .drawBehind {
                        val line = Tokens.SettingsSheet.tabLine.toPx()
                        if (chosen) drawRect(Tokens.Palette.accent, Offset(0f, size.height - line), Size(size.width, line))
                    }
                    .semantics { selected = chosen }
                    .press(role = Role.Tab) { onChange(tab) },
                contentAlignment = Alignment.Center,
            ) { BasicText(stringResource(tab.label), style = if (chosen) AeroText.bodyStrong else AeroText.body, maxLines = 1) }
        }
    }
}

// Giao diện

@Composable
private fun LookTab(model: LauncherModel) {
    val settings = model.settings
    val onChange = model::change
    val glass = settings.glass
    fun change(next: GlassStyle) = onChange(settings.copy(glass = next))
    val percent = Tokens.Glass.MAX_PERCENT
    SliderRow(model.grip, R.string.look_clear, glass.clear, percent, R.string.percent) { change(glass.copy(clear = it)) }
    SliderRow(model.grip, R.string.look_blur, glass.blur, Tokens.Glass.MAX_BLUR, R.string.pixels) { change(glass.copy(blur = it)) }
    SliderRow(model.grip, R.string.look_shine, glass.shine, percent, R.string.percent) { change(glass.copy(shine = it)) }
    SliderRow(model.grip, R.string.look_spectrum, glass.spectrum, percent, R.string.percent) { change(glass.copy(spectrum = it)) }
    LabeledRow(R.string.look_tint, Modifier.height(Tokens.SettingsSheet.choiceRow)) {
        val names = listOf(R.string.tint_night, R.string.tint_sea, R.string.tint_plum, R.string.tint_smoke)
        Tokens.Glass.tints.forEachIndexed { index, tint ->
            val name = stringResource(names[index])
            val chosen = tint == glass.tint
            Box(
                Modifier
                    .size(Tokens.SettingsSheet.tintWidth, Tokens.Control.touch)
                    .semantics {
                        contentDescription = name
                        selected = chosen
                    }
                    .press(role = Role.RadioButton) { change(glass.copy(tint = tint)) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(Tokens.SettingsSheet.tintSwatchWidth, Tokens.SettingsSheet.tintSwatchHeight)
                        .picked(chosen)
                        .background(tint, RoundedCornerShape(Tokens.Radius.largeButton)),
                )
            }
        }
    }
    LabeledRow(R.string.look_icon, Modifier.height(Tokens.SettingsSheet.choiceRow)) {
        Segment(stringResource(R.string.icon_original), settings.iconStyle == IconStyle.Original) {
            onChange(settings.copy(iconStyle = IconStyle.Original))
        }
        Segment(stringResource(R.string.icon_glass), settings.iconStyle == IconStyle.Glass) {
            onChange(settings.copy(iconStyle = IconStyle.Glass))
        }
    }
    BasicText(
        stringResource(R.string.look_wallpaper),
        Modifier.height(Tokens.SettingsSheet.wallpaperTitle),
        style = AeroText.row,
    )
    Wallpapers(model)
}

/** Các hình có sẵn, những ảnh đã thêm, và ô thêm ảnh luôn ở cuối. */
@Composable
private fun Wallpapers(model: LauncherModel) {
    val settings = model.settings
    val photos = settings.ownWallpapers
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.addWallpaper(uri)
    }
    val builtIn = WallpaperChoice.entries.filter { it.image != null }
    val current = settings.ownWallpaper.takeIf { settings.wallpaper == WallpaperChoice.Own }
    // Ảnh đang dùng đứng ở ô thứ ba, để luôn thấy ô ngay sau nó: ảnh kế tiếp hoặc ô thêm ảnh
    val at = builtIn.size + photos.indexOf(current)
    val list = rememberLazyListState(if (current == null) 0 else at - 2)
    LaunchedEffect(current) {
        if (current == null) return@LaunchedEffect
        // Ảnh vừa thêm thì hàng chưa có ô của nó
        snapshotFlow { list.layoutInfo.totalItemsCount }.first { it == builtIn.size + photos.size + 1 }
        val whole = list.layoutInfo.run {
            visibleItemsInfo.filter { it.offset >= 0 && it.offset + it.size <= viewportEndOffset }.map { it.index }
        }
        if (at !in whole || at + 1 !in whole) list.animateScrollToItem(at - 2)
    }
    BoxWithConstraints {
        val gap = Tokens.SettingsSheet.rowGap
        val shown = if (photos.isEmpty()) builtIn.size + 1f else Tokens.SettingsSheet.WALLPAPERS_SHOWN
        val tile = Modifier.width((maxWidth - gap * (ceil(shown) - 1)) / shown)
        LazyRow(
            Modifier.bleed(Tokens.SettingsSheet.contentSide, Tokens.SettingsSheet.contentSide),
            state = list,
            contentPadding = PaddingValues(horizontal = Tokens.SettingsSheet.contentSide),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            items(builtIn, key = { it.name }) { choice ->
                val image = rememberThumbnail(choice) { choice.image?.let(model::wallpaperSource) }
                WallpaperTile(stringResource(choice.label), image, choice == settings.wallpaper, tile) {
                    model.change(model.settings.copy(wallpaper = choice))
                }
            }
            itemsIndexed(photos, key = { _, photo -> photo }) { index, photo ->
                val number = index + 1
                val image = rememberThumbnail(photo) { model.wallpaperSource(photo) }
                Box {
                    WallpaperTile(stringResource(R.string.wallpaper_photo, number), image, photo == current, tile) {
                        model.useWallpaper(photo)
                    }
                    RemovePhoto(number, Modifier.align(Alignment.TopEnd)) { model.removeWallpaper(photo) }
                }
            }
            item(key = WallpaperChoice.Own.name) {
                WallpaperTile(stringResource(WallpaperChoice.Own.label), Thumbnail.None, chosen = null, tile) {
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
        }
    }
}

/** [chosen] là null với ô chỉ để bấm, không phải một lựa chọn. */
@Composable
private fun WallpaperTile(label: String, image: Thumbnail, chosen: Boolean?, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Tokens.Radius.largeButton)
    Column(
        modifier
            .semantics(mergeDescendants = true) { if (chosen != null) selected = chosen }
            .press(role = if (chosen != null) Role.RadioButton else Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Tokens.SettingsSheet.wallpaperGap),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(Tokens.SettingsSheet.wallpaperHeight)
                .picked(chosen == true)
                .background(Tokens.Palette.wallpaperFallback, shape)
                .clip(shape),
            contentAlignment = Alignment.Center,
        ) {
            when (image) {
                Thumbnail.Loading -> Unit
                Thumbnail.None -> Glyph(Glyphs.add, Tokens.Edit.barGlyph)
                is Thumbnail.Ready ->
                    Image(image.bitmap, contentDescription = null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
        }
        BasicText(
            label,
            style = AeroText.small.copy(color = Tokens.Palette.text),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RemovePhoto(number: Int, modifier: Modifier, onClick: () -> Unit) {
    val label = stringResource(R.string.wallpaper_photo_remove, number)
    // Vùng chạm rộng hơn nút, cùng tâm
    val shift = Tokens.SettingsSheet.photoRemoveOverhang +
        (Tokens.SettingsSheet.photoRemoveTouch - Tokens.SettingsSheet.photoRemove) / 2
    Box(
        modifier
            .offset(x = shift, y = -shift)
            .size(Tokens.SettingsSheet.photoRemoveTouch)
            .semantics { contentDescription = label }
            .press(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(Tokens.SettingsSheet.photoRemove)
                .plate(Tokens.Edit.remove, Tokens.Edit.removeRadius, Tokens.Edit.removeBorder),
            contentAlignment = Alignment.Center,
        ) { Glyph(Glyphs.remove, Tokens.SettingsSheet.photoRemoveGlyph) }
    }
}

private sealed interface Thumbnail {
    data object Loading : Thumbnail
    data object None : Thumbnail
    data class Ready(val bitmap: ImageBitmap) : Thumbnail
}

@Composable
private fun rememberThumbnail(key: Any, source: () -> ImageDecoder.Source?): Thumbnail {
    val width = with(LocalDensity.current) { Tokens.StartMenu.categoryWidth.roundToPx() }
    val image by produceState<Thumbnail>(Thumbnail.Loading, key, width) {
        value = withContext(Dispatchers.Default) {
            try {
                source()?.let { Thumbnail.Ready(decodeThumbnail(it, width)) }
            } catch (e: IOException) {
                Log.w("AeroWallpaper", "Không đọc được ảnh thu nhỏ", e)
                null
            } ?: Thumbnail.None
        }
    }
    return image
}

/** Viền trắng dày bên ngoài khi đang chọn, viền mảnh bên trong khi không. */
private fun Modifier.picked(chosen: Boolean) = drawBehind {
    val radius = Tokens.Radius.largeButton.toPx()
    val ring = (if (chosen) Tokens.SettingsSheet.pickedRing else Tokens.Control.borderWidth).toPx()
    drawRoundRect(
        if (chosen) Tokens.Palette.text else Tokens.Control.border,
        Offset(-ring, -ring),
        Size(size.width + ring * 2, size.height + ring * 2),
        CornerRadius(radius + ring),
    )
}

@Composable
private fun SliderRow(grip: Grip, @StringRes name: Int, value: Int, max: Int, @StringRes unit: Int, onChange: (Int) -> Unit) {
    val text = stringResource(unit, value)
    LabeledRow(name, Modifier.height(Tokens.SettingsSheet.sliderRow)) {
        Slider(value, max, stringResource(name), text, grip, onChange, Modifier.weight(1f))
        BasicText(text, Modifier.width(Tokens.SettingsSheet.valueWidth), style = AeroText.body.copy(textAlign = TextAlign.End))
    }
}

@Composable
private fun LabeledRow(
    @StringRes name: Int,
    modifier: Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Tokens.SettingsSheet.rowGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(stringResource(name), Modifier.width(Tokens.SettingsSheet.labelWidth), style = AeroText.row)
        content()
    }
}

// Taskbar

@Composable
private fun TaskbarTab(model: LauncherModel) {
    val settings = model.settings
    Row(
        Modifier.fillMaxWidth().heightIn(min = Tokens.SettingsSheet.toggleRow),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Tokens.SettingsSheet.segmentGap),
    ) {
        BasicText(stringResource(R.string.taskbar_size), Modifier.weight(1f), style = AeroText.row)
        for (size in TaskbarSize.entries) {
            Segment(stringResource(size.label), size == settings.taskbarSize) { model.change(settings.copy(taskbarSize = size)) }
        }
    }
    ToggleRow(
        R.string.taskbar_recents,
        stringResource(R.string.taskbar_recents_note, Tokens.Taskbar.RECENT_LIMIT),
        settings.showRecents,
    ) {
        model.change(settings.copy(showRecents = it))
    }
    SectionTitle(R.string.taskbar_pins)
    val pins = model.pinnedApps()
    pins.forEachIndexed { index, app -> PinRow(app, first = index == 0, model) }
    if (pins.isEmpty()) BasicText(stringResource(R.string.taskbar_no_pins), style = AeroText.row)
    BasicText(
        stringResource(R.string.taskbar_pins_note, Tokens.Taskbar.MAX_PINNED),
        Modifier.padding(top = Tokens.SettingsSheet.sectionBottom),
        style = AeroText.note,
    )
}

private val TaskbarSize.label: Int
    @StringRes get() = when (this) {
        TaskbarSize.Small -> R.string.taskbar_small
        TaskbarSize.Medium -> R.string.taskbar_medium
        TaskbarSize.Large -> R.string.taskbar_large
    }

@Composable
private fun PinRow(app: AppEntry, first: Boolean, model: LauncherModel) {
    val up = stringResource(R.string.taskbar_pin_up, app.label)
    val unpin = stringResource(R.string.taskbar_pin_off, app.label)
    Row(Modifier.height(Tokens.SettingsSheet.pinRow), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app.icon, Tokens.SettingsSheet.pinIcon, Tokens.Radius.listIcon)
        BasicText(
            app.label,
            Modifier.weight(1f).padding(horizontal = Tokens.StartMenu.rowGap),
            style = AeroText.row,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            Modifier
                .size(Tokens.Control.touch)
                .alpha(if (first) Tokens.SettingsSheet.DISABLED_ALPHA else 1f)
                .semantics { contentDescription = up }
                .press(enabled = !first) { model.movePinEarlier(app.key) },
            contentAlignment = Alignment.Center,
        ) { Glyph(Glyphs.up, Tokens.StartMenu.backspaceGlyph) }
        Box(
            Modifier
                .size(Tokens.Control.touch)
                .semantics { contentDescription = unpin }
                .press { model.unpin(app.key) },
            contentAlignment = Alignment.Center,
        ) { Glyph(Glyphs.close, Tokens.Sheet.closeGlyph) }
    }
}

// Tìm app

@Composable
private fun SearchTab(model: LauncherModel) {
    val settings = model.settings
    val onChange = model::change
    ToggleRow(R.string.search_auto, stringResource(R.string.search_auto_note), settings.autoOpen) { onChange(settings.copy(autoOpen = it)) }
    ToggleRow(R.string.search_bottom, stringResource(R.string.search_bottom_note), settings.bestAtBottom) {
        onChange(settings.copy(bestAtBottom = it))
    }
    ToggleRow(
        R.string.search_new,
        stringResource(R.string.search_new_note, Tokens.NewApp.DAYS),
        settings.highlightNew,
        model::highlightNew,
    )
    val unsure = model.sort.appsIn(null).size
    Row(
        Modifier.fillMaxWidth().padding(top = Tokens.SettingsSheet.sectionTop),
        horizontalArrangement = Arrangement.spacedBy(Tokens.SettingsSheet.rowGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            if (unsure > 0) pluralStringResource(R.plurals.search_unsure, unsure, unsure) else stringResource(R.string.search_all_sorted),
            Modifier.weight(1f),
            style = AeroText.row,
        )
        BarButton({ model.openSort() }) { BasicText(stringResource(R.string.sort_title), style = AeroText.button) }
    }
}

// Desktop

@Composable
private fun DesktopTab(model: LauncherModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_TYPE)) { uri ->
        if (uri != null) scope.launch { model.backupDone(context.write(uri, model.backup())) }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { model.restore(context.read(uri)) }
    }
    ToggleRow(R.string.desktop_labels, null, model.settings.showLabels) {
        model.change(model.settings.copy(showLabels = it))
    }
    GroupLine()
    ToggleRow(
        R.string.desktop_badges,
        stringResource(if (model.badgesAllowed) R.string.desktop_badges_note else R.string.desktop_badges_ask),
        model.settings.showBadges && model.badgesAllowed,
        model::showBadges,
    )
    Spacer(Modifier.height(Tokens.SettingsSheet.groupLineGap))
    ToggleRow(
        R.string.history_keep,
        if (model.badgesAllowed || model.noteHistory.on) {
            stringResource(R.string.history_keep_note, NotificationHistory.DAYS)
        } else {
            stringResource(R.string.desktop_badges_ask)
        },
        model.noteHistory.on,
        model::keepHistory,
    )
    // Vẫn để công tắc bật, vì tắt là cách duy nhất để xóa những gì đã ghi
    if (model.noteHistory.on && !model.badgesAllowed) {
        BasicText(stringResource(R.string.history_no_access), Modifier.padding(vertical = Tokens.SettingsSheet.sectionTop), style = AeroText.small)
        BarButton(model::askNotificationAccess) { BasicText(stringResource(R.string.history_allow), style = AeroText.button) }
    }
    GroupLine()
    SectionTitle(R.string.desktop_layout)
    Row(horizontalArrangement = Arrangement.spacedBy(Tokens.StartMenu.gap)) {
        BarButton({ save.launch(BACKUP_NAME) }) { BasicText(stringResource(R.string.desktop_backup), style = AeroText.button) }
        // Nhiều trình quản lý file không nhận ra .json, nên cho chọn mọi loại rồi tự kiểm tra
        BarButton({ open.launch(arrayOf("*/*")) }) { BasicText(stringResource(R.string.desktop_restore), style = AeroText.button) }
    }
    SectionTitle(R.string.desktop_version)
    BasicText(versionText(BuildConfig.VERSION_NAME, BuildConfig.COMMIT_SHA), style = AeroText.row)
}

internal fun versionText(version: String, commit: String) = if (commit.isEmpty()) version else "$version ($commit)"

private const val BACKUP_TYPE = "application/json"
private const val BACKUP_NAME = "aerolauncher.json"

/** File sao lưu thật chỉ vài KB. Lớn hơn mức này thì chắc chắn chọn nhầm. */
private const val MAX_BACKUP_BYTES = 1 shl 20

private suspend fun Context.write(uri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
    try {
        val stream = contentResolver.openOutputStream(uri, "wt") ?: return@withContext false
        stream.use { it.write(text.toByteArray()) }
        true
    } catch (e: IOException) {
        Log.w("AeroBackup", "Không ghi được bản sao lưu", e)
        false
    }
}

private suspend fun Context.read(uri: Uri): String? = withContext(Dispatchers.IO) {
    try {
        contentResolver.openInputStream(uri)?.use { stream ->
            val bytes = ByteArray(MAX_BACKUP_BYTES + 1)
            var size = 0
            while (size < bytes.size) {
                val read = stream.read(bytes, size, bytes.size - size)
                if (read < 0) break
                size += read
            }
            if (size <= MAX_BACKUP_BYTES) String(bytes, 0, size) else null
        }
    } catch (e: IOException) {
        Log.w("AeroBackup", "Không đọc được bản sao lưu", e)
        null
    }
}

// Dùng chung

@Composable
private fun GroupLine() {
    Box(
        Modifier
            .padding(vertical = Tokens.SettingsSheet.groupLineGap)
            .fillMaxWidth()
            .height(Tokens.Control.borderWidth)
            .background(Tokens.SettingsSheet.groupLine),
    )
}

@Composable
private fun SectionTitle(@StringRes title: Int) {
    BasicText(
        stringResource(title),
        Modifier.padding(top = Tokens.SettingsSheet.sectionTop, bottom = Tokens.SettingsSheet.sectionBottom),
        style = AeroText.bodyStrong,
    )
}

@Composable
private fun ToggleRow(@StringRes title: Int, note: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Tokens.SettingsSheet.toggleRow),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(stringResource(title), style = AeroText.row)
            if (note != null) BasicText(note, style = AeroText.small)
        }
        Switch(on, stringResource(title), onChange)
    }
}
