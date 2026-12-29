package com.alfrededison.aerolauncher.data

import com.alfrededison.aerolauncher.design.Tokens
import com.alfrededison.aerolauncher.layout.AppKey
import com.alfrededison.aerolauncher.layout.Cell
import com.alfrededison.aerolauncher.layout.Desktop
import com.alfrededison.aerolauncher.layout.DesktopItem
import com.alfrededison.aerolauncher.layout.ItemContent
import com.alfrededison.aerolauncher.layout.Layout
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Bản sao bố cục dạng JSON: các desktop, các ô và app ghim. File cũ không có `startPins`. */
object Backup {
    private const val VERSION = 1

    fun write(layout: Layout): String = JSONObject()
        .put("app", "AeroLauncher")
        .put("version", VERSION)
        .put("desktops", layout.desktops.toJson { JSONObject().put("id", it.id).put("name", it.name) })
        .put("items", layout.items.toJson(::itemToJson))
        .put("pins", layout.pins.toJson(::keyToJson))
        .put("startPins", layout.startPins.toJson(::keyToJson))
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
            Layout(desktops, items, root.getJSONArray("pins").map(::keyFromJson), startPins).fitPins()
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
        .apply {
            when (val content = item.content) {
                is ItemContent.App -> put("app", keyToJson(content.key))
                is ItemContent.Widget -> put("widget", keyToJson(content.provider)).put("appWidgetId", content.appWidgetId)
            }
        }

    private fun itemFromJson(json: JSONObject): DesktopItem {
        val content = if (json.has("app")) {
            ItemContent.App(keyFromJson(json.getJSONObject("app")))
        } else {
            val id = if (json.has("appWidgetId")) json.getInt("appWidgetId") else null
            ItemContent.Widget(keyFromJson(json.getJSONObject("widget")), id)
        }
        val cell = Cell(json.getInt("column"), json.getInt("row"), json.getInt("width"), json.getInt("height"))
        return DesktopItem(json.getLong("id"), json.getLong("desktop"), cell, content)
    }

    private fun keyToJson(key: AppKey) =
        JSONObject().put("package", key.packageName).put("class", key.className).put("user", key.user)

    private fun keyFromJson(json: JSONObject) =
        AppKey(json.getString("package"), json.getString("class"), json.getLong("user"))

    private fun <T> List<T>.toJson(entry: (T) -> JSONObject) = JSONArray().also { array -> forEach { array.put(entry(it)) } }

    private fun <T> JSONArray.map(entry: (JSONObject) -> T) = List(length()) { entry(getJSONObject(it)) }
}
