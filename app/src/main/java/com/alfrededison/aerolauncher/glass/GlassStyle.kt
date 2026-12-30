package com.alfrededison.aerolauncher.glass

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.alfrededison.aerolauncher.design.Stop
import com.alfrededison.aerolauncher.design.Tokens

/** Loại tấm kính. Mỗi loại đậm nhạt và mờ khác nhau, tính từ cùng một [GlassStyle]. */
enum class GlassSurface(
    internal val extraTint: Float,
    internal val extraBlur: Int,
    internal val spectrum: List<Stop>,
    internal val maxTint: Float = Tokens.Glass.TINT_MAX,
    /** Nền cố định, không theo màu kính và độ trong người dùng chọn. */
    internal val fixedTint: Color? = null,
) {
    Widget(0f, 0, Tokens.Glass.widgetSpectrum),
    Taskbar(Tokens.Glass.TASKBAR_EXTRA_TINT, 0, Tokens.Glass.taskbarSpectrum),
    StartMenu(
        Tokens.Glass.START_MENU_EXTRA_TINT,
        Tokens.Glass.START_MENU_EXTRA_BLUR,
        Tokens.Glass.startMenuSpectrum,
    ),
    ContextMenu(
        Tokens.Glass.CONTEXT_MENU_EXTRA_TINT,
        Tokens.Glass.START_MENU_EXTRA_BLUR,
        Tokens.Glass.contextMenuSpectrum,
        Tokens.Glass.CONTEXT_MENU_TINT_MAX,
    ),
    Notice(
        0f,
        Tokens.Glass.START_MENU_EXTRA_BLUR,
        Tokens.Glass.noticeSpectrum,
        fixedTint = Tokens.Glass.noticeTint,
    ),
}

/** Năm thông số kính người dùng chỉnh được trong cài đặt. */
@Immutable
data class GlassStyle(
    /** Độ trong, 0 đến 100. */
    val clear: Int = Tokens.Glass.DEFAULT_CLEAR,
    /** Độ mờ theo dp, là độ lệch chuẩn của Gauss như `blur()` trong CSS. */
    val blur: Int = Tokens.Glass.DEFAULT_BLUR,
    /** Vệt sáng, 0 đến 100. */
    val shine: Int = Tokens.Glass.DEFAULT_SHINE,
    /** Dải màu, 0 đến 100. */
    val spectrum: Int = Tokens.Glass.DEFAULT_SPECTRUM,
    /** Màu kính. */
    val tint: Color = Tokens.Glass.tint,
    /** Lớp phủ tối thiểu để chữ trắng đọc được trên hình nền đang dùng, không phải do người dùng chỉnh. */
    val minTintAlpha: Float = 0f,
) {
    fun tintColor(surface: GlassSurface): Color {
        surface.fixedTint?.let { return it }
        val base = Tokens.Glass.TINT_RANGE * (1 - clear / 100f) + Tokens.Glass.TINT_BASE
        val alpha = (base + surface.extraTint).coerceAtMost(surface.maxTint)
        return tint.copy(alpha = maxOf(alpha, minTintAlpha))
    }

    fun blurDp(surface: GlassSurface): Int = blur + surface.extraBlur

    fun spectrumStops(surface: GlassSurface): List<Stop> =
        surface.spectrum.scaledBy(spectrum / Tokens.Glass.DEFAULT_SPECTRUM.toFloat())

    fun streakStops(): List<Stop> =
        Tokens.Glass.streak.scaledBy(shine / Tokens.Glass.DEFAULT_SHINE.toFloat())

    // Độ đậm trong tokens.json đã nhân sẵn mức mặc định, nên chỉ nhân thêm phần chênh lệch
    private fun List<Stop>.scaledBy(factor: Float) =
        map { it.copy(color = it.color.copy(alpha = (it.color.alpha * factor).coerceIn(0f, 1f))) }
}
