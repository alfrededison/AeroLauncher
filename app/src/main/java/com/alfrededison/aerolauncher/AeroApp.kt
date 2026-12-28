package com.alfrededison.aerolauncher

import android.app.Application
import com.alfrededison.aerolauncher.apps.LauncherAppsCatalog
import com.alfrededison.aerolauncher.data.LauncherStore
import com.alfrededison.aerolauncher.model.LauncherModel
import com.alfrededison.aerolauncher.widgets.AppWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Giữ những thứ sống cùng tiến trình. Launcher chỉ có một màn hình nên nối tay là đủ. */
class AeroApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store by lazy { LauncherStore(this) }
    val widgets by lazy { AppWidgets(this) }
    val catalog by lazy { LauncherAppsCatalog(this, scope) }
    val model by lazy { LauncherModel(this, catalog, widgets, store, scope) }
}
