package com.fujivibe.render

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FalloffRenderPipelineTest {

    private object PassthroughPipeline : RenderPipeline {
        override suspend fun render(source: PixelImage, selection: RenderSelection): PixelImage = source
    }

    private val rembrandt = RenderSelection.Simulation(FilmSimulation.REMBRANDT)
    private val white = 0xFFFFFFFF.toInt()

    private fun solid(width: Int, height: Int, argb: Int) =
        PixelImage(width, height, IntArray(width * height) { argb })

    private fun red(pixel: Int) = (pixel ushr 16) and 0xFF

    @Test
    fun `Original and looks without a falloff pass through untouched`() = runTest {
        val source = solid(40, 40, white)
        val pipeline = FalloffRenderPipeline(PassthroughPipeline)

        assertSame(source, pipeline.render(source, RenderSelection.Original))
        assertSame(
            source,
            pipeline.render(source, RenderSelection.Simulation(FilmSimulation.CHARCOAL)),
        )
    }

    @Test
    fun `Rembrandt leaves the centre untouched and darkens the corners`() = runTest {
        val source = solid(100, 100, white)
        val result = FalloffRenderPipeline(PassthroughPipeline).render(source, rembrandt)

        assertEquals(255, red(result.pixels[42 * 100 + 50]))
        assertTrue(red(result.pixels[0]) < 90, "corner should sink toward the dark ground")
        assertTrue(red(result.pixels[99 * 100 + 99]) < 90)
    }

    @Test
    fun `darkness grows steadily from the centre outward`() = runTest {
        val source = solid(200, 200, white)
        val result = FalloffRenderPipeline(PassthroughPipeline).render(source, rembrandt)

        var previous = 256
        for (x in 100 downTo 0 step 5) {
            val value = red(result.pixels[84 * 200 + x])
            assertTrue(value <= previous, "must not brighten moving outward at x=$x")
            previous = value
        }
    }

    @Test
    fun `the ground is a warm umber, not neutral black`() = runTest {
        val result = FalloffRenderPipeline(PassthroughPipeline).render(solid(100, 100, 0xFF000000.toInt()), rembrandt)

        val corner = result.pixels[0]
        assertTrue(red(corner) > ((corner ushr 8) and 0xFF))
        assertTrue(((corner ushr 8) and 0xFF) > (corner and 0xFF))
    }

    @Test
    fun `alpha is preserved and output has the same size`() = runTest {
        val source = solid(30, 50, 0x80FFFFFF.toInt())
        val result = FalloffRenderPipeline(PassthroughPipeline).render(source, rembrandt)

        assertEquals(30, result.width)
        assertEquals(50, result.height)
        for (pixel in result.pixels) assertEquals(0x80, (pixel ushr 24) and 0xFF)
    }

    @Test
    fun `does not modify the inner pipeline's output in place`() = runTest {
        val source = solid(40, 40, white)
        val before = source.pixels.copyOf()

        FalloffRenderPipeline(PassthroughPipeline).render(source, rembrandt)

        assertTrue(before.contentEquals(source.pixels))
    }
}
