package com.alfrededison.aerolauncher

import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.lifecycleScope
import com.alfrededison.aerolauncher.apps.PinnedShortcut
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.GlassCorners
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.glass.GlassSurface
import com.alfrededison.aerolauncher.glass.glassCoat
import com.alfrededison.aerolauncher.ui.AppIcon
import com.alfrededison.aerolauncher.ui.BarButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Hỏi người dùng khi một app xin thêm lối tắt ra màn hình chính, ví dụ một thiết bị trong SmartThings. */
class AddShortcutActivity : ComponentActivity() {
    private val app get() = application as AeroApp
    private var answered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val transparent = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(transparent, transparent)
        super.onCreate(savedInstanceState)
        val request = getSystemService(LauncherApps::class.java).getPinItemRequest(intent)
        val info = request?.shortcutInfo
        if (request == null || info == null || !request.isValid) {
            finish()
            return
        }
        setContent {
            val model = app.model
            // Kiểu icon nằm trong cài đặt, nên đọc xong cài đặt mới vẽ
            val shown by produceState(PinnedShortcut("", null), model.settingsLoaded) {
                if (model.settingsLoaded) value = withContext(Dispatchers.Default) { app.catalog.describe(info) }
            }
            val owner = model.app(app.catalog.keyOf(info).owner)?.label.orEmpty()
            AddShortcutDialog(shown, owner, model.settings.glass, ::finish) { add(request, info) }
        }
    }

    private fun add(request: LauncherApps.PinItemRequest, info: ShortcutInfo) {
        if (answered) return
        answered = true
        lifecycleScope.launch {
            // Launcher có thể vừa được gọi dậy, chưa đọc xong bố cục
            snapshotFlow { app.model.ready }.first { it }
            val label = app.catalog.labelOf(info)
            when {
                !request.isValid || !request.accept() -> toast(R.string.notice_shortcut_failed)
                app.model.addShortcut(app.catalog.keyOf(info), label) -> toast(R.string.notice_added, label)
                else -> toast(R.string.notice_all_full)
            }
            finish()
        }
    }

    private fun toast(@StringRes message: Int, vararg args: Any) =
        Toast.makeText(applicationContext, getString(message, *args), Toast.LENGTH_SHORT).show()
}

@Composable
internal fun AddShortcutDialog(
    shortcut: PinnedShortcut,
    owner: String,
    style: GlassStyle,
    onCancel: () -> Unit,
    onAdd: () -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onCancel() } }.clearAndSetSemantics {})
        Column(
            Modifier
                .safeDrawingPadding()
                .padding(Tokens.AddShortcut.margin)
                .widthIn(max = Tokens.AddShortcut.width)
                .fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures {} }
                // Phía sau là app khác, không lấy được ảnh để làm mờ, nên kính nằm trên nền đặc
                .background(Tokens.Palette.wallpaperFallback, RoundedCornerShape(Tokens.Radius.contextMenu))
                .glassCoat(style, GlassSurface.ContextMenu, GlassCorners(Tokens.Radius.contextMenu))
                .padding(Tokens.AddShortcut.padding),
            verticalArrangement = Arrangement.spacedBy(Tokens.AddShortcut.gap),
        ) {
            BasicText(stringResource(R.string.shortcut_title), style = AeroText.title)
            Row(
                horizontalArrangement = Arrangement.spacedBy(Tokens.AddShortcut.iconGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(shortcut.icon, Tokens.Desktop.icon, Tokens.Radius.desktopIcon)
                Column {
                    BasicText(shortcut.label, style = AeroText.rowStrong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BasicText(owner, style = AeroText.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Tokens.AddShortcut.buttonGap, Alignment.End),
            ) {
                BarButton(onCancel) { BasicText(stringResource(R.string.cancel), style = AeroText.button) }
                BarButton(onAdd, solid = true) {
                    BasicText(stringResource(R.string.add), style = AeroText.button.copy(color = Tokens.Palette.textOnLight))
                }
            }
        }
    }
}
