# 01: MoodPortrait look (built as "Rembrandt"): LUT, face pool of light, canvas texture

**Status: shipped and installed on the user's Pixel 10 Pro** as `FilmSimulation.REMBRANDT`, shown as **MoodPortrait**
(`MP`). The user tried three versions on the phone and chose the first; it is what ships. Design, history and every
decision are in `docs/adr/0015-rembrandt-portrait-look.md`. Read that first.

## Done
- [x] `RembrandtCorrection` + `BakeRembrandtLut` (warm WB, low-key tone, earth-tone hue/saturation, umber/cream
  split-tone) with unit tests; `derived-luts/Rembrandt sRGB.cube`; `./gradlew :render:bakeRembrandtLut`
- [x] `FalloffRenderPipeline`: a pool of light on the face falling off into dark umber, oval fallback with no face;
  `Face` / `FaceProvider` seam; grain profile used as canvas texture; wired in `ReviewScreen` and the preview tool
- [x] On-device face detection in `:app` (`com.fujivibe.face`): MediaPipe BlazeFace via tasks-vision 1.2.2, model in
  `assets/`, arm64 only, cached once per Capture, failure falls back to the oval
- [x] Rejected approaches deleted: the oval-only version was the fallback; the subject-mask versions (contours and
  smudges) are gone from the code, recorded in the ADR
- [x] Tuned on 7 laptop portraits and then on the phone; the phone's first version restored exactly (0 differing pixels
  against a render saved before that install). Three options are built, tested and switched off in the shipped profile:
  `foreheadStretch`, `shadowLift` (eye lift), and a brightness cap that starts outside the face box
- [x] Renamed to MoodPortrait (label, short name, export file names; old `Rembrandt_...` exports still map to the look)

## Known and accepted (the user prefers this version)
- A slight glow around the head on bright walls, a pale patch on the forehead, and dark eyes. Causes and the options
  that were tried are in the ADR.
- Bright shirts and hats outside the face are dulled.
- Photos with no face get the plain oval vignette, which the user chose to keep as it is.

## Open
- [ ] First-swipe timing (face detection) on the phone is not measured.
- [ ] Skin tones were tested on medium-brown skin only.
- [ ] 02: use the desktop pipeline as a filter in another desktop application (`02-desktop-filter.md`)
- [ ] 03: the matching X-T5 Recipe (`03-xt5-recipe.md`)

## For a new session on this
Keep a Capture on the Roll (Back, not Done) when testing on the phone: it can be pulled from the debug app with
`adb exec-out run-as com.fujivibe cat files/roll/<name>.jpg`, run through `tools/make_faces.py`, and tuned against on
the laptop. Exports in `Pictures/FujiVibe/` are already-graded output and cannot be re-tuned.
