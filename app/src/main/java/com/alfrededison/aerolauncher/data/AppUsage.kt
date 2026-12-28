package com.alfrededison.aerolauncher.data

import com.alfrededison.aerolauncher.layout.AppKey
import kotlin.math.pow

enum class AppCategory { Contact, Work, Money, Fun, Travel, Shopping, Photo, Tool }

/**
 * Lịch sử mở một app **từ launcher**, và danh mục người dùng tự chọn.
 *
 * [score] cộng 1 mỗi lần mở và giảm một nửa sau mỗi [HALF_LIFE_MS], để app hay dùng dạo này
 * đứng trên app chỉ hay dùng hồi trước.
 */
data class AppUsage(
    val key: AppKey,
    val score: Double = 0.0,
    val lastOpened: Long = 0,
    val category: AppCategory? = null,
) {
    fun scoreAt(now: Long): Double =
        score * .5.pow((now - lastOpened).coerceAtLeast(0) / HALF_LIFE_MS)

    fun opened(now: Long) = copy(score = scoreAt(now) + 1, lastOpened = now)

    private companion object {
        const val HALF_LIFE_MS = 7 * 24 * 3_600_000.0
    }
}
