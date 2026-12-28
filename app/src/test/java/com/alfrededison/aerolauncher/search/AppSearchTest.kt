package com.alfrededison.aerolauncher.search

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Kết quả phải trùng với `search/search.js` trên mọi trường hợp trong `search/vectors.json`. */
class AppSearchTest {
    private class App(val name: SearchName, val usage: Double)

    private val apps = JSONArray(File("../search/sample-apps.json").readText()).objects()
        .map { App(SearchName(it.getString("name")), it.getDouble("usage")) }
    private val vectors = JSONObject(File("../search/vectors.json").readText())

    @Test
    fun `ket qua tim`() {
        val cases = vectors.getJSONArray("search").objects()
        assertEquals(28, cases.size)
        for (case in cases) {
            val mode = if (case.getString("mode") == "tap") SearchMode.Tap else SearchMode.Type
            val query = case.getString("query")
            val expected = case.getJSONArray("results").objects()
                .map { it.getString("name") to it.getJSONArray("matched").let { at -> List(at.length(), at::getInt) } }
            val actual = searchApps(apps, query, mode, { it.name }, { it.usage }).map { it.app.name.display to it.matched }
            assertEquals("$mode \"$query\"", expected, actual)
        }
    }

    @Test
    fun `chu con bam duoc`() {
        val cases = vectors.getJSONArray("nextLetters").objects()
        assertEquals(8, cases.size)
        for (case in cases) {
            val query = case.getString("query")
            val actual = nextLetters(apps.map { it.name }, query).filter { it in 'a'..'z' }.sorted().joinToString("")
            assertEquals("\"$query\"", case.getString("letters"), actual.uppercase())
        }
    }

    private fun JSONArray.objects() = List(length(), ::getJSONObject)
}
