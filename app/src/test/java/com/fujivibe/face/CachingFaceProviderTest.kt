package com.fujivibe.face

import com.fujivibe.render.Face
import com.fujivibe.render.FaceProvider
import com.fujivibe.render.PixelImage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import java.util.concurrent.atomic.AtomicInteger

class CachingFaceProviderTest {

    private val image = PixelImage(2, 2, IntArray(4))
    private val otherImage = PixelImage(4, 4, IntArray(16))
    private val face = Face(0.5f, 0.4f, 0.3f, 0.3f, 0f)

    private class CountingProvider(private val answer: Face?) : FaceProvider {
        val calls = AtomicInteger()
        override suspend fun faceFor(source: PixelImage): Face? {
            calls.incrementAndGet()
            return answer
        }
    }

    @Test
    fun `asks the detector once however many renders follow`() = runBlocking {
        val delegate = CountingProvider(face)
        val cached = CachingFaceProvider(delegate)

        repeat(5) { cached.faceFor(image) }

        assertEquals(1, delegate.calls.get())
    }

    @Test
    fun `later renders at another resolution reuse the first answer`() = runBlocking {
        val delegate = CountingProvider(face)
        val cached = CachingFaceProvider(delegate)

        val first = cached.faceFor(image)
        val second = cached.faceFor(otherImage)

        assertSame(first, second)
        assertEquals(1, delegate.calls.get())
    }

    @Test
    fun `remembers that there is no face, rather than looking again every time`() = runBlocking {
        val delegate = CountingProvider(null)
        val cached = CachingFaceProvider(delegate)

        assertNull(cached.faceFor(image))
        assertNull(cached.faceFor(image))

        assertEquals(1, delegate.calls.get())
    }

    @Test
    fun `concurrent first renders still detect only once`() = runBlocking {
        val delegate = CountingProvider(face)
        val cached = CachingFaceProvider(delegate)

        val results = (1..8).map { async { cached.faceFor(image) } }.awaitAll()

        assertEquals(1, delegate.calls.get())
        results.forEach { assertSame(face, it) }
    }

    @Test
    fun `each cache is its own, so a new Capture finds its own face`() = runBlocking {
        val first = CachingFaceProvider(CountingProvider(face))
        val other = Face(0.2f, 0.2f, 0.1f, 0.1f, 0f)
        val second = CachingFaceProvider(CountingProvider(other))

        assertSame(face, first.faceFor(image))
        assertSame(other, second.faceFor(image))
    }
}
