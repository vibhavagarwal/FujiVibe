# MoodPortrait desktop tools (built as "Rembrandt")

The look runs on the laptop with the same code as the app (`:render`, plain JVM). Only the face detection needs
Python. Nothing here is installed globally.

## One-time setup
Needs a JDK 21 and Gradle (the repo uses a wrapper-less Gradle 8.10.2; see the project memory) and Python 3.

```bash
python -m venv .venv                      # anywhere; the one used so far lived in a temp folder
.venv/Scripts/python -m pip install mediapipe pillow numpy     # tested with mediapipe 1.2.2, Python 3.14
```

The face model is already in the repo: `app/src/main/assets/blaze_face_short_range.tflite` (BlazeFace short range,
229,746 bytes, from `https://storage.googleapis.com/mediapipe-models/face_detector/blaze_face_short_range/float16/latest/blaze_face_short_range.tflite`).

## Per photo
1. **Prepare the photo**: the preview tool reads JPEG or PNG and ignores EXIF orientation. HEIC and rotated JPEGs must be
   converted upright first, for example `ffmpeg -i photo.jpg -q:v 2 upright.jpg` (ffmpeg applies the rotation when it
   re-encodes a JPEG; for HEIC use `ffmpeg -i photo.HEIC -q:v 2 out.jpg`).
2. **Find the face** (writes `<name>.face.txt`, one line `centerX centerY width height rollRadians`, plus a
   `<name>-face.jpg` overlay to check by eye):
   ```bash
   .venv/Scripts/python -I make_faces.py app/src/main/assets/blaze_face_short_range.tflite <photos_dir> <faces_dir>
   ```
3. **Render the look** (use `C:/...` paths for the arguments, not `/c/...`, or Java writes to a stray `C:\c\` folder):
   ```bash
   ./gradlew :render:previewFilmSimulation --args="C:/in/photo.jpg C:/out/photo-moodportrait.jpg REMBRANDT C:/faces/photo.face.txt"
   ```
   Panels are `ORIGINAL` or a `FilmSimulation` name, comma separated; a single panel writes just that render. With
   no face file the look uses its no-face oval. Add `ORIGINAL,REMBRANDT` for a side-by-side.
4. **Compare approaches or versions** (a tuning aid): `contact_sheet.py <originals> <rendered_dir> <out_dir> [columns]`
   builds one strip per photo from the folders under `.scratch/rembrandt/rendered/`.

## Re-baking the LUT
`./gradlew :render:bakeRembrandtLut` regenerates `derived-luts/Rembrandt sRGB.cube` from `RembrandtCorrection`'s
constants. A 32-point `.cube`, sRGB in and out, usable in other applications for the tone and colour part only.

## What is not in git
The seven tuning portraits, all renders, contact sheets, and phone exports are personal photos of people and 100 MB or
more, so `.gitignore` excludes the images under `.scratch/rembrandt/`. They stay on disk in that folder. Face files
(`faces/*.face.txt`), these scripts and the notes are committed.
