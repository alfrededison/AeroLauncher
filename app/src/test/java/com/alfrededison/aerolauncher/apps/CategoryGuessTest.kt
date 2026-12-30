package com.alfrededison.aerolauncher.apps

import android.content.pm.ApplicationInfo
import com.alfrededison.aerolauncher.data.AppCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryGuessTest {
    @Test
    fun `doan theo ten goi roi toi danh muc app khai bao`() {
        assertEquals(AppCategory.Money, guessCategory("com.mbmobile.bank", ApplicationInfo.CATEGORY_UNDEFINED))
        assertEquals("Tên gói được xét trước", AppCategory.Work, guessCategory("com.Slack", ApplicationInfo.CATEGORY_SOCIAL))
        assertEquals(AppCategory.Travel, guessCategory("com.example.lạ", ApplicationInfo.CATEGORY_MAPS))
    }

    @Test
    fun `khong co dau hieu nao thi chua ro`() {
        assertNull(guessCategory("com.example.app", ApplicationInfo.CATEGORY_UNDEFINED))
        assertNull(guessCategory("com.example.app", ApplicationInfo.CATEGORY_ACCESSIBILITY))
    }
}
