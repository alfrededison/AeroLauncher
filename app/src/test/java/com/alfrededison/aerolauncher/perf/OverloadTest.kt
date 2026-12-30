package com.alfrededison.aerolauncher.perf

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Cùng bộ mẫu với bản tham chiếu `perf/overload.js`. */
class OverloadTest {
    private val vectors = JSONObject(File("../perf/vectors.json").readText())

    @Test
    fun `bao ban khi giu du lau`() {
        each("overload") {
            assertEquals(it.getString("name"), it.flags("over"), it.run(Threshold.CpuOver))
            assertEquals(it.getString("name"), it.flags("busy"), it.run(Threshold.CpuBusy))
        }
        each("gpu") { assertEquals(it.getString("name"), it.flags("busy"), it.run(Threshold.GpuBusy)) }
    }

    @Test
    fun `doi so doc duoc ra phan tram va mA`() {
        each("percent") { assertEquals(it.optInt("want", -1), clockPercent(it.longs("cur"), it.longs("max")) ?: -1) }
        each("milliAmps") { assertEquals(it.getDouble("want"), milliAmps(it.getLong("raw")), 1e-6) }
        each("gpuText") { assertEquals("$it", it.optInt("want", -1), gpuPercent(it.optString("text")) ?: -1) }
    }

    private fun each(key: String, check: (JSONObject) -> Unit) {
        val cases = vectors.getJSONArray(key)
        assert(cases.length() > 0)
        repeat(cases.length()) { check(cases.getJSONObject(it)) }
    }

    private fun JSONObject.run(threshold: Threshold): List<Boolean> {
        val counter = BusyCounter(getInt("rateMs"), threshold)
        return getJSONArray("samples").let { samples ->
            List(samples.length()) { counter.push(if (samples.isNull(it)) null else samples.getInt(it)) }
        }
    }

    private fun JSONObject.flags(key: String) = getJSONArray(key).let { List(it.length(), it::getBoolean) }
    private fun JSONObject.longs(key: String): List<Long> = getJSONArray(key).let { list: JSONArray -> List(list.length(), list::getLong) }
}
