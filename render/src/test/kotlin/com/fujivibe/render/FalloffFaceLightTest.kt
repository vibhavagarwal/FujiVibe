package com.fujivibe.render

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FalloffFaceLightTest {

    private object PassthroughPipeline : RenderPipeline {
        override suspend fun render(source: PixelImage, selection: RenderSelection): PixelImage = source
    }

    private val rembrandt = RenderSelection.Simulation(FilmSimulation.REMBRANDT)
    private val size = 200

    private fun grey(level: Int) =
        PixelImage(size, size, IntArray(size * size) { 0xFF000000.toInt() or (level shl 16) or (level shl 8) or level })

    // A mid-grey photo (luma 0.5): below the brightness ceiling, so tests of the light itself see few effects of it.
    private fun photo() = grey(128)

    private fun red(image: PixelImage, x: Int, y: Int) = (image.pixels[y * size + x] ushr 16) and 0xFF

    // A face in the upper middle: 100 px wide and tall (half-size 50 px, above the pool's minimum of 20% of
    // the width = 40 px, so its own size is used), centred at (100, 70).
    private val face = Face(centerX = 0.5f, centerY = 0.35f, width = 0.5f, height = 0.5f, roll = 0f)

    private val shipped = FalloffRenderPipeline.REMBRANDT_PROFILE

    // Options the shipped profile has switched off (the user preferred the look without them), kept built and tested.
    private val withForeheadStretch = shipped.copy(foreheadStretch = 1.35f)
    private val withEyeLift = shipped.copy(shadowLift = 0.08f)
    private val withCapOutsideFace = shipped.copy(ceilingFrom = 1.1f, ceilingOver = 0.4f, foreheadStretch = 1.35f)

    private fun pipeline(face: Face? = this.face, profile: FalloffRenderPipeline.FalloffProfile = shipped) =
        FalloffRenderPipeline(
            PassthroughPipeline,
            faceProvider = { face },
            profiles = mapOf(FilmSimulation.REMBRANDT to profile),
        )

    @Test
    fun `the face itself is left fully lit`() = runTest {
        val result = pipeline().render(photo(), rembrandt)

        assertEquals(128, red(result, 100, 70))
    }

    @Test
    fun `light falls off smoothly from the face outward`() = runTest {
        val result = pipeline().render(photo(), rembrandt)

        var previous = 256
        for (y in 70 until 200 step 10) {
            val value = red(result, 100, y)
            assertTrue(value <= previous, "must not brighten moving away from the face at y=$y")
            previous = value
        }
    }

    @Test
    fun `far from the face it is dark, and the ground is warm umber, not neutral grey`() = runTest {
        val result = pipeline().render(photo(), rembrandt)

        assertTrue(red(result, 5, 190) < 60, "far from the face is dark: ${red(result, 5, 190)}")
        val pixel = result.pixels[190 * size + 5]
        assertTrue(((pixel ushr 16) and 0xFF) > ((pixel ushr 8) and 0xFF))
        assertTrue(((pixel ushr 8) and 0xFF) > (pixel and 0xFF))
    }

    @Test
    fun `the photographed wall is not shown far from the face`() = runTest {
        val bright = pipeline().render(grey(255), rembrandt)
        val dim = pipeline().render(grey(64), rembrandt)

        // A white wall and a dark wall end up within a few levels of each other.
        assertTrue(Math.abs(red(bright, 5, 190) - red(dim, 5, 190)) < 25)
    }

    @Test
    fun `the pool of light follows the head tilt`() = runTest {
        // A wide, short face rolled a quarter turn is tall and narrow on screen: it lights the pixel
        // above its centre more than the pixel the same distance to its side.
        val tilted = Face(centerX = 0.5f, centerY = 0.5f, width = 0.4f, height = 0.1f, roll = (Math.PI / 2).toFloat())

        val result = pipeline(tilted).render(photo(), rembrandt)

        assertTrue(red(result, 100, 100 - 40) > red(result, 100 - 40, 100) + 20)
    }

    @Test
    fun `a bright wall outside the face is capped, but a bright face is not`() = runTest {
        val white = pipeline().render(grey(255), rembrandt)

        // Inside the face box nothing is capped: white stays white. Just outside it the ceiling has
        // already pulled white well down relative to how lit that spot is.
        assertEquals(255, red(white, 100, 70))
        val grey = pipeline().render(photo(), rembrandt)
        val whiteRatio = red(white, 100, 160) / 255f
        val greyRatio = red(grey, 100, 160) / 128f
        assertTrue(whiteRatio < greyRatio - 0.08f, "white should lose more of its light: $whiteRatio vs $greyRatio")
    }

    @Test
    fun `a brighter photo never renders darker than a dimmer one at the same spot`() = runTest {
        // The brightness ceiling is a strictly increasing curve: a patch of wall in shade can never end up
        // brighter than the lit wall beside it, which is what made the patchy per-pixel version blotchy.
        for (spot in listOf(30 to 150, 100 to 160, 170 to 90, 100 to 190)) {
            var previous = -1
            for (level in 0..255 step 5) {
                val value = red(pipeline().render(grey(level), rembrandt), spot.first, spot.second)
                assertTrue(value >= previous, "non-monotonic at $spot: level $level gave $value after $previous")
                previous = value
            }
        }
    }

    @Test
    fun `with the cap moved outside the face, nothing inside the face box is dimmed, forehead included`() = runTest {
        // The cap once started 0.6 face half-sizes out, inside the face itself, so the cheeks and forehead lost
        // their highlights and only the centre of the face stayed bright (a glow in the middle, and a flat grey
        // patch on the forehead). With the cap moved out (an option; the shipped profile keeps its first, inside
        // start, which the user preferred) a white face must stay white right up to its box edge.
        val result = pipeline(profile = withCapOutsideFace).render(grey(255), rembrandt)

        // The face box is 100 px tall (half-size 50) centred at y=70: its edges are y=20 and y=120.
        for (offset in listOf(0, 20, 35, 45)) {
            assertTrue(red(result, 100, 70 + offset) >= 250, "below the centre by $offset: ${red(result, 100, 70 + offset)}")
            assertTrue(red(result, 100, 70 - offset) >= 250, "above the centre by $offset: ${red(result, 100, 70 - offset)}")
        }
        // The forehead, just above the box (the detector's box starts at the eyebrows), is covered by the upward stretch.
        assertTrue(red(result, 100, 70 - 60) >= 240, "forehead: ${red(result, 100, 10)}")
        // The cap does take hold farther out.
        assertTrue(red(result, 100, 190) < 200)
    }

    @Test
    fun `with the eye lift on, the darkest tones inside the face are lifted a little`() = runTest {
        val result = pipeline(profile = withEyeLift).render(grey(20), rembrandt)

        val lifted = red(result, 100, 70)
        assertTrue(lifted > 20 + 8, "dark pixels in the face should come up: $lifted")
        assertTrue(lifted < 20 + 45, "but only a little, not a grey haze: $lifted")
    }

    @Test
    fun `the lift fades out toward mid-grey and leaves brighter tones alone`() = runTest {
        // Mid-grey and brighter pixels in the face are untouched; the lift is zero by luma 0.5.
        assertEquals(128, red(pipeline(profile = withEyeLift).render(grey(128), rembrandt), 100, 70))
        assertEquals(200, red(pipeline(profile = withEyeLift).render(grey(200), rembrandt), 100, 70))
    }

    @Test
    fun `the lift stays inside the face and does not brighten the dark surroundings`() = runTest {
        val result = pipeline(profile = withEyeLift).render(grey(20), rembrandt)

        // Far from the face a dark pixel just becomes the ground: nowhere near the lifted face value.
        assertTrue(red(result, 5, 190) < red(result, 100, 70), "the face is lifted, the surround is not")
    }

    @Test
    fun `with the forehead stretch on, the forehead above the face box is lit at least as much as the chin below`() = runTest {
        // The detector's box runs from the eyebrows to the chin. With the pool stretched upward, a pixel 1.2
        // half-sizes above the centre is lit at least as much as one 1.2 half-sizes below it.
        val result = pipeline(profile = withForeheadStretch).render(photo(), rembrandt)

        assertTrue(red(result, 100, 70 - 60) >= red(result, 100, 70 + 60), "forehead ${red(result, 100, 10)} vs chin ${red(result, 100, 130)}")
    }

    @Test
    fun `a small face still gets a wide, gentle pool, not a bright disc`() = runTest {
        // A face only 20 px wide (half-size 10 px) would light a disc a few dozen pixels across; with the
        // minimum pool size (40 px half-size) the light reaches much farther.
        val tiny = Face(centerX = 0.5f, centerY = 0.35f, width = 0.1f, height = 0.1f, roll = 0f)

        val result = pipeline(tiny).render(photo(), rembrandt)

        // 30 px from the face: 3 half-sizes of the tiny face (about 37 without the minimum, nearly dark), but well
        // inside the stretched pool. It is not the full 128 because the brightness ceiling deliberately dims a
        // wall as bright as the face to about 71% of it, so no wall near the head outshines the face.
        assertTrue(red(result, 100, 100) > 70, "should still be lit 30 px from a tiny face: ${red(result, 100, 100)}")
    }

    @Test
    fun `a face already larger than the minimum keeps its own size`() = runTest {
        val big = Face(centerX = 0.5f, centerY = 0.35f, width = 0.9f, height = 0.9f, roll = 0f)
        val small = Face(centerX = 0.5f, centerY = 0.35f, width = 0.5f, height = 0.5f, roll = 0f)

        val bigResult = pipeline(big).render(photo(), rembrandt)
        val smallResult = pipeline(small).render(photo(), rembrandt)

        assertTrue(red(bigResult, 100, 150) > red(smallResult, 100, 150) + 10, "the bigger face should light farther")
    }

    @Test
    fun `no face found falls back to the oval`() = runTest {
        val withFace = pipeline().render(photo(), rembrandt)
        val withoutFace = pipeline(face = null).render(photo(), rembrandt)

        // The oval leaves the middle of the frame clear and darkens the corners, a different picture from the pool.
        assertEquals(128, red(withoutFace, 100, 84))
        assertTrue(red(withoutFace, 2, 2) < 60)
        assertTrue(withFace.pixels.toList() != withoutFace.pixels.toList())
    }

    @Test
    fun `looks without a falloff never ask for a face`() = runTest {
        var asked = false
        val pipeline = FalloffRenderPipeline(PassthroughPipeline, faceProvider = { asked = true; null })

        pipeline.render(photo(), RenderSelection.Simulation(FilmSimulation.CHARCOAL))
        pipeline.render(photo(), RenderSelection.Original)

        assertEquals(false, asked)
    }
}
