package com.alfrededison.aerolauncher.model

import android.database.sqlite.SQLiteCantOpenDatabaseException
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.alfrededison.aerolauncher.FakeBadges
import com.alfrededison.aerolauncher.FakeCatalog
import com.alfrededison.aerolauncher.FakePerf
import com.alfrededison.aerolauncher.FakeWidgets
import com.alfrededison.aerolauncher.Sample
import com.alfrededison.aerolauncher.apps.AppEntry
import com.alfrededison.aerolauncher.data.AppCategory
import com.alfrededison.aerolauncher.data.Backup
import com.alfrededison.aerolauncher.data.LauncherStore
import com.alfrededison.aerolauncher.data.Settings
import com.alfrededison.aerolauncher.data.WallpaperChoice
import com.alfrededison.aerolauncher.desktop.DesktopGeometry
import com.alfrededison.aerolauncher.desktop.isWidgetReady
import com.alfrededison.aerolauncher.history.HistoryDao
import com.alfrededison.aerolauncher.history.NoteRow
import com.alfrededison.aerolauncher.history.NotificationHistory
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.layout.Layout
import com.alfrededison.aerolauncher.layout.PinPlace
import com.alfrededison.aerolauncher.layout.ShortcutKey
import com.alfrededison.aerolauncher.perf.Metric
import com.alfrededison.aerolauncher.perf.Performance
import com.alfrededison.aerolauncher.widgets.WidgetRequest
import com.alfrededison.aerolauncher.widgets.isBuiltIn
import java.io.File
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper.idleMainLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "vi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LauncherModelTest {
    private val context = RuntimeEnvironment.getApplication()
    private val files = CoroutineScope(Dispatchers.IO)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val store = Sample.store(context, files)
    private val catalog = FakeCatalog()
    private val widgets = FakeWidgets()
    private val badges = FakeBadges()
    private val perf = FakePerf()
    private val performance = Performance(perf)
    private var time = 1_000_000L
    private val geometry = DesktopGeometry(IntSize(412, 869), 42, 0, Density(1f))

    @After
    fun tearDown() {
        scope.cancel()
        files.cancel()
    }

    /** Ghi một ảnh một màu ra file tạm, giống ảnh người dùng chọn. */
    private fun photo(color: Int): Uri {
        val file = File.createTempFile("photo", ".png", context.cacheDir)
        val image = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(file)
    }

    private fun waitFor(done: () -> Boolean) {
        repeat(200) { _ -> if (!done()) settle() }
        assertTrue(done())
    }

    private fun LauncherModel.add(color: Int): String {
        val before = settings.ownWallpapers
        addWallpaper(photo(color))
        waitFor { settings.ownWallpapers.size > before.size }
        assertEquals(before, settings.ownWallpapers.dropLast(1))
        return settings.ownWallpapers.last()
    }

    private fun photoFiles() = File(context.filesDir, "wallpaper").list().orEmpty().toSet()

    @Test
    fun `nho nhieu anh nen rieng`() {
        val model = model()
        val red = model.add(Color.RED)
        val blue = model.add(Color.BLUE)
        assertEquals(WallpaperChoice.Own, model.settings.wallpaper)
        assertEquals(blue, model.settings.ownWallpaper)
        assertEquals(setOf(red, blue), photoFiles())

        // Chuyển sang hình có sẵn thì các ảnh vẫn còn để chọn lại
        model.change(model.settings.copy(wallpaper = WallpaperChoice.Bien))
        model.useWallpaper(red)
        assertEquals(red, model.settings.ownWallpaper)
        assertNotNull(model.wallpaperSource())

        // File không phải ảnh thì giữ nguyên hình nền đang dùng
        val kept = model.settings
        val broken = File.createTempFile("photo", ".jpg", context.cacheDir).apply { writeText("khong phai anh") }
        model.addWallpaper(Uri.fromFile(broken))
        waitFor { model.notice != null }
        assertEquals("Không đọc được ảnh này", model.notice!!.text)
        assertEquals(kept, model.settings)
        assertEquals(setOf(red, blue), photoFiles())
    }

    @Test
    fun `xoa anh nen rieng va hoan tac`() {
        val model = model()
        val red = model.add(Color.RED)
        val blue = model.add(Color.BLUE)

        // Ảnh đang dùng: về hình mặc định, hoàn tác thì trở lại đúng chỗ
        val before = model.settings
        model.removeWallpaper(blue)
        assertEquals("Đã xóa ảnh 2", model.notice!!.text)
        assertEquals(WallpaperChoice.Dai, model.settings.wallpaper)
        assertEquals(listOf(red), model.settings.ownWallpapers)
        model.undo()
        assertEquals(before, model.settings)
        assertEquals(setOf(red, blue), photoFiles())

        // Ảnh không dùng: hình nền giữ nguyên, hết giờ hoàn tác thì file mới mất
        model.removeWallpaper(red)
        assertEquals(blue, model.settings.ownWallpaper)
        assertEquals(WallpaperChoice.Own, model.settings.wallpaper)
        assertEquals(setOf(red, blue), photoFiles())
        idleMainLooper(8, TimeUnit.SECONDS)
        waitFor { photoFiles() == setOf(blue) }
        assertNull(model.notice)

        // Đã chọn hình khác trong lúc chờ thì hoàn tác chỉ trả lại ảnh
        model.removeWallpaper(blue)
        model.change(model.settings.copy(wallpaper = WallpaperChoice.Chieu))
        model.undo()
        assertEquals(listOf(blue), model.settings.ownWallpapers)
        assertEquals(WallpaperChoice.Chieu, model.settings.wallpaper)
    }

    @Test
    fun `mo lai launcher thi don anh la va bo anh da mat`() {
        val folder = File(context.filesDir, "wallpaper").apply { mkdirs() }
        listOf("1.webp", "la.webp").forEach { File(folder, it).writeText("x") }
        runBlocking {
            store.saveSettings(
                Settings(wallpaper = WallpaperChoice.Own, ownWallpapers = listOf("2.webp", "1.webp"), ownWallpaper = "2.webp"),
            )
        }
        val model = model()
        assertEquals(listOf("1.webp"), model.settings.ownWallpapers)
        assertEquals(WallpaperChoice.Dai, model.settings.wallpaper)
        assertNull(model.settings.ownWallpaper)
        assertEquals(setOf("1.webp"), photoFiles())
    }

    @Test
    fun `khong doc duoc lich su thong bao thi dong lai va bao loi`() {
        val dao = Sample.historyDao(context)
        val broken = object : HistoryDao by dao {
            override fun since(since: Long) = flow<List<NoteRow>> { throw SQLiteCantOpenDatabaseException() }
        }
        val model = model(history = broken)
        model.unlocked()
        runBlocking { model.historyNotes().toList() }
        assertNull(model.panel)
        assertEquals("Không đọc ghi được lịch sử thông báo. Hãy dọn bớt bộ nhớ rồi thử lại.", model.notice!!.text)
    }

    private fun model(
        saved: Layout? = Sample.layout,
        measure: Boolean = true,
        history: HistoryDao = Sample.historyDao(context),
        store: LauncherStore = this.store,
    ): LauncherModel {
        runBlocking {
            if (saved != null) store.saveLayout(saved)
            store.saveUsages(Sample.usages(time))
        }
        return LauncherModel(context, catalog, widgets, badges, NotificationHistory(history, store, scope) { time }, store, scope, performance) { time }.also {
            if (measure) it.measured(geometry)
            repeat(200) { _ -> if (!it.ready) settle() }
            assertTrue(it.ready)
        }
    }

    /** Chờ cả việc ghi xuống máy ở luồng khác. */
    private fun settle() {
        repeat(3) {
            idleMainLooper()
            Thread.sleep(5)
        }
        idleMainLooper()
    }

    private fun waitMs(ms: Long) {
        idleMainLooper(ms, TimeUnit.MILLISECONDS)
        settle()
    }

    private fun LauncherModel.icon(app: String): DesktopItem = layout.items.first { it.app == Sample.key(app) }

    @Test
    fun `them loi tat, mo, go va hoan tac`() {
        val model = model()
        val key = Sample.shortcut("Chrome", "passwords")
        model.desktop.jump(3, 1)
        assertTrue(model.addShortcut(key, "Mật khẩu"))
        val item = model.layout.items.first { it.shortcut != null }
        assertEquals("Đặt ở desktop đang xem", 20L, item.desktop)
        assertFalse("Người dùng đang ở app khác", model.editing)
        settle()
        assertEquals("Tên mới nhất từ hệ thống", "passwords", model.labelOf(item))
        assertEquals(model.layout.items.toSet(), runBlocking { store.layout() }!!.items.toSet())

        model.open(item)
        assertEquals(listOf("passwords"), catalog.launchedShortcuts)
        catalog.launchWorks = false
        model.open(item)
        assertEquals("Không mở được passwords", model.notice!!.text)

        model.remove(item.id)
        waitMs(4000)
        assertTrue("Còn hoàn tác được thì chưa bỏ ghim", key in catalog.pinnedShortcuts.value)
        model.undo()
        assertEquals(item, model.layout.items.first { it.shortcut != null })
        waitMs(9000)
        assertTrue(key in catalog.pinnedShortcuts.value)
        model.remove(item.id)
        waitMs(7100)
        assertTrue(catalog.pinnedShortcuts.value.isEmpty())
    }

    @Test
    fun `hai o cung mot loi tat thi go mot o van con ghim`() {
        val model = model()
        val key = Sample.shortcut("Chrome", "passwords")
        repeat(2) { assertTrue(model.addShortcut(key, "Mật khẩu")) }
        model.remove(model.layout.items.first { it.shortcut != null }.id)
        waitMs(7100)
        assertTrue(key in catalog.pinnedShortcuts.value)
    }

    @Test
    fun `mo lai launcher thi bo ghim loi tat khong con tren desktop`() {
        val kept = Sample.shortcut("Chrome", "passwords")
        val gone = DesktopItem(998, 10, Cell(3, 14, 1, 2), ItemContent.Shortcut(ShortcutKey("app.la", "x", 0), "Lạ"))
        val item = DesktopItem(999, 10, Cell(2, 14, 1, 2), ItemContent.Shortcut(kept, "Mật khẩu"))
        catalog.pin(listOf(kept, Sample.shortcut("Chrome", "cu")))
        val model = model(Sample.layout.copy(items = Sample.layout.items + item + gone))
        assertEquals(setOf(kept), catalog.pinnedShortcuts.value.keys)
        assertEquals("App đã gỡ thì lối tắt mất theo", listOf(999L), model.layout.items.filter { it.shortcut != null }.map { it.id })
    }

    @Test
    fun `loi tat khong mo duoc thi noi ro vi sao`() {
        val model = model()
        val key = Sample.shortcut("Chrome", "passwords")
        assertTrue(model.addShortcut(key, "Mật khẩu"))
        settle()
        val item = model.layout.items.first { it.shortcut != null }
        catalog.launchWorks = false

        catalog.disabledShortcuts += key
        model.open(item)
        assertEquals("Lối tắt passwords đã bị tắt", model.notice!!.text)

        catalog.pinnedShortcuts.value = emptyMap()
        settle()
        model.open(item)
        assertEquals("Lối tắt Mật khẩu đã mất, hãy thêm lại", model.notice!!.text)
    }

    @Test
    fun `them loi tat khi chua do man hinh`() {
        val model = model(measure = false)
        assertTrue(model.addShortcut(Sample.shortcut("Chrome", "passwords"), "Mật khẩu"))
        model.measured(DesktopGeometry(IntSize(412, 600), 42, 0, Density(1f)))
        val items = model.layout.items
        assertTrue("Đo xong thì mọi ô nằm trong lưới", items.any { it.shortcut != null })
        for (a in items) assertTrue(items.none { it.id != a.id && it.desktop == a.desktop && it.cell.overlaps(a.cell) })
    }

    @Test
    fun `lan mo dau tien co san desktop va app ghim`() {
        val model = model(saved = null)
        assertEquals(1, model.layout.desktops.size)
        assertEquals(listOf(Cell(0, 0, 1, 2), Cell(0, 2, 1, 2)), model.layout.items.map { it.cell })
        assertEquals(listOf(Sample.key("Chrome")), model.layout.pins)
        settle()
        assertEquals("Phải lưu ngay", model.layout, runBlocking { store.layout() })
    }

    @Test
    fun `giu nguyen bo cuc da luu`() {
        assertEquals(Sample.layout.items.toSet(), model().layout.items.toSet())
    }

    @Test
    fun `keo icon len icon khac thi doi cho va duoc luu`() {
        val model = model()
        val phone = model.icon("Điện thoại")
        model.startLift(phone.id, Offset(50f, 80f))
        assertTrue(model.editing)
        model.moveLift(Offset(50f, 80f + 2 * 52f))
        assertEquals(Cell(0, 2, 1, 2), model.dropTargets.single().cell)
        assertEquals("Chưa thả thì chưa đổi", phone.cell, model.icon("Điện thoại").cell)
        model.dropLift()
        assertEquals(Cell(0, 2, 1, 2), model.icon("Điện thoại").cell)
        assertEquals(Cell(0, 0, 1, 2), model.icon("Máy ảnh").cell)
        settle()
        assertEquals(model.layout.items.toSet(), runBlocking { store.layout() }!!.items.toSet())
    }

    @Test
    fun `keo sang desktop khac`() {
        val model = model()
        val phone = model.icon("Điện thoại")
        model.startLift(phone.id, Offset(50f, 80f))
        model.moveLift(Offset(410f, 80f + 11 * 52f))
        model.flipLift(1)
        model.flipLift(1)
        model.flipLift(1)
        assertEquals("Hết desktop thì đứng lại", 2, model.desktop.page)
        model.dropLift()
        assertEquals(30L, model.icon("Điện thoại").desktop)
        assertNull(model.lift)
    }

    @Test
    fun `tha xuong taskbar de ghim hoac go`() {
        val model = model()
        model.unpin(Sample.key("Chrome"))
        val camera = model.icon("Máy ảnh")
        model.startLift(camera.id, Offset(50f, 180f))
        model.moveLift(Offset(100f, 850f))
        assertEquals(DropZone.Pin, model.dropZone)
        assertTrue(model.dropTargets.isEmpty())
        model.dropLift()
        assertEquals(Sample.key("Máy ảnh"), model.layout.pins.last())
        assertEquals("Ghim thì icon vẫn ở desktop", camera, model.icon("Máy ảnh"))

        model.startLift(camera.id, Offset(50f, 180f))
        model.moveLift(Offset(300f, 850f))
        assertEquals(DropZone.Remove, model.dropZone)
        model.dropLift()
        assertTrue(model.layout.items.none { it.id == camera.id })
        model.undo()
        assertEquals(camera, model.icon("Máy ảnh"))

        val widget = model.layout.items.first { it.widget != null }
        model.startLift(widget.id, Offset(200f, 60f))
        model.moveLift(Offset(100f, 850f))
        assertEquals("Widget không ghim được", DropZone.Remove, model.dropZone)
        model.cancelLift()
        assertEquals(widget, model.layout.items.first { it.id == widget.id })
    }

    private fun LauncherModel.drag(item: DesktopItem, from: Offset, to: Offset) {
        startLift(item.id, from)
        moveLift(to)
        dropLift()
    }

    @Test
    fun `keo nhieu o cung luc va hoan tac`() {
        val model = model()
        val before = model.layout
        val phone = model.icon("Điện thoại")
        val camera = model.icon("Máy ảnh")
        model.startEditing(phone.id)
        assertEquals(phone.id, model.selected)
        model.toggleSelected(camera.id)
        assertEquals(setOf(phone.id, camera.id), model.selection)
        assertNull("Chọn nhiều ô thì không có nút gỡ và tay nắm", model.selected)

        // Cầm icon thứ hai kéo xuống một hàng, icon bên dưới nhảy vào chỗ vừa trống
        model.startLift(camera.id, Offset(50f, 180f))
        model.moveLift(Offset(50f, 180f + 2 * 52f))
        assertEquals(listOf(Cell(0, 2, 1, 2), Cell(0, 4, 1, 2)), model.dropTargets.map { it.cell })
        model.dropLift()
        assertEquals(Cell(0, 2, 1, 2), model.icon("Điện thoại").cell)
        assertEquals(Cell(0, 4, 1, 2), model.icon("Máy ảnh").cell)
        assertEquals(Cell(0, 0, 1, 2), model.icon("MB Bank").cell)

        // Kéo quá mép thì cả nhóm dừng ở mép, vẫn giữ hình
        model.startLift(camera.id, Offset(50f, 280f))
        model.moveLift(Offset(50f, 0f))
        assertEquals(listOf(Cell(0, 0, 1, 2), Cell(0, 2, 1, 2)), model.dropTargets.map { it.cell })
        model.cancelLift()

        model.undoEdit()
        assertEquals(before, model.layout)
        assertFalse(model.canUndoEdit)
        assertTrue("Hoàn tác thì vẫn sắp xếp tiếp được", model.editing)
        settle()
        assertEquals(before.items.toSet(), runBlocking { store.layout() }!!.items.toSet())
    }

    @Test
    fun `keo o ngoai nhom thi chi o do di`() {
        val model = model()
        val camera = model.icon("Máy ảnh")
        model.startEditing(model.icon("Điện thoại").id)
        model.toggleSelected(model.icon("MB Bank").id)
        model.startLift(camera.id, Offset(50f, 180f))
        assertEquals(setOf(camera.id), model.lift!!.grabs.keys)
        assertEquals(camera.id, model.selected)
        model.cancelLift()
    }

    @Test
    fun `cham de them bot o khi dang chon nhieu`() {
        val model = model()
        val (phone, camera, bank) = listOf("Điện thoại", "Máy ảnh", "MB Bank").map { model.icon(it).id }
        model.startEditing(phone)
        model.tapItem(camera)
        assertEquals("Đang chọn một ô thì chạm là chuyển sang ô khác", setOf(camera), model.selection)
        model.toggleSelected(phone)
        model.tapItem(bank)
        assertEquals(setOf(phone, camera, bank), model.selection)
        model.tapItem(phone)
        assertEquals(setOf(camera, bank), model.selection)

        // Nhóm không trải ra nhiều desktop
        model.desktop.jump(3, 1)
        val slack = model.icon("Slack").id
        model.toggleSelected(slack)
        assertEquals(setOf(slack), model.selection)
    }

    @Test
    fun `keo nhom sang desktop khac va tha vao thung rac`() {
        val model = model()
        val before = model.layout
        val phone = model.icon("Điện thoại")
        val weather = before.items.first { it.id == 1L }
        model.startEditing(phone.id)
        model.toggleSelected(weather.id)
        model.startLift(phone.id, Offset(50f, 80f))
        model.moveLift(Offset(50f, 80f + 11 * 52f))
        model.flipLift(1)
        model.dropLift()
        assertEquals(listOf(20L, 20L), model.layout.items.filter { it.id == phone.id || it.id == weather.id }.map { it.desktop })
        val moved = model.layout

        model.startLift(phone.id, Offset(50f, 80f))
        model.moveLift(Offset(100f, 850f))
        assertEquals("Nhiều ô thì không ghim được", DropZone.Remove, model.dropZone)
        model.dropLift()
        assertEquals("Đã gỡ 2 mục", model.notice!!.text)
        assertEquals(before.items.size - 2, model.layout.items.size)

        // Hoàn tác từ thông báo cũng là lùi một bước
        model.undo()
        assertEquals(moved, model.layout)
        model.desktop.settle(2)
        model.undoEdit()
        assertEquals(before, model.layout)
        assertFalse(model.canUndoEdit)
        assertEquals("Sang desktop có thay đổi", 0, model.desktop.page)
        waitMs(9000)
        assertTrue(widgets.deleted.isEmpty())
    }

    @Test
    fun `hoan tac tung buoc ve truoc khi sap xep`() {
        val model = model()
        val before = model.layout
        model.startEditing()
        model.drag(model.icon("Điện thoại"), Offset(50f, 80f), Offset(50f, 80f + 2 * 52f))
        model.resize(model.layout.items.first { it.id == 1L }, Edge.Right, columns = -1, halfRows = 0)
        model.finishResize()
        model.remove(4)
        waitMs(9000)
        assertTrue("Còn lùi lại được thì giữ id widget", widgets.deleted.isEmpty())
        model.widgetBound(WidgetRequest(Sample.Kind.Music.key, 3, 2, itemId = null), 77)
        model.undoEdit()
        assertEquals("Widget vừa thêm mà hoàn tác thì trả id ngay", listOf(77), widgets.deleted)
        repeat(3) { model.undoEdit() }
        assertEquals(before, model.layout)
        assertFalse(model.canUndoEdit)
        model.undoEdit()
        assertEquals(before, model.layout)

        // Bấm Xong thì không lùi được nữa, thông báo vẫn hoàn tác được tới khi hết giờ
        model.remove(4)
        model.stopEditing()
        assertFalse(model.canUndoEdit)
        assertEquals(listOf(77), widgets.deleted)
        model.undo()
        assertEquals(before.items.toSet(), model.layout.items.toSet())
        model.startEditing()
        model.remove(4)
        waitMs(9000)
        model.stopEditing()
        assertEquals(listOf(77, 4), widgets.deleted)
    }

    @Test
    fun `go app khoi may trong luc sap xep thi hoan tac khong mang app do ve`() {
        val model = model()
        model.startEditing()
        model.drag(model.icon("Điện thoại"), Offset(50f, 80f), Offset(50f, 80f + 2 * 52f))
        catalog.apps.value = catalog.apps.value!!.filter { it.label != "YouTube" }
        settle()
        model.undoEdit()
        assertEquals(Cell(0, 0, 1, 2), model.icon("Điện thoại").cell)
        assertTrue(model.layout.items.none { it.app == Sample.key("YouTube") })
    }

    @Test
    fun `thong bao moi van giu loi tat ma thong bao cu vua bo`() {
        val model = model()
        val key = Sample.shortcut("Chrome", "passwords")
        repeat(2) { assertTrue(model.addShortcut(key, "Mật khẩu")) }
        val (first, second) = model.layout.items.filter { it.shortcut != null }
        model.remove(first.id)
        model.remove(second.id)
        assertTrue("Còn hoàn tác được thì chưa bỏ ghim", key in catalog.pinnedShortcuts.value)
        model.undo()
        assertTrue(second in model.layout.items)
        model.remove(second.id)
        waitMs(9000)
        assertTrue(catalog.pinnedShortcuts.value.isEmpty())
    }

    @Test
    fun `hoan tac thong bao co tu truoc khi sap xep`() {
        val model = model()
        val before = model.layout
        model.removeDesktop(20)
        model.startEditing()
        model.undo()
        assertEquals(before.items.toSet(), model.layout.items.toSet())
        assertFalse("Chưa sắp xếp gì thì không có gì để lùi", model.canUndoEdit)

        // Đã sắp xếp rồi mới hoàn tác: không lùi được về bố cục thiếu desktop vừa trả lại
        model.stopEditing()
        model.removeDesktop(20)
        model.startEditing()
        model.renameDesktop(10, "Nhà")
        assertTrue(model.canUndoEdit)
        model.undo()
        assertFalse(model.canUndoEdit)
        model.undoEdit()
        waitMs(9000)
        assertEquals(listOf(10L, 20L, 30L), model.layout.desktops.map { it.id })
        assertEquals(before.items.toSet(), model.layout.items.toSet())
        assertTrue(widgets.deleted.isEmpty())
    }

    @Test
    fun `hoan tac trong luc dang keo`() {
        val model = model()
        val before = model.layout
        val widget = before.items.first { it.id == 3L }
        model.startEditing()
        model.remove(1)
        model.resize(widget, Edge.Right, columns = -1, halfRows = 0)
        assertNotEquals(model.layout.items, model.visibleItems)
        model.undoEdit()
        assertEquals(before.items, model.visibleItems)
        model.finishResize()
        assertEquals("Nhả tay không ghi đè bố cục vừa lùi", before, model.layout)

        // Widget đang kéo vừa bị chính lần hoàn tác đó gỡ đi
        model.resize(widget.copy(id = 99), Edge.Right, columns = -1, halfRows = 0)
        model.finishResize()
        assertEquals(before, model.layout)

        // Đang kéo icon thì bấm Hoàn tác trên thông báo
        model.remove(1)
        val phone = model.icon("Điện thoại").id
        model.startLift(phone, geometry.cellCorner(Cell(0, 0, 1, 2)))
        model.undo()
        model.dropLift()
        assertEquals(before, model.layout)
    }

    @Test
    fun `hinh dau thong bao theo noi dung`() {
        val model = model()
        fun icon() = (model.notice!!.mark as NoticeMark.App).icon()
        fun iconOf(app: String) = model.apps.first { it.label == app }.icon
        model.remove(model.icon("Máy ảnh").id)
        assertEquals(iconOf("Máy ảnh"), icon())
        model.remove(4)
        assertEquals("Widget lấy icon của app chủ", iconOf("Spotify"), icon())
        catalog.launchWorks = false
        model.open(Sample.key("Zalo"))
        assertEquals("Nói về một app thì luôn là icon của app đó", iconOf("Zalo"), icon())
        model.pin(Sample.key("Gmail"))
        assertEquals(NoticeMark.Error, model.notice!!.mark)
        model.restore("không phải JSON")
        assertEquals(NoticeMark.Error, model.notice!!.mark)
        model.backupDone(true)
        assertEquals(NoticeMark.Done, model.notice!!.mark)
        model.removeDesktop(20)
        assertEquals(NoticeMark.Done, model.notice!!.mark)
    }

    @Test
    fun `go widget thi chi tra id khi het gio hoan tac`() {
        val model = model()
        model.remove(4)
        waitMs(6900)
        assertTrue("Hoàn tác được trong 7 giây", widgets.deleted.isEmpty())
        model.undo()
        waitMs(9000)
        assertTrue("Đã hoàn tác thì giữ id", widgets.deleted.isEmpty())
        model.remove(4)
        waitMs(7100)
        assertEquals(listOf(4), widgets.deleted)
        assertNull(model.notice)
    }

    @Test
    fun `ghim toi da hai app, bo ghim hoan tac ve dung cho`() {
        val model = model()
        for (app in listOf("Zalo", "Slack")) model.pin(Sample.key(app))
        assertEquals(listOf("Zalo", "Chrome").map(Sample::key), model.layout.pins)
        assertEquals("Taskbar đã đủ 2 app ghim", model.notice?.text)
        model.unpin(Sample.key("Zalo"))
        assertEquals(1, model.layout.pins.size)
        model.undo()
        assertEquals(Sample.key("Zalo"), model.layout.pins[0])
        model.movePinEarlier(Sample.key("Chrome"))
        assertEquals(Sample.key("Chrome"), model.layout.pins[0])
    }

    @Test
    fun `bo cuc cu ghim nhieu hon thi app thua sang menu Start`() {
        val pins = listOf("Zalo", "Chrome", "YouTube", "Slack", "Grab", "Be").map(Sample::key)
        val layout = model(Sample.layout.copy(pins = pins, startPins = emptyList())).layout
        assertEquals(pins.take(2), layout.pins)
        assertEquals(pins.subList(2, 5), layout.startPins)
    }

    @Test
    fun `ghim menu Start toi da ba app va dung dau nhom Hay dung`() {
        val model = model()
        model.openStart()
        fun names() = model.start.rows.map { it.app.label }
        assertEquals(listOf("YouTube", "Spotify"), names().take(2))
        model.pin(Sample.key("Be"), PinPlace.Start)
        assertEquals(listOf("YouTube", "Spotify", "Be"), names().take(3))
        assertEquals(listOf(true, true, true, false), model.start.rows.take(4).map { it.pinned })
        assertEquals("Số dòng không đổi, app không lặp lại", 9, names().distinct().size)
        assertEquals(9, names().size)
        assertEquals("Không đụng tới taskbar", Sample.layout.pins, model.layout.pins)

        model.pin(Sample.key("Slack"), PinPlace.Start)
        assertEquals("Menu Start đã đủ 3 app ghim", model.notice?.text)
        assertEquals(3, model.layout.startPins.size)

        model.unpin(Sample.key("Spotify"), PinPlace.Start)
        assertEquals(listOf("YouTube", "Be"), names().take(2))
        model.undo()
        assertEquals(listOf("YouTube", "Spotify", "Be"), names().take(3))
        settle()
        assertEquals(model.layout.startPins, runBlocking { store.layout() }!!.startPins)
    }

    /** Giả như vừa cài thêm các app này, app sau mới hơn app trước. */
    private fun install(vararg names: String) {
        catalog.apps.value = Sample.apps(names.associateWith { time += 1000; time })
        settle()
    }

    private fun LauncherModel.newNames() = newApps.map { it.label }

    @Test
    fun `app moi dung ngay duoi app ghim trong nhom Hay dung`() {
        val model = model()
        model.openStart()
        fun names() = model.start.rows.map { it.app.label }
        val before = names()
        assertTrue("App có sẵn không phải là mới", model.newApps.isEmpty())

        install("Netflix", "Tài liệu", "CapCut")
        assertEquals(listOf("CapCut", "Tài liệu", "Netflix"), model.newNames())
        assertEquals("Hai app mới nhất, còn lại như cũ", before.take(2) + listOf("CapCut", "Tài liệu") + before.subList(2, 7), names())
        assertEquals(listOf(true, true, false), model.start.rows.take(3).map { it.pinned })

        model.pin(Sample.key("CapCut"), PinPlace.Start)
        assertEquals("App mới đã ghim thì không lặp lại", before.take(2) + listOf("CapCut", "Tài liệu", "Netflix"), names().take(5))
        assertEquals(9, names().distinct().size)

        model.open(Sample.key("Tài liệu"))
        model.openStart()
        assertEquals("Mở lần đầu là hết mới", listOf("CapCut", "Netflix"), model.newNames())
        assertFalse("Tài liệu" in names())

        model.change(model.settings.copy(highlightNew = false))
        assertTrue(model.newApps.isEmpty())
        assertFalse("Netflix" in names())
    }

    @Test
    fun `app moi khong doi thu tu trong nhom va khi tim`() {
        val model = model()
        val work = StartGroup.Category(AppCategory.Work)
        fun orders(): List<List<String>> {
            model.openStart()
            return listOf<StartMenuModel.() -> Unit>({ group = work }, { group = StartGroup.All }, { type("t") }).map { show ->
                model.start.show()
                model.start.rows.map { it.app.label }
            }
        }
        val before = orders()
        install("Netflix", "Tài liệu")
        assertEquals(before, orders())
    }

    @Test
    fun `nhom co app moi thi co cham`() {
        val model = model()
        model.openStart()
        val work = StartGroup.Category(AppCategory.Work)
        val play = StartGroup.Category(AppCategory.Fun)
        fun hints() = StartGroup.entries.filter(model.start::hintsNew)
        assertEquals(emptyList<StartGroup>(), hints())
        install("Netflix", "Tài liệu")
        assertEquals(listOf(work, play, StartGroup.All), hints())
        model.start.group = work
        assertEquals("Nhóm đang chọn thì không có chấm", listOf(play, StartGroup.All), hints())
        model.start.group = StartGroup.All
        assertEquals(listOf(work, play), hints())
        model.setCategory(Sample.key("Netflix"), AppCategory.Work)
        assertEquals("Theo danh mục người dùng chọn", listOf(work), hints())
    }

    @Test
    fun `app moi het moi sau bay ngay du launcher van chay`() {
        val model = model()
        install("Netflix")
        time += Duration.ofDays(7).toMillis()
        model.openStart()
        assertEquals(listOf("Netflix"), model.newNames())
        time += 1
        model.openStart()
        assertTrue(model.newApps.isEmpty())
    }

    /** App [name] có thêm một màn hình chính là [className], cài lúc [installed]. */
    private fun extraIcon(name: String, className: String, installed: Long): AppEntry {
        val key = Sample.key(name).copy(className = className)
        return AppEntry(key, "$name $className", AppCategory.Fun, installed)
    }

    @Test
    fun `mo roi thi khong sang lai khi nang cap doi ten man hinh chinh`() {
        val model = model()
        install("Netflix")
        model.open(Sample.key("Netflix"))
        assertTrue(model.newApps.isEmpty())
        val installed = catalog.apps.value!!.first { it.label == "Netflix" }.firstInstallTime
        catalog.apps.value = Sample.apps().filter { it.label != "Netflix" } + extraIcon("Netflix", "Main2", installed)
        settle()
        assertEquals("Main2", model.app(Sample.key("Netflix"))!!.key.className)
        assertTrue(model.newApps.isEmpty())
    }

    @Test
    fun `app co hai icon chi tinh la mot app moi`() {
        val model = model()
        install("Tài liệu", "Netflix")
        val installed = catalog.apps.value!!.first { it.label == "Netflix" }.firstInstallTime
        catalog.apps.value = catalog.apps.value!! + extraIcon("Netflix", "Hai", installed)
        settle()
        model.openStart()
        assertEquals(listOf("Netflix", "Tài liệu"), model.start.rows.map { it.app.label }.subList(2, 4))
        assertFalse(model.start.rows.any { it.app.label == "Netflix Hai" })
        assertEquals(3, model.newApps.size)
        model.open(Sample.key("Netflix"))
        assertEquals("Mở một icon thì cả hai hết sáng", listOf("Tài liệu"), model.newNames())
    }

    @Test
    fun `tat roi bat lai thi app dang sang het sang`() {
        val model = model()
        install("Netflix")
        time += 1000
        model.highlightNew(false)
        assertTrue(model.newApps.isEmpty())
        model.highlightNew(true)
        assertTrue(model.newApps.isEmpty())
        val since = time
        waitFor { runBlocking { store.newAppsSince(0, time) } == since }
        catalog.apps.value = Sample.apps(mapOf("Netflix" to since - 1000, "Tài liệu" to since + 1))
        time += 1000
        settle()
        assertEquals("App cài sau đó vẫn sáng", listOf("Tài liệu"), model.newNames())
        model.highlightNew(true)
        assertEquals("Đang bật sẵn thì không đổi mốc", listOf("Tài liệu"), model.newNames())
    }

    @Test
    fun `moc theo ban sao luu sang may moi thi tinh lai`() {
        runBlocking { store.saveNewAppsSince(500) }
        val me = shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName)
        me.firstInstallTime = time - 1000
        catalog.apps.value = Sample.apps(mapOf("Netflix" to time - 500))
        assertTrue(model().newApps.isEmpty())
    }

    @Test
    fun `app cai truoc lan dau chay thi khong phai la moi`() {
        catalog.apps.value = Sample.apps(mapOf("Netflix" to time - 1))
        assertTrue(model().newApps.isEmpty())
    }

    @Test
    fun `vua mo toi da sau app, khong tinh app da ghim`() {
        val model = model()
        for (app in listOf("Shopee", "Grab", "Be", "Zalo", "Slack", "Chrome", "MB Bank", "Netflix")) {
            time += 1000
            model.open(Sample.key(app))
        }
        assertEquals(listOf("Netflix", "MB Bank", "Slack", "Be", "Grab", "Shopee"), model.recents.map { it.label })
        model.unpin(Sample.key("Chrome"))
        assertEquals(listOf("Netflix", "MB Bank", "Chrome", "Slack", "Be", "Grab"), model.recents.map { it.label })
    }

    @Test
    fun `mo app thi len dau danh sach vua mo`() {
        val model = model()
        assertEquals(Sample.key("Google Maps"), model.recents.first().key)
        time += 1000
        model.openStart()
        model.open(Sample.key("Grab"))
        assertEquals(listOf(Sample.key("Grab")), catalog.launched)
        assertEquals(Sample.key("Grab"), model.recents.first().key)
        assertNull(model.panel)

        catalog.launchWorks = false
        model.open(Sample.key("Slack"))
        assertEquals("Không mở được Slack", model.notice?.text)
        assertFalse(model.recents.first().key == Sample.key("Slack"))
    }

    @Test
    fun `chon app de them vao desktop`() {
        val model = model()
        model.openStart(pick = true)
        model.open(Sample.key("Be"))
        assertTrue(catalog.launched.isEmpty())
        // Desktop đầu đã kín: 7 icon và 4 widget chỉ chừa hai nửa hàng cuối ở cột phải
        val added = model.icon("Be")
        assertEquals(added.id, model.selected)
        assertTrue(model.editing)
        assertTrue(model.layout.items.none { it.id != added.id && it.desktop == added.desktop && it.cell.overlaps(added.cell) })
        assertEquals("Đã thêm Be vào desktop", model.notice?.text)
    }

    @Test
    fun `them widget va gan lai`() {
        val model = model()
        val kind = Sample.Kind.Note
        model.widgetBound(WidgetRequest(kind.key, kind.width, kind.height, itemId = null), 77)
        val added = model.layout.items.first { it.widget?.appWidgetId == 77 }
        assertEquals("Desktop đầu không còn chỗ 2 cột x 3", 20L, added.desktop)
        assertEquals(1, model.desktop.page)

        model.widgetBound(WidgetRequest(kind.key, 2, 3, added.id), 78)
        assertEquals(78, model.layout.items.first { it.id == added.id }.widget?.appWidgetId)
        model.widgetBound(WidgetRequest(kind.key, 2, 3, itemId = 12345), 79)
        assertEquals("Ô đã bị gỡ trong lúc chờ", listOf(79), widgets.deleted)
    }

    /** Bảng thêm widget để launcher đứng đầu, rồi mới tới các app. */
    private fun LauncherModel.builtInChoices() = runBlocking { widgets.owners(geometry.metrics) }.first().choices

    @Test
    fun `them widget Hieu nang khong qua buoc gan cua Android`() {
        val model = model()
        val choices = model.builtInChoices()
        assertEquals(listOf(4 to 4, 2 to 3, 4 to 8), choices.map { it.width to it.height })
        choices.forEach(model::requestWidget)
        val added = model.layout.items.filter { it.widget?.provider?.isBuiltIn == true }
        assertEquals(3, added.size)
        assertTrue(added.all { it.widget?.appWidgetId == null && model.isWidgetReady(it) })
        assertEquals("Hiệu năng", model.labelOf(added.first()))
        assertTrue("Thêm xong thì vào chế độ sắp xếp", model.editing)

        val small = added.first { it.cell.width == 2 }
        model.desktop.jump(model.layout.desktops.size, model.layout.desktops.indexOfFirst { it.id == small.desktop })
        model.resize(small, Edge.Bottom, columns = 0, halfRows = -5)
        model.finishResize()
        assertEquals("Nhỏ nhất là 2 cột, 2 nửa hàng", 2, model.layout.items.first { it.id == small.id }.cell.height)

        model.remove(small.id)
        waitMs(10_000)
        assertTrue("Không có id nào để trả lại cho Android", widgets.deleted.isEmpty())
    }

    @Test
    fun `khoi phuc va doc lai widget Hieu nang`() {
        val model = model()
        model.requestWidget(model.builtInChoices().first())
        val item = model.layout.items.first { it.widget?.provider?.isBuiltIn == true }
        val copy = model.backup()
        model.remove(item.id)
        model.restore(copy)
        assertEquals(item, model.layout.items.first { it.id == item.id })
        assertTrue(model.isWidgetReady(item))
        waitMs(500)
        assertEquals(item, runBlocking { store.layout() }!!.items.first { it.id == item.id })
    }

    @Test
    fun `chi do khi co so dang hien`() {
        val model = model()
        assertFalse(model.showsPerformance)
        model.requestWidget(model.builtInChoices().first())
        assertTrue(model.showsPerformance)
        model.desktop.jump(model.layout.desktops.size, 0)
        assertFalse("Widget ở desktop khác", model.showsPerformance)
        model.openPerformance(Metric.Ram)
        assertTrue(model.showsPerformance)
        model.closePanel()
        assertFalse(model.showsPerformance)
        model.previewingPerformance = true
        assertTrue(model.showsPerformance)
    }

    @Test
    fun `app vua mo trong bang Hieu nang`() {
        // Chrome ghim trên taskbar vẫn có mặt, khác với phần vừa mở của taskbar
        assertEquals(listOf("Google Maps", "Chrome", "Spotify"), model().lastOpened.map { it.label })
    }

    @Test
    fun `doi co widget day o ben duoi`() {
        val model = model()
        val weather = model.layout.items.first { it.id == 1L }
        model.desktop.jump(3, 0)
        model.resize(weather, Edge.Right, columns = -1, halfRows = 0)
        model.finishResize()
        assertEquals(Cell(1, 0, 2, 2), model.layout.items.first { it.id == 1L }.cell)
        model.resize(weather, Edge.Right, columns = -5, halfRows = 0)
        model.finishResize()
        assertEquals("Không nhỏ hơn mức app cho phép", 2, model.layout.items.first { it.id == 1L }.cell.width)
    }

    @Test
    fun `them, doi ten, doi cho va xoa desktop`() {
        val model = model()
        model.desktop.jump(3, 1)
        model.moveDesktop(20, 0)
        assertEquals(listOf(20L, 10L, 30L), model.layout.desktops.map { it.id })
        assertEquals("Vẫn xem đúng desktop cũ", 0, model.desktop.page)
        model.renameDesktop(20, "   ")
        assertEquals("Desktop", model.layout.desktops[0].name)
        model.renameDesktop(20, " Một cái tên quá dài để vừa ")
        assertEquals(18, model.layout.desktops[0].name.length)

        val before = model.layout
        model.removeDesktop(20)
        assertEquals(listOf(10L, 30L), model.layout.desktops.map { it.id })
        assertTrue(model.layout.items.none { it.desktop == 20L })
        model.undo()
        assertEquals(before.desktops, model.layout.desktops)
        assertEquals(before.items.toSet(), model.layout.items.toSet())

        repeat(20) { model.addDesktop() }
        assertEquals(9, model.layout.desktops.size)
        model.layout.desktops.forEach { model.removeDesktop(it.id) }
        assertEquals("Luôn còn một desktop", 1, model.layout.desktops.size)
    }

    @Test
    fun `chon desktop mac dinh`() {
        val model = model()
        assertEquals("Chưa chọn thì là desktop đầu", 0, model.layout.homeIndex)
        model.setHome(30)
        assertEquals("Nút Home giờ sẽ mở desktop Giải trí", model.notice!!.text)
        assertEquals("Chọn thì chưa chuyển trang", 0, model.desktop.page)
        model.home()
        assertEquals(2, model.desktop.page)

        // Đổi chỗ thì vẫn là desktop đó
        model.moveDesktop(30, 0)
        model.desktop.jump(3, 2)
        model.home()
        assertEquals(0, model.desktop.page)
        model.moveDesktop(30, 1)
        settle()
        assertEquals("Khởi động lại thì mở desktop mặc định", 1, model(null).desktop.page)

        // Xóa thì về desktop đầu, hoàn tác thì trở lại
        model.removeDesktop(30)
        assertNull(model.layout.home)
        model.undo()
        assertEquals(30L, model.layout.home)
        model.removeDesktop(30)
        model.setHome(20)
        assertEquals(20L, model.layout.home)

        val copy = model.backup()
        model.setHome(10)
        model.restore(copy)
        assertEquals(20L, model.layout.home)
        assertEquals(1, model.desktop.page)
    }

    /** Kéo [items] tới giữa ô [target] rồi giữ yên ở đó. Ô đầu tiên trong [items] là ô được nắm. */
    private fun LauncherModel.gather(target: DesktopItem, vararg items: DesktopItem) {
        if (items.size > 1) {
            startEditing(items.first().id)
            items.drop(1).forEach { toggleSelected(it.id) }
        }
        startLift(items.first().id, geometry.bounds(items.first()).center)
        moveLift(geometry.bounds(target).center)
        offerFolder()
        dropLift()
    }

    private fun LauncherModel.folder() = layout.items.single { it.folder != null }

    private fun apps(vararg names: String) = names.map { ItemContent.App(Sample.key(it)) }

    @Test
    fun `giu yen tren icon khac thi gom vao thu muc`() {
        val model = model()
        val before = model.layout
        val phone = model.icon("Điện thoại")
        val camera = model.icon("Máy ảnh")
        model.startLift(phone.id, geometry.bounds(phone).center)
        model.moveLift(geometry.bounds(camera).center)
        assertEquals("Chưa giữ đủ lâu thì vẫn là đổi chỗ", DropZone.Grid, model.dropZone)
        model.offerFolder()
        assertEquals(DropZone.Folder, model.dropZone)
        assertEquals(listOf(camera), model.dropTargets)
        assertEquals("Ô dưới ngón tay trở về chỗ cũ", before.items, model.visibleItems)
        model.moveLift(geometry.bounds(camera).center + Offset(3f, 3f))
        assertEquals("Nhích một chút thì vẫn là thư mục", DropZone.Folder, model.dropZone)
        model.moveLift(geometry.bounds(model.icon("MB Bank")).center)
        assertEquals("Sang ô khác thì lại đổi chỗ", DropZone.Grid, model.dropZone)
        model.moveLift(geometry.bounds(camera).center)
        model.offerFolder()
        model.dropLift()

        val folder = model.folder()
        assertEquals(camera.copy(content = ItemContent.Folder("Thư mục", apps("Máy ảnh", "Điện thoại"))), folder)
        assertEquals(before.items.size - 1, model.layout.items.size)
        settle()
        assertEquals(model.layout.items.toSet(), runBlocking { store.layout() }!!.items.toSet())
        model.undo()
        assertEquals(before, model.layout)
        assertFalse("Chỉ lùi một bước", model.canUndoEdit)
    }

    @Test
    fun `them nhieu o vao thu muc va hoan tac sau khi sap xep xong`() {
        val model = model()
        model.gather(model.icon("Máy ảnh"), model.icon("Điện thoại"))
        val before = model.layout
        model.gather(model.folder(), model.icon("MB Bank"), model.icon("Gmail"))
        assertEquals("Đã đưa 2 mục vào Thư mục", model.notice!!.text)
        assertEquals(apps("Máy ảnh", "Điện thoại", "MB Bank", "Gmail"), model.folder().contents)
        model.stopEditing()
        model.undo()
        assertEquals(before.items.toSet(), model.layout.items.toSet())

        // Icon của app đã có trong thư mục thì chỉ mất icon ngoài desktop
        model.addApp(Sample.key("Máy ảnh"))
        model.desktop.jump(3, 0)
        val extra = model.icon("Máy ảnh")
        model.gather(model.folder(), extra.takeIf { it.desktop == 10L } ?: return)
        assertEquals(apps("Máy ảnh", "Điện thoại"), model.folder().contents)
    }

    @Test
    fun `widget, thu muc va icon trung nhau thi khong gom`() {
        val model = model()
        fun offered(target: DesktopItem, item: DesktopItem): Boolean {
            model.startLift(item.id, geometry.bounds(item).center)
            model.moveLift(geometry.bounds(target).center)
            model.offerFolder()
            return (model.dropZone == DropZone.Folder).also { model.cancelLift() }
        }
        val weather = model.layout.items.first { it.id == 1L }
        assertFalse(offered(weather, model.icon("Gmail")))
        assertFalse(offered(model.icon("Gmail"), weather))
        assertFalse("Chính nó", offered(model.icon("Gmail"), model.icon("Gmail")))
        model.gather(model.icon("Máy ảnh"), model.icon("Điện thoại"))
        assertFalse("Thư mục không lồng nhau", offered(model.icon("Gmail"), model.folder()))
        assertTrue(offered(model.folder(), model.icon("Gmail")))
    }

    @Test
    fun `mo thu muc, doi ten va mo app ben trong`() {
        val model = model()
        model.gather(model.icon("Máy ảnh"), model.icon("Điện thoại"))
        model.stopEditing()
        badges.set("Máy ảnh" to 2, "Điện thoại" to 3)
        assertEquals(5, model.badge(model.folder()))

        model.open(model.folder())
        assertEquals(model.folder(), model.openFolder)
        model.startFolderName()
        model.typeFolderName("Bỏ đi")
        model.back()
        assertNull(model.folderName)
        assertEquals("Back bỏ tên đang gõ", "Thư mục", model.openFolder!!.folder!!.name)
        model.startFolderName()
        model.typeFolderName("  Hay dùng  ")
        model.closeFolder()
        assertEquals("Đóng thì vẫn lưu", "Hay dùng", model.labelOf(model.folder()))
        model.openFolder(model.folder().id, renaming = true)
        model.typeFolderName(" ")
        model.finishFolderName()
        assertEquals("Thư mục", model.labelOf(model.folder()))

        model.back()
        assertNull(model.openFolder)
        model.open(model.folder())
        model.desktop.jump(3, 1)
        model.home()
        assertNull("Home đóng thư mục trước", model.openFolder)
        assertEquals(1, model.desktop.page)
        model.open(model.folder())
        model.open(model.folder().contents.first())
        assertEquals(listOf(Sample.key("Máy ảnh")), catalog.launched)
        assertNull(model.openFolder)
        model.open(model.folder())
        model.openSort(Sample.key("Máy ảnh"))
        assertNull("Thư mục không che bảng xếp danh mục", model.openFolder)
    }

    @Test
    fun `dua app ra khoi thu muc`() {
        val model = model()
        model.gather(model.icon("Máy ảnh"), model.icon("Điện thoại"), model.icon("Gmail"))
        model.stopEditing()
        val (camera, phone, mail) = apps("Máy ảnh", "Điện thoại", "Gmail")
        val before = model.layout
        val id = model.folder().id
        model.open(model.folder())
        model.takeOut(FolderEntry(id, phone))
        assertEquals(listOf(camera, mail), model.folder().contents)
        val out = model.icon("Điện thoại")
        assertEquals("Chỗ trống gần thư mục nhất", 10L to Cell(0, 0, 1, 2), out.desktop to out.cell)
        assertEquals(out.id, model.selected)
        assertNull(model.openFolder)
        model.undoEdit()
        assertEquals(before, model.layout)
        model.stopEditing()

        // Còn một app thì thành icon thường, hoàn tác thì lại là thư mục nhưng không tự mở
        model.open(model.folder())
        model.removeEntry(FolderEntry(id, camera))
        assertEquals("Đã gỡ Máy ảnh", model.notice!!.text)
        assertEquals(listOf(phone, mail), model.openFolder!!.contents)
        val two = model.layout
        model.removeEntry(FolderEntry(id, phone))
        assertEquals(mail, model.layout.items.first { it.id == id }.content)
        assertNull(model.openFolder)
        model.undo()
        assertEquals(two, model.layout)
        assertNull(model.openFolder)
    }

    /** Nhấc [name] từ thư mục đang mở rồi kéo ra ngoài tới [to]. */
    private fun LauncherModel.pull(name: String, to: Offset) {
        open(folder())
        startEntryLift(FolderEntry(folder().id, apps(name).single()))
        pullEntry(to, to - Offset(50f, 50f))
    }

    @Test
    fun `doi cho trong thu muc`() {
        val model = model()
        model.gather(model.icon("Máy ảnh"), model.icon("Điện thoại"), model.icon("Gmail"))
        model.stopEditing()
        val (camera, phone, mail) = apps("Máy ảnh", "Điện thoại", "Gmail")
        val before = model.layout
        val id = model.folder().id
        model.startEntryLift(FolderEntry(id, camera))
        assertNull("Thư mục chưa mở", model.entryLift)

        model.open(model.folder())
        model.startEntryLift(FolderEntry(id, camera))
        assertFalse(model.moveEntryLift(0))
        assertTrue(model.moveEntryLift(2))
        assertEquals(listOf(phone, mail, camera), model.entryLift!!.order)
        assertEquals("Chưa thả thì chưa lưu", before, model.layout)
        model.back()
        assertNull("Back bỏ lượt kéo trước", model.entryLift)
        assertNotNull(model.openFolder)
        assertEquals(before, model.layout)

        model.startEntryLift(FolderEntry(id, camera))
        model.moveEntryLift(1)
        model.dropEntryLift()
        assertEquals(listOf(phone, camera, mail), model.openFolder!!.contents)
        model.moveEntry(FolderEntry(id, mail), 0)
        assertEquals(listOf(mail, phone, camera), model.openFolder!!.contents)
        assertEquals("Thư mục", model.labelOf(model.folder()))

        // App bị gỡ khỏi máy giữa chừng thì thứ tự đang kéo không còn đúng
        model.startEntryLift(FolderEntry(id, mail))
        model.moveEntryLift(2)
        catalog.apps.value = catalog.apps.value!!.filter { it.label != "Điện thoại" }
        settle()
        model.dropEntryLift()
        assertEquals(listOf(mail, camera), model.folder().contents)
    }

    @Test
    fun `keo app tu thu muc ra desktop`() {
        val model = model()
        model.gather(model.icon("Máy ảnh"), model.icon("Điện thoại"), model.icon("Gmail"))
        model.stopEditing()
        val (camera, phone, mail) = apps("Máy ảnh", "Điện thoại", "Gmail")
        val before = model.layout
        val folder = model.folder()
        val free = geometry.bounds(folder.copy(cell = Cell(0, 0, 1, 2))).center

        model.pull("Điện thoại", free)
        assertNull(model.openFolder)
        assertTrue(model.isPulling)
        assertTrue(model.canPinLifted)
        assertEquals(Cell(0, 0, 1, 2), model.dropTargets.single().cell)
        assertEquals("Chưa thả thì chưa lưu", before, model.layout)
        model.back()
        assertFalse(model.isPulling)
        assertEquals(before, model.layout)
        assertEquals(before.items, model.visibleItems)
        assertTrue(model.selection.isEmpty())
        assertFalse(model.canUndoEdit)

        model.pull("Điện thoại", free)
        model.dropLift()
        assertEquals(listOf(camera, mail), model.folder().contents)
        val out = model.icon("Điện thoại")
        assertEquals(10L to Cell(0, 0, 1, 2), out.desktop to out.cell)
        assertEquals(out.id, model.selected)
        model.undoEdit()
        assertEquals("Một bước là về như cũ", before, model.layout)
        assertFalse(model.canUndoEdit)

        // Thả vào vùng gỡ thì gỡ khỏi thư mục, thả vào vùng ghim thì vẫn ở trong thư mục
        val bar = geometry.screen.height - 10f
        model.pull("Điện thoại", Offset(geometry.screen.width - 10f, bar))
        assertEquals(DropZone.Remove, model.dropZone)
        model.dropLift()
        assertEquals(listOf(camera, mail), model.folder().contents)
        assertEquals("Đã gỡ Điện thoại", model.notice!!.text)
        model.undo()
        assertEquals(before, model.layout)
        model.pull("Máy ảnh", Offset(10f, bar))
        assertEquals(DropZone.Pin, model.dropZone)
        model.dropLift()
        assertEquals(before.items, model.layout.items)
        assertEquals(listOf(camera, phone, mail), model.folder().contents)
    }

    @Test
    fun `keo app tu thu muc nay sang thu muc khac`() {
        val model = model()
        model.gather(model.icon("Máy ảnh"), model.icon("Điện thoại"))
        model.openFolder(model.folder().id, renaming = true)
        model.typeFolderName("Hay dùng")
        model.closeFolder()
        model.stopEditing()
        model.dismissNotice()
        val before = model.layout
        val source = model.folder()

        // Thư mục tạm thành icon, thả lại vào đó thì vẫn là thư mục cũ
        model.pull("Điện thoại", geometry.bounds(source).center)
        assertTrue(model.visibleItems.none { it.folder != null })
        model.offerFolder()
        assertEquals(DropZone.Folder, model.dropZone)
        model.dropLift()
        assertEquals(before, model.layout)
        assertFalse(model.canUndoEdit)
        assertNull(model.notice)

        val mail = model.icon("Gmail")
        model.pull("Điện thoại", geometry.bounds(mail).center)
        model.offerFolder()
        model.dropLift()
        assertEquals(apps("Gmail", "Điện thoại"), model.folder().contents)
        assertEquals(mail.id, model.folder().id)
        assertEquals(apps("Máy ảnh").single(), model.layout.items.first { it.id == source.id }.content)
        assertEquals("Đã tạo thư mục. Mở ra rồi chạm vào tên để đổi tên", model.notice!!.text)
        // Xong việc sắp xếp thì không còn lùi từng bước, nút trên thông báo vẫn trả app về thư mục cũ
        model.stopEditing()
        model.undo()
        assertEquals(before, model.layout)
    }

    @Test
    fun `keo app tu thu muc len icon o goc dau roi nhich ra thi khong de len nhau`() {
        val model = model()
        model.gather(model.icon("Máy ảnh"), model.icon("Gmail"))
        model.stopEditing()
        val phone = model.icon("Điện thoại")
        assertEquals(Cell(0, 0, 1, 2), phone.cell)
        val bounds = geometry.bounds(phone)
        model.pull("Gmail", bounds.center)
        model.offerFolder()
        assertEquals(DropZone.Folder, model.dropZone)
        // Ra khỏi icon một chút, nhưng ô gần nhất vẫn là ô đó
        model.moveLift(Offset(bounds.center.x, bounds.top - 2f))
        assertEquals(DropZone.Grid, model.dropZone)
        model.dropLift()
        val items = model.layout.itemsOn(10)
        val cells = items.map { it.cell }
        assertTrue("$cells", cells.indices.all { i -> cells.drop(i + 1).none(cells[i]::overlaps) })
        assertEquals(Cell(0, 0, 1, 2), items.single { it.app == Sample.key("Gmail") }.cell)
    }

    @Test
    fun `hoan tac tao thu muc sau khi da keo app ra thi khong thua icon`() {
        val model = model()
        model.gather(model.icon("Máy ảnh"), model.icon("Điện thoại"), model.icon("Gmail"))
        model.stopEditing()
        model.pull("Điện thoại", geometry.bounds(model.folder().copy(cell = Cell(0, 0, 1, 2))).center)
        model.dropLift()
        val out = model.icon("Điện thoại")
        assertEquals("Đã tạo thư mục. Mở ra rồi chạm vào tên để đổi tên", model.notice!!.text)
        model.undo()
        assertEquals("Chỉ trả lại app còn trong thư mục", listOf(out), model.layout.items.filter { it.app == out.app })
        assertTrue(model.layout.items.none { it.folder != null })
        model.icon("Gmail")
    }

    @Test
    fun `mo bang hoac xem tat ca desktop thi dong thu muc`() {
        val model = model()
        model.gather(model.icon("Máy ảnh"), model.icon("Gmail"))
        model.stopEditing()
        val ways = listOf<LauncherModel.() -> Unit>(
            { openStart() }, { openWidgets() }, { openSettings() }, { openPerformance(Metric.Cpu) }, { toggleOverview() },
        )
        ways.forEachIndexed { index, open ->
            model.open(model.folder())
            assertNotNull(model.openFolder)
            model.open()
            assertNull("Cách thứ $index", model.openFolder)
            model.home()
        }
    }

    @Test
    fun `go app khoi may thi thu muc cung bo app do`() {
        val model = model()
        model.gather(model.icon("Máy ảnh"), model.icon("Điện thoại"), model.icon("Gmail"))
        model.stopEditing()
        val id = model.folder().id
        fun uninstall(name: String) {
            catalog.apps.value = catalog.apps.value!!.filter { it.label != name }
            settle()
        }
        uninstall("Điện thoại")
        assertEquals(apps("Máy ảnh", "Gmail"), model.folder().contents)
        uninstall("Máy ảnh")
        assertEquals(apps("Gmail").single(), model.layout.items.first { it.id == id }.content)
    }

    @Test
    fun `loi tat trong thu muc van con ghim toi khi go han`() {
        val model = model()
        val key = Sample.shortcut("Chrome", "passwords")
        model.remove(model.icon("Máy ảnh").id)
        assertTrue(model.addShortcut(key, "Mật khẩu"))
        val shortcut = model.layout.items.first { it.shortcut != null }
        model.gather(model.icon("Điện thoại"), shortcut)
        model.stopEditing()
        waitMs(8000)
        assertTrue(key in catalog.pinnedShortcuts.value)
        assertTrue("Khởi động lại thì vẫn giữ", key in model(null).let { catalog.pinnedShortcuts.value })
        model.removeEntry(FolderEntry(model.folder().id, shortcut.content))
        assertTrue("Còn hoàn tác được", key in catalog.pinnedShortcuts.value)
        waitMs(8000)
        assertFalse(key in catalog.pinnedShortcuts.value)
    }

    @Test
    fun `go app khoi may thi icon va ghim bien mat`() {
        val model = model()
        catalog.apps.value = catalog.apps.value!!.filter { it.label != "YouTube" && it.label != "Chrome" }
        settle()
        assertTrue(model.layout.items.none { it.app == Sample.key("YouTube") })
        assertEquals(listOf(Sample.key("Zalo")), model.layout.pins)
        assertEquals(listOf(Sample.key("Spotify")), model.layout.startPins)
    }

    @Test
    fun `khoi phuc bo cuc`() {
        val model = model()
        val copy = model.backup()
        val before = model.layout
        model.removeDesktop(10)
        widgets.bound -= 5
        model.restore(copy)
        assertEquals(before.desktops, model.layout.desktops)
        assertNull("Widget không còn thì chờ gắn lại", model.layout.items.first { it.id == 5L }.widget?.appWidgetId)
        assertEquals(6, model.layout.items.first { it.id == 6L }.widget?.appWidgetId)
        model.undo()
        assertEquals(2, model.layout.desktops.size)
        model.restore("không phải JSON")
        assertEquals("File này không phải bản sao bố cục", model.notice?.text)
        assertEquals(2, model.layout.desktops.size)
        assertNotNull(Backup.read(copy))
    }

    @Test
    fun `Back dong tung lop, Home dong het roi ve desktop dau`() {
        val model = model()
        model.openStart(pick = true)
        model.holdApp(Sample.key("Zalo"), Offset.Zero)
        model.back()
        assertNull(model.holdMenu)
        assertNotNull(model.panel)
        model.back()
        assertNull(model.panel)
        model.back()

        model.desktop.jump(3, 2)
        model.toggleOverview()
        model.home()
        assertFalse(model.overview)
        assertEquals("Còn thứ đang mở thì chưa về desktop đầu", 2, model.desktop.page)
        model.home()
        assertEquals(0, model.desktop.page)
    }

    @Test
    fun `tim va doi danh muc`() {
        val model = model()
        model.openStart()
        model.start.tapLetter('m')
        assertEquals("Máy ảnh", model.start.rows.first().app.label)
        model.start.tapLetter('t')
        assertEquals(listOf("Máy tính"), model.start.rows.map { it.app.label })
        assertTrue("Mặc định không tự mở", catalog.launched.isEmpty())
        model.start.openBest()
        assertEquals(listOf(Sample.key("Máy tính")), catalog.launched)

        model.change(model.settings.copy(autoOpen = true))
        model.openStart()
        model.start.type("mt")
        assertEquals("Gõ thì không tự mở", 1, catalog.launched.size)
        model.start.type("")
        model.start.tapLetter('m')
        model.start.tapLetter('t')
        assertEquals(2, catalog.launched.size)

        model.setCategory(Sample.key("Zalo"), AppCategory.Work)
        assertEquals("Zalo vào nhóm Công việc", model.notice?.text)
        model.openStart()
        model.start.group = StartGroup.Category(AppCategory.Work)
        assertTrue(model.start.rows.any { it.app.label == "Zalo" })
        waitFor { runBlocking { store.usages() }.first { it.key == Sample.key("Zalo") }.category == AppCategory.Work }
    }

    @Test
    fun `muc hay dung giam dan theo thoi gian`() {
        val model = model()
        val before = model.usageLevels().getValue(Sample.key("Zalo"))
        assertEquals(9.0, before, 1e-3)
        time += Duration.ofDays(70).toMillis()
        assertTrue(model.usageLevels().getValue(Sample.key("Zalo")) < 1)
    }
}
