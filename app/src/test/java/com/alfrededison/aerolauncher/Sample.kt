package com.alfrededison.aerolauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import com.alfrededison.aerolauncher.apps.AppCatalog
import com.alfrededison.aerolauncher.apps.AppEntry
import com.alfrededison.aerolauncher.apps.AppShortcut
import com.alfrededison.aerolauncher.apps.PinnedShortcut
import com.alfrededison.aerolauncher.apps.ShortcutTrouble
import com.alfrededison.aerolauncher.badges.BadgeOwner
import com.alfrededison.aerolauncher.badges.Badges
import com.alfrededison.aerolauncher.data.AppCategory
import com.alfrededison.aerolauncher.data.AppUsage
import com.alfrededison.aerolauncher.data.IconStyle
import com.alfrededison.aerolauncher.data.LauncherDatabase
import com.alfrededison.aerolauncher.data.LauncherStore
import com.alfrededison.aerolauncher.data.SessionDao
import com.alfrededison.aerolauncher.data.SessionDatabase
import com.alfrededison.aerolauncher.design.AeroText
import com.alfrededison.aerolauncher.history.HistoryDatabase
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.Desktop
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.layout.Layout
import com.alfrededison.aerolauncher.layout.ShortcutKey
import com.alfrededison.aerolauncher.perf.Battery
import com.alfrededison.aerolauncher.perf.BatteryHealth
import com.alfrededison.aerolauncher.perf.Core
import com.alfrededison.aerolauncher.perf.Cpu
import com.alfrededison.aerolauncher.perf.Heat
import com.alfrededison.aerolauncher.perf.Limit
import com.alfrededison.aerolauncher.perf.Load
import com.alfrededison.aerolauncher.perf.Network
import com.alfrededison.aerolauncher.perf.PerfReading
import com.alfrededison.aerolauncher.perf.PerfSource
import com.alfrededison.aerolauncher.perf.Space
import com.alfrededison.aerolauncher.widgets.CellMetrics
import com.alfrededison.aerolauncher.widgets.ResizeLimits
import com.alfrededison.aerolauncher.widgets.WidgetChoice
import com.alfrededison.aerolauncher.widgets.WidgetOwner
import com.alfrededison.aerolauncher.widgets.Widgets
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray

/** Cùng app, widget và bố cục với dữ liệu mẫu trong `design/source/Main.dc.html`. */
object Sample {
    private val categories = listOf("lienlac", "viec", "tien", "choi", "di", "mua", "anh", "cu")
    private val raw = JSONArray(File("../search/sample-apps.json").readText()).let { List(it.length(), it::getJSONObject) }
    private val recent = listOf("Google Maps", "Chrome", "Spotify", "Gmail", "Máy ảnh")

    fun key(app: String) = AppKey("app.${raw.indexOfFirst { it.getString("name") == app }}", "Main", 0)

    /** [installed] là giờ cài của các app vừa cài thêm, app khác coi như có từ đầu. [unsure] là app không đoán được danh mục. */
    fun apps(installed: Map<String, Long> = emptyMap(), unsure: Collection<String> = emptySet()) = raw.map {
        val name = it.getString("name")
        val category = AppCategory.entries[categories.indexOf(it.getString("category"))].takeIf { name !in unsure }
        AppEntry(key(name), name, category, installed[name] ?: 0).apply { icon = icon(name) }
    }.sortedBy { it.name.low }

    fun usages(now: Long) = raw.map {
        val name = it.getString("name")
        val opened = recent.indexOf(name).let { index -> if (index < 0) 0 else now - index }
        AppUsage(key(name), it.getDouble("usage"), if (opened == 0L) now - 1000 else opened)
    }

    private fun icons(desktop: Long, names: List<String>, cell: (Int) -> Cell) = names.mapIndexed { index, name ->
        DesktopItem(desktop * 100 + index + 1, desktop, cell(index), ItemContent.App(key(name)))
    }

    private fun widget(id: Long, desktop: Long, kind: Kind, column: Int, row: Int, width: Int = kind.width) =
        DesktopItem(id, desktop, Cell(column, row, width, kind.height), ItemContent.Widget(kind.key, id.toInt()))

    val layout = Layout(
        listOf(Desktop(10, "Chính"), Desktop(20, "Công việc"), Desktop(30, "Giải trí")),
        icons(10, listOf("Điện thoại", "Máy ảnh", "MB Bank", "Google Maps", "Gmail", "Shopee", "Cài đặt")) { Cell(0, it * 2, 1, 2) } +
            listOf(
                widget(1, 10, Kind.Weather, 1, 0),
                widget(2, 10, Kind.Month, 1, 2),
                widget(3, 10, Kind.Next, 1, 8),
                widget(4, 10, Kind.Music, 1, 10),
                widget(5, 20, Kind.Todo, 0, 0),
                widget(6, 20, Kind.Note, 0, 4),
                widget(7, 20, Kind.Battery, 2, 4),
                widget(8, 30, Kind.Photo, 0, 0),
                widget(9, 30, Kind.Music, 0, 5, width = 4),
            ) +
            icons(20, listOf("Gmail", "Slack", "GitHub", "Google Drive", "Lịch", "Tài liệu", "Claude", "Ghi chú")) { Cell(it % 4, 7 + 2 * (it / 4), 1, 2) } +
            icons(30, listOf("YouTube", "Spotify", "Netflix", "TikTok", "Thư viện ảnh", "CapCut", "Lazada", "Tiki")) { Cell(it % 4, 7 + 2 * (it / 4), 1, 2) },
        listOf("Zalo", "Chrome").map(::key),
        listOf("YouTube", "Spotify").map(::key),
    )

    enum class Kind(val label: String, val owner: String, val width: Int, val height: Int, val minWidth: Int, val minHeight: Int) {
        Weather("Thời tiết", "Thời tiết", 3, 2, 2, 1),
        Month("Lịch tháng", "Lịch", 3, 6, 3, 6),
        Next("Sắp tới", "Lịch", 3, 2, 2, 2),
        Todo("Việc hôm nay", "Lịch", 4, 4, 3, 4),
        Music("Đang phát", "Spotify", 3, 2, 3, 2),
        Note("Ghi chú dán", "Ghi chú", 2, 3, 2, 2),
        Battery("Pin", "Cài đặt", 2, 3, 2, 3),
        Photo("Ảnh ngày này", "Thư viện ảnh", 4, 5, 2, 3),
        ;

        val key get() = AppKey(key(owner).packageName, name, 0)
    }

    private val coreMax = List(4) { 1_950_000L } + List(2) { 2_400_000L } + List(2) { 2_730_000L }

    /** [cpu] và [gpu] là phần trăm, null khi máy không cho đọc. */
    fun reading(cpu: Int? = 44, gpu: Int? = 1, ramUsed: Double = 6.4, celsius: Float = 26.5f, limit: Limit = Limit.None) = PerfReading(
        cpu = cpu?.let { percent -> Cpu(percent, coreMax.map { Core(it * percent / 100, it) }) },
        gpu = gpu,
        ram = Space((ramUsed * 1e9).toLong(), 11_800_000_000),
        heat = Heat(celsius, .54f, limit),
        network = Network(2.3e6f, .7e6f, 3_400_000_000, 600_000_000),
        storage = Space(118_000_000_000, 247_000_000_000),
        battery = Battery(72, 3.6f, 218.0, charging = false, BatteryHealth.Good),
    )

    fun shortcut(app: String, id: String) = ShortcutKey(key(app).packageName, id, 0)

    /** Lưu trong bộ nhớ, mỗi lần gọi là một máy mới. */
    fun store(context: Context, scope: CoroutineScope, sessions: SessionDao = sessionDao(context)) = LauncherStore(
        Room.inMemoryDatabaseBuilder(context, LauncherDatabase::class.java)
            .setQueryCoroutineContext(Dispatchers.IO)
            .allowMainThreadQueries()
            .build()
            .dao(),
        sessions,
        PreferenceDataStoreFactory.create(scope = scope) {
            File.createTempFile("settings", ".preferences_pb", context.cacheDir).apply { delete() }
        },
    )

    private fun sessionDao(context: Context) = Room.inMemoryDatabaseBuilder(context, SessionDatabase::class.java)
        .setQueryCoroutineContext(Dispatchers.IO)
        .allowMainThreadQueries()
        .build()
        .dao()

    fun historyDao(context: Context) = Room.inMemoryDatabaseBuilder(context, HistoryDatabase::class.java)
        .setQueryCoroutineContext(Dispatchers.IO)
        .allowMainThreadQueries()
        .build()
        .dao()

    private fun icon(name: String): androidx.compose.ui.graphics.ImageBitmap {
        val side = 168
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val hue = (name.hashCode() and 0xFFFF) % 360f
        val top = android.graphics.Color.HSVToColor(floatArrayOf(hue, .55f, .85f))
        val bottom = android.graphics.Color.HSVToColor(floatArrayOf(hue, .75f, .5f))
        val canvas = Canvas(bitmap)
        canvas.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, side.toFloat(), top, bottom, Shader.TileMode.CLAMP) })
        val glyph = PathParser.createPathFromPathData("M12 5a7 7 0 1 0 0 14 7 7 0 0 0 0-14z")
        canvas.scale(side / 24f, side / 24f)
        canvas.drawPath(glyph, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; style = Paint.Style.STROKE; strokeWidth = 1.4f })
        return bitmap.asImageBitmap()
    }
}

class FakeCatalog : AppCatalog {
    override val apps = MutableStateFlow<List<AppEntry>?>(Sample.apps())
    override var iconStyle = IconStyle.Original
    override fun start() = Unit
    val launched = mutableListOf<AppKey>()
    var launchWorks = true

    override fun isInstalled(key: AppKey) = apps.value.orEmpty().any { it.key.packageName == key.packageName }

    override fun launch(key: AppKey, source: Rect?): Boolean {
        launched += key
        return launchWorks
    }

    val infoOpened = mutableListOf<AppKey>()

    override fun openInfo(key: AppKey) {
        infoOpened += key
    }

    override var hasDeviceCare = true
    var deviceCareOpened = 0

    override fun openDeviceCare() {
        deviceCareOpened++
    }

    override suspend fun shortcuts(key: AppKey) =
        if (key == Sample.key("Google Maps")) {
            listOf("Chỉ đường về nhà", "Chỉ đường đi làm").map { AppShortcut(key, it, it) }
        } else {
            emptyList()
        }

    val launchedShortcuts = mutableListOf<String>()

    override fun launch(shortcut: AppShortcut, source: Rect?): Boolean {
        launchedShortcuts += shortcut.id
        return launch(shortcut.key, source)
    }

    val disabledShortcuts = mutableSetOf<ShortcutKey>()

    override fun troubleWith(shortcut: ShortcutKey) = when (shortcut) {
        !in pinnedShortcuts.value -> ShortcutTrouble.Gone
        in disabledShortcuts -> ShortcutTrouble.Disabled
        else -> null
    }

    /** Lối tắt đang ghim, giống sổ ghi của hệ thống. */
    override val pinnedShortcuts = MutableStateFlow<Map<ShortcutKey, PinnedShortcut>>(emptyMap())

    override fun pin(shortcuts: Collection<ShortcutKey>) {
        pinnedShortcuts.value = shortcuts.associateWith { PinnedShortcut(it.id, null) } + pinnedShortcuts.value
    }

    override fun unpin(shortcuts: Collection<ShortcutKey>) {
        pinnedShortcuts.value -= shortcuts.toSet()
    }

    override fun unpinAllExcept(shortcuts: Set<ShortcutKey>) {
        pinnedShortcuts.value = pinnedShortcuts.value.filterKeys { it in shortcuts }
    }

    override fun defaultShortcuts() = listOf("Điện thoại", "Máy ảnh").map(Sample::key)

    override fun defaultPins() = listOf(Sample.key("Chrome"))
}

class FakeBadges : Badges {
    override var allowed by mutableStateOf(true)
    override var counts by mutableStateOf<Map<BadgeOwner, Int>>(emptyMap())

    fun set(vararg apps: Pair<String, Int>) {
        counts = apps.associate { (app, count) -> Sample.key(app).let { BadgeOwner(it.packageName, it.user) } to count }
    }
}

class FakeWidgets : Widgets {
    override val changes = MutableSharedFlow<Unit>()
    val deleted = mutableListOf<Int>()
    val bound = Sample.layout.items.mapNotNull { it.widget?.appWidgetId }.toMutableSet()

    private fun kind(key: AppKey) = Sample.Kind.entries.first { it.key == key }

    override suspend fun owners(metrics: CellMetrics) = Sample.Kind.entries.groupBy { it.owner }.map { (owner, kinds) ->
        val icon = Sample.apps().first { it.label == owner }.icon
        WidgetOwner(owner, owner, icon, kinds.map { WidgetChoice(it.key, it.label, it.width, it.height) })
    }

    override fun limits(widget: ItemContent.Widget, metrics: CellMetrics) =
        kind(widget.provider).let { ResizeLimits(it.minWidth, it.minHeight) }

    /** Các widget giả có tự tô nền. */
    val painted = mutableStateListOf<Int>()

    override fun paintsBackground(appWidgetId: Int) = appWidgetId in painted

    override fun canConfigure(widget: ItemContent.Widget) = kind(widget.provider) == Sample.Kind.Weather

    override fun label(widget: ItemContent.Widget) = kind(widget.provider).label

    override fun isInstalled(provider: AppKey) = true

    override fun isBound(provider: AppKey, appWidgetId: Int) = appWidgetId in bound

    override fun delete(appWidgetId: Int) {
        deleted += appWidgetId
    }

    override fun deleteAllExcept(appWidgetIds: Set<Int>) = Unit

    @Composable
    override fun Content(widget: ItemContent.Widget, size: DpSize, modifier: Modifier) = Face(kind(widget.provider), modifier)

    @Composable
    override fun Preview(choice: WidgetChoice, size: DpSize, modifier: Modifier) = Face(kind(choice.provider), modifier)

    @Composable
    private fun Face(kind: Sample.Kind, modifier: Modifier) =
        Box(modifier.padding(14.dp)) { BasicText("[${kind.label}]", style = AeroText.title) }
}

/** Số đo của máy thử SM-N976N trong bản thiết kế. */
class FakePerf : PerfSource {
    /** Số đo của lần đọc thứ mấy, tính từ 0. */
    var next: (Int) -> PerfReading = { Sample.reading() }
    var reads = 0
        private set

    override suspend fun read(quick: Boolean) = next(reads++)

    /** Số đo trong lúc ở app khác, lần thứ mấy tính từ 0. */
    var background: (Int) -> Load = { Load(60, 70) }
    var loads = 0
        private set

    override suspend fun load() = background(loads++)
}
