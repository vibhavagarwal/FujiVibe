---
status: accepted
---

# MoodPortrait (built as "Rembrandt"): a baked low-key LUT, a pool of light on the face, and a canvas-texture grain profile

> **Naming.** The look is called **MoodPortrait** in the app: its label in Review, the `MP` tag in the Library, and
> `MoodPortrait_<datetime>.jpg` for exports (photos already exported as `Rembrandt_...` still show their look). It was
> built, tuned and documented as "Rembrandt" (a portrait lit like a Rembrandt painting), and that name deliberately
> stays everywhere inside the project: `FilmSimulation.REMBRANDT`, `RembrandtCorrection`, `BakeRembrandtLut`, the
> `bakeRembrandtLut` Gradle task, `derived-luts/Rembrandt sRGB.cube`, this file's name, and `.scratch/rembrandt/`. When
> this document or the code says Rembrandt, it means MoodPortrait.

The user wanted a portrait look that renders a Capture like a Rembrandt painting: chiaroscuro, a dark warm ground the
subject emerges from, an earth-tone palette, a hint of canvas. A single LUT can do the tone and color but not the
ground, which is spatial (it depends on where a pixel is in the frame).

**Decision:** ship `REMBRANDT` ("MoodPortrait", shortName `MP`) as a FujiVibe Film Simulation, last in the swipe order.
Like Charcoal (ADR 0011) it has no source LUT: `derived-luts/Rembrandt sRGB.cube` is baked offline by
`BakeRembrandtLut` straight from `RembrandtCorrection`, in sRGB-encoded coordinates. The correction:

1. warm white balance (red 1.04, blue 0.93);
2. low-key tone: `x^1.45` darkens everything below white, then a mild S-curve (p = 1.35) deepens the shadows;
3. earth-tone color: saturation scaled by hue family (warm hues 0.92 so skin keeps its color, magenta 0.55, green
   through blue 0.30), blended smoothly across the boundaries;
4. split-tone: shadows pulled toward umber (so blacks stay warm and slightly lifted, never neutral), highlights
   multiplied toward cream.

Two parts are not in the LUT, because they are spatial:

## A pool of light on the face (`FalloffRenderPipeline`)

A decorator in the same shape as `GrainRenderPipeline`, with a per-look `FalloffProfile` map (`FALLOFF_PROFILES`, only
Rembrandt today). It runs *before* grain, so the texture still shows in the darkness:
`GrainRenderPipeline(FalloffRenderPipeline(LutRenderPipeline(), faceProvider))`, in the app and in the preview tool.

The face is a pool of light, as in a Rembrandt portrait, and everything falls off smoothly into shadow with distance
from it. **Nothing depends on an exact edge**, so there are no contours to smudge. With a `Face` from the
`FaceProvider`:

The shipped values (`FalloffRenderPipeline.REMBRANDT_PROFILE`) are:

- the pool is an oval in the face's own tilted axes, fully lit out to 0.9 face half-sizes and then falling off as a
  Gaussian tail (sigma 1.1), so there is no rim where a bright flat wall would show the pool's edge;
- the pool is never smaller than 20% of the image width (`poolMinHalfSize`): a small face lights a small bright disc on
  a flat wall, which reads as a halo, while a large face's big pool is a gentle gradient. A face smaller than the
  minimum stretches its pool up to it; a larger one keeps its own size;
- every pixel moves up to 94% of the way toward a dark umber ground (`#0F0905`), so the photographed background
  barely shows, and what survives is warmed (red up, blue down, 16% at full shade) so a dimmed wall reads brown, not
  cool grey;
- outside the face, brightness is softly capped at 1.5 times the face's own mean brightness (kept within 0.45..0.70), so
  a white wall or sky next to a dark face is not a spotlight halo. The cap starts 0.8 face half-sizes out and is full
  by 1.3, and is the curve `x / sqrt(1 + (x/c)^2)`: **strictly increasing**, so a patch of wall in shade can never end
  up brighter than the lit wall beside it. A cap that dimmed pixels by their own brightness was not monotonic and made
  blotchy patches; a sharper knee (an exponent of 4) flattened shirts and hats into grey plates.

Three options are built and covered by tests (the pipeline takes the profile map, so tests can switch them on) but are
**switched off in the shipped profile**, because the user tried them on the phone and preferred the look without them:

- `foreheadStretch` (1.35 tried): stretch the pool upward, since the detector's box runs from the eyebrows to the chin
  and the forehead sits just outside it;
- `shadowLift` (0.08 tried): lift the darkest tones inside the face a little, because the low-key grade crushes the eyes
  into dark pits; it only adds to dark pixels, by an amount that falls as they brighten, so it keeps the "never darker
  than a dimmer pixel" property;
- moving the cap's start out to 1.1 face half-sizes, just outside the face box (with `ceilingRatio` 1.0, `ceilingMin`
  0.30). The shipped cap starts at 0.8, **which is inside the face box** (its edge is 1.0), so it mildly flattens
  highlights on the cheeks and forehead, and the pale forehead patch on the phone comes from that. Tightening the cap
  to the face's own brightness and moving it in to 0.6 made it much worse: a bright centre of the face with flat paler
  edges, read as a glow in the middle of the face. Moving it out to 1.1 fixes that on the laptop photos, but the user
  still preferred the first version overall.

With no face found, it falls back to a geometric ellipse across the frame (clear in the middle, darkening toward the
corners). That cannot tell a wall from a face and is visibly oval, so it is only the fallback.

`Face` (centre and size as fractions of the image, and the tilt in radians, positive clockwise on screen) and
`FaceProvider` are the seam: `:render` stays plain JVM, the app supplies an on-device detector, the preview tool reads a
file made offline, and tests supply fakes. The pipeline asks for a face only for looks that have a falloff, so a
Capture shown with other looks never pays for detection.

## Canvas texture

`GrainRenderPipeline` gains a profile (320 cells across the width, 10% opacity): coarser than the default, softer than
Charcoal's, so it reads as canvas tooth rather than film grain. Fixed per look, like every other profile.

## On-device face detection (`:app`, package `com.fujivibe.face`)

- `MediaPipeFaceProvider` runs MediaPipe's BlazeFace short-range detector on the CPU: the same model, via the same
  MediaPipe release (1.2.2), as the offline tuning, so what was tuned is what the phone renders. The 230 KB model is
  bundled in `assets/` and stored uncompressed (`noCompress`) so it can be memory-mapped. The detector is built, used
  and closed per call. The largest face wins; the tilt comes from the eye keypoints. Any failure is logged and answered
  as "no face", so the look falls back to the oval and Review never fails because of it.
- `CachingFaceProvider` asks once per Capture and remembers the answer (including "no face"): Review renders a Capture
  many times, at different resolutions (preview, zoomed detail, full-resolution Export), and a face is stored as
  fractions of the image, so the first answer serves them all. It is made per Capture (`remember(captureStore)`), so the
  next Capture cannot inherit this one's face.
- `FaceGeometry` (box in pixels, eyes as fractions) is pure Kotlin so the conversion to a render `Face` is unit tested,
  including the sign and units of the tilt.
- The native library is built for **arm64-v8a only** (11 to 23 MB per ABI otherwise). A 32-bit or x86 device or
  emulator will not install the build; add its ABI to `abiFilters` if one is needed.
- Third-party notices are in `docs/third-party-notices.md`.
- **Why MediaPipe and not ML Kit:** the same model runs on the laptop, so tuning there carries to the phone; it is not a
  beta API tied to Play services or ML Kit's usage telemetry; and the model is a plain file that can be swapped.

## How the falloff was chosen: four approaches, reviewed on the same seven portraits

The look was tuned by eye against seven real portraits (flat window light, a white door, a white overcast sky, a dark
shop interior, a bright room with a window, a close crop, a warm wall with busy colour), all with medium-brown skin.

1. **Geometric oval** (the first version): the oval is visible, and the wall beside the head stays bright.
2. **Subject mask** (MediaPipe's selfie segmenter) and 3. **mask plus face light**: the background sinks and gets a
   gradient, but any mask edge that is slightly wrong shows as a rim, a dark outline or a smudge, differently on every
   photo, and fixing one made another worse: erosion made a black line, blur made a ghost ring, and a later glow
   switch-off lightened the hair's rim. The user rejected them ("contours everywhere", "sporadic smudges"). Cutting a
   person out needs hair-accurate matting that a coarse on-device mask does not give. **Deleted**, including
   `SubjectMask`, the mask provider, their tests and the offline mask script; removing them left the face-pool output
   pixel-identical (checked on two photos against renders made before the cleanup).
4. **Face pool** (this decision): clean on all seven photos. After review its halo was fixed with the Gaussian tail
   (a wider tail, sigma 1.6, made a plain cool vignette), the warmth, and the minimum pool size, after the user
   preferred the renders of large faces and still saw a halo on the small ones.

## First run on the phone

On the Pixel 10 Pro the detector found the face, the pool of light showed instead of the oval, and the MediaPipe
library loaded (the model appeared in the app's cache) with no errors logged. A photo with no face (a door) correctly
fell back to the oval, which the user chose to keep as it is. The portrait showed three things the laptop set had not: a
glow around the head (a wall brighter than a darkish face under warm light), a grey patch on the forehead, and eyes
crushed to black. Two rounds of fixes followed (cap tightened and moved in, forehead stretch, eye lift; then the cap
moved out of the face), checked on the seven laptop portraits and on the user's two phone exports, and the user did not
like either: "just go back a couple of versions, the earlier look that I liked". **The first version is what ships**, and
it was restored exactly: its output is pixel-identical (0 differing pixels on three photos) to a render made before
that first phone install. The glow around the head, the grey forehead patch and the dark eyes are therefore known and
accepted. The phone's two portraits were deleted from the Roll when the user finished them, so none could be re-run.

## Explicitly not done

- **First-swipe timing is not measured.**
- **Whether the three options above, or something else, could improve the face without losing the look the user likes**
  is open; the next attempt should start from a Capture kept on the Roll (Back, not Done) so it can be pulled and tuned.
- **Bright clothes and hats outside the face box are dulled and look flat** (the shirt and hat in `hat`): the ceiling
  cannot tell a white wall from a white shirt.
- **On a small face the background shows more** than it did before the minimum pool size, which was the price of
  removing the halo.
- **Multiple faces:** only the largest is used.
- **A directional light on the face** (the key light on one side, the soft triangle on the shadow cheek) is not done.
- **Skin tones were only tested on medium-brown skin.** Very light and very dark skin may need the warm-hue saturation
  or the gamma retuned.
- **Not tuned against Pixel HDR+ output** specifically, and not checked on a device.
- The falloff allocates one extra full-size `IntArray` per render, like grain does. Not measured on the phone.
