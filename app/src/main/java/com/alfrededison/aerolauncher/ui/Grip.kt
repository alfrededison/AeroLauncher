package com.alfrededison.aerolauncher.ui

import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset

/**
 * Lúc quay về launcher, Android còn trượt cả cửa sổ thêm một lúc. Ngón tay đứng yên mà cửa sổ chạy bên dưới
 * thì tọa độ trong cửa sổ cứ đổi, chạm bị hiểu thành vuốt. Vì vậy [steady] giữ nguyên độ lệch như lúc đặt tay.
 */
class Grip {
    private var held = Offset.Zero

    /** Cửa sổ đã trượt bao nhiêu từ lúc đặt tay. Thứ đang kéo phải cộng thêm quãng này mới nằm đúng dưới ngón tay. */
    var drift = Offset.Zero
        private set

    fun steady(event: MotionEvent) {
        val at = Offset(event.x, event.y)
        val onScreen = Offset(event.rawX, event.rawY)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) held = at - onScreen
        drift = at - onScreen - held
        event.offsetLocation(-drift.x, -drift.y)
    }
}
