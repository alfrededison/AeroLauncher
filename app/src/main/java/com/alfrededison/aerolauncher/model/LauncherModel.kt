package com.alfrededison.aerolauncher.model

import android.content.Context
import android.content.pm.PackageManager
import android.database.SQLException
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import com.alfrededison.aerolauncher.R
import com.alfrededison.aerolauncher.apps.AppCatalog
import com.alfrededison.aerolauncher.apps.AppEntry
import com.alfrededison.aerolauncher.apps.AppShortcut
import com.alfrededison.aerolauncher.apps.PinnedShortcut
import com.alfrededison.aerolauncher.apps.isNewApp
import com.alfrededison.aerolauncher.badges.BadgeOwner
import com.alfrededison.aerolauncher.badges.Badges
import com.alfrededison.aerolauncher.data.AppCategory
import com.alfrededison.aerolauncher.data.AppUsage
import com.alfrededison.aerolauncher.data.Backup
import com.alfrededison.aerolauncher.data.LauncherStore
import com.alfrededison.aerolauncher.data.Settings
import com.alfrededison.aerolauncher.data.WallpaperChoice
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.desktop.DesktopGeometry
import com.alfrededison.aerolauncher.desktop.DesktopState
import com.alfrededison.aerolauncher.history.NoteRow
import com.alfrededison.aerolauncher.history.NotificationHistory
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.Desktop
import com.alfrededison.aerolauncher.layout.DesktopFactory
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.GridSize
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.layout.Layout
import com.alfrededison.aerolauncher.layout.PinPlace
import com.alfrededison.aerolauncher.layout.ShortcutKey
import com.alfrededison.aerolauncher.layout.arrange
import com.alfrededison.aerolauncher.layout.fitTo
import com.alfrededison.aerolauncher.layout.place
import com.alfrededison.aerolauncher.wallpaper.OwnWallpaper
import com.alfrededison.aerolauncher.widgets.WidgetChoice
import com.alfrededison.aerolauncher.widgets.WidgetRequest
import com.alfrededison.aerolauncher.widgets.Widgets
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Những việc phải nhờ Activity làm. */
interface LauncherActions {
    fun bindWidget(request: WidgetRequest)

    /** Mở màn hình cài đặt mà app làm cho widget này. */
    fun configureWidget(appWidgetId: Int)

    /** Mở chỗ cho phép đọc thông báo trong cài đặt của máy. */
    fun askNotificationAccess()

    /** Kéo bảng thông báo và cài đặt nhanh của máy xuống. False nếu máy không cho. */
    fun openNotifications(): Boolean

    /**
     * Hỏi vân tay, khuôn mặt hoặc mã khóa của máy, đúng thì gọi [LauncherModel.unlocked].
     * False nếu máy chưa đặt khóa màn hình.
     */
    fun unlock(): Boolean

    /** Id của widget đang chờ người dùng cho phép hoặc cấu hình. */
    val pendingWidgetId: Int?
}

/**
 * Toàn bộ trạng thái của launcher. Sống cùng tiến trình, nên không mất khi Activity dựng lại.
 * Mọi hàm gọi trên luồng chính.
 */
@Stable
class LauncherModel(
    private val context: Context,
    private val catalog: AppCatalog,
    val widgets: Widgets,
    private val badges: Badges,
    val history: NotificationHistory,
    private val store: LauncherStore,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {
    var actions: LauncherActions? = null

    var settings by mutableStateOf(Settings())
        private set

    /** False tới khi đọc xong những gì đã lưu và danh sách app. */
    var ready by mutableStateOf(false)
        private set
    var layout by mutableStateOf(Layout(listOf(Desktop(0, "")), emptyList(), emptyList()))
        private set
    val desktop = DesktopState()

    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set
    private val appsByKey by derivedStateOf { apps.associateBy { it.key } }
    private val appsByPackage by derivedStateOf { apps.groupBy { it.key.packageName to it.key.user } }
    private val usages = mutableStateMapOf<AppKey, AppUsage>()
    private var pinnedShortcuts by mutableStateOf<Map<ShortcutKey, PinnedShortcut>>(emptyMap())

    var panel by mutableStateOf<Panel?>(null)
        private set
    var settingsTab by mutableStateOf(SettingsTab.Look)
    var overview by mutableStateOf(false)
        private set
    var editing by mutableStateOf(false)
        private set
    var selected by mutableStateOf<Long?>(null)
        private set
    var holdMenu by mutableStateOf<HoldMenu?>(null)
        private set
    var notice by mutableStateOf<Notice?>(null)
        private set
    val start = StartMenuModel(this)

    var lift by mutableStateOf<Lift?>(null)
        private set
    var dropZone by mutableStateOf(DropZone.Grid)
        private set

    /** Bố cục xem trước trong lúc kéo hoặc đổi cỡ. Null khi chỗ đang trỏ tới không đủ chỗ. */
    private var preview by mutableStateOf<List<DesktopItem>?>(null)
    private var previewing by mutableStateOf(false)

    /** Các ô đang hiện, kể cả khi đang xem trước. */
    val visibleItems: List<DesktopItem> get() = if (previewing) preview ?: layout.items else layout.items

    /** Chỗ sẽ thả của ô đang kéo, null khi không thả được vào lưới. */
    val dropTarget: DesktopItem?
        get() = lift?.takeIf { dropZone == DropZone.Grid }?.let { lift -> preview?.find { it.id == lift.id } }

    val currentDesktop: Desktop get() = layout.desktops[desktop.page.coerceIn(layout.desktops.indices)]

    /** App vừa mở từ launcher, mới nhất đứng đầu. Không gồm app đã ghim trên taskbar. */
    val recents: List<AppEntry> by derivedStateOf {
        val pinned = pinnedApps()
        usages.values.filter { it.lastOpened > 0 }
            .sortedByDescending { it.lastOpened }
            .mapNotNull { appsByKey[it.key] }
            .filter { it !in pinned }
            .take(Tokens.Taskbar.RECENT_LIMIT)
    }

    /** Mốc để tính app mới. Đọc xong trước khi có [apps]. */
    private var newAppsSince by mutableLongStateOf(Long.MAX_VALUE)

    /** Giờ dùng để xét app nào còn mới. Lấy lại mỗi lần mở menu Start và mỗi khi danh sách app đổi. */
    private var newAppsAt by mutableLongStateOf(0)

    /**
     * Lần cuối mở từng app, tính chung mọi màn hình chính của nó. Nhờ vậy app có nhiều icon, hoặc nâng cấp
     * rồi đổi tên màn hình chính, chỉ cần mở một lần là hết mới.
     */
    private val packagesOpened by derivedStateOf {
        usages.values.groupingBy { it.key.owner }.fold(0L) { last, usage -> maxOf(last, usage.lastOpened) }
    }

    /** App mới cài mà chưa mở, mới nhất đứng đầu. Rỗng khi tắt trong cài đặt. */
    val newApps: List<AppEntry> by derivedStateOf {
        if (!settings.highlightNew) return@derivedStateOf emptyList()
        apps.filter { isNewApp(it.firstInstallTime, packagesOpened[it.key.owner] ?: 0, newAppsSince, newAppsAt) }
            .sortedByDescending { it.firstInstallTime }
    }

    /** Chưa đọc xong cài đặt thì chưa nạp hình nền, để không nháy qua hình mặc định. */
    var settingsLoaded by mutableStateOf(false)
        private set

    private val ownWallpaper = OwnWallpaper(context, Dispatchers.IO)
    private val settingsRead = Job()
    private val wallpaperSize = CompletableDeferred<IntSize>()
    private var geometry: DesktopGeometry? = null
    private var lastId = 0L
    private val factory = DesktopFactory(::newId) { context.getString(R.string.desktop_default_name, it) }
    private val layoutToSave = MutableStateFlow<Layout?>(null)
    private val settingsToSave = MutableStateFlow<Settings?>(null)
    private var noticeTimer: Job? = null

    init {
        scope.launch { layoutToSave.filterNotNull().collect(store::saveLayout) }
        // Kéo thanh trượt tạo ra rất nhiều giá trị, chỉ ghi giá trị cuối
        scope.launch {
            settingsToSave.filterNotNull().collectLatest {
                delay(SAVE_DELAY_MS)
                store.saveSettings(it)
            }
        }
        scope.launch {
            settings = withoutLostPhotos(store.settings())
            catalog.iconStyle = settings.iconStyle
            settingsLoaded = true
            settingsRead.complete()
            catalog.start()
            val launcher = context.packageManager.getPackageInfo(context.packageName, 0)
            newAppsSince = store.newAppsSince(launcher.firstInstallTime, now())
            store.usages().forEach { usages[it.key] = it }
            val saved = store.layout()
            catalog.apps.filterNotNull().collect { list ->
                newAppsAt = now()
                apps = list
                if (ready) dropUninstalled() else open(saved)
            }
        }
        scope.launch { catalog.pinnedShortcuts.collect { pinnedShortcuts = it } }
        scope.launch { widgets.changes.collect { if (ready) dropUninstalled() } }
    }

    /** Ảnh nền riêng không theo bản sao lưu của Google, nên trên máy mới có thể đã mất. */
    private suspend fun withoutLostPhotos(saved: Settings): Settings {
        val left = ownWallpaper.tidy(saved.ownWallpapers)
        val current = saved.ownWallpaper?.takeIf { it in left }
        val lost = saved.wallpaper == WallpaperChoice.Own && current == null
        return saved.copy(
            wallpaper = if (lost) Settings().wallpaper else saved.wallpaper,
            ownWallpapers = left,
            ownWallpaper = current,
        )
    }

    private fun open(saved: Layout?) {
        val first = (saved ?: firstLayout()).fitPins()
        lastId = (first.desktops.map { it.id } + first.items.map { it.id }).maxOrNull() ?: 0
        layout = first
        desktop.jump(first.desktops.size, 0)
        ready = true
        if (saved == null) update(first)
        dropUninstalled()
        geometry?.let { fit(it) }
        // Widget bị gỡ mà launcher tắt trước khi hết giờ Hoàn tác thì còn sót id
        widgets.deleteAllExcept(first.widgetIds() + setOfNotNull(actions?.pendingWidgetId))
        catalog.unpinAllExcept(first.shortcutKeys())
    }

    private fun firstLayout(): Layout {
        val main = Desktop(0, context.getString(R.string.desktop_main))
        val icons = catalog.defaultShortcuts().mapIndexed { index, key ->
            val cell = iconCell(row = index * Tokens.Grid.ICON_HALF_ROWS)
            DesktopItem(index + 1L, main.id, cell, ItemContent.App(key))
        }
        return Layout(listOf(main), icons, catalog.defaultPins())
    }

    private fun iconCell(row: Int = 0) = Cell(0, row, 1, Tokens.Grid.ICON_HALF_ROWS)

    private fun newId() = ++lastId

    private fun update(next: Layout) {
        layout = next
        layoutToSave.value = next
    }

    private fun text(@StringRes id: Int, vararg args: Any) = context.getString(id, *args)

    /** Màn hình vừa đo xong hoặc đổi cỡ. */
    fun measured(next: DesktopGeometry) {
        if (next == geometry) return
        geometry = next
        wallpaperSize.complete(next.wallpaper)
        if (ready) fit(next)
    }

    private fun fit(geometry: DesktopGeometry) {
        if (layout.items.all { geometry.grid.holds(it.cell) }) return
        update(layout.fitTo(geometry.grid, factory))
        desktop.resize(layout.desktops.size)
    }

    private fun dropUninstalled() {
        val items = layout.items.filter {
            when (val content = it.content) {
                is ItemContent.App -> app(content.key) != null || catalog.isInstalled(content.key)
                is ItemContent.Shortcut -> app(content.key.owner) != null || catalog.isInstalled(content.key.owner)
                is ItemContent.Widget -> widgets.isInstalled(content.provider) || catalog.isInstalled(content.provider)
            }
        }
        fun List<AppKey>.installed() = filter { app(it) != null || catalog.isInstalled(it) }
        val next = layout.copy(items = items, pins = layout.pins.installed(), startPins = layout.startPins.installed())
        if (next != layout) update(next)
    }

    // App

    /** Nâng cấp app có thể đổi tên màn hình chính, khi đó lấy màn hình còn lại của cùng gói. */
    fun app(key: AppKey): AppEntry? =
        appsByKey[key] ?: appsByPackage[key.packageName to key.user]?.firstOrNull()

    val badgesAllowed get() = badges.allowed

    fun badge(key: AppKey): Int =
        if (settings.showBadges) badges.counts[BadgeOwner(key.packageName, key.user)] ?: 0 else 0

    fun showBadges(on: Boolean) {
        change(settings.copy(showBadges = on))
        if (on && !badges.allowed) actions?.askNotificationAccess()
    }

    /** Bật lại thì tính từ lúc này, để tắt rồi bật là các app đang sáng đều hết sáng, ví dụ sau khi chuyển máy. */
    fun highlightNew(on: Boolean) {
        if (on && !settings.highlightNew) {
            val since = now()
            newAppsSince = since
            scope.launch { store.saveNewAppsSince(since) }
        }
        change(settings.copy(highlightNew = on))
    }

    fun keepHistory(on: Boolean) {
        history.keep(on) { say(text(R.string.notice_history_failed)) }
        if (on && !badges.allowed) askNotificationAccess()
    }

    fun askNotificationAccess() {
        actions?.askNotificationAccess()
    }

    fun historyNotes(): Flow<List<NoteRow>> = history.notes().catch { e ->
        if (e !is SQLException) throw e
        Log.w("AeroHistory", "Không đọc được lịch sử thông báo", e)
        lockHistory()
        say(text(R.string.notice_history_failed))
    }

    fun openHistory() {
        if (actions?.unlock() == false) say(text(R.string.notice_no_lock))
    }

    /** Người dùng vừa mở khóa để xem lịch sử thông báo. */
    fun unlocked() {
        holdMenu = null
        overview = false
        stopEditing()
        panel = Panel.History
    }

    /** Rời launcher là khóa lại. */
    fun lockHistory() {
        if (panel == Panel.History) closePanel()
    }

    /** Thông báo có thể đến từ phần của hệ thống, không có trong danh sách app. */
    fun labelOf(owner: BadgeOwner): String = appOf(owner)?.label ?: try {
        val packages = context.packageManager
        packages.getApplicationLabel(packages.getApplicationInfo(owner.packageName, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        owner.packageName
    }

    fun appOf(owner: BadgeOwner): AppEntry? = appsByPackage[owner.packageName to owner.user]?.firstOrNull()

    fun openNotifications() {
        if (actions?.openNotifications() == false) say(text(R.string.notice_no_shade))
    }

    fun categoryOf(app: AppEntry): AppCategory = usages[app.key]?.category ?: app.guessedCategory

    fun setCategory(key: AppKey, category: AppCategory) {
        val app = app(key) ?: return
        saveUsage((usages[app.key] ?: AppUsage(app.key)).copy(category = category))
        holdMenu = null
        say(text(R.string.notice_category, app.label, text(category.label)))
    }

    /** Mức hay dùng của các app, từ 0 đến 9 như dữ liệu mẫu trong `search/sample-apps.json`. */
    fun usageLevels(): Map<AppKey, Double> {
        val time = now()
        val scores = usages.values.filter { it.score > 0 }.associate { it.key to it.scoreAt(time) }
        val top = scores.values.maxOrNull()?.takeIf { it > 0 } ?: return emptyMap()
        return scores.mapValues { it.value / maxOf(top, MIN_TOP_SCORE) * MAX_USAGE_LEVEL }
    }

    private fun saveUsage(usage: AppUsage) {
        usages[usage.key] = usage
        scope.launch { store.saveUsage(usage) }
    }

    /** Chạm một app ở bất cứ đâu. Đang chọn app để thêm thì thêm vào desktop thay vì mở. */
    fun open(key: AppKey, source: Rect? = null) {
        val app = app(key) ?: return
        if ((panel as? Panel.Start)?.pick == true) {
            addApp(app.key)
            return
        }
        if (catalog.launch(app.key, source)) opened(app.key) else say(text(R.string.notice_cannot_open, app.label))
    }

    fun open(shortcut: AppShortcut) {
        if (catalog.launch(shortcut, null)) opened(shortcut.key) else say(text(R.string.notice_cannot_open, shortcut.label))
    }

    /** Mở icon trên desktop. Widget thì tự nhận chạm, không mở theo đường này. */
    fun open(item: DesktopItem, source: Rect? = null) {
        when (val content = item.content) {
            is ItemContent.App -> open(content.key, source)
            is ItemContent.Shortcut -> {
                val label = labelOf(content)
                if (catalog.launch(AppShortcut(content.key.owner, content.key.id, label), source)) {
                    app(content.key.owner)?.let { opened(it.key) }
                } else {
                    say(text(R.string.notice_cannot_open, label))
                }
            }
            is ItemContent.Widget -> Unit
        }
    }

    private fun opened(key: AppKey) {
        saveUsage((usages[key] ?: AppUsage(key)).opened(now()))
        panel = null
        holdMenu = null
        overview = false
    }

    fun openInfo(key: AppKey) {
        holdMenu = null
        app(key)?.let { catalog.openInfo(it.key) }
    }

    // Bảng và menu

    fun openStart(pick: Boolean = false) {
        newAppsAt = now()
        start.reset(if (pick) StartGroup.All else StartGroup.Frequent)
        panel = Panel.Start(pick)
        overview = false
        holdMenu = null
        if (!pick) stopEditing()
    }

    fun toggleStart() = if (panel is Panel.Start) closePanel() else openStart()

    fun openWidgets() {
        holdMenu = null
        overview = false
        panel = Panel.Widgets
    }

    fun openSettings() {
        holdMenu = null
        overview = false
        stopEditing()
        settingsTab = SettingsTab.Look
        panel = Panel.Settings
    }

    fun closePanel() {
        panel = null
        start.reset()
    }

    fun toggleOverview() {
        if (overview) {
            overview = false
            return
        }
        closePanel()
        holdMenu = null
        stopEditing()
        overview = true
    }

    fun openDesktop(index: Int) {
        desktop.jump(layout.desktops.size, index)
        overview = false
    }

    fun holdBlank(at: Offset) {
        holdMenu = HoldMenu.Blank(at)
    }

    fun holdApp(key: AppKey, at: Offset, itemId: Long? = null) {
        val app = app(key) ?: return
        val menu = HoldMenu.App(at, app.key, itemId, emptyList())
        holdMenu = menu
        scope.launch {
            val shortcuts = catalog.shortcuts(app.key)
            val current = holdMenu
            if (shortcuts.isNotEmpty() && current is HoldMenu.App && current.key == app.key) {
                holdMenu = current.copy(shortcuts = shortcuts)
            }
        }
    }

    fun holdShortcut(item: DesktopItem, at: Offset) {
        holdMenu = HoldMenu.Shortcut(at, item.id, item.shortcut ?: return)
    }

    fun chooseCategory(choosing: Boolean) {
        holdMenu = (holdMenu as? HoldMenu.App)?.copy(choosingCategory = choosing)
    }

    fun closeHoldMenu() {
        holdMenu = null
    }

    /** Đóng thứ đang mở trên cùng. Trả về false nếu không có gì để đóng. */
    private fun closeTopmost(): Boolean {
        when {
            holdMenu != null -> holdMenu = null
            lift != null -> cancelLift()
            panel != null -> closePanel()
            overview -> overview = false
            editing -> stopEditing()
            else -> return false
        }
        return true
    }

    /** Nút Back không bao giờ thoát launcher. */
    fun back() {
        closeTopmost()
    }

    /** Bấm Home khi đang ở launcher: đóng những gì đang mở, nếu không thì về desktop đầu. */
    fun home() {
        val open = holdMenu != null || panel != null || overview || editing
        if (!open) {
            desktop.settle(0)
            return
        }
        cancelLift()
        holdMenu = null
        closePanel()
        overview = false
        stopEditing()
    }

    // Thông báo và hoàn tác

    private fun say(message: String, undo: (() -> Unit)? = null, onExpire: () -> Unit = {}) {
        noticeTimer?.cancel()
        notice?.onExpire()
        val next = Notice(message, undo, onExpire)
        notice = next
        noticeTimer = scope.launch {
            delay(if (undo != null) Tokens.Toast.UNDO_MS else Tokens.Toast.SHORT_MS)
            notice = null
            next.onExpire()
        }
    }

    fun undo() {
        val undo = notice?.undo ?: return
        noticeTimer?.cancel()
        notice = null
        undo()
    }

    // App ghim

    fun isPinned(key: AppKey, place: PinPlace = PinPlace.Taskbar) = app(key)?.key in pinnedApps(place).map { it.key }

    fun pinnedApps(place: PinPlace = PinPlace.Taskbar): List<AppEntry> = layout.pinsAt(place).mapNotNull(::app).distinct()

    fun pin(key: AppKey, place: PinPlace = PinPlace.Taskbar) {
        val app = app(key) ?: return
        holdMenu = null
        when {
            isPinned(key, place) -> say(text(place.alreadyPinned, app.label))
            layout.pinsAt(place).size >= place.limit -> say(text(place.full, place.limit))
            else -> {
                update(layout.withPins(place, layout.pinsAt(place) + app.key))
                say(
                    text(R.string.notice_pinned, app.label),
                    undo = { update(layout.withPins(place, layout.pinsAt(place) - app.key)) },
                )
            }
        }
    }

    fun unpin(key: AppKey, place: PinPlace = PinPlace.Taskbar) {
        val app = app(key) ?: return
        val index = layout.pinsAt(place).indexOfFirst { app(it)?.key == app.key }
        holdMenu = null
        if (index < 0) return
        val pinned = layout.pinsAt(place)[index]
        update(layout.withPins(place, layout.pinsAt(place) - pinned))
        say(
            text(R.string.notice_unpinned, app.label),
            undo = {
                val now = layout.pinsAt(place)
                if (pinned !in now && now.size < place.limit) {
                    val pins = now.toMutableList().apply { add(index.coerceAtMost(size), pinned) }
                    update(layout.withPins(place, pins))
                }
            },
        )
    }

    fun movePinEarlier(key: AppKey) {
        val index = layout.pins.indexOfFirst { app(it)?.key == key }
        if (index <= 0) return
        val pins = layout.pins.toMutableList().apply { add(index - 1, removeAt(index)) }
        update(layout.copy(pins = pins))
    }

    // Thêm và gỡ ô

    fun addApp(key: AppKey) {
        val app = app(key) ?: return
        add(iconCell(), ItemContent.App(app.key), app.label)
    }

    /**
     * Đặt lên desktop một lối tắt mà app khác vừa xin ghim và hệ thống đã ghi nhận. Chỉ gọi khi [ready].
     * Người dùng đang ở app kia nên không vào chế độ sắp xếp. Trả về false khi các desktop đều đã đầy.
     */
    fun addShortcut(key: ShortcutKey, label: String): Boolean {
        val item = DesktopItem(newId(), currentDesktop.id, iconCell(), ItemContent.Shortcut(key, label))
        // Launcher vừa được gọi dậy thì chưa đo màn hình. Đặt tạm theo lưới đoán, đo xong sẽ dời nếu lệch
        val grid = geometry?.grid ?: GridSize(Tokens.Grid.COLUMNS, Tokens.Grid.USUAL_HALF_ROWS)
        val (next, placed) = layout.place(item, desktop.page, grid, factory) ?: run {
            release(listOf(item))
            return false
        }
        update(next)
        desktop.resize(next.desktops.size, next.desktops.indexOfFirst { it.id == placed.desktop })
        catalog.pin(listOf(key))
        return true
    }

    fun requestWidget(choice: WidgetChoice) {
        actions?.bindWidget(WidgetRequest(choice.provider, choice.width, choice.height, itemId = null))
    }

    /** Gắn lại một ô widget đã mất liên kết, ví dụ sau khi khôi phục bố cục. */
    fun rebindWidget(item: DesktopItem) {
        val widget = item.widget ?: return
        if (!widgets.isInstalled(widget.provider)) {
            say(text(R.string.notice_widget_gone))
            return
        }
        actions?.bindWidget(WidgetRequest(widget.provider, item.cell.width, item.cell.height, item.id))
    }

    fun widgetBound(request: WidgetRequest, appWidgetId: Int) {
        val content = ItemContent.Widget(request.provider, appWidgetId)
        val existing = layout.items.find { it.id == request.itemId }
        when {
            existing != null -> replaceItem(existing.copy(content = content))
            request.itemId != null -> widgets.delete(appWidgetId)
            else -> {
                val label = widgets.label(content) ?: text(R.string.widget)
                if (!add(Cell(0, 0, request.width, request.height), content, label)) widgets.delete(appWidgetId)
            }
        }
    }

    fun widgetFailed() = say(text(R.string.notice_widget_failed))

    fun configureWidget(item: DesktopItem) {
        item.widget?.takeIf(widgets::canConfigure)?.appWidgetId?.let { actions?.configureWidget(it) }
    }

    fun widgetConfigureFailed() = say(text(R.string.notice_widget_configure_failed))

    private fun replaceItem(item: DesktopItem) =
        update(layout.copy(items = layout.items.map { if (it.id == item.id) item else it }))

    /** Đặt vào chỗ trống đầu tiên từ desktop đang xem, rồi vào chế độ sắp xếp với ô mới được chọn. */
    private fun add(cell: Cell, content: ItemContent, label: String): Boolean {
        val grid = geometry?.grid ?: return false
        val item = DesktopItem(newId(), currentDesktop.id, cell, content)
        val (next, placed) = layout.place(item, desktop.page, grid, factory) ?: run {
            say(text(R.string.notice_all_full))
            return false
        }
        update(next)
        desktop.resize(next.desktops.size, next.desktops.indexOfFirst { it.id == placed.desktop })
        closePanel()
        holdMenu = null
        overview = false
        editing = true
        selected = placed.id
        say(text(R.string.notice_added, label))
        return true
    }

    fun labelOf(item: DesktopItem): String = when (val content = item.content) {
        is ItemContent.App -> app(content.key)?.label ?: content.key.packageName
        is ItemContent.Shortcut -> labelOf(content)
        is ItemContent.Widget -> widgets.label(content) ?: text(R.string.widget)
    }

    fun labelOf(shortcut: ItemContent.Shortcut) = pinnedShortcuts[shortcut.key]?.label ?: shortcut.label

    /** Chưa đọc được icon của lối tắt thì dùng icon của app chủ. */
    fun iconOf(shortcut: ItemContent.Shortcut): ImageBitmap? =
        pinnedShortcuts[shortcut.key]?.icon ?: app(shortcut.key.owner)?.icon

    fun remove(id: Long) {
        val item = layout.items.find { it.id == id } ?: return
        holdMenu = null
        selected = null
        update(layout.copy(items = layout.items - item))
        say(
            text(R.string.notice_removed, labelOf(item)),
            undo = { putBack(item) },
            onExpire = { release(listOf(item)) },
        )
    }

    /** Trả ô về chỗ cũ. Chỗ cũ đã có ô khác thì lấy chỗ trống gần nhất. */
    private fun putBack(item: DesktopItem) {
        val free = layout.desktops.any { it.id == item.desktop } &&
            layout.itemsOn(item.desktop).none { it.cell.overlaps(item.cell) }
        if (free) {
            update(layout.copy(items = layout.items + item))
            return
        }
        val grid = geometry?.grid ?: return
        val from = layout.desktops.indexOfFirst { it.id == item.desktop }.takeIf { it >= 0 } ?: desktop.page
        val placed = layout.place(item, from, grid, factory)
        if (placed == null) {
            release(listOf(item))
            say(text(R.string.notice_all_full))
            return
        }
        update(placed.first)
        desktop.resize(layout.desktops.size)
    }

    /** Trả lại id của các widget và bỏ ghim các lối tắt không còn dùng. */
    private fun release(items: List<DesktopItem>) {
        val used = layout.widgetIds()
        items.mapNotNull { it.widget?.appWidgetId }.filter { it !in used }.forEach(widgets::delete)
        val shortcuts = items.mapNotNull { it.shortcut?.key } - layout.shortcutKeys()
        if (shortcuts.isNotEmpty()) catalog.unpin(shortcuts)
    }

    // Sắp xếp

    fun startEditing(id: Long? = null) {
        holdMenu = null
        editing = true
        selected = id
    }

    fun select(id: Long?) {
        selected = id
    }

    fun stopEditing() {
        editing = false
        selected = null
    }

    /** [finger] là chỗ đặt tay lúc đầu, tính trong màn hình. */
    fun startLift(id: Long, finger: Offset) {
        val geometry = geometry ?: return
        val item = layout.items.find { it.id == id } ?: return
        holdMenu = null
        editing = true
        selected = id
        lift = Lift(id, finger - geometry.cellCorner(item.cell), finger)
        dropZone = DropZone.Grid
        previewing = true
        preview = layout.items
    }

    fun moveLift(finger: Offset) {
        val geometry = geometry ?: return
        val current = lift ?: return
        val item = layout.items.find { it.id == current.id } ?: return cancelLift()
        val next = current.copy(finger = finger)
        val margin = with(geometry.density) { Tokens.Edit.dropMargin.toPx() }
        lift = next
        dropZone = when {
            finger.y <= geometry.taskbarTop(settings.taskbarSize) - margin -> DropZone.Grid
            item.app != null && finger.x < geometry.screen.width / 2f -> DropZone.Pin
            else -> DropZone.Remove
        }
        if (dropZone != DropZone.Grid) {
            preview = layout.items
            return
        }
        val moved = item.copy(desktop = currentDesktop.id, cell = geometry.nearest(next.corner, item.cell))
        val shown = preview?.find { it.id == item.id }
        // Còn trong cùng một ô thì khỏi tính lại
        if (shown != moved) preview = arrange(layout.items, moved, geometry.grid)
    }

    /** Sang desktop bên cạnh trong lúc đang kéo. */
    fun flipLift(step: Int) {
        val current = lift ?: return
        val target = desktop.page + step
        if (target !in layout.desktops.indices) return
        desktop.settle(target)
        moveLift(current.finger)
    }

    fun dropLift() {
        val current = lift ?: return
        val item = layout.items.find { it.id == current.id }
        val placed = preview
        val zone = dropZone
        endPreview()
        when {
            item == null -> Unit
            zone == DropZone.Remove -> remove(item.id)
            zone == DropZone.Pin -> item.app?.let(::pin)
            placed == null -> say(text(R.string.notice_no_room))
            placed != layout.items -> update(layout.copy(items = placed))
        }
    }

    fun cancelLift() {
        if (lift != null) endPreview()
    }

    private fun endPreview() {
        lift = null
        previewing = false
        preview = null
        dropZone = DropZone.Grid
    }

    /** Kéo cạnh [edge] của [original] đi [columns] cột và [halfRows] nửa hàng. */
    fun resize(original: DesktopItem, edge: Edge, columns: Int, halfRows: Int) {
        val geometry = geometry ?: return
        val widget = original.widget ?: return
        val limits = widgets.limits(widget, geometry.metrics)
        val cell = resized(original.cell, edge, columns, halfRows, limits, geometry.grid)
        previewing = true
        arrange(layout.items, original.copy(cell = cell), geometry.grid)?.let { preview = it }
    }

    fun finishResize() {
        val placed = preview
        endPreview()
        if (placed != null && placed != layout.items) update(layout.copy(items = placed))
    }

    // Các desktop

    fun addDesktop() {
        if (layout.desktops.size >= Tokens.Desktop.MAX_DESKTOPS) return
        update(layout.copy(desktops = layout.desktops + factory.create(layout.desktops.size)))
        desktop.jump(layout.desktops.size, desktop.page)
    }

    fun renameDesktop(id: Long, name: String) {
        val clean = name.trim().take(Tokens.Desktop.MAX_NAME_LENGTH).ifEmpty { text(R.string.desktop) }
        update(layout.copy(desktops = layout.desktops.map { if (it.id == id) it.copy(name = clean) else it }))
    }

    fun moveDesktop(id: Long, to: Int) {
        val from = layout.desktops.indexOfFirst { it.id == id }
        if (from < 0 || from == to) return
        val current = currentDesktop.id
        val desktops = layout.desktops.toMutableList().apply { add(to, removeAt(from)) }
        update(layout.copy(desktops = desktops))
        desktop.jump(desktops.size, desktops.indexOfFirst { it.id == current })
    }

    fun removeDesktop(id: Long) {
        val index = layout.desktops.indexOfFirst { it.id == id }
        if (index < 0 || layout.desktops.size == 1) return
        val gone = layout.desktops[index]
        val items = layout.itemsOn(id)
        val page = desktop.page
        update(layout.copy(desktops = layout.desktops - gone, items = layout.items - items.toSet()))
        desktop.jump(layout.desktops.size, if (page > index) page - 1 else page)
        say(
            text(R.string.notice_desktop_removed, gone.name),
            undo = {
                val desktops = layout.desktops.toMutableList().apply { add(index.coerceAtMost(size), gone) }
                update(layout.copy(desktops = desktops, items = layout.items + items))
                desktop.jump(desktops.size, page)
            },
            onExpire = { release(items) },
        )
    }

    // Cài đặt

    fun change(next: Settings) {
        settings = next
        catalog.iconStyle = next.iconStyle
        settingsToSave.value = next
    }

    /** Nguồn hình nền đang dùng. Null khi ảnh riêng không còn trên máy. */
    fun wallpaperSource(): ImageDecoder.Source? =
        settings.wallpaper.image?.let(::wallpaperSource) ?: settings.ownWallpaper?.let(::wallpaperSource)

    fun wallpaperSource(@DrawableRes image: Int): ImageDecoder.Source = ImageDecoder.createSource(context.resources, image)

    fun wallpaperSource(photo: String): ImageDecoder.Source? =
        ownWallpaper.file(photo).takeIf { it.exists() }?.let(ImageDecoder::createSource)

    /** Thêm một ảnh của người dùng vào danh sách và dùng luôn. */
    fun addWallpaper(uri: Uri) {
        scope.launch {
            // Launcher có thể vừa được mở lại sau khi chọn ảnh, chưa đọc cài đặt và chưa đo màn hình
            settingsRead.join()
            val name = ownWallpaper.import(uri, wallpaperSize.await())
            if (name == null) {
                say(text(R.string.notice_wallpaper_failed))
            } else {
                change(settings.copy(ownWallpapers = settings.ownWallpapers + name))
                useWallpaper(name)
            }
        }
    }

    fun useWallpaper(photo: String) = change(settings.copy(wallpaper = WallpaperChoice.Own, ownWallpaper = photo))

    /** Xóa một ảnh. Đang dùng ảnh đó thì về hình nền mặc định. File chỉ mất khi hết giờ Hoàn tác. */
    fun removeWallpaper(photo: String) {
        val before = settings
        val at = before.ownWallpapers.indexOf(photo)
        if (at < 0) return
        val used = before.wallpaper == WallpaperChoice.Own && before.ownWallpaper == photo
        val fallback = Settings().wallpaper
        val notice = text(R.string.notice_wallpaper_removed, at + 1)
        change(
            before.copy(
                wallpaper = if (used) fallback else before.wallpaper,
                ownWallpapers = before.ownWallpapers - photo,
                ownWallpaper = before.ownWallpaper.takeIf { it != photo },
            ),
        )
        say(
            notice,
            undo = {
                val photos = settings.ownWallpapers.toMutableList().apply { add(at.coerceAtMost(size), photo) }
                change(settings.copy(ownWallpapers = photos))
                // Đã chọn hình khác trong lúc chờ thì giữ hình đó
                if (used && settings.wallpaper == fallback) useWallpaper(photo)
            },
            onExpire = { scope.launch { ownWallpaper.delete(photo) } },
        )
    }

    fun backup(): String = Backup.write(layout)

    fun backupDone(saved: Boolean) = say(text(if (saved) R.string.notice_backup_done else R.string.notice_backup_failed))

    fun restore(content: String?) {
        val read = content?.let(Backup::read)
        if (read == null) {
            say(text(R.string.notice_restore_failed))
            return
        }
        val before = layout
        val page = desktop.page
        lastId = maxOf(lastId, (read.desktops.map { it.id } + read.items.map { it.id }).max())
        // Widget cũ còn trên máy thì dùng lại, còn không thì để trống chờ gắn lại
        val items = read.items.map { item ->
            val widget = item.widget ?: return@map item
            val id = widget.appWidgetId?.takeIf { widgets.isBound(widget.provider, it) }
            item.copy(content = widget.copy(appWidgetId = id))
        }
        val restored = read.copy(items = items)
        update(geometry?.let { restored.fitTo(it.grid, factory) } ?: restored)
        desktop.jump(layout.desktops.size, 0)
        dropUninstalled()
        catalog.pin(layout.shortcutKeys())
        say(
            text(R.string.notice_restored),
            undo = {
                update(before)
                desktop.jump(before.desktops.size, page)
            },
            onExpire = { release(before.items) },
        )
    }

    private companion object {
        const val SAVE_DELAY_MS = 300L
        const val MAX_USAGE_LEVEL = 9

        /** Mới mở vài lần thì chưa coi là hay dùng, để không lấn át kết quả khớp hơn. */
        const val MIN_TOP_SCORE = 5.0
    }
}

/** Gói và hồ sơ chứa app, không kể màn hình nào. */
internal val AppKey.owner get() = packageName to user

private fun Layout.widgetIds(): Set<Int> = items.mapNotNull { it.widget?.appWidgetId }.toSet()

private fun Layout.shortcutKeys(): Set<ShortcutKey> = items.mapNotNull { it.shortcut?.key }.toSet()

private val PinPlace.alreadyPinned: Int
    @StringRes get() = when (this) {
        PinPlace.Taskbar -> R.string.notice_already_pinned
        PinPlace.Start -> R.string.notice_already_pinned_start
    }

private val PinPlace.full: Int
    @StringRes get() = when (this) {
        PinPlace.Taskbar -> R.string.notice_pins_full
        PinPlace.Start -> R.string.notice_pins_full_start
    }
