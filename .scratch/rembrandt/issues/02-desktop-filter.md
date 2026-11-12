# 02: Use the MoodPortrait filter on the PC, in another desktop application

**Goal (from the user, at the end of the first thread):** "I would like to use the PC filter you had built (before we
implemented on Android) as I really liked it, in a different desktop application." Not started. This is the topic of
the next thread.

## What "the PC filter" is today
The look first existed only on the laptop, as the `:render` module's preview tool plus a small Python face detector.
It is the same code the Android app now uses (`:render` is plain JVM and shared), so the PC output and the phone
output are the same look. The renders the user liked are in `.scratch/rembrandt/rendered/face-pool/` (these are the
shipped look; they are on disk but not in git, see below).

Pipeline, per photo (full commands in `.scratch/rembrandt/tools/README.md`):
1. `tools/make_faces.py` finds the largest face with MediaPipe BlazeFace and writes a one-line `.face.txt`.
2. `./gradlew :render:previewFilmSimulation --args="<in> <out> REMBRANDT <face file>"` renders the look: the LUT
   (`derived-luts/Rembrandt sRGB.cube`), then the face pool of light, then canvas-texture grain.
3. `tools/contact_sheet.py` makes comparison strips (a tuning aid, not needed for use).

## What a desktop application could take
- **The LUT alone** (`derived-luts/Rembrandt sRGB.cube`, a standard 32-point `.cube`) loads in most editors and
  colour tools (Lightroom/Photoshop via Color Lookup, DaVinci Resolve, darktable, RawTherapee, and others). It gives the
  warm low-key tone and earth-tone colour only. **It cannot do the pool of light, which depends on where the face is,
  nor the grain.** The LUT is sRGB-in, sRGB-out; apps that expect another colour space need it applied at the right
  stage.
- **The whole look** needs the face, so it needs a program: a command-line tool or a small desktop app that detects
  the face and renders the pipeline above. Options to weigh in the new thread: a self-contained script or `.bat` that
  wraps the two steps (needs Python + MediaPipe and a JDK today); a single JVM jar that bundles the detector so only
  Java is needed; drag-and-drop batch processing; or an export step that produces a layered/edited file for the other
  application.

## Open questions for the user (ask first)
1. **Which desktop application** is "the different desktop application"? It decides whether a LUT is enough, whether a
   plug-in or a folder-watching tool makes sense, or whether a standalone tool that writes finished JPEGs is simplest.
2. One photo at a time, or batches?
3. Is the grain/face-pool part essential, or is the colour grade alone (the LUT) good enough in that application?
4. Input formats: JPEG only, or also HEIC / RAW? (The preview tool reads JPEG and PNG only; HEIC had to be converted
   with ffmpeg and EXIF rotation applied first.)

## Things to know before starting
- The preview tool ignores EXIF orientation: pre-rotate photos (ffmpeg's `-i` autorotates when re-encoding a JPEG).
- Face coordinates are fractions of the image, so a face found on a small copy applies to the full-size photo.
- With no face the look falls back to a frame-centred oval; a desktop tool should do the same.
- `:render` runs on the CPU, about 0.1 µs/pixel for the LUT on the phone; a 24 MP photo is a few seconds on a laptop.
- The test portraits are personal photos of people and are deliberately not in git.
