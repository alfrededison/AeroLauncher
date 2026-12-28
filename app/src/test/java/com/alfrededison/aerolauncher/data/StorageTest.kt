package com.alfrededison.aerolauncher.data

import androidx.compose.ui.graphics.Color
import com.alfrededison.aerolauncher.Sample
import com.alfrededison.aerolauncher.design.TaskbarSize
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.layout.ItemContent
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
        assertEquals(Sample.layout.items.toSet(), saved.items.toSet())

        val changed = Sample.layout.copy(
            desktops = Sample.layout.desktops.reversed(),
            items = Sample.layout.items.drop(3),
            pins = Sample.layout.pins.reversed(),
        )
        store.saveLayout(changed)
        assertEquals(changed.desktops, store.layout()!!.desktops)
        assertEquals(changed.pins, store.layout()!!.pins)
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
            showLabels = false,
            showBadges = false,
        )
        store.saveSettings(settings)
        assertEquals(settings, store.settings())
        assertTrue(store.takeFirstRun())
        assertFalse(store.takeFirstRun())

        val usage = AppUsage(Sample.key("Zalo"), 3.5, 1234, AppCategory.Work)
        store.saveUsage(usage.copy(score = 1.0, category = null))
        store.saveUsage(usage)
        assertEquals(listOf(usage), store.usages())
    }

    @Test
    fun `sao luu roi khoi phuc`() {
        val unbound = Sample.layout.items.last().copy(id = 999, content = ItemContent.Widget(Sample.Kind.Battery.key, null))
        val layout = Sample.layout.copy(items = Sample.layout.items + unbound)
        assertEquals(layout, Backup.read(Backup.write(layout)))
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
