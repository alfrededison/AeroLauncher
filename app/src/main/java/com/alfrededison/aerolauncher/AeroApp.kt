package com.alfrededison.aerolauncher

import android.app.Application
import com.alfrededison.aerolauncher.apps.LauncherAppsCatalog
import com.alfrededison.aerolauncher.badges.NotificationBadges
import com.alfrededison.aerolauncher.data.LauncherStore
import com.alfrededison.aerolauncher.history.NotificationHistory
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.perf.DevicePerf
import com.alfrededison.aerolauncher.perf.Performance
import com.alfrededison.aerolauncher.widgets.AppWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Giữ những thứ sống cùng tiến trình. Launcher chỉ có một màn hình nên nối tay là đủ. */
class AeroApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store by lazy { LauncherStore(this) }
    val widgets by lazy { AppWidgets(this) }
    val badges by lazy { NotificationBadges(this) }
    val history by lazy { NotificationHistory(this, store, scope) }
    val catalog by lazy { LauncherAppsCatalog(this, scope) }
    val model by lazy {
        LauncherModel(this, catalog, widgets, badges, history, store, scope, Performance(DevicePerf(this)))
    }

    override fun onCreate() {
        super.onCreate()
        // Bản trước ghi hiệu năng trong lúc dùng từng app vào file này. Mục đó đã gỡ, nên xóa những gì còn lại
        scope.launch(Dispatchers.IO) { deleteDatabase("history.db") }
    }
}
