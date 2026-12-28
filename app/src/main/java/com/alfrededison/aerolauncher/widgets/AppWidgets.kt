package com.alfrededison.aerolauncher.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.PackageManager.NameNotFoundException
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.os.UserManager
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.viewinterop.AndroidView
import com.alfrededison.aerolauncher.apps.renderIcon
import com.alfrededison.aerolauncher.data.IconStyle
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.ItemContent
import java.text.Collator
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext

private const val TAG = "AeroWidgets"

class AppWidgets(
    private val context: Context,
    private val background: CoroutineDispatcher = Dispatchers.Default,
) : Widgets {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(context)
    private val users = context.getSystemService(UserManager::class.java)
    private val density = context.resources.displayMetrics.density

    private val providerChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val changes: Flow<Unit> = providerChanges

    /** Những widget đã biết có tự tô nền hay không, theo `appWidgetId`. */
    private val backgrounds = mutableStateMapOf<Int, Boolean>()

    val host: AppWidgetHost = object : AppWidgetHost(context, HOST_ID) {
        override fun onCreateView(context: Context, appWidgetId: Int, info: AppWidgetProviderInfo?) =
            FramelessHostView(context) { painted -> backgrounds[appWidgetId] = painted }

        override fun onProvidersChanged() {
            providerChanges.tryEmit(Unit)
        }
    }

    fun userOf(key: AppKey) = users.getUserForSerialNumber(key.user)

    fun componentOf(key: AppKey) = ComponentName(key.packageName, key.className)

    override suspend fun owners(metrics: CellMetrics): List<WidgetOwner> = withContext(background) {
        val packages = context.packageManager
        val collator = Collator.getInstance(Locale.forLanguageTag("vi"))
        users.userProfiles
            .flatMap { user -> manager.getInstalledProvidersForProfile(user) }
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }
            .filter { it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0 }
            .groupBy { it.provider.packageName to it.profile }
            .map { (owner, providers) ->
                val app = packages.getApplicationInfoOrNull(owner.first)
                WidgetOwner(
                    id = "${owner.first}/${users.getSerialNumberForUser(owner.second)}",
                    label = app?.let(packages::getApplicationLabel)?.toString() ?: owner.first,
                    icon = app?.let(packages::getApplicationIcon)?.let { renderOwnerIcon(it) },
                    choices = providers
                        .map { it.toChoice(metrics) }
                        .sortedWith { a, b -> collator.compare(a.label, b.label) },
                )
            }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
    }

    private fun renderOwnerIcon(icon: Drawable) = renderIcon(
        icon,
        IconStyle.Original,
        (Tokens.WidgetSheet.ownerIcon.value * density).roundToInt(),
    )

    private fun AppWidgetProviderInfo.toChoice(metrics: CellMetrics): WidgetChoice {
        val size = cellSize(metrics)
        return WidgetChoice(
            AppKey(provider.packageName, provider.className, users.getSerialNumberForUser(profile)),
            loadLabel(context.packageManager),
            size.first,
            size.second,
        )
    }

    /** Cỡ mặc định theo số cột và số nửa hàng. */
    private fun AppWidgetProviderInfo.cellSize(metrics: CellMetrics): Pair<Int, Int> {
        // minWidth và minHeight mà hệ thống trả về đã đổi sang px
        val width = maxOf(targetCellWidth, columnsFor(minWidth, metrics))
        // App tính cỡ theo ô đầy đủ, nên làm tròn lên cả hàng. Nửa hàng chỉ dùng khi người dùng tự thu lại
        val full = Tokens.Grid.ICON_HALF_ROWS
        val height = maxOf(targetCellHeight, ceil(halfRowsFor(minHeight, metrics) / full.toFloat()).toInt()) * full
        return width.coerceIn(1, metrics.columns) to height.coerceIn(1, metrics.rows)
    }

    private fun columnsFor(px: Int, metrics: CellMetrics) =
        ceil((px / density + metrics.inset.value * 2) / metrics.cell.width.value).toInt().coerceIn(1, metrics.columns)

    private fun halfRowsFor(px: Int, metrics: CellMetrics) =
        ceil((px / density + metrics.inset.value * 2) / metrics.cell.height.value).toInt().coerceIn(1, metrics.rows)

    /**
     * Nhiều app khai là không cho đổi cỡ, hoặc cỡ lớn nhất rất nhỏ, dù vẫn hiện tốt ở cỡ khác. Vì vậy
     * launcher luôn cho đổi, chỉ giữ cỡ nhỏ nhất.
     */
    override fun limits(widget: ItemContent.Widget, metrics: CellMetrics): ResizeLimits {
        val info = infoOf(widget) ?: return ResizeLimits(1, 1)
        fun smallest(resize: Int, default: Int) = if (resize in 1..default) resize else default
        return ResizeLimits(
            minWidth = columnsFor(smallest(info.minResizeWidth, info.minWidth), metrics),
            minHeight = halfRowsFor(smallest(info.minResizeHeight, info.minHeight), metrics),
        )
    }

    private fun infoOf(widget: ItemContent.Widget): AppWidgetProviderInfo? =
        widget.appWidgetId?.let(manager::getAppWidgetInfo) ?: providerInfo(widget.provider)

    fun providerInfo(key: AppKey): AppWidgetProviderInfo? {
        val user = userOf(key) ?: return null
        val component = componentOf(key)
        return manager.getInstalledProvidersForPackage(key.packageName, user).firstOrNull { it.provider == component }
    }

    override fun paintsBackground(appWidgetId: Int): Boolean? = backgrounds[appWidgetId]

    override fun canConfigure(widget: ItemContent.Widget): Boolean =
        widget.appWidgetId?.let(manager::getAppWidgetInfo)?.configure != null

    override fun label(widget: ItemContent.Widget): String? = infoOf(widget)?.loadLabel(context.packageManager)

    override fun isInstalled(provider: AppKey): Boolean = providerInfo(provider) != null

    override fun isBound(provider: AppKey, appWidgetId: Int): Boolean =
        manager.getAppWidgetInfo(appWidgetId)?.provider == componentOf(provider)

    override fun delete(appWidgetId: Int) {
        host.deleteAppWidgetId(appWidgetId)
        backgrounds.remove(appWidgetId)
    }

    override fun deleteAllExcept(appWidgetIds: Set<Int>) {
        host.appWidgetIds.filter { it !in appWidgetIds }.forEach(host::deleteAppWidgetId)
    }

    @Composable
    override fun Content(widget: ItemContent.Widget, size: DpSize, modifier: Modifier) {
        val id = widget.appWidgetId ?: return
        // Đổi id thì phải dựng lại view, vì mỗi view gắn với một id
        key(id) {
            AndroidView(
                factory = { host.createView(it, id, manager.getAppWidgetInfo(id)) },
                modifier = modifier,
                update = { (it as? FramelessHostView)?.report(size) },
            )
        }
    }

    @Composable
    override fun Preview(choice: WidgetChoice, size: DpSize, modifier: Modifier) {
        key(choice.provider) {
            AndroidView(factory = { previewOf(it, choice) }, modifier = modifier)
        }
    }

    private fun previewOf(context: Context, choice: WidgetChoice): View {
        val frame = FrameLayout(context)
        val info = providerInfo(choice.provider) ?: return frame
        if (info.previewLayout != Resources.ID_NULL) {
            try {
                frame.addView(RemoteViews(info.provider.packageName, info.previewLayout).apply(context, frame))
                return frame
            } catch (e: RuntimeException) {
                // App khai báo bố cục xem trước mà hệ thống không dựng được. Dùng ảnh thay thế
                Log.w(TAG, "Không dựng được bản xem trước của ${info.provider}", e)
            }
        }
        val image = info.loadPreviewImage(context, 0) ?: info.loadIcon(context, 0)
        frame.addView(
            ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(image)
            },
        )
        return frame
    }

    private companion object {
        const val HOST_ID = 1
    }
}

private fun PackageManager.getApplicationInfoOrNull(name: String) = try {
    getApplicationInfo(name, 0)
} catch (_: NameNotFoundException) {
    null
}
