package com.fujivibe.face

import com.fujivibe.render.Face
import kotlin.math.atan2

/**
 * One face as the detector reports it: the box in pixels of the image it was found in, and the two eyes
 * as fractions of that image (the detector's own units). Kept free of MediaPipe types so the geometry that
 * turns it into a render [Face] can be unit tested on the JVM.
 */
data class DetectedFace(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    /** The two eyes, in either order; null when the detector gave no keypoints. */
    val eyes: Pair<Eye, Eye>?,
    val score: Float,
) {
    data class Eye(val x: Float, val y: Float)

    val area: Float get() = width * height
}

/** The face with the biggest box, or null if there are none: the one a portrait is of. */
fun List<DetectedFace>.largest(): DetectedFace? = maxByOrNull { it.area }

/**
 * This face as the render module wants it: centre and size as fractions of the [imageWidth] x
 * [imageHeight] image it was found in, and the head tilt from the line between the eyes, in radians,
 * positive clockwise on screen (the right eye lower than the left one). Without keypoints the tilt is 0.
 */
fun DetectedFace.toFace(imageWidth: Int, imageHeight: Int): Face {
    val w = imageWidth.toFloat()
    val h = imageHeight.toFloat()
    val roll = eyes?.let { (first, second) ->
        val (leftEye, rightEye) = if (first.x <= second.x) first to second else second to first
        atan2((rightEye.y - leftEye.y) * h, (rightEye.x - leftEye.x) * w)
    } ?: 0f
    return Face(
        centerX = (left + width / 2f) / w,
        centerY = (top + height / 2f) / h,
        width = width / w,
        height = height / h,
        roll = roll,
    )
}
