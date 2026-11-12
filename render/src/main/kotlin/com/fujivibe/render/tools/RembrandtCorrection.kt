package com.fujivibe.render.tools

import com.fujivibe.render.Rgb
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Pointwise Rembrandt correction: warm white balance, a low-key tone curve, earth-tone color, then a
 * umber/cream split-tone. The look is chiaroscuro: shadows crushed hard and kept warm (never neutral
 * black), highlights rolled off and creamy, and a palette of umber, ochre and sienna with blues and
 * greens pulled back. The edge falloff and canvas texture are spatial, so they live in
 * `FalloffRenderPipeline` and `GrainRenderPipeline`, not here. Every constant is a starting guess:
 * re-run `BakeRembrandtLut` after editing one. See `.scratch/rembrandt/spec.md`.
 */
object RembrandtCorrection {

    /** Warm white balance, as per-channel gains applied before the tone curve. */
    const val WB_RED_GAIN = 1.04f
    const val WB_BLUE_GAIN = 0.93f

    /**
     * Low-key tone: `x^LOW_KEY_GAMMA` darkens everything below white (gamma > 1), then a mild S-curve
     * (`x^p / (x^p + (1-x)^p)`) deepens the shadows further. Both are fixed at 0 and 1, so white stays
     * white until the split-tone tints it.
     */
    const val LOW_KEY_GAMMA = 1.45f
    const val S_CURVE_STEEPNESS = 1.35f

    /**
     * Saturation multipliers by hue family. Rembrandt's palette is earth tones, so the warm hues
     * (red, orange, yellow: skin lives here) keep most of their color, magenta and purple go back
     * some, and the cool hues (green, cyan, blue) go back hard.
     */
    const val WARM_SATURATION = 0.92f
    const val MAGENTA_SATURATION = 0.55f
    const val COOL_SATURATION = 0.30f

    /** Hue boundaries in degrees: warm runs to [WARM_END], cool spans [COOL_START]..[COOL_END]. */
    const val WARM_END = 65f
    const val COOL_START = 95f
    const val COOL_END = 255f
    const val MAGENTA_START = 295f
    const val WARM_RETURN = 345f

    /**
     * Shadow split-tone: black is pulled toward [UMBER] by [SHADOW_TINT], fading out by mid-grey
     * (weight `(1 - luma)^2`). This is also what keeps the blacks warm and slightly lifted.
     */
    val UMBER = Rgb(0.26f, 0.15f, 0.07f)
    const val SHADOW_TINT = 0.30f

    /** Highlight split-tone: whites are multiplied toward cream, by weight `luma^2`. */
    val CREAM = Rgb(1.00f, 0.975f, 0.89f)

    fun whiteBalance(rgb: Rgb): Rgb = Rgb(
        (rgb.r * WB_RED_GAIN).coerceIn(0f, 1f),
        rgb.g,
        (rgb.b * WB_BLUE_GAIN).coerceIn(0f, 1f),
    )

    /** Monotonic, `0 -> 0` and `1 -> 1`; below the identity everywhere in between. */
    fun toneCurve(x: Float): Float {
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        val darkened = x.toDouble().pow(LOW_KEY_GAMMA.toDouble())
        val up = darkened.pow(S_CURVE_STEEPNESS.toDouble())
        val down = (1.0 - darkened).pow(S_CURVE_STEEPNESS.toDouble())
        return (up / (up + down)).toFloat()
    }

    /** Saturation multiplier for a hue in degrees (0..360), blending smoothly between families. */
    fun saturationFor(hue: Float): Float = when {
        hue <= WARM_END -> WARM_SATURATION
        hue < COOL_START -> lerp(WARM_SATURATION, COOL_SATURATION, smooth((hue - WARM_END) / (COOL_START - WARM_END)))
        hue <= COOL_END -> COOL_SATURATION
        hue < MAGENTA_START -> lerp(COOL_SATURATION, MAGENTA_SATURATION, smooth((hue - COOL_END) / (MAGENTA_START - COOL_END)))
        hue < WARM_RETURN -> lerp(MAGENTA_SATURATION, WARM_SATURATION, smooth((hue - MAGENTA_START) / (WARM_RETURN - MAGENTA_START)))
        else -> WARM_SATURATION
    }

    fun luma(rgb: Rgb): Float = 0.2126f * rgb.r + 0.7152f * rgb.g + 0.0722f * rgb.b

    fun correct(rgb: Rgb): Rgb {
        val warmed = whiteBalance(rgb)
        val toned = Rgb(toneCurve(warmed.r), toneCurve(warmed.g), toneCurve(warmed.b))
        val colored = scaleSaturation(toned)
        return splitTone(colored)
    }

    private fun scaleSaturation(rgb: Rgb): Rgb {
        val maxC = max(rgb.r, max(rgb.g, rgb.b))
        val minC = min(rgb.r, min(rgb.g, rgb.b))
        val delta = maxC - minC
        if (delta < 1e-6f) return rgb
        val hue = hueOf(rgb, maxC, delta)
        val factor = saturationFor(hue)
        // Saturation scales the distance from the pixel's own grey (its max channel kept as value).
        return Rgb(
            maxC - (maxC - rgb.r) * factor,
            maxC - (maxC - rgb.g) * factor,
            maxC - (maxC - rgb.b) * factor,
        )
    }

    private fun hueOf(rgb: Rgb, maxC: Float, delta: Float): Float {
        val sector = when (maxC) {
            rgb.r -> ((rgb.g - rgb.b) / delta).let { if (it < 0f) it + 6f else it }
            rgb.g -> (rgb.b - rgb.r) / delta + 2f
            else -> (rgb.r - rgb.g) / delta + 4f
        }
        return sector * 60f
    }

    private fun splitTone(rgb: Rgb): Rgb {
        val l = luma(rgb).coerceIn(0f, 1f)
        val shadowWeight = (1f - l) * (1f - l) * SHADOW_TINT
        val highlightWeight = l * l
        return Rgb(
            splitChannel(rgb.r, UMBER.r, CREAM.r, shadowWeight, highlightWeight),
            splitChannel(rgb.g, UMBER.g, CREAM.g, shadowWeight, highlightWeight),
            splitChannel(rgb.b, UMBER.b, CREAM.b, shadowWeight, highlightWeight),
        )
    }

    private fun splitChannel(value: Float, shadow: Float, highlight: Float, shadowWeight: Float, highlightWeight: Float): Float {
        val shadowed = value + (shadow - value) * shadowWeight
        val creamed = shadowed * (1f + (highlight - 1f) * highlightWeight)
        return creamed.coerceIn(0f, 1f)
    }

    private fun smooth(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
