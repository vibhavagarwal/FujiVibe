# Rembrandt Spec: the portrait look (shown in the app as "MoodPortrait")

> The look is called **MoodPortrait** in the app; "Rembrandt" is the name it was built under and stays in the code,
> docs and this folder (see the naming note in ADR 0015).

## Problem Statement
The user wants a portrait look that renders a Capture like a Rembrandt painting (chiaroscuro, dark warm ground,
earth tones, a hint of canvas), plus a matching X-T5 Recipe so the camera can shoot toward the same look.

## Solution (see ADR 0015 for the design and for why it ended up this way)
`FilmSimulation.REMBRANDT`, three layers:
1. Baked `Rembrandt sRGB.cube` from `RembrandtCorrection` (warm WB, low-key tone, earth-tone hue/saturation,
   umber/cream split-tone). `./gradlew :render:bakeRembrandtLut`.
2. `FalloffRenderPipeline`: a pool of light on the face, falling off smoothly into dark umber. The face comes from an
   on-device BlazeFace detector (`:app`, `com.fujivibe.face`), found once per Capture. With no face it falls back to a
   frame-centred oval. Runs before grain.
3. A `GrainRenderPipeline` profile used as canvas texture (320 cells, 10%).

Not started: a directional light across the face (key light on one side, the soft triangle on the shadow cheek); the
X-T5 Recipe.

## Implementation Decisions
- `RembrandtCorrection.kt`, `BakeRembrandtLut.kt` in `com.fujivibe.render.tools`; `FalloffRenderPipeline.kt` and
  `Face.kt` in `com.fujivibe.render`; per-look profile maps in both decorators.
- Preview: `./gradlew :render:previewFilmSimulation --args="C:/<in> C:/<out> ORIGINAL,REMBRANDT C:/<face file>"`
  (use `C:/` paths). The face file comes from `tools/make_faces.py` (needs a Python venv with `mediapipe` and the
  BlazeFace model); `tools/contact_sheet.py` builds comparison strips. The tool needs JPEG/PNG: it can't read HEIC.
- Test photos in this folder: seven portraits, all medium-brown skin. Fixed by eye, no automated image test.

## Out of Scope
A strength slider; very light and very dark skin tuning; Pixel-specific tuning; the X-T5 Recipe (next ticket).
