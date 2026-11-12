package com.fujivibe.render.tools

import com.fujivibe.render.Rgb
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RembrandtCorrectionTest {

    @Test
    fun `tone curve is fixed at both ends`() {
        assertEquals(0f, RembrandtCorrection.toneCurve(0f), 1e-6f)
        assertEquals(1f, RembrandtCorrection.toneCurve(1f), 1e-6f)
    }

    @Test
    fun `tone curve is monotonic and darker than the identity in the midtones`() {
        val outputs = (0..100).map { RembrandtCorrection.toneCurve(it / 100f) }

        for (i in 1 until outputs.size) assertTrue(outputs[i] >= outputs[i - 1])
        assertTrue(RembrandtCorrection.toneCurve(0.5f) < 0.4f, "low-key: mid-grey should land well below 0.5")
        assertTrue(RembrandtCorrection.toneCurve(0.25f) < 0.15f, "shadows should be crushed")
    }

    @Test
    fun `black stays a warm dark brown, never neutral and never pure black`() {
        val black = RembrandtCorrection.correct(Rgb(0f, 0f, 0f))

        assertTrue(black.r > black.g && black.g > black.b, "expected warm: $black")
        assertTrue(black.r > 0.02f && black.r < 0.15f, "expected slightly lifted, still dark: $black")
    }

    @Test
    fun `white stays bright but turns creamy`() {
        val white = RembrandtCorrection.correct(Rgb(1f, 1f, 1f))

        assertTrue(white.r > 0.95f)
        assertTrue(white.b < white.r, "highlights should be warm: $white")
        assertTrue(white.b > 0.7f, "cream, not yellow: $white")
    }

    @Test
    fun `a neutral grey ramp is warm and monotonic`() {
        var previous = -1f
        for (i in 0..20) {
            val v = i / 20f
            val out = RembrandtCorrection.correct(Rgb(v, v, v))
            assertTrue(out.r >= out.b, "grey $v should not go blue: $out")
            val l = RembrandtCorrection.luma(out)
            assertTrue(l >= previous - 1e-5f, "luma must not decrease at $v")
            previous = l
        }
    }

    @Test
    fun `blue sky loses far more saturation than skin`() {
        fun saturation(c: Rgb): Float {
            val max = maxOf(c.r, c.g, c.b)
            val min = minOf(c.r, c.g, c.b)
            return if (max <= 0f) 0f else (max - min) / max
        }
        val sky = Rgb(0.45f, 0.65f, 0.95f)
        val skin = Rgb(0.85f, 0.62f, 0.50f)

        val skyIn = saturation(sky)
        val skyOut = saturation(RembrandtCorrection.correct(sky))
        val skinIn = saturation(skin)
        val skinOut = saturation(RembrandtCorrection.correct(skin))

        assertTrue(skyOut / skyIn < 0.6f, "sky should be heavily desaturated")
        assertTrue(skinOut / skinIn > 0.85f, "skin should keep its color")
    }

    @Test
    fun `skin keeps a warm orange hue`() {
        val out = RembrandtCorrection.correct(Rgb(0.80f, 0.58f, 0.46f))

        assertTrue(out.r > out.g && out.g > out.b, "skin should stay r > g > b: $out")
    }

    @Test
    fun `saturation multiplier blends smoothly through every hue`() {
        var previous = RembrandtCorrection.saturationFor(0f)
        for (hue in 1..360) {
            val current = RembrandtCorrection.saturationFor(hue.toFloat())
            assertTrue(Math.abs(current - previous) < 0.05f, "jump at hue $hue: $previous -> $current")
            previous = current
        }
    }

    @Test
    fun `output always stays inside the unit cube`() {
        for (r in 0..4) for (g in 0..4) for (b in 0..4) {
            val out = RembrandtCorrection.correct(Rgb(r / 4f, g / 4f, b / 4f))
            for (channel in listOf(out.r, out.g, out.b)) assertTrue(channel in 0f..1f)
        }
    }
}
