package com.alfrededison.aerolauncher.data

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.Desktop
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.layout.Layout
import com.alfrededison.aerolauncher.layout.ShortcutKey

@Entity(tableName = "desktop")
data class DesktopRow(
    @PrimaryKey val id: Long,
    val position: Int,
    val name: String,
    @ColumnInfo(defaultValue = "0") val isHome: Boolean = false,
)

/**
 * Một ô trên desktop. [isWidget] cho biết [key] là app hay là nơi cung cấp widget.
 * Có [shortcutId] thì là lối tắt của app [key], tên là [label].
 * [isFolder] là thư mục tên [label], [key] để trống, còn bên trong có gì thì xem [FolderEntryRow].
 */
@Entity(tableName = "item")
data class ItemRow(
    @PrimaryKey val id: Long,
    val desktop: Long,
    @Embedded val cell: Cell,
    @Embedded(prefix = "app_") val key: AppKey,
    val isWidget: Boolean,
    val appWidgetId: Int?,
    val shortcutId: String? = null,
    val label: String? = null,
    @ColumnInfo(defaultValue = "0") val isFolder: Boolean = false,
)

/** Một app hoặc lối tắt trong thư mục [folder], là id của ô chứa nó. */
@Entity(tableName = "folder_entry", primaryKeys = ["folder", "position"])
data class FolderEntryRow(
    val folder: Long,
    val position: Int,
    @Embedded(prefix = "app_") val key: AppKey,
    val shortcutId: String?,
    val label: String?,
)

@Entity(tableName = "pin")
data class PinRow(@PrimaryKey val position: Int, @Embedded val key: AppKey)

@Entity(tableName = "start_pin")
data class StartPinRow(@PrimaryKey val position: Int, @Embedded val key: AppKey)

@Entity(tableName = "app_usage", primaryKeys = ["packageName", "className", "user"])
data class UsageRow(@Embedded val key: AppKey, val score: Double, val lastOpened: Long, val category: String?)

@Dao
abstract class LauncherDao {
    @Query("SELECT * FROM desktop ORDER BY position")
    protected abstract suspend fun desktops(): List<DesktopRow>

    @Query("SELECT * FROM item ORDER BY id")
    protected abstract suspend fun items(): List<ItemRow>

    @Query("SELECT * FROM folder_entry ORDER BY folder, position")
    protected abstract suspend fun folderEntries(): List<FolderEntryRow>

    @Query("SELECT * FROM pin ORDER BY position")
    protected abstract suspend fun pins(): List<PinRow>

    @Query("SELECT * FROM start_pin ORDER BY position")
    protected abstract suspend fun startPins(): List<StartPinRow>

    @Query("DELETE FROM desktop")
    protected abstract suspend fun clearDesktops()

    @Query("DELETE FROM item")
    protected abstract suspend fun clearItems()

    @Query("DELETE FROM folder_entry")
    protected abstract suspend fun clearFolderEntries()

    @Query("DELETE FROM pin")
    protected abstract suspend fun clearPins()

    @Query("DELETE FROM start_pin")
    protected abstract suspend fun clearStartPins()

    @Insert
    protected abstract suspend fun insertDesktops(rows: List<DesktopRow>)

    @Insert
    protected abstract suspend fun insertItems(rows: List<ItemRow>)

    @Insert
    protected abstract suspend fun insertFolderEntries(rows: List<FolderEntryRow>)

    @Insert
    protected abstract suspend fun insertPins(rows: List<PinRow>)

    @Insert
    protected abstract suspend fun insertStartPins(rows: List<StartPinRow>)

    @Query("SELECT * FROM app_usage")
    abstract suspend fun usages(): List<UsageRow>

    /** Room ghi cả danh sách trong một giao dịch. */
    @Upsert
    abstract suspend fun saveUsages(rows: List<UsageRow>)

    /** Null khi chưa lưu lần nào. */
    @Transaction
    open suspend fun layout(): Layout? {
        val desktopRows = desktops()
        if (desktopRows.isEmpty()) return null
        val desktops = desktopRows.map { Desktop(it.id, it.name) }
        val entries = folderEntries().groupBy({ it.folder }, { iconContent(it.key, it.shortcutId, it.label) })
        val items = items().map {
            val content = when {
                it.isWidget -> ItemContent.Widget(it.key, it.appWidgetId)
                it.isFolder -> ItemContent.Folder(it.label.orEmpty(), entries[it.id].orEmpty())
                else -> iconContent(it.key, it.shortcutId, it.label)
            }
            DesktopItem(it.id, it.desktop, it.cell, content)
        }
        return Layout(desktops, items, pins().map { it.key }, startPins().map { it.key }, desktopRows.find { it.isHome }?.id)
    }

    private fun iconContent(key: AppKey, shortcutId: String?, label: String?): ItemContent =
        if (shortcutId == null) ItemContent.App(key)
        else ItemContent.Shortcut(ShortcutKey(key.packageName, shortcutId, key.user), label.orEmpty())

    /** Bố cục chỉ vài chục dòng, nên ghi lại toàn bộ trong một giao dịch cho chắc. */
    @Transaction
    open suspend fun saveLayout(layout: Layout) {
        clearDesktops()
        clearItems()
        clearFolderEntries()
        clearPins()
        clearStartPins()
        insertDesktops(layout.desktops.mapIndexed { index, it -> DesktopRow(it.id, index, it.name, it.id == layout.home) })
        insertItems(
            layout.items.map {
                when (val content = it.content) {
                    is ItemContent.App -> ItemRow(it.id, it.desktop, it.cell, content.key, isWidget = false, appWidgetId = null)
                    is ItemContent.Shortcut -> ItemRow(
                        it.id,
                        it.desktop,
                        it.cell,
                        content.key.owner,
                        isWidget = false,
                        appWidgetId = null,
                        content.key.id,
                        content.label,
                    )
                    is ItemContent.Widget -> ItemRow(it.id, it.desktop, it.cell, content.provider, isWidget = true, content.appWidgetId)
                    is ItemContent.Folder -> ItemRow(
                        it.id,
                        it.desktop,
                        it.cell,
                        AppKey("", "", 0),
                        isWidget = false,
                        appWidgetId = null,
                        label = content.name,
                        isFolder = true,
                    )
                }
            },
        )
        insertFolderEntries(
            layout.items.filter { it.folder != null }.flatMap { item ->
                item.contents.mapIndexedNotNull { index, content ->
                    when (content) {
                        is ItemContent.App -> FolderEntryRow(item.id, index, content.key, shortcutId = null, label = null)
                        is ItemContent.Shortcut -> FolderEntryRow(item.id, index, content.key.owner, content.key.id, content.label)
                        is ItemContent.Widget, is ItemContent.Folder -> null
                    }
                }
            },
        )
        insertPins(layout.pins.mapIndexed(::PinRow))
        insertStartPins(layout.startPins.mapIndexed(::StartPinRow))
    }
}

@Database(
    entities = [
        DesktopRow::class,
        ItemRow::class,
        FolderEntryRow::class,
        PinRow::class,
        StartPinRow::class,
        UsageRow::class,
    ],
    version = 5,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
    ],
)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun dao(): LauncherDao
}
