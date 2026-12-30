package com.alfrededison.aerolauncher.model

import androidx.compose.ui.geometry.Offset
import com.alfrededison.aerolauncher.FakeBadges
import com.alfrededison.aerolauncher.FakeCatalog
import com.alfrededison.aerolauncher.FakePerf
import com.alfrededison.aerolauncher.FakeWidgets
import com.alfrededison.aerolauncher.Sample
import com.alfrededison.aerolauncher.data.AppCategory
import com.alfrededison.aerolauncher.data.AppUsage
import com.alfrededison.aerolauncher.history.NotificationHistory
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.perf.Performance
import com.alfrededison.aerolauncher.perf.SessionRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper.idleMainLooper

/** Bảng sắp xếp danh mục. Be, Claude và Vietmap không đoán được, riêng Vietmap người dùng đã tự chọn. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "vi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SortModelTest {
    private val context = RuntimeEnvironment.getApplication()
    private val files = CoroutineScope(Dispatchers.IO)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val store = Sample.store(context, files)
    private val catalog = FakeCatalog()
    private lateinit var model: LauncherModel
    private val sort get() = model.sort

    @Before
    fun setUp() {
        catalog.apps.value = Sample.apps(unsure = listOf("Be", "Claude", "Vietmap"))
        val vietmap = Sample.key("Vietmap")
        runBlocking {
            store.saveLayout(Sample.layout)
            // Be chưa có dòng nào trong lịch sử
            store.saveUsages(
                Sample.usages(TIME).filter { it.key != Sample.key("Be") }
                    .map { if (it.key == vietmap) it.copy(category = AppCategory.Travel) else it },
            )
        }
        val perf = FakePerf()
        val recorder = SessionRecorder(perf, flowOf(true), scope) { TIME }
        val history = NotificationHistory(Sample.historyDao(context), store, scope) { TIME }
        model = LauncherModel(context, catalog, FakeWidgets(), FakeBadges(), history, store, scope, Performance(perf), recorder) { TIME }
        waitFor { model.ready }
        model.openSort()
    }

    @After
    fun tearDown() {
        scope.cancel()
        files.cancel()
    }

    private fun waitFor(done: () -> Boolean) {
        repeat(400) { _ ->
            if (done()) return
            idleMainLooper()
            Thread.sleep(5)
        }
        assertTrue(done())
    }

    private fun app(name: String) = model.app(Sample.key(name))!!

    private fun names(group: AppCategory?) = sort.appsIn(group).map { it.label }

    private fun drop(name: String, on: AppCategory?) {
        sort.startLift(app(name), Offset.Zero)
        sort.moveLift(Offset.Zero, on)
        sort.dropLift()
    }

    private fun saved(): Map<AppKey, AppUsage> = runBlocking { store.usages() }.associateBy { it.key }

    @Test
    fun `app chua ro chi nam o o Chua ro`() {
        assertEquals(Panel.Sort, model.panel)
        assertNull(sort.group)
        assertEquals("Vietmap đã tự chọn nên không còn là chưa rõ", listOf("Be", "Claude"), names(null))
        assertTrue("Claude" !in names(AppCategory.Tool))
        assertEquals(model.apps.size, SortModel.groups.sumOf { sort.appsIn(it).size })

        // Menu Start không đổi: app chưa rõ vẫn nằm trong Công cụ
        assertEquals(AppCategory.Tool, model.categoryOf(app("Claude")))
        model.openStart()
        model.start.group = StartGroup.Category(AppCategory.Tool)
        assertTrue(model.start.rows.map { it.app.label }.containsAll(listOf("Be", "Claude")))
    }

    @Test
    fun `keo vao Cong cu la da xep xong`() {
        drop("Claude", AppCategory.Tool)
        assertEquals(listOf("Be"), names(null))
        assertTrue("Claude" in names(AppCategory.Tool))
        assertEquals(1, sort.lastMove!!.before.size)
    }

    @Test
    fun `chuyen nhieu app roi hoan tac ve dung gia tri cu`() {
        waitFor { saved().isNotEmpty() }
        val before = saved()
        // Trong Đi lại: Vietmap tự chọn, còn Grab do launcher đoán
        sort.tapGroup(AppCategory.Travel)
        sort.toggle(app("Grab"))
        drop("Vietmap", AppCategory.Work)
        assertEquals(emptyList<String>(), sort.selected.map { it.label })
        assertTrue(names(AppCategory.Work).containsAll(listOf("Grab", "Vietmap")))
        waitFor { saved().getValue(Sample.key("Grab")).category == AppCategory.Work }
        assertEquals("Ghi cùng một lượt", AppCategory.Work, saved().getValue(Sample.key("Vietmap")).category)
        assertEquals("Lịch sử mở app giữ nguyên", before.getValue(Sample.key("Grab")).score, saved().getValue(Sample.key("Grab")).score, 0.0)

        sort.undo()
        assertNull(sort.lastMove)
        assertTrue(names(AppCategory.Travel).containsAll(listOf("Grab", "Vietmap")))
        waitFor { saved() == before }
        assertNull(saved().getValue(Sample.key("Grab")).category)
        assertEquals(AppCategory.Travel, saved().getValue(Sample.key("Vietmap")).category)
    }

    @Test
    fun `hoan tac tra app ve Chua ro, ke ca khi bam ngay`() {
        sort.toggleAll()
        drop("Be", AppCategory.Travel)
        assertEquals(emptyList<String>(), names(null))
        sort.undo()
        assertEquals(listOf("Be", "Claude"), names(null))
        waitFor { Sample.key("Be") in saved() }
        idleMainLooper()
        waitFor { saved().getValue(Sample.key("Be")).category == null }
        assertNull(saved().getValue(Sample.key("Claude")).category)
    }

    @Test
    fun `hoan tac khong de len danh muc vua doi o cho khac`() {
        sort.toggleAll()
        drop("Be", AppCategory.Travel)
        model.setCategory(Sample.key("Claude"), AppCategory.Work)
        sort.undo()
        assertEquals(listOf("Be"), names(null))
        assertTrue("Claude" in names(AppCategory.Work))
    }

    @Test
    fun `nut Hoan tac con toi khi chon app khac, xem nhom khac hoac dong bang`() {
        fun move() {
            drop("Be", AppCategory.Travel)
            assertNotNull(sort.lastMove)
        }
        move()
        sort.tapGroup(null)
        assertNotNull("Chạm lại nhóm đang xem thì vẫn còn", sort.lastMove)
        sort.toggle(app("Claude"))
        assertNull(sort.lastMove)
        sort.tapGroup(AppCategory.Tool)
        assertNull("Đang chọn thì chỉ bỏ chọn", sort.group)

        model.setCategory(Sample.key("Be"), AppCategory.Tool)
        sort.tapGroup(AppCategory.Tool)
        move()
        sort.tapGroup(null)
        assertNull(sort.lastMove)

        sort.tapGroup(AppCategory.Travel)
        drop("Be", AppCategory.Tool)
        model.closePanel()
        model.openSort()
        assertNull(sort.lastMove)
    }

    @Test
    fun `tha ngoai nhom thi giu nguyen lua chon`() {
        sort.toggle(app("Be"))
        for (target in listOf(null, sort.group)) {
            drop("Claude", target)
            assertEquals(listOf("Be", "Claude"), sort.selected.map { it.label })
            assertNull(sort.lastMove)
        }
    }

    @Test
    fun `app bi go trong luc chon thi khong tinh nua`() {
        sort.toggleAll()
        catalog.apps.value = catalog.apps.value!!.filter { it.label != "Be" }
        idleMainLooper()
        assertEquals(listOf("Claude"), sort.selected.map { it.label })
        drop("Claude", AppCategory.Work)
        assertEquals(setOf(Sample.key("Claude")), sort.lastMove!!.before.keys)
    }

    @Test
    fun `doi ten nhom dang xem`() {
        sort.startRename()
        assertNull("Ô Chưa rõ không đổi tên được", sort.newName)

        sort.tapGroup(AppCategory.Work)
        sort.startRename()
        assertEquals("Công việc", sort.newName)
        sort.typeName("  Cơ quan ")
        sort.finishRename()
        assertNull(sort.newName)
        assertEquals("Cơ quan", model.nameOf(AppCategory.Work))

        for (name in listOf("   ", "Công việc")) {
            model.renameCategory(AppCategory.Work, "Cơ quan")
            model.renameCategory(AppCategory.Work, name)
            assertEquals("Về tên gốc, để tên vẫn theo ngôn ngữ", emptyMap<AppCategory, String>(), model.settings.categoryNames)
        }
        assertEquals("Công việc", model.nameOf(AppCategory.Work))
    }

    @Test
    fun `lam viec khac thi luu ten dang go, Back thi bo`() {
        fun rename(name: String) {
            sort.tapGroup(AppCategory.Tool)
            sort.startRename()
            sort.typeName(name)
        }
        rename("Một")
        sort.tapGroup(AppCategory.Work)
        assertEquals("Lưu cho nhóm cũ", mapOf(AppCategory.Tool to "Một"), model.settings.categoryNames)
        rename("Hai")
        sort.toggle(sort.apps.first())
        assertEquals("Hai", model.nameOf(AppCategory.Tool))
        sort.toggleAll()
        rename("Ba")
        sort.toggleAll()
        assertEquals("Ba", model.nameOf(AppCategory.Tool))
        sort.toggleAll()

        drop(sort.apps.first().label, AppCategory.Work)
        rename("Bốn")
        sort.undo()
        assertNull(sort.newName)
        assertEquals("Bốn", model.nameOf(AppCategory.Tool))

        rename("Năm")
        model.back()
        assertNull(sort.newName)
        assertEquals("Bốn", model.nameOf(AppCategory.Tool))
        assertEquals("Back chỉ bỏ đổi tên, chưa đóng bảng", Panel.Sort, model.panel)
    }

    private companion object {
        const val TIME = 1_000_000L
    }
}
