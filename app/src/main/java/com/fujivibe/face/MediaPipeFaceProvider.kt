package com.fujivibe.face

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.fujivibe.bitmap.toBitmap
import com.fujivibe.render.Face
import com.fujivibe.render.FaceProvider
import com.fujivibe.render.PixelImage
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Finds the face in a Capture with MediaPipe's BlazeFace (short range) detector, run on the CPU with
 * the model bundled in `assets/`: no network, no Play services. It is the same model the Rembrandt look
 * was tuned with offline (ADR 0015), so what was tuned is what the phone renders.
 *
 * Any failure (model missing, native library trouble) is logged and answered as "no face", so the look
 * falls back to its oval instead of Review failing. The detector is built, used and closed per call: a
 * Capture's face is looked up once (see [CachingFaceProvider]), and holding the model between Captures
 * would only pin native memory.
 */
class MediaPipeFaceProvider(context: Context) : FaceProvider {

    private val appContext = context.applicationContext

    override suspend fun faceFor(source: PixelImage): Face? = withContext(Dispatchers.Default) {
        try {
            detect(source)
        } catch (e: Throwable) {
            Log.w(TAG, "Face detection failed; the look will use its fallback", e)
            null
        }
    }

    private fun detect(source: PixelImage): Face? {
        val full = source.toBitmap()
        // BlazeFace looks at a 128 px square; anything much larger than a megapixel is wasted work.
        val bitmap = full.scaledToAtMost(MAX_SIDE)
        if (bitmap !== full) full.recycle()

        val options = FaceDetector.FaceDetectorOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath(MODEL_ASSET).build())
            .setRunningMode(RunningMode.IMAGE)
            .setMinDetectionConfidence(MIN_CONFIDENCE)
            .build()
        return FaceDetector.createFromOptions(appContext, options).use { detector ->
            val detections = detector.detect(BitmapImageBuilder(bitmap).build()).detections()
            val width = bitmap.width
            val height = bitmap.height
            bitmap.recycle()
            detections.map { detection ->
                val box = detection.boundingBox()
                val keypoints = detection.keypoints().orElse(emptyList())
                DetectedFace(
                    left = box.left,
                    top = box.top,
                    width = box.width(),
                    height = box.height(),
                    // Keypoints 0 and 1 are the eyes (then nose, mouth, and the two ears).
                    eyes = if (keypoints.size >= 2) {
                        DetectedFace.Eye(keypoints[0].x(), keypoints[0].y()) to DetectedFace.Eye(keypoints[1].x(), keypoints[1].y())
                    } else {
                        null
                    },
                    score = detection.categories().firstOrNull()?.score() ?: 0f,
                )
            }.largest()?.toFace(width, height)
        }
    }

    private fun Bitmap.scaledToAtMost(maxSide: Int): Bitmap {
        val longest = maxOf(width, height)
        if (longest <= maxSide) return this
        val scale = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(this, (width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1), true)
    }

    private companion object {
        const val TAG = "FaceDetection"
        const val MODEL_ASSET = "blaze_face_short_range.tflite"
        const val MAX_SIDE = 1024
        const val MIN_CONFIDENCE = 0.4f
    }
}
