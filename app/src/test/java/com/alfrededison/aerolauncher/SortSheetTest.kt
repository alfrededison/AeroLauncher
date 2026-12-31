package com.alfrededison.aerolauncher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.alfrededison.aerolauncher.data.AppCategory
import com.alfrededison.aerolauncher.model.Panel
import com.alfrededison.aerolauncher.model.SettingsTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.robolectric.annotation.Config

/** Bảng sắp xếp danh mục. */
class SortSheetTest : AeroScreenBase() {
    private fun picked() = model.sort.selected.map { it.label }

    private fun tile(name: String) = compose.onNode(hasContentDescription("$name, ", substring = true) and hasClickAction())

    @Test
    fun `cham va vuot ngang de chon app`() {
        openSort()
        compose.onNodeWithText("Chưa rõ, 11 app").assertIsDisplayed()
        compose.onNodeWithText("Chạm hoặc vuốt ngang để chọn app").assertIsDisplayed()
        capture("23-sap-xep")
        compose.onNodeWithText("Be").performTouchInput { click() }
        compose.onNodeWithText("Be").assertIsOn()

        // Một nhịp nhảy qua cả hàng và hơi chéo, như khi vuốt nhanh
        val from = center("Thời tiết")
        compose.onRoot().performTouchInput {
            down(from)
            moveTo(center("Vietmap") + Offset(0f, 20.dp()))
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf("Be", "Thời tiết", "Tiki", "Vietmap"), picked())
        compose.onNodeWithText("Đã chọn 4 app").assertIsDisplayed()
        capture("23b-da-chon")

        // Bắt đầu từ app đã chọn thì quét để bỏ, kể cả khi đi qua app chưa chọn
        compose.onRoot().performTouchInput {
            down(center("Be"))
            moveTo(center("Claude"))
            moveTo(center("Lazada"))
            moveTo(center("Tiki"))
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf("Thời tiết", "Vietmap"), picked())

        compose.onNodeWithText("Bỏ chọn").performClick()
        assertEquals(emptyList<String>(), picked())
        compose.onNodeWithText("Chọn hết").performClick()
        assertEquals(11, picked().size)
        tile("Đi lại").performClick()
        assertEquals("Đang chọn mà chạm nhóm thì chỉ bỏ chọn", emptyList<String>(), picked())
        assertNull(model.sort.group)
        tile("Đi lại").performClick()
        assertEquals(AppCategory.Travel, model.sort.group)
        compose.onNodeWithText("Đi lại, 2 app").assertIsDisplayed()
    }

    @Test
    fun `vuot doc trong bang sap xep la cuon`() {
        openSort(Sample.apps().map { it.label })
        compose.onNodeWithText("Zalo").assertDoesNotExist()
        compose.onNodeWithText("Techcombank").assertIsNotDisplayed()
        val at = center("Gmail")
        compose.onRoot().performTouchInput {
            swipe(at, at - Offset(30.dp(), 300.dp()), 300)
        }
        compose.waitForIdle()
        compose.onNodeWithText("Techcombank").assertIsDisplayed()
        assertEquals(emptyList<String>(), picked())
    }

    @Test
    fun `cuon xong thi cham va giu app an ngay lan dau`() {
        openSort(Sample.apps().map { it.label })
        fun scroll(by: Offset) {
            val at = center("Techcombank".takeIf { by.y > 0 } ?: "Gmail")
            compose.onRoot().performTouchInput { swipe(at, at + by, 300) }
            compose.waitForIdle()
        }
        scroll(Offset(0f, -300.dp()))
        compose.onRoot().performTouchInput { click(center("Techcombank")) }
        assertEquals(listOf("Techcombank"), picked())

        scroll(Offset(0f, 300.dp()))
        press(center("Gmail"))
        assertEquals(listOf("Gmail", "Techcombank"), picked())
        assertEquals(Sample.key("Gmail"), model.sort.lift?.front)
        compose.onRoot().performTouchInput { up() }
    }

    @Test
    fun `cham luc danh sach con troi chi de dung lai`() {
        openSort(Sample.apps().map { it.label })
        val at = center("Gmail")
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { swipe(at, at - Offset(0f, 150.dp()), 60) }
        compose.mainClock.advanceTimeBy(50)
        compose.onRoot().performTouchInput { click(at) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(emptyList<String>(), picked())
    }

    @Test
    fun `keo chong app vao nhom roi hoan tac`() {
        openSort()
        for (app in listOf("Be", "Vietmap")) compose.onNodeWithText(app).performTouchInput { click() }
        press(center("Tiki"))
        assertEquals("Giữ app chưa chọn thì thêm vào chồng", listOf("Be", "Tiki", "Vietmap"), picked())
        compose.onNodeWithText("Thả vào một nhóm").assertIsDisplayed()
        val travel = center(tile("Đi lại").getBoundsInRoot())
        val viewed = center(tile("Chưa rõ").getBoundsInRoot())

        compose.onRoot().performTouchInput { moveTo(viewed) }
        assertNull("Nhóm đang xem không nhận thả", model.sort.lift!!.over)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertNull(model.sort.lift)
        assertEquals("Thả ngoài nhóm thì giữ nguyên lựa chọn", 3, picked().size)
        compose.onNodeWithText("Chưa rõ, 11 app").assertDoesNotExist()

        press(center("Tiki"))
        compose.onRoot().performTouchInput { moveTo(travel) }
        assertEquals(AppCategory.Travel, model.sort.lift!!.over)
        capture("23c-dang-keo")
        compose.onRoot().performTouchInput { up() }
        compose.onNodeWithText("Đã chuyển 3 app vào Đi lại").assertIsDisplayed()
        assertNull("Không dùng thông báo", model.notice)
        compose.onNodeWithText("Chưa rõ, 8 app").assertIsDisplayed()
        tile("Đi lại").assert(hasContentDescription("Đi lại, 5 app"))
        capture("23d-da-chuyen")

        compose.onNodeWithText("Hoàn tác").performClick()
        compose.onNodeWithText("Chưa rõ, 11 app").assertIsDisplayed()
        compose.onNodeWithText("Hoàn tác").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "vi-w360dp-h640dp-480dpi")
    fun `bang sap xep vua man hinh nho va chu lon`() {
        fontScale = 1.3f
        openSort()
        compose.onNodeWithText("Be").performTouchInput { click() }
        capture("23g-man-hinh-nho")
        assertFalse(endsInDots("Giữ một app đã chọn rồi kéo vào nhóm"))
        assertEquals("Tên nhóm hiện đủ", emptyList<String>(), listOf("Chưa rõ", "Công việc", "Tài chính", "Mua sắm", "Công cụ").filter(::endsInDots))
        compose.onNodeWithText("Bỏ chọn").performClick()
        tile("Công việc").performClick()
        capture("23m-man-hinh-nho-xem-nhom")
        assertFalse(endsInDots("Công việc, ${model.sort.apps.size} app"))
        tile("Chưa rõ").performClick()
        compose.onNodeWithText("Be").performTouchInput { click() }
        press(center("Đồng hồ"))
        val tools = center(tile("Công cụ").getBoundsInRoot())
        compose.onRoot().performTouchInput {
            moveTo(tools)
            up()
        }
        compose.onNodeWithText("Đã chuyển 2 app vào Công cụ").assertIsDisplayed()
        assertFalse(endsInDots("Đã chuyển 2 app vào Công cụ"))
        capture("23h-man-hinh-nho-da-chuyen")
    }

    @Test
    fun `dong bang giua luc keo thi bo chong app`() {
        openSort()
        press(center("Be"))
        back()
        assertNull("Back bỏ kéo trước", model.sort.lift)
        assertEquals(Panel.Sort, model.panel)
        compose.onRoot().performTouchInput { up() }

        press(center("Be"))
        compose.runOnUiThread { model.closePanel() }
        compose.waitForIdle()
        assertNull(model.sort.lift)
        compose.onRoot().performTouchInput { up() }
    }

    @Test
    fun `trinh doc man hinh chuyen ca chong app`() {
        openSort()
        compose.onNodeWithText("Be").performSemanticsAction(SemanticsActions.OnClick)
        val actions = compose.onNodeWithText("Vietmap").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(8, actions.size)
        compose.runOnUiThread { actions.first { it.label == "Chuyển vào Đi lại" }.action() }
        compose.onNodeWithText("Đã chuyển 2 app vào Đi lại").assertIsDisplayed()
        tile("Đi lại").performClick()
        val inTravel = compose.onNodeWithText("Vietmap").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertFalse("Không có nhóm đang xem", inTravel.any { it.label == "Chuyển vào Đi lại" })
    }

    @Test
    fun `doi ten danh muc`() {
        openSort()
        compose.onNodeWithContentDescription("Đổi tên", substring = true).assertDoesNotExist()
        tile("Công việc").performClick()
        capture("23i-xem-nhom")
        compose.onNodeWithContentDescription("Đổi tên Công việc").performClick()
        val field = compose.onNode(hasSetTextAction())
        field.assertIsFocused()
        capture("23j-dang-doi-ten")
        field.performTextReplacement("Cơ quan")
        field.performTextReplacement("Dài hơn mười tám chữ cái")
        field.performImeAction()
        compose.onNodeWithText("Cơ quan, ", substring = true).assertIsDisplayed()
        tile("Cơ quan").assertIsDisplayed()
        capture("23k-da-doi-ten")

        // Đóng bảng giữa chừng thì vẫn lưu
        compose.onNodeWithContentDescription("Đổi tên Cơ quan").performClick()
        field.performTextReplacement("Văn phòng")
        compose.waitForIdle()
        compose.runOnUiThread { model.closePanel() }
        compose.waitForIdle()
        assertEquals("Văn phòng", model.nameOf(AppCategory.Work))

        // Mọi nơi khác cùng theo tên mới
        compose.runOnUiThread { model.openStart() }
        tab("Văn phòng").assertIsDisplayed()
        capture("23l-start-ten-moi")
        compose.runOnUiThread {
            model.holdApp(Sample.key("Slack"), Offset(100.dp(), 300.dp()))
            model.chooseCategory(true)
        }
        compose.onNodeWithText("Văn phòng (đang chọn)").assertIsDisplayed()
        compose.onNodeWithText("Công việc").assertDoesNotExist()
        compose.runOnUiThread { model.setCategory(Sample.key("Zalo"), AppCategory.Work) }
        compose.onNodeWithText("Zalo vào nhóm Văn phòng").assertIsDisplayed()
    }

    @Test
    fun `mo bang sap xep tu cai dat va tu menu cua app`() {
        catalog.apps.value = Sample.apps(unsure = unsure)
        compose.runOnUiThread {
            model.openSettings()
            model.settingsTab = SettingsTab.Search
        }
        compose.onNodeWithText("11 app chưa rõ danh mục").assertIsDisplayed()
        capture("16b-cai-dat-chua-ro")
        compose.onNodeWithText("Sắp xếp danh mục").performClick()
        assertEquals(Panel.Sort, model.panel)
        assertNull(model.sort.group)
        compose.onNodeWithText("Chọn hết").performClick()
        press(center("Be"))
        val tools = center(tile("Công cụ").getBoundsInRoot())
        compose.onRoot().performTouchInput {
            moveTo(tools)
            up()
        }
        compose.onNodeWithText("Đã xếp hết. Chạm một nhóm bên dưới để xem lại.").assertIsDisplayed()
        capture("23e-da-xep-het")

        // App nằm cuối danh sách thì cuộn sẵn tới nó
        compose.runOnUiThread {
            model.closePanel()
            Sample.apps().forEach { model.setCategory(it.key, AppCategory.Fun) }
            model.openStart()
            model.holdApp(Sample.key("Zalo"), Offset(100.dp(), 300.dp()))
            model.chooseCategory(true)
        }
        compose.waitForIdle()
        capture("23f-menu-danh-muc")
        assertFalse("Dòng dài nhất không bị cắt", endsInDots("Xếp nhiều app cùng lúc"))
        compose.onNodeWithText("Xếp nhiều app cùng lúc").performClick()
        assertEquals(AppCategory.Fun, model.sort.group)
        compose.onNodeWithText("Zalo").assertIsDisplayed().assertIsOn()
        assertEquals(listOf("Zalo"), picked())
    }
}
