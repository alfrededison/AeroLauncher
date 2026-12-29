package com.alfrededison.aerolauncher.apps

import java.time.Duration
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewAppTest {
    private val since = 1_000_000_000L
    private val installed = since + 5_000
    private val week = Duration.ofDays(7).toMillis()

    private fun isNew(installed: Long = this.installed, lastOpened: Long = 0, now: Long = installed + 1_000) =
        isNewApp(installed, lastOpened, since, now)

    @Test
    fun `du ca ba dieu kien thi la moi`() = assertTrue(isNew())

    @Test
    fun `chi tinh app cai sau lan dau chay ban co tinh nang nay`() {
        assertFalse("Có sẵn từ trước", isNew(installed = since - 1))
        assertFalse(isNew(installed = since))
        assertTrue(isNew(installed = since + 1))
        assertFalse("Hệ thống không cho biết giờ cài", isNew(installed = 0))
    }

    @Test
    fun `qua bay ngay thi het moi`() {
        assertTrue(isNew(now = installed + week))
        assertFalse(isNew(now = installed + week + 1))
    }

    @Test
    fun `mo tu launcher ke tu luc cai thi het moi`() {
        assertFalse(isNew(lastOpened = installed + 1))
        assertFalse(isNew(lastOpened = installed))
        assertTrue("Lần mở của bản cài trước, app đã gỡ rồi cài lại", isNew(lastOpened = installed - 1))
    }

    @Test
    fun `gio cai nam o tuong lai thi khong tinh`() = assertFalse(isNew(now = installed - 1))
}
