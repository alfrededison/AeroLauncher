package com.alfrededison.aerolauncher.widgets

import android.app.Activity
import android.app.ActivityOptions
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.alfrededison.aerolauncher.layout.AppKey

/** Một yêu cầu gắn widget: thêm mới cỡ [width] x [height], hoặc gắn lại cho ô [itemId]. */
data class WidgetRequest(val provider: AppKey, val width: Int, val height: Int, val itemId: Long?)

/**
 * Gắn widget: cấp id, xin phép nếu cần, mở màn hình cấu hình nếu widget có, rồi báo [onBound].
 * Mỗi lần chỉ làm một yêu cầu. Người dùng bỏ ngang thì id được trả lại.
 */
class WidgetBinder(
    private val activity: Activity,
    private val widgets: AppWidgets,
    private val onBound: (WidgetRequest, Int) -> Unit,
    private val onFailed: () -> Unit,
    private val onConfigureFailed: () -> Unit,
) {
    private var request: WidgetRequest? = null
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    /** Id đang chờ người dùng, chưa nằm trên desktop nên không được dọn đi. */
    val pendingId: Int? get() = appWidgetId.takeIf { request != null }

    fun bind(next: WidgetRequest) {
        cancel()
        val user = widgets.userOf(next.provider) ?: return onFailed()
        val component = widgets.componentOf(next.provider)
        request = next
        appWidgetId = widgets.host.allocateAppWidgetId()
        if (widgets.manager.bindAppWidgetIdIfAllowed(appWidgetId, user, component, null)) {
            configure()
            return
        }
        val ask = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, component)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, user)
        start { activity.startActivityForResult(ask, REQUEST_BIND) }
    }

    /** Trả về true nếu kết quả này thuộc về việc gắn widget. */
    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        // Widget tự cập nhật theo cài đặt mới. Bỏ ngang thì widget giữ nguyên
        if (requestCode == REQUEST_RECONFIGURE) return true
        if (requestCode != REQUEST_BIND && requestCode != REQUEST_CONFIGURE) return false
        when {
            request == null -> Unit
            resultCode != Activity.RESULT_OK -> cancel()
            requestCode == REQUEST_BIND -> configure()
            else -> finish()
        }
        return true
    }

    private fun configure() {
        val info = widgets.manager.getAppWidgetInfo(appWidgetId)
        if (info == null) {
            fail()
            return
        }
        if (!info.needsConfiguration()) {
            finish()
            return
        }
        start { openConfiguration(appWidgetId, REQUEST_CONFIGURE) }
    }

    /** Mở lại màn hình cài đặt của một widget đang nằm trên desktop. */
    fun reconfigure(appWidgetId: Int) =
        start(onConfigureFailed) { openConfiguration(appWidgetId, REQUEST_RECONFIGURE) }

    private fun openConfiguration(appWidgetId: Int, requestCode: Int) =
        widgets.host.startAppWidgetConfigureActivityForResult(activity, appWidgetId, 0, requestCode, allowActivityStart())

    private inline fun start(onError: () -> Unit = ::fail, action: () -> Unit) {
        try {
            action()
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Không mở được màn hình của widget", e)
            onError()
        } catch (e: SecurityException) {
            Log.w(TAG, "Không mở được màn hình của widget", e)
            onError()
        }
    }

    private fun finish() {
        val done = request ?: return
        val id = appWidgetId
        request = null
        onBound(done, id)
    }

    private fun fail() {
        cancel()
        onFailed()
    }

    private fun cancel() {
        pendingId?.let(widgets::delete)
        request = null
    }

    /** Màn hình cấu hình có thể làm hệ thống tắt launcher để lấy bộ nhớ, nên phải nhớ việc đang dở. */
    fun save(state: Bundle) {
        val current = request ?: return
        state.putInt("widget_id", appWidgetId)
        state.putStringArray("widget_provider", arrayOf(current.provider.packageName, current.provider.className))
        state.putLong("widget_user", current.provider.user)
        state.putIntArray("widget_size", intArrayOf(current.width, current.height))
        state.putLong("widget_item", current.itemId ?: NO_ITEM)
    }

    fun restore(state: Bundle) {
        val provider = state.getStringArray("widget_provider") ?: return
        val size = state.getIntArray("widget_size") ?: return
        appWidgetId = state.getInt("widget_id")
        request = WidgetRequest(
            AppKey(provider[0], provider[1], state.getLong("widget_user")),
            size[0],
            size[1],
            state.getLong("widget_item").takeIf { it != NO_ITEM },
        )
    }

    private companion object {
        const val TAG = "AeroWidgets"
        const val REQUEST_BIND = 1001
        const val REQUEST_CONFIGURE = 1002
        const val REQUEST_RECONFIGURE = 1003
        const val NO_ITEM = -1L

        fun AppWidgetProviderInfo.needsConfiguration(): Boolean {
            val skippable = AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE or
                AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL
            return configure != null && widgetFeatures and skippable != skippable
        }

        /** Từ Android 14, bên mở phải nói rõ là cho phép thì màn hình cấu hình mới hiện được. */
        fun allowActivityStart(): Bundle? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    .toBundle()
            } else {
                null
            }
    }
}
