package com.alfrededison.aerolauncher.widgets

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Picture
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import kotlin.math.max

/**
 * Launcher đã có lề riêng, nên bỏ lề mặc định của hệ thống. Sau mỗi lần widget vẽ lại thì báo
 * [onBackground] biết app có tự tô nền không.
 */
internal class FramelessHostView(context: Context, private val onBackground: (Boolean) -> Unit) : AppWidgetHostView(context) {
    private var reported: DpSize? = null
    private var checking = false
    private val check = Runnable {
        checking = false
        if (width > 0 && height > 0) onBackground(paintsBackground())
    }

    override fun setAppWidget(appWidgetId: Int, info: AppWidgetProviderInfo?) {
        super.setAppWidget(appWidgetId, info)
        setPadding(0, 0, 0, 0)
    }

    /** Báo cỡ mới cho app, để app chọn bố cục vừa khung. */
    fun report(size: DpSize) {
        if (size == reported) return
        reported = size
        updateAppWidgetSize(Bundle(), listOf(SizeF(size.width.value, size.height.value)))
    }

    override fun updateAppWidget(remoteViews: RemoteViews?) {
        super.updateAppWidget(remoteViews)
        checkSoon()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) checkSoon()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(check)
        checking = false
    }

    /** Gộp nhiều lần cập nhật sát nhau làm một, và chờ nội dung mới xếp chỗ xong. */
    private fun checkSoon() {
        if (checking) return
        checking = true
        postDelayed(check, CHECK_DELAY_MS)
    }

    private companion object {
        const val CHECK_DELAY_MS = 150L
    }
}

/** Phần lớn diện tích đã được tô. Chữ và icon trên nền trong suốt thì chỉ chiếm một phần nhỏ. */
internal fun View.paintsBackground(): Boolean {
    val scale = SAMPLE_PX / max(width, height).toFloat()
    val columns = (width * scale).toInt().coerceAtLeast(1)
    val rows = (height * scale).toInt().coerceAtLeast(1)
    // Đi qua Picture vì widget có thể chứa bitmap phần cứng, không vẽ thẳng vào bitmap thường được
    val picture = Picture()
    val canvas = picture.beginRecording(columns, rows)
    canvas.scale(columns / width.toFloat(), rows / height.toFloat())
    draw(canvas)
    picture.endRecording()
    val image = Bitmap.createBitmap(picture, columns, rows, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(columns * rows)
    image.getPixels(pixels, 0, columns, 0, 0, columns, rows)
    image.recycle()
    return pixels.count { Color.alpha(it) >= PAINTED_ALPHA } >= pixels.size * PAINTED_SHARE
}

private const val SAMPLE_PX = 48
private const val PAINTED_ALPHA = 64
private const val PAINTED_SHARE = .4f
