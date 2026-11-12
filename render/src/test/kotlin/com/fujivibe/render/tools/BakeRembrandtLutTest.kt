package com.fujivibe.render.tools

import com.fujivibe.render.Rgb
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BakeRembrandtLutTest {

    @Test
    fun `bakes a cube of the requested size`() {
        assertEquals(5, BakeRembrandtLut.bake(5).size)
        assertEquals(BakeRembrandtLut.GRID_SIZE, BakeRembrandtLut.bake().size)
    }

    @Test
    fun `each grid point is the correction of its own sRGB-encoded coordinate`() {
        val baked = BakeRembrandtLut.bake(5)

        for (r in 0 until 5) for (g in 0 until 5) for (b in 0 until 5) {
            val expected = RembrandtCorrection.correct(Rgb(r / 4f, g / 4f, b / 4f))
            val actual = baked.valueAt(r, g, b)
            assertEquals(expected.r, actual.r, 1e-6f)
            assertEquals(expected.g, actual.g, 1e-6f)
            assertEquals(expected.b, actual.b, 1e-6f)
        }
    }
}
