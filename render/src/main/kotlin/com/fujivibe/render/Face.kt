package com.fujivibe.render

/**
 * Where the subject's face is in a Capture, as fractions of the image so it applies at any
 * resolution: [centerX] and [centerY] are the centre of the face box, [width] and [height] its size
 * (eyebrows to chin), and [roll] is the head tilt in radians, positive clockwise on screen.
 */
class Face(val centerX: Float, val centerY: Float, val width: Float, val height: Float, val roll: Float) {
    init {
        require(width > 0f && height > 0f) { "face must have a size, got ${width}x$height" }
    }
}

/**
 * Finds the face to light. Behind a seam for the same reason as [SubjectMaskProvider]: `:render` stays
 * plain JVM, the app supplies an on-device detector, the preview tool reads a file and tests use fakes.
 * Returns the largest face, or null when there is none.
 */
fun interface FaceProvider {
    suspend fun faceFor(source: PixelImage): Face?
}
