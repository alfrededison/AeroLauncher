package com.alfrededison.aerolauncher

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.alfrededison.aerolauncher.data.Backup
import com.alfrededison.aerolauncher.model.SettingsTab
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** Màn hình chọn file và ảnh của hệ thống: đổi tab hay đóng cài đặt trong lúc chờ cũng không mất kết quả. */
class SystemPickersTest : AeroScreenBase() {
    private val started get() = shadowOf(compose.activity).nextStartedActivityForResult
    private val file by lazy { File(compose.activity.filesDir, "chon.json") }

    private fun show(tab: SettingsTab) {
        compose.runOnUiThread {
            model.openSettings()
            model.settingsTab = tab
        }
        compose.waitForIdle()
    }

    /** Chờ bảng gỡ hẳn khỏi màn hình. */
    private fun close() {
        compose.runOnUiThread { model.closePanel() }
        compose.waitForIdle()
    }

    private fun button(name: String) = compose.onNode(hasText(name) and hasClickAction()).performScrollTo()

    private fun assertWaiting(name: String, waiting: Boolean) = button(name).assert(
        if (waiting) SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Đang mở…")
        else SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription),
    ).let {}

    private fun answer(request: Intent, uri: Uri?) {
        compose.runOnUiThread {
            val result = if (uri == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
            shadowOf(compose.activity).receiveResult(request, result, uri?.let { Intent().setData(it) })
        }
        compose.waitForIdle()
    }

    @Test
    fun `sao luu roi doi tab hay dong cai dat van ghi duoc file`() {
        for (leave in listOf(::close, { show(SettingsTab.Look) })) {
            show(SettingsTab.Desktop)
            button("Sao lưu").performClick()
            val request = started.intent
            leave()
            file.delete()
            answer(request, Uri.fromFile(file))
            waitFor { model.notice != null }
            assertEquals(model.layout, Backup.read(file.readText()))
            compose.runOnUiThread { model.dismissNotice() }
        }
    }

    @Test
    fun `khoi phuc roi dong cai dat van doi bo cuc`() {
        val saved = model.layout
        file.writeText(model.backup())
        compose.runOnUiThread { model.renameDesktop(10, "Khác") }
        assertNotEquals(saved, model.layout)
        show(SettingsTab.Desktop)
        button("Khôi phục").performClick()
        val request = started.intent
        close()
        answer(request, Uri.fromFile(file))
        waitFor { model.layout == saved }
    }

    @Test
    fun `doi tab van dang cho, khong mo them man hinh nao, huy thi bam lai duoc`() {
        show(SettingsTab.Desktop)
        button("Sao lưu").performClick()
        val request = started.intent
        show(SettingsTab.Look)
        assertWaiting("Ảnh của bạn", false)
        button("Ảnh của bạn").performClick()
        show(SettingsTab.Desktop)
        assertWaiting("Sao lưu", true)
        assertWaiting("Khôi phục", false)
        for (name in listOf("Sao lưu", "Khôi phục")) button(name).performClick()
        assertNull("Mỗi lúc chỉ mở một màn hình", started)

        answer(request, null)
        assertWaiting("Sao lưu", false)
        assertNull("Hủy thì không báo gì", model.notice)
        show(SettingsTab.Look)
        button("Ảnh của bạn").performClick()
        assertWaiting("Ảnh của bạn", true)
        assertNotNull(started)
    }
}
