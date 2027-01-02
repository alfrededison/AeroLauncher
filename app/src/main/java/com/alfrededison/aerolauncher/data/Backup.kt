package com.alfrededison.aerolauncher.data

import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.Desktop
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.layout.Layout
import com.alfrededison.aerolauncher.layout.ShortcutKey
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Bản sao bố cục dạng JSON: các desktop, các ô và app ghim. File cũ không có `startPins`.
 * `home` là id của desktop mặc định, không có khi chưa chọn.
 */
object Backup {
    private const val VERSION = 1

    fun write(layout: Layout): String = JSONObject()
        .put("app", "AeroLauncher")
        .put("version", VERSION)
        .put("desktops", layout.desktops.toJson { JSONObject().put("id", it.id).put("name", it.name) })
        .put("items", layout.items.toJson(::itemToJson))
        .put("pins", layout.pins.toJson(::keyToJson))
        .put("startPins", layout.startPins.toJson(::keyToJson))
        .put("home", layout.home)
        .toString(2)

    /** Trả về null khi file không phải bản sao lưu đọc được. */
    fun read(text: String): Layout? = try {
        val root = JSONObject(text)
        val desktops = root.getJSONArray("desktops").map {
            Desktop(it.getLong("id"), it.getString("name").take(Tokens.Desktop.MAX_NAME_LENGTH))
        }
        val ids = desktops.map { it.id }.toSet()
        val items = root.getJSONArray("items").map(::itemFromJson)
        val sound = root.getInt("version") == VERSION &&
            desktops.size in 1..Tokens.Desktop.MAX_DESKTOPS && ids.size == desktops.size &&
            items.map { it.id }.toSet().size == items.size &&
            items.all { it.desktop in ids && it.cell.width > 0 && it.cell.height > 0 }
        if (sound) {
            val startPins = root.optJSONArray("startPins")?.map(::keyFromJson).orEmpty()
            val home = if (root.has("home")) root.getLong("home").takeIf { it in ids } else null
            Layout(desktops, items, root.getJSONArray("pins").map(::keyFromJson), startPins, home).fitPins()
        } else {
            null
        }
    } catch (_: JSONException) {
        null
    }

    private fun itemToJson(item: DesktopItem) = JSONObject()
        .put("id", item.id)
        .put("desktop", item.desktop)
        .put("column", item.cell.column)
        .put("row", item.cell.row)
        .put("width", item.cell.width)
        .put("height", item.cell.height)
        .putContent(item.content)

    private fun JSONObject.putContent(content: ItemContent): JSONObject = when (content) {
        is ItemContent.App -> put("app", keyToJson(content.key))
        is ItemContent.Shortcut -> put("shortcut", shortcutToJson(content))
        is ItemContent.Widget -> put("widget", keyToJson(content.provider)).put("appWidgetId", content.appWidgetId)
        is ItemContent.Folder -> {
            val contents = content.contents.toJson { JSONObject().putContent(it) }
            put("folder", JSONObject().put("name", content.name).put("contents", contents))
        }
    }

    private fun itemFromJson(json: JSONObject): DesktopItem {
        val content = when {
            json.has("folder") -> folderFromJson(json.getJSONObject("folder"))
            json.has("widget") -> {
                val id = if (json.has("appWidgetId")) json.getInt("appWidgetId") else null
                ItemContent.Widget(keyFromJson(json.getJSONObject("widget")), id)
            }
            else -> iconFromJson(json)
        }
        val cell = Cell(json.getInt("column"), json.getInt("row"), json.getInt("width"), json.getInt("height"))
        return DesktopItem(json.getLong("id"), json.getLong("desktop"), cell, content)
    }

    private fun iconFromJson(json: JSONObject): ItemContent =
        if (json.has("shortcut")) shortcutFromJson(json.getJSONObject("shortcut"))
        else ItemContent.App(keyFromJson(json.getJSONObject("app")))

    private fun folderFromJson(json: JSONObject): ItemContent {
        val contents = json.getJSONArray("contents").map(::iconFromJson).distinct()
        if (contents.size < 2) throw JSONException("Thư mục phải có ít nhất hai thứ")
        return ItemContent.Folder(json.getString("name").take(Tokens.Folder.MAX_NAME_LENGTH), contents)
    }

    private fun shortcutToJson(shortcut: ItemContent.Shortcut) = JSONObject()
        .put("package", shortcut.key.packageName)
        .put("id", shortcut.key.id)
        .put("user", shortcut.key.user)
        .put("label", shortcut.label)

    private fun shortcutFromJson(json: JSONObject) = ItemContent.Shortcut(
        ShortcutKey(json.getString("package"), json.getString("id"), json.getLong("user")),
        json.getString("label"),
    )

    private fun keyToJson(key: AppKey) =
        JSONObject().put("package", key.packageName).put("class", key.className).put("user", key.user)

    private fun keyFromJson(json: JSONObject) =
        AppKey(json.getString("package"), json.getString("class"), json.getLong("user"))

    private fun <T> List<T>.toJson(entry: (T) -> JSONObject) = JSONArray().also { array -> forEach { array.put(entry(it)) } }

    private fun <T> JSONArray.map(entry: (JSONObject) -> T) = List(length()) { entry(getJSONObject(it)) }
}
