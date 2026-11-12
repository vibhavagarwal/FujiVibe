package com.fujivibe.face

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class FaceGeometryTest {

    private fun detected(
        left: Float = 100f, top: Float = 200f, width: Float = 300f, height: Float = 300f,
        eyes: Pair<DetectedFace.Eye, DetectedFace.Eye>? = null, score: Float = 0.9f,
    ) = DetectedFace(left, top, width, height, eyes, score)

    @Test
    fun `centre and size are fractions of the image the face was found in`() {
        val face = detected(left = 100f, top = 200f, width = 300f, height = 300f).toFace(1000, 2000)

        assertEquals(0.25f, face.centerX, 1e-6f) // (100 + 150) / 1000
        assertEquals(0.175f, face.centerY, 1e-6f) // (200 + 150) / 2000
        assertEquals(0.3f, face.width, 1e-6f)
        assertEquals(0.15f, face.height, 1e-6f)
    }

    @Test
    fun `the same face at two resolutions gives the same result`() {
        val small = detected(left = 50f, top = 100f, width = 150f, height = 150f).toFace(500, 1000)
        val large = detected(left = 100f, top = 200f, width = 300f, height = 300f).toFace(1000, 2000)

        assertEquals(small.centerX, large.centerX, 1e-6f)
        assertEquals(small.centerY, large.centerY, 1e-6f)
        assertEquals(small.width, large.width, 1e-6f)
        assertEquals(small.height, large.height, 1e-6f)
    }

    @Test
    fun `level eyes give no tilt`() {
        val face = detected(eyes = DetectedFace.Eye(0.4f, 0.3f) to DetectedFace.Eye(0.6f, 0.3f)).toFace(1000, 1000)

        assertEquals(0f, face.roll, 1e-6f)
    }

    @Test
    fun `the right eye lower than the left tilts clockwise, a positive roll`() {
        val face = detected(eyes = DetectedFace.Eye(0.4f, 0.3f) to DetectedFace.Eye(0.6f, 0.4f)).toFace(1000, 1000)

        // 0.1 down over 0.2 across, on a square image: atan(0.5).
        assertEquals(Math.atan(0.5).toFloat(), face.roll, 1e-5f)
    }

    @Test
    fun `the right eye higher than the left tilts anticlockwise, a negative roll`() {
        val face = detected(eyes = DetectedFace.Eye(0.4f, 0.4f) to DetectedFace.Eye(0.6f, 0.3f)).toFace(1000, 1000)

        assertEquals(-Math.atan(0.5).toFloat(), face.roll, 1e-5f)
    }

    @Test
    fun `the order the eyes are given in does not matter`() {
        val a = detected(eyes = DetectedFace.Eye(0.4f, 0.3f) to DetectedFace.Eye(0.6f, 0.4f)).toFace(1000, 1000)
        val b = detected(eyes = DetectedFace.Eye(0.6f, 0.4f) to DetectedFace.Eye(0.4f, 0.3f)).toFace(1000, 1000)

        assertEquals(a.roll, b.roll, 1e-6f)
    }

    @Test
    fun `tilt is measured in pixels, so a non-square image does not skew it`() {
        // 0.1 of the height (200 px) down over 0.1 of the width (100 px) across: atan(2), not atan(1).
        val face = detected(eyes = DetectedFace.Eye(0.4f, 0.3f) to DetectedFace.Eye(0.5f, 0.4f)).toFace(1000, 2000)

        assertEquals(Math.atan(2.0).toFloat(), face.roll, 1e-5f)
    }

    @Test
    fun `without keypoints there is no tilt`() {
        assertEquals(0f, detected(eyes = null).toFace(1000, 1000).roll, 0f)
    }

    @Test
    fun `the largest face is the one with the biggest box`() {
        val small = detected(width = 100f, height = 100f, score = 0.99f)
        val big = detected(width = 400f, height = 400f, score = 0.5f)

        assertEquals(big, listOf(small, big).largest())
        assertEquals(big, listOf(big, small).largest())
    }

    @Test
    fun `no faces means no largest`() {
        assertNull(emptyList<DetectedFace>().largest())
    }
}
