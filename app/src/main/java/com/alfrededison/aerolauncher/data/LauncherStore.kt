package com.alfrededison.aerolauncher.data

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.glass.GlassStyle
import com.alfrededison.aerolauncher.layout.Layout
import com.alfrededison.aerolauncher.perf.Session
import kotlinx.coroutines.flow.first

/** Nơi lưu xuống máy: bố cục, lịch sử mở app và lịch sử hiệu năng bằng Room, cài đặt bằng DataStore. */
class LauncherStore(
    private val dao: LauncherDao,
    private val sessions: SessionDao,
    private val preferences: DataStore<Preferences>,
) {

    constructor(context: Context) : this(
        Room.databaseBuilder(context, LauncherDatabase::class.java, "launcher.db").build().dao(),
        Room.databaseBuilder(context, SessionDatabase::class.java, SessionDatabase.FILE).build().dao(),
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        ) { context.preferencesDataStoreFile("settings") },
    )

    suspend fun layout(): Layout? = dao.layout()

    suspend fun saveLayout(layout: Layout) = dao.saveLayout(layout)

    suspend fun usages(): List<AppUsage> = dao.usages().map { row ->
        AppUsage(row.key, row.score, row.lastOpened, row.category?.let { enumOrNull<AppCategory>(it) })
    }

    /** Ghi hết trong một giao dịch, hoặc không ghi app nào. */
    suspend fun saveUsages(usages: List<AppUsage>) =
        dao.saveUsages(usages.map { UsageRow(it.key, it.score, it.lastOpened, it.category?.name) })

    /** Lưu thêm [added] và trả về mọi lần dùng app còn giữ, mới nhất đứng đầu. */
    suspend fun sessions(added: List<Session>, now: Long): List<Session> = sessions.update(added, now)

    suspend fun settings(): Settings = preferences.data.first().toSettings()

    suspend fun saveSettings(settings: Settings) {
        preferences.edit { it.put(settings) }
    }

    /** Chỉ hỏi làm launcher mặc định một lần. Trả về true ở lần gọi đầu tiên. */
    suspend fun takeFirstRun(): Boolean {
        var first = false
        preferences.edit {
            first = it[Keys.askedHome] != true
            it[Keys.askedHome] = true
        }
        return first
    }

    /**
     * Lần đầu chạy bản launcher biết làm nổi app mới. Chưa có thì lấy [now] và lưu lại.
     * Mốc cũ hơn [launcherInstalled] là của máy trước, theo bản sao lưu của Google sang, nên phải lấy lại.
     * Đồng hồ máy có thể từng chạy nhanh: mốc nằm ở tương lai thì cũng lấy lại, còn giờ cài launcher
     * nằm ở tương lai thì không dùng để so.
     */
    suspend fun newAppsSince(launcherInstalled: Long, now: Long): Long {
        var since = now
        preferences.edit {
            since = it[Keys.newAppsSince]?.takeIf { saved ->
                saved <= now && (saved >= launcherInstalled || launcherInstalled > now)
            } ?: now
            it[Keys.newAppsSince] = since
        }
        return since
    }

    suspend fun saveNewAppsSince(since: Long) {
        preferences.edit { it[Keys.newAppsSince] = since }
    }

    suspend fun keepsHistory(): Boolean = preferences.data.first()[Keys.keepHistory] == true

    suspend fun saveKeepsHistory(on: Boolean) {
        preferences.edit { it[Keys.keepHistory] = on }
    }
}

private object Keys {
    val clear = intPreferencesKey("clear")
    val blur = intPreferencesKey("blur")
    val shine = intPreferencesKey("shine")
    val spectrum = intPreferencesKey("spectrum")
    val tint = intPreferencesKey("tint")
    val iconStyle = stringPreferencesKey("icon_style")
    val wallpaper = stringPreferencesKey("wallpaper")
    val ownWallpapers = stringPreferencesKey("own_wallpapers")
    val ownWallpaper = stringPreferencesKey("own_wallpaper")
    val taskbarSize = stringPreferencesKey("taskbar_size")
    val showRecents = booleanPreferencesKey("show_recents")
    val autoOpen = booleanPreferencesKey("auto_open")
    val bestAtBottom = booleanPreferencesKey("best_at_bottom")
    val letterOrder = stringPreferencesKey("letter_order")
    val highlightNew = booleanPreferencesKey("highlight_new")
    val showLabels = booleanPreferencesKey("show_labels")
    val showBadges = booleanPreferencesKey("show_badges")
    val historyGrouping = stringPreferencesKey("history_grouping")
    val perfRate = intPreferencesKey("perf_rate")
    val perfGpu = booleanPreferencesKey("perf_gpu")
    val perfLog = booleanPreferencesKey("perf_log")
    val askedHome = booleanPreferencesKey("asked_home")
    val newAppsSince = longPreferencesKey("new_apps_since")
    val keepHistory = booleanPreferencesKey("keep_history")

    fun categoryName(category: AppCategory) = stringPreferencesKey("category_name_${category.name}")
}

private fun MutablePreferences.put(settings: Settings) {
    this[Keys.clear] = settings.glass.clear
    this[Keys.blur] = settings.glass.blur
    this[Keys.shine] = settings.glass.shine
    this[Keys.spectrum] = settings.glass.spectrum
    this[Keys.tint] = settings.glass.tint.toArgb()
    this[Keys.iconStyle] = settings.iconStyle.name
    this[Keys.wallpaper] = settings.wallpaper.name
    this[Keys.ownWallpapers] = settings.ownWallpapers.joinToString("/")
    settings.ownWallpaper?.let { this[Keys.ownWallpaper] = it } ?: remove(Keys.ownWallpaper)
    this[Keys.taskbarSize] = settings.taskbarSize.name
    this[Keys.showRecents] = settings.showRecents
    this[Keys.autoOpen] = settings.autoOpen
    this[Keys.bestAtBottom] = settings.bestAtBottom
    this[Keys.letterOrder] = settings.letterOrder.name
    this[Keys.highlightNew] = settings.highlightNew
    for (category in AppCategory.entries) {
        val key = Keys.categoryName(category)
        settings.categoryNames[category]?.let { this[key] = it } ?: remove(key)
    }
    this[Keys.showLabels] = settings.showLabels
    this[Keys.showBadges] = settings.showBadges
    this[Keys.historyGrouping] = settings.historyGrouping.name
    this[Keys.perfRate] = settings.perfRate
    this[Keys.perfGpu] = settings.perfGpu
    this[Keys.perfLog] = settings.perfLog
}

private fun Preferences.toSettings(): Settings {
    val default = Settings()
    val glass = GlassStyle()
    return Settings(
        glass = GlassStyle(
            clear = this[Keys.clear] ?: glass.clear,
            blur = this[Keys.blur] ?: glass.blur,
            shine = this[Keys.shine] ?: glass.shine,
            spectrum = this[Keys.spectrum] ?: glass.spectrum,
            tint = this[Keys.tint]?.let { Color(it) } ?: glass.tint,
        ),
        iconStyle = this[Keys.iconStyle]?.let { enumOrNull(it) } ?: default.iconStyle,
        wallpaper = this[Keys.wallpaper]?.let { enumOrNull(it) } ?: default.wallpaper,
        ownWallpapers = this[Keys.ownWallpapers].orEmpty().split("/").filter { it.isNotEmpty() },
        ownWallpaper = this[Keys.ownWallpaper],
        taskbarSize = this[Keys.taskbarSize]?.let { enumOrNull(it) } ?: default.taskbarSize,
        showRecents = this[Keys.showRecents] ?: default.showRecents,
        autoOpen = this[Keys.autoOpen] ?: default.autoOpen,
        bestAtBottom = this[Keys.bestAtBottom] ?: default.bestAtBottom,
        letterOrder = this[Keys.letterOrder]?.let { enumOrNull(it) } ?: default.letterOrder,
        highlightNew = this[Keys.highlightNew] ?: default.highlightNew,
        categoryNames = buildMap {
            for (category in AppCategory.entries) this@toSettings[Keys.categoryName(category)]?.let { put(category, it) }
        },
        showLabels = this[Keys.showLabels] ?: default.showLabels,
        showBadges = this[Keys.showBadges] ?: default.showBadges,
        historyGrouping = this[Keys.historyGrouping]?.let { enumOrNull(it) } ?: default.historyGrouping,
        perfRate = this[Keys.perfRate]?.takeIf { it in Tokens.Performance.rates } ?: default.perfRate,
        perfGpu = this[Keys.perfGpu] ?: default.perfGpu,
        perfLog = this[Keys.perfLog] ?: default.perfLog,
    )
}

internal inline fun <reified T : Enum<T>> enumOrNull(name: String): T? = enumValues<T>().firstOrNull { it.name == name }
