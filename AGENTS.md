# FujiVibe: guide for coding agents

## Read this first: branches

- The newest work (the MoodPortrait look, ADR 0015) is on **`moodportrait`**. It is **not merged into `master`**. Check it out before working: `git switch moodportrait`.
- `master` is the default branch and has everything up to and including Camera recipes (PR #1).
- `raw-develop` is merged into `master`; `charcoal-zoom-library` is an older, fully contained branch.
- This file is on both `master` and `moodportrait`. On `master`, anything about MoodPortrait describes code that is not there yet.

## What it is and who it is for

An Android camera app that gives phone photos a Fujifilm-style film look, tuned by eye for how Pixel phones process JPEGs. A second part writes film recipes into a Fujifilm X-T5's custom slots over USB. It is a personal, sideloaded app: the owner is the product owner and tester, uses a Pixel 10 Pro and an X-T5, and sets direction while AI agents do most of the implementation. No store release.

## Stack

Kotlin, Jetpack Compose, CameraX, coroutines, MediaPipe tasks-vision (face detection), JUnit 5, Gradle 8.10.2 (wrapper committed). minSdk 29, target/compile SDK 35. APK is arm64-v8a only. The app has no internet access.

## Install, run, test

Needs JDK 21 and the Android SDK.

- `gradle.properties` pins `org.gradle.java.home` to the owner's own JDK 21 path. On another machine, change or remove that line (Gradle 8.10.2 cannot run on JDK 25, Android Studio's bundled runtime at the time).
- Create `local.properties` with `sdk.dir=<Android SDK path>` (git-ignored; Android Studio writes it).

```bash
./gradlew :render:test :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Preview looks on a computer (JPEG/PNG only, ignores EXIF rotation):

```bash
./gradlew :render:previewFilmSimulation --args="C:/in.jpg C:/out.jpg ORIGINAL,CLASSIC_NEG_PIXEL,CHARCOAL"
```

On Windows give the JVM `C:/...` paths, never Git Bash `/c/...` paths, or Java writes to a stray `C:\c\` folder.

Re-bake color tables: `:render:run` (Classic Neg), `:render:bakeNostalgicNegPixelLut`, `:render:bakeKoda64PixelLut`, `:render:bakeCharcoalLut`, `:render:bakeRembrandtLut`. The first three need the git-ignored `raw-assets/abpy-fujifilm-camera-profiles/` from [abpy/FujifilmCameraProfiles](https://github.com/abpy/FujifilmCameraProfiles). Building and testing do not.

## Key folders and files

| Path | Contents |
|---|---|
| `render/` | Plain-JVM color engine: LUT, grain, face light; bake and preview tools in `render/tools/` |
| `app/src/main/java/com/fujivibe/` | Android app: `viewfinder`, `capture`, `review`, `library`, `gallery`, `face`, `camera` (USB/PTP), `recipe`, `ui` |
| `app/src/main/assets/recipes.json` | Camera recipe set, with source links |
| `derived-luts/` | Committed `.cube` tables the app ships, with their own license |
| `CONTEXT.md` | Domain glossary |
| `docs/adr/` | Decisions and why |
| `docs/FujiVibe_PRD.md` | Original product spec |
| `.scratch/` | Specs and tickets, one folder per feature |
| `README.md` | Public description, limitations, credits |

## Working conventions

- **Issues and specs** are local Markdown: spec at `.scratch/<feature>/spec.md`, one ticket per file at `.scratch/<feature>/issues/NN-<slug>.md`, a `Status:` line near the top, discussion appended under `## Comments`. See `docs/agents/issue-tracker.md`.
- **Domain docs:** read `CONTEXT.md` and the relevant ADRs first. Use the glossary's terms (Capture, Roll, Review, Export, Library, Film Simulation, Recipe, Slot) and avoid its listed synonyms. If a change contradicts an ADR, say so openly. See `docs/agents/domain.md`.
- Small, well-defined changes; tests and a debug build pass before a change is accepted.
- Unit tests cover logic. Camera, gestures, USB and gallery writes can only be verified on a real device, by the owner.

## Rules and decisions to preserve

- LUTs run on the CPU, one lookup per pixel, no pre-transform (ADR 0001, 0002). Spatial effects (grain, face light) are separate passes. `:render` stays free of Android.
- Export keeps Review open; each look exports once per Capture (ADR 0009). The Roll holds 50 Captures for 30 days (ADR 0012).
- Licensing: code is MIT; `derived-luts/` is CC BY-NC-SA 4.0 (non-commercial, share-alike; ADR 0003). Never commit `raw-assets/`. Keep attributions in `README.md`, `derived-luts/LICENSE.md` and `docs/third-party-notices.md` current.
- **The GitHub repo is public.** Never commit personal photos (the tuning portraits in `.scratch/rembrandt/` are deliberately ignored), secrets or machine-specific files.
- MoodPortrait is the display name; `REMBRANDT` / "Rembrandt" stays in code, files and docs on purpose.

### Camera recipes (ADR 0014)

- Slot C1 is the owner's default and is never written. The app loads C2 to C7.
- Back up all slots before writing, read back after writing, offer restore.
- **Never write Clarity** (it slows saving); the screen suggests a diffusion-filter strength instead.
- Color simulations reject the monochrome properties and monochrome ones reject Color. Order for white balance: mode, temperature, then shifts (changing mode or temperature resets shifts).
- The protocol is unofficial (ported from FilmKit and libfuji), checked on X-T5 firmware 4.31. Camera must be awake and in USB RAW CONV./BACKUP RESTORE mode, phone as USB host.
- With the phone's USB port used by the camera there is no adb: hand the owner the APK file to install and ask for logs or screenshots.

### Judging looks

- The owner decides by eye on their own photos. Show side-by-side comparison strips of all approaches.
- Smooth falloffs win. Anything depending on an exact subject edge (segmentation masks) was rejected for contours and smudges.
- After about three rounds of fixing one symptom, say the approach has a ceiling and propose another.
- Measure performance on the phone; desktop JVM timings do not predict it. The LUT render is allocation-free and parallel (about 0.1 µs per pixel on the Pixel 10 Pro); `ParallelRenderTest` pins its output.

## Current status

As of the handoff (December 2026), on `moodportrait`: 225 app and 140 render unit tests pass and the debug APK assembles.

- Working: Viewfinder with manual controls, Roll, Review, Export, Library; looks Classic Neg (Pixel), Nostalgic Neg (Pixel), Koda64 (Pixel), Charcoal and MoodPortrait.
- Camera recipes: slot loading verified on the X-T5; 23 recipes; the app can suggest six for what you are shooting.
- MoodPortrait: installed and chosen by the owner on the phone.
- Parked: developing RAF files through the camera (ADR 0013). It works but gives 10 MP, not 40 MP.

## Known issues

- MoodPortrait: slight glow around the head on bright walls, a pale forehead patch, dark eyes (accepted by the owner). Tested on medium-brown skin only. Face detection timing on the phone is unmeasured.
- Looks are tuned on few photos; low-light shots come out dark. Full-resolution Export time has not been re-measured since the render speed-up.
- Review zoom is softer than the saved file.
- Some recipe settings are not written (most noise reduction steps, monochrome color shifts).
- Which looks were exported is forgotten if the app is killed.
- Some `.scratch/` tickets still say `needs-testing`, `in-progress` or have unticked boxes after the work shipped. Check the code before trusting them.
- `README.md` lags: it does not describe MoodPortrait, and its roadmap still lists recipe suggestions as future.

## Next steps

1. Decide whether to merge `moodportrait` into `master` (owner's call).
2. `.scratch/rembrandt/issues/02-desktop-filter.md`: use the MoodPortrait filter on a PC in another application. Ask which application first.
3. `.scratch/rembrandt/issues/03-xt5-recipe.md`: a matching X-T5 recipe.
4. Improve the Camera recipes screen (`ui/camera/`), which the owner has wanted to revisit.
5. README roadmap: more tuning on real Pixel photos, a downloadable release, named recipe sets.
