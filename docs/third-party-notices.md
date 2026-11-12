# Third-party notices

FujiVibe's own code is under the MIT license (see `LICENSE`). The LUT files in `derived-luts/` are under a different,
non-commercial license (see `derived-luts/LICENSE.md`). Two other pieces come from Google's MediaPipe project:

## MediaPipe Tasks (the `com.google.mediapipe:tasks-vision` library)

Runs the face detector on the phone for the Rembrandt look (ADR 0015). MediaPipe is released by Google under the
Apache License 2.0: <https://github.com/google-ai-edge/mediapipe>. It is bundled as a native library for arm64 only.

## BlazeFace (short range) face detection model

`app/src/main/assets/blaze_face_short_range.tflite` (229,746 bytes) is Google's BlazeFace short-range face detector,
as published for MediaPipe at
`https://storage.googleapis.com/mediapipe-models/face_detector/blaze_face_short_range/float16/latest/blaze_face_short_range.tflite`.
It is not modified. Its model card is at
<https://storage.googleapis.com/mediapipe-assets/MediaPipe%20BlazeFace%20Model%20Card%20(Short%20Range).pdf>;
check the license stated there before redistributing the file or an APK that contains it.

The model runs entirely on the device. It is given the Capture's pixels and returns where the face is; nothing is
sent anywhere. (The MediaPipe library itself has no analytics, unlike ML Kit's, which was the reason it was chosen
over ML Kit: see ADR 0015.)
