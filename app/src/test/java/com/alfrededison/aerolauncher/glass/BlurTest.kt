package com.alfrededison.aerolauncher.glass

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurTest {
    @Test
    fun `anh mot mau giu nguyen`() {
        val pixels = IntArray(40 * 30) { 0xFF336699.toInt() }
        assertArrayEquals(pixels, gaussianBlur(pixels, 40, 30, 5f))
    }

    @Test
    fun `mep sang toi gan dung Gauss`() {
        val size = 121
        for (sigma in listOf(2.6f, 6f, 11f)) {
            val pixels = IntArray(size * size) { if (it % size < size / 2) 0xFF000000.toInt() else -1 }
            val row = gaussianBlur(pixels, size, size, sigma).copyOfRange(60 * size, 61 * size).map { it and 0xFF }
            for (x in 0 until size) {
                val expected = 255 * cumulative((x + .5 - size / 2) / sigma)
                assertTrue("sigma=$sigma x=$x: ${row[x]} khác $expected", abs(row[x] - expected) < 8)
            }
        }
    }

    @Test
    fun `phuong sai cua ba luot gan sigma binh phuong`() {
        for (sigma in listOf(2f, 2.6f, 4f, 11f, 20f)) {
            val variance = boxRadii(sigma).sumOf { ((2 * it + 1) * (2 * it + 1) - 1) / 12.0 }
            assertEquals(sigma.toDouble(), sqrt(variance), .3)
        }
        assertArrayEquals(intArrayOf(0, 0, 0), boxRadii(0f))
    }

    @Test
    fun `anh nho hon ban kinh khong loi`() {
        assertEquals(6, gaussianBlur(IntArray(6) { -1 }, 3, 2, 20f).size)
    }

    @Test
    fun `bao hoa giu nguyen mau xam va day mau ruc`() {
        val pixels = intArrayOf(0xFF808080.toInt(), 0xFF804040.toInt())
        saturate(pixels, 1.2f)
        assertEquals(0xFF808080.toInt(), pixels[0])
        assertEquals(0xFF8A3D3D.toInt(), pixels[1])
    }

    // Xấp xỉ Abramowitz-Stegun của hàm phân phối chuẩn
    private fun cumulative(z: Double): Double {
        val t = 1 / (1 + .2316419 * abs(z))
        val tail = .3989423 * exp(-z * z / 2) *
            t * (.3193815 + t * (-.3565638 + t * (1.781478 + t * (-1.821256 + t * 1.330274))))
        return if (z > 0) 1 - tail else tail
    }
}
