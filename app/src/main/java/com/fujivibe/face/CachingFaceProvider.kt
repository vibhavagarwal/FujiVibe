package com.fujivibe.face

import com.fujivibe.render.Face
import com.fujivibe.render.FaceProvider
import com.fujivibe.render.PixelImage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Asks [delegate] for the face once and remembers the answer, including "no face". One instance is made
 * per Capture: Review renders the same Capture over and over (every swipe back to the look, the sharper
 * zoomed render, the full-resolution Export), at different resolutions, and a face is found as fractions
 * of the image, so the first answer holds for all of them. Detection runs only when a look that needs
 * a face is first shown, never for the others.
 */
class CachingFaceProvider(private val delegate: FaceProvider) : FaceProvider {

    private val lock = Mutex()
    private var resolved = false
    private var face: Face? = null

    override suspend fun faceFor(source: PixelImage): Face? = lock.withLock {
        if (!resolved) {
            face = delegate.faceFor(source)
            resolved = true
        }
        face
    }
}
