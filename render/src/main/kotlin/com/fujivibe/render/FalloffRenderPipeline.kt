package com.fujivibe.render

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * [RenderPipeline] decorator: renders through [inner] unchanged, then, only for the looks in
 * [FALLOFF_PROFILES], sinks the picture into a dark painted ground. Never touches [inner] itself.
 * It has two modes (ADR 0015):
 *
 * - **Face light** (a face from [faceProvider]): the face is a pool of light, as in a Rembrandt
 *   portrait, and everything falls off smoothly into shadow with distance from it. Nothing depends on
 *   an exact edge, so there are no contours to smudge; an attempt to cut the subject out with a
 *   segmentation mask was rejected for exactly that reason.
 * - **Geometric** (no face found): an ellipse across the frame. It cannot tell a wall from a face, so it
 *   is visibly oval, and is only the fallback.
 */
class FalloffRenderPipeline(
    private val inner: RenderPipeline,
    private val faceProvider: FaceProvider = FaceProvider { null },
    /** Which looks get a falloff, and how. Tests pass their own to exercise options the shipped profile has off. */
    private val profiles: Map<FilmSimulation, FalloffProfile> = FALLOFF_PROFILES,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : RenderPipeline {

    override suspend fun render(source: PixelImage, selection: RenderSelection): PixelImage {
        val rendered = inner.render(source, selection)
        val filmSimulation = (selection as? RenderSelection.Simulation)?.filmSimulation
        val profile = profiles[filmSimulation] ?: return rendered
        // Asked of the source, not the graded image: a dark, graded image is harder to analyse. Only looks
        // that have a falloff get here, so a Capture with other looks never pays for face detection.
        val face = faceProvider.faceFor(source)
        return withContext(dispatcher) {
            if (face != null) applyFaceLight(rendered, profile, face) else applyOval(rendered, profile)
        }
    }

    /** 0 inside the frame's clear ellipse, easing to 1 at its outer edge. */
    private fun frameEdge(u: Float, v: Float, profile: FalloffProfile): Float {
        val dx = (u - profile.centerX) / profile.radiusX
        val dy = (v - profile.centerY) / profile.radiusY
        val distanceSquared = dx * dx + dy * dy
        val innerSquared = profile.innerRadius * profile.innerRadius
        val outerSquared = profile.outerRadius * profile.outerRadius
        if (distanceSquared <= innerSquared) return 0f
        return smoothstep(((distanceSquared - innerSquared) / (outerSquared - innerSquared)).coerceIn(0f, 1f))
    }

    private suspend fun applyOval(image: PixelImage, profile: FalloffProfile): PixelImage {
        val width = image.width
        val outPixels = IntArray(image.pixels.size)
        val widthDivisor = width.coerceAtLeast(1).toFloat()
        val heightDivisor = image.height.coerceAtLeast(1).toFloat()

        parallelBands(image.pixels.size) { band ->
            for (index in band) {
                val y = index / width
                val x = index - y * width
                val weight = frameEdge((x + 0.5f) / widthDivisor, (y + 0.5f) / heightDivisor, profile) * profile.strength
                outPixels[index] = if (weight <= 0f) image.pixels[index] else blendToTarget(image.pixels[index], profile.ground, weight)
            }
        }
        return PixelImage(image.width, image.height, outPixels)
    }

    private suspend fun applyFaceLight(image: PixelImage, profile: FalloffProfile, face: Face): PixelImage {
        val width = image.width
        val outPixels = IntArray(image.pixels.size)
        val widthDivisor = width.coerceAtLeast(1).toFloat()
        val heightDivisor = image.height.coerceAtLeast(1).toFloat()
        val faceHalfWidth = (face.width * widthDivisor / 2f).coerceAtLeast(1f)
        val faceHalfHeight = (face.height * heightDivisor / 2f).coerceAtLeast(1f)
        // The pool is never smaller than a fraction of the frame, however small the face: a small pool is a
        // bright disc on a flat wall, which reads as a halo, while a large one is a gentle gradient. A face
        // larger than that minimum keeps its own size. [poolScale] is how much the pool is stretched.
        val poolScale = max(1f, profile.poolMinHalfSize * widthDivisor / max(faceHalfWidth, faceHalfHeight))
        val halfWidth = faceHalfWidth * poolScale
        val halfHeight = faceHalfHeight * poolScale
        val cosRoll = cos(face.roll)
        val sinRoll = sin(face.roll)
        // No background should be brighter than the face itself: the ceiling follows the face's own
        // brightness, so a dark, backlit face gets a low ceiling and the wall behind it is not a bright disc.
        val ceiling = (faceLuma(image, face) * profile.ceilingRatio).coerceIn(profile.ceilingMin, profile.ceilingMax)

        parallelBands(image.pixels.size) { band ->
            for (index in band) {
                val y = index / width
                val x = index - y * width
                val u = (x + 0.5f) / widthDivisor
                val v = (y + 0.5f) / heightDivisor

                // Distance from the face centre, in face half-sizes, in the face's own tilted axes.
                val px = (u - face.centerX) * widthDivisor
                val py = (v - face.centerY) * heightDivisor
                val fx = (px * cosRoll + py * sinRoll) / halfWidth
                val fy = (-px * sinRoll + py * cosRoll) / halfHeight
                // The detector's box runs from the eyebrows to the chin, so the forehead lies just outside it:
                // stretch the pool upward (negative fy is up in the face's axes) so the forehead is inside the
                // pool and under the brightness ceiling's start. Without this the ceiling flattened the
                // forehead's highlight into a dull grey patch.
                val distance = sqrt(fx * fx + (if (fy < 0f) fy / profile.foreheadStretch else fy).let { it * it })
                // The same distance in units of the real face box, for what must stay inside the face itself.
                val faceBoxDistance = sqrt(fx * fx + fy * fy) * poolScale

                // Fully lit out to poolInner, then a Gaussian tail: it never reaches zero at a fixed radius, so
                // there is no rim where a bright flat background would show the edge of the pool.
                val beyond = (distance - profile.poolInner).coerceAtLeast(0f) / profile.poolSigma
                val pool = Math.exp((-0.5f * beyond * beyond).toDouble()).toFloat()
                val weight = profile.faceStrength * (1f - pool)

                // A soft ceiling on brightness outside the face box: a white wall or sky inside the pool is
                // far brighter than a face and would glow like a spotlight halo. It is a smooth, strictly
                // increasing curve of the pixel's own brightness (so a shaded patch of wall never ends up
                // brighter than the lit wall around it, which patchy per-pixel dimming does), and it fades in
                // with distance so nothing inside the face box is touched: teeth and eye highlights keep
                // their light. It is measured from the real face box, not the stretched pool: it must still
                // start right outside the face, or the wall hugging a small head stays bright.
                val pixel = image.pixels[index]
                val luma = (0.2126f * ((pixel ushr 16) and 0xFF) + 0.7152f * ((pixel ushr 8) and 0xFF) + 0.0722f * (pixel and 0xFF)) / 255f
                val ratio = limiterRatio(luma, ceiling)
                val ramp = smoothstep(((distance * poolScale - profile.ceilingFrom) / profile.ceilingOver).coerceIn(0f, 1f))
                val scale = 1f + (ratio - 1f) * ramp

                // The low-key grade crushes the shadows hard, and in a face that is the eyes: they sink into
                // black pits. Inside the face box, lift the darkest tones a little (most at black, none by
                // mid-grey), warmed so the lift is not a grey haze. It only adds to dark pixels, by an amount
                // that falls as they get brighter, so brighter pixels still never render darker.
                val darkness = (1f - 2f * luma).coerceAtLeast(0f)
                val inFace = 1f - smoothstep(((faceBoxDistance - 0.8f) / 0.4f).coerceIn(0f, 1f))
                val lift = profile.shadowLift * darkness * darkness * inFace
                val lifted = if (lift <= 0f) pixel else liftShadows(pixel, lift)
                outPixels[index] = blendToTarget(lifted, profile.ground, weight, scale, profile.shadowWarmth)
            }
        }
        return PixelImage(image.width, image.height, outPixels)
    }

    private fun smoothstep(t: Float): Float = t * t * (3f - 2f * t)

    /** Adds [lift] (0..1 of full scale) to the pixel, a little less to green and blue than to red: a warm lift. */
    private fun liftShadows(pixel: Int, lift: Float): Int {
        val a = (pixel ushr 24) and 0xFF
        val r = (((pixel ushr 16) and 0xFF) + lift * 255f).toInt().coerceAtMost(255)
        val g = (((pixel ushr 8) and 0xFF) + lift * 255f * 0.82f).toInt().coerceAtMost(255)
        val b = ((pixel and 0xFF) + lift * 255f * 0.62f).toInt().coerceAtMost(255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** Mean brightness (0..1) over an 8x8 grid of samples across the middle of the face box. */
    private fun faceLuma(image: PixelImage, face: Face): Float {
        var sum = 0f
        for (i in 0 until 8) for (j in 0 until 8) {
            val u = face.centerX + (i - 3.5f) / 3.5f * face.width * 0.25f
            val v = face.centerY + (j - 3.5f) / 3.5f * face.height * 0.25f
            val x = (u * image.width).toInt().coerceIn(0, image.width - 1)
            val y = (v * image.height).toInt().coerceIn(0, image.height - 1)
            val pixel = image.pixels[y * image.width + x]
            sum += (0.2126f * ((pixel ushr 16) and 0xFF) + 0.7152f * ((pixel ushr 8) and 0xFF) + 0.0722f * (pixel and 0xFF)) / 255f
        }
        return sum / 64f
    }

    /**
     * Multiplier that maps brightness `x` onto `x / sqrt(1 + (x / ceiling)^2)`: about 1 well below
     * [ceiling], easing toward [ceiling] as x grows. The curve it traces is strictly increasing in `x`.
     * A sharper knee (an exponent of 4) gave flat grey plates on bright shirts and hats: this one keeps
     * a little of their shading.
     */
    private fun limiterRatio(x: Float, ceiling: Float): Float {
        val q = x / ceiling
        return 1f / Math.sqrt((1f + q * q).toDouble()).toFloat()
    }

    /**
     * Blends [pixel] (first scaled by [scale]) toward [target] by [weight]. The part of the pixel that
     * survives is also warmed by [warmth] in proportion to [weight]: red up, blue down. A wall pulled
     * into shadow would otherwise stay the wall's cool grey, which reads as a plain vignette; a
     * Rembrandt shadow is brown.
     */
    private fun blendToTarget(pixel: Int, target: Rgb, weight: Float, scale: Float = 1f, warmth: Float = 0f): Int {
        val a = (pixel ushr 24) and 0xFF
        val r = (pixel ushr 16) and 0xFF
        val g = (pixel ushr 8) and 0xFF
        val b = pixel and 0xFF
        val keep = 1f - weight
        val tint = warmth * weight
        val outR = (r * scale * (1f + tint) * keep + target.r * 255f * weight + 0.5f).toInt().coerceIn(0, 255)
        val outG = (g * scale * keep + target.g * 255f * weight + 0.5f).toInt().coerceIn(0, 255)
        val outB = (b * scale * (1f - 2f * tint) * keep + target.b * 255f * weight + 0.5f).toInt().coerceIn(0, 255)
        return (a shl 24) or (outR shl 16) or (outG shl 8) or outB
    }

    /**
     * One look's falloff.
     *
     * **Face light:** distances are in face half-sizes from the face centre. The pool is fully lit out to
     * [poolInner] and then falls off as a Gaussian tail of width [poolSigma] (no fixed outer radius, so no
     * visible rim). The face's half-size is raised to at least [poolMinHalfSize] of the image width, so a
     * small face still gets a wide, gentle pool and not a bright disc. Every pixel moves up to [faceStrength]
     * of the way toward [ground], warmed by [shadowWarmth]. Outside the face box (fading in from
     * [ceilingFrom] over [ceilingOver] face half-sizes) brightness is also softly capped at the face's own
     * mean brightness times [ceilingRatio] (kept within [ceilingMin]..[ceilingMax], on a 0..1 scale), so no
     * wall near the head is brighter than the face and it does not read as a spotlight halo.
     *
     * **Geometric (no face):** the frame centre (as fractions of the frame, with radii) is clear inside
     * [innerRadius] and eases to [strength] of the way toward [ground] at [outerRadius].
     */
    data class FalloffProfile(
        val centerX: Float,
        val centerY: Float,
        val radiusX: Float,
        val radiusY: Float,
        val innerRadius: Float,
        val outerRadius: Float,
        val strength: Float,
        val poolInner: Float,
        val poolSigma: Float,
        val poolMinHalfSize: Float,
        val faceStrength: Float,
        val ceilingRatio: Float,
        val ceilingMin: Float,
        val ceilingMax: Float,
        val ceilingFrom: Float,
        val ceilingOver: Float,
        val foreheadStretch: Float,
        val shadowLift: Float,
        val shadowWarmth: Float,
        val ground: Rgb,
    )

    companion object {
        /** Faces sit in the upper half of a portrait, so the geometric fallback's clear centre is above the middle. */
        val REMBRANDT_PROFILE = FalloffProfile(
            centerX = 0.5f,
            centerY = 0.42f,
            radiusX = 0.58f,
            radiusY = 0.58f,
            innerRadius = 0.35f,
            outerRadius = 1.0f,
            strength = 0.92f,
            // These are the values the user chose after trying three versions on the phone (ADR 0015): the first
            // one. Its brightness cap starts inside the face box (0.8), which is not ideal but is the look they
            // liked; the later tightening that "fixed" the glow around the head made the face look worse.
            poolInner = 0.9f,
            poolSigma = 1.1f,
            poolMinHalfSize = 0.20f,
            faceStrength = 0.94f,
            ceilingRatio = 1.5f,
            ceilingMin = 0.45f,
            ceilingMax = 0.70f,
            ceilingFrom = 0.8f,
            ceilingOver = 0.5f,
            // Two options that are built and tested but switched off here, because the user preferred the look
            // without them: stretching the pool up over the forehead (1.35 tried) and lifting the darkest tones
            // in the face so the eyes keep detail (0.08 tried).
            foreheadStretch = 1.0f,
            shadowLift = 0.0f,
            shadowWarmth = 0.16f,
            ground = Rgb(0.06f, 0.035f, 0.02f),
        )

        /** Which Film Simulations get a falloff. Looks not listed pass through untouched. */
        val FALLOFF_PROFILES: Map<FilmSimulation, FalloffProfile> = mapOf(
            FilmSimulation.REMBRANDT to REMBRANDT_PROFILE,
        )
    }
}
