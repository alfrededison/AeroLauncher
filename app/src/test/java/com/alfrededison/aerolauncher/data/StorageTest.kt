package com.alfrededison.aerolauncher.data

import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import com.alfrededison.aerolauncher.Sample
import com.alfrededison.aerolauncher.design.TaskbarSize
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.Desktop
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.layout.Layout
import com.alfrededison.aerolauncher.perf.Metric
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class StorageTest {
    private val scope = CoroutineScope(Dispatchers.IO)
    private val store = Sample.store(RuntimeEnvironment.getApplication(), scope)

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `luu va doc lai bo cuc`() = runBlocking {
        assertNull(store.layout())
        store.saveLayout(Sample.layout)
        val saved = store.layout()!!
        assertEquals(Sample.layout.desktops, saved.desktops)
        assertEquals(Sample.layout.pins, saved.pins)
        assertEquals(Sample.layout.startPins, saved.startPins)
        assertEquals(Sample.layout.items.toSet(), saved.items.toSet())

        val changed = Sample.layout.copy(
            desktops = Sample.layout.desktops.reversed(),
            items = Sample.layout.items.drop(3),
            pins = Sample.layout.pins.reversed(),
            startPins = Sample.layout.startPins.reversed(),
        )
        store.saveLayout(changed)
        assertEquals(changed.desktops, store.layout()!!.desktops)
        assertEquals(changed.pins, store.layout()!!.pins)
        assertEquals(changed.startPins, store.layout()!!.startPins)
        assertEquals(changed.items.toSet(), store.layout()!!.items.toSet())
    }

    @Test
    fun `luu va doc lai cai dat va lich su`() = runBlocking {
        assertEquals(Settings(), store.settings())
        val settings = Settings(
            glass = GlassStyle(clear = 10, blur = 22, shine = 5, spectrum = 99, tint = Color(0xFF5A2350)),
            iconStyle = IconStyle.Glass,
            wallpaper = WallpaperChoice.Own,
            ownWallpapers = listOf("2.webp", "1.webp"),
            ownWallpaper = "1.webp",
            taskbarSize = TaskbarSize.Large,
            showRecents = false,
            autoOpen = true,
            bestAtBottom = false,
            letterOrder = LetterOrder.Qwerty,
            highlightNew = false,
            categoryNames = mapOf(AppCategory.Work to "Cơ quan", AppCategory.Tool to "Đồ nghề"),
            showLabels = false,
            showBadges = false,
            historyGrouping = HistoryGrouping.App,
            perfRate = 3,
            perfHidden = setOf(Metric.Gpu, Metric.Storage),
        )
        store.saveSettings(settings)
        assertEquals(settings, store.settings())
        val shown = settings.copy(perfHidden = setOf(Metric.Gpu))
        store.saveSettings(shown)
        assertEquals("Bật lại số đo", shown, store.settings())
        val renamed = settings.copy(categoryNames = settings.categoryNames - AppCategory.Work)
        store.saveSettings(renamed)
        assertEquals("Bỏ tên đã đặt thì không còn sót", renamed, store.settings())
        assertTrue(store.takeFirstRun())
        assertFalse(store.takeFirstRun())

        val usage = AppUsage(Sample.key("Zalo"), 3.5, 1234, AppCategory.Work)
        store.saveUsages(listOf(usage.copy(score = 1.0, category = null), AppUsage(Sample.key("Be"))))
        store.saveUsages(listOf(usage))
        assertEquals(setOf(usage, AppUsage(Sample.key("Be"))), store.usages().toSet())
    }

    @Test
    fun `da tat GPU o ban cu thi van tat`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val preferences = PreferenceDataStoreFactory.create(scope = scope) {
            File.createTempFile("old", ".preferences_pb", context.cacheDir).apply { delete() }
        }
        preferences.edit { it[booleanPreferencesKey("perf_gpu")] = false }
        val dao = Room.inMemoryDatabaseBuilder(context, LauncherDatabase::class.java).build().dao()
        assertEquals(setOf(Metric.Gpu), LauncherStore(dao, preferences).settings().perfHidden)
    }

    @Test
    fun `moc tinh app moi chi lay mot lan tren moi may`() = runBlocking {
        assertEquals(500L, store.newAppsSince(launcherInstalled = 100, now = 500))
        assertEquals("Lần sau vẫn là mốc cũ", 500L, store.newAppsSince(launcherInstalled = 100, now = 900))
        store.saveSettings(Settings(highlightNew = false))
        assertEquals("Lưu cài đặt không làm mất mốc", 500L, store.newAppsSince(launcherInstalled = 100, now = 900))
        assertEquals("Mốc theo bản sao lưu từ máy khác sang", 900L, store.newAppsSince(launcherInstalled = 800, now = 900))
        assertEquals(900L, store.newAppsSince(launcherInstalled = 800, now = 1000))
        store.saveNewAppsSince(950)
        assertEquals("Mốc lấy lại khi bật tính năng", 950L, store.newAppsSince(launcherInstalled = 800, now = 1000))
    }

    @Test
    fun `dong ho may tung chay nhanh thi moc van dung duoc`() = runBlocking {
        store.saveNewAppsSince(10_000)
        assertEquals("Mốc nằm ở tương lai", 600L, store.newAppsSince(launcherInstalled = 100, now = 600))
        for (now in listOf(700L, 800L)) {
            assertEquals("Giờ cài launcher nằm ở tương lai", 600L, store.newAppsSince(launcherInstalled = 9_000, now = now))
        }
    }

    @Test
    fun `luu va sao luu loi tat`() = runBlocking {
        val shortcut = ItemContent.Shortcut(Sample.shortcut("Chrome", "passwords"), "Trình quản lý mật khẩu")
        val item = Sample.layout.items.first().copy(id = 999, content = shortcut)
        val layout = Sample.layout.copy(items = Sample.layout.items + item)
        assertEquals(layout, Backup.read(Backup.write(layout)))
        store.saveLayout(layout)
        assertEquals(layout.items.toSet(), store.layout()!!.items.toSet())
    }

    @Test
    fun `luu va sao luu desktop mac dinh`() = runBlocking {
        val layout = Sample.layout.copy(home = 20)
        assertEquals(layout, Backup.read(Backup.write(layout)))
        store.saveLayout(layout)
        assertEquals(20L, store.layout()!!.home)
        store.saveLayout(Sample.layout)
        assertNull(store.layout()!!.home)
        val backup = Backup.write(layout)
        assertNull("Desktop mặc định không có thật", Backup.read(backup.replace("\"home\": 20", "\"home\": 99"))!!.home)
    }

    @Test
    fun `luu va sao luu thu muc`() = runBlocking {
        val contents = listOf(
            ItemContent.App(Sample.key("Zalo")),
            ItemContent.Shortcut(Sample.shortcut("Chrome", "passwords"), "Mật khẩu"),
            ItemContent.App(Sample.key("Be")),
        )
        val folder = Sample.layout.items.first().copy(content = ItemContent.Folder("Hay dùng", contents))
        val layout = Sample.layout.copy(items = listOf(folder) + Sample.layout.items.drop(1))
        assertEquals(layout, Backup.read(Backup.write(layout)))
        store.saveLayout(layout)
        assertEquals(layout.items.toSet(), store.layout()!!.items.toSet())
        store.saveLayout(Sample.layout)
        assertEquals("Không còn sót thư mục cũ", Sample.layout.items.toSet(), store.layout()!!.items.toSet())

        val single = layout.copy(items = listOf(folder.copy(content = ItemContent.Folder("Lẻ", contents.take(1)))))
        assertNull("Thư mục phải có từ hai thứ", Backup.read(Backup.write(single)))
    }

    @Test
    fun `sao luu roi khoi phuc`() {
        val unbound = Sample.layout.items.last().copy(id = 999, content = ItemContent.Widget(Sample.Kind.Battery.key, null))
        val layout = Sample.layout.copy(items = Sample.layout.items + unbound)
        assertEquals(layout, Backup.read(Backup.write(layout)))
    }

    @Test
    fun `ban sao cu ghim ba app va chua co ghim Start`() {
        val pins = listOf("Zalo", "Chrome", "YouTube").map(Sample::key)
        val old = JSONObject(Backup.write(Sample.layout.copy(pins = pins))).apply { remove("startPins") }
        val read = Backup.read(old.toString())!!
        assertEquals(pins.take(2), read.pins)
        assertEquals("App thừa ra chuyển sang menu Start", pins.drop(2), read.startPins)
    }

    /** Dựng cơ sở dữ liệu của bản [version], ghi dữ liệu bằng [fill] rồi đọc bố cục bằng bản hiện tại. */
    private fun upgraded(version: Int, fill: SQLiteDatabase.() -> Unit): Layout? {
        val context = RuntimeEnvironment.getApplication()
        val schema = JSONObject(File("schemas/${LauncherDatabase::class.java.name}/$version.json").readText()).getJSONObject("database")
        context.getDatabasePath("old.db").parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("old.db"), null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                old.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName")))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.fill()
            old.version = version
        }
        val database = Room.databaseBuilder(context, LauncherDatabase::class.java, "old.db").build()
        return try {
            runBlocking { database.dao().layout() }
        } finally {
            database.close()
        }
    }

    private fun SQLiteDatabase.addIcon() = execSQL(
        "INSERT INTO item (id, desktop, `column`, row, width, height, app_packageName, app_className, app_user, isWidget) " +
            "VALUES (8, 7, 0, 2, 1, 2, 'a', 'Main', 0, 0)",
    )

    @Test
    fun `nang cap tu ban 1 thi giu nguyen bo cuc`() {
        val upgraded = upgraded(1) {
            execSQL("INSERT INTO desktop VALUES (7, 0, 'Nhà')")
            addIcon()
            execSQL("INSERT INTO pin (position, packageName, className, user) VALUES (0, 'a', 'Main', 0)")
        }
        val app = AppKey("a", "Main", 0)
        val icon = DesktopItem(8, 7, Cell(0, 2, 1, 2), ItemContent.App(app))
        assertEquals(Layout(listOf(Desktop(7, "Nhà")), listOf(icon), listOf(app)), upgraded)
    }

    @Test
    fun `nang cap tu ban chua co thu muc thi giu desktop mac dinh`() {
        val upgraded = upgraded(4) {
            execSQL("INSERT INTO desktop (id, position, name, isHome) VALUES (6, 0, 'Chính', 0), (7, 1, 'Nhà', 1)")
            addIcon()
        }
        val icon = DesktopItem(8, 7, Cell(0, 2, 1, 2), ItemContent.App(AppKey("a", "Main", 0)))
        assertEquals(Layout(listOf(Desktop(6, "Chính"), Desktop(7, "Nhà")), listOf(icon), emptyList(), home = 7), upgraded)
    }

    @Test
    fun `file la thi khong nhan`() {
        val good = Backup.write(Sample.layout)
        assertNull(Backup.read(""))
        assertNull(Backup.read("[]"))
        assertNull(Backup.read("{}"))
        assertNull(Backup.read(good.dropLast(20)))
        assertNull(Backup.read(good.replace("\"version\": 1", "\"version\": 2")))
        assertNull("Ô nằm trên desktop không có", Backup.read(Backup.write(Sample.layout.copy(desktops = Sample.layout.desktops.take(1)))))
        assertNull(Backup.read(Backup.write(Sample.layout.copy(desktops = emptyList(), items = emptyList()))))
    }
}
