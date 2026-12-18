# CLAUDE.md — Akshar team rules (read this first, every session)

Akshar: an **offline** Android app that helps Indian children (6–10) with dyslexia read their own Hindi and English textbooks. Phone on a stand over the page; the line under the child's finger is highlighted; resting the finger 1.5 s on a word shows coloured syllables/matras and speaks the word. 12-hour hackathon, 3 tracks working in parallel.

Docs: `docs/PRD.md` (what), `docs/ARCHITECTURE.md` (how), `docs/TASKS.md` (who does what), `docs/TIMELINE.md`, `docs/TESTING.md`, `docs/RISKS.md`, `docs/DESIGN_CHANGES.md`, `docs/DEMO.md`, `docs/PITCH.md`. Design source of truth: `docs/design/design.md` + `docs/design/stitch/*.html`.

## Stack
Kotlin 2.2 · Jetpack Compose (Material 3) · CameraX 1.4 · ML Kit Text Recognition v2 (**bundled** Latin + Devanagari) · MediaPipe Hand Landmarker (`assets/models/hand_landmarker.task`) · built-in Piper voices on sherpa-onnx (en, hi; Android TextToSpeech as fallback; `docs/VOICES.md`) · Vosk offline speech recognition for Teach Ollie (models in `assets/vosk/`, not in git; see README) · Room 2.7 (KSP) · ZXing core (QR) · minSdk 26, target 35 · single `:app` module, package `com.aksharlens`. Versions: `gradle/libs.versions.toml` (integrator only).

## Package ownership — only edit packages you own

| Owner | Packages (main + matching test folders) |
|---|---|
| **Track A — Vision & Lens** (branch `track-a`) | `com.aksharlens.lens.**`, `assets/models/`, `assets/demo/` |
| **Track B — Language & Audio** (branch `track-b`) | `com.aksharlens.language.**` |
| **Track C — App & Experience** (branch `track-c`) | `com.aksharlens.ui.**`, `com.aksharlens.data.**`, `MainActivity.kt`, `res/**` |
| **Integrator** (branch `main`) | `com.aksharlens.core.**` (contracts, fakes, di), `AksharApp.kt`, all Gradle files, `AndroidManifest.xml`, `CLAUDE.md`, `docs/**` |

- If you need something outside your packages, **don't edit it** — ask the integrator (or the owner) and log it in `docs/DECISIONS.md`.
- Everyone may *append* to `docs/DECISIONS.md`.
- Track A/B may *use* `ui.theme` and `ui.components` but not change them; ask Track C for additions.

## Contracts are frozen
- `com.aksharlens.core.contracts` is frozen. Do not add, rename or change anything there. Changes need the integrator, and are logged in `docs/DECISIONS.md`.
- Also frozen: the signatures of `lens.ui.LiveLensScreen(graph, onExit)` and `language.matra.MatraBreakdownCard(word, onSpeakWord, onSpeakGlyph, modifier)`.
- **Fakes** in `core/fakes` let every track run alone. To switch to your real code, change **only your module file**: `lens/LensModule.kt` (A), `language/LanguageModule.kt` (B), `data/DataModule.kt` (C). Never edit `core/di/AppGraph.kt`.
- Keep contracts pure Kotlin. Your *implementations* may use Android APIs.

## Git workflow
- Branches: `track-a`, `track-b`, `track-c`. Integrator merges into `main` at H5, H8, H10 (see TIMELINE). Never push to `main` yourself.
- **Small commits**, one logical change each, message like `track-b: akshara splitter handles nukta`.
- Pull `main` into your branch after each integration (`git merge origin/main`); conflicts should be impossible if you stay in your packages.
- **Before every push**, from the repo root:
  ```bash
  ./gradlew :app:testDebugUnitTest :app:assembleDebug     # Windows: gradlew.bat ...
  ```
  Do not push a red build. Do not skip, delete or @Ignore tests to get green.
- Do not commit `local.properties`, `build/`, keystores or large media other than the demo assets.

## Privacy (non-negotiable)
- **Never add network permissions** (`INTERNET`, `ACCESS_NETWORK_STATE`) and never remove the `tools:node="remove"` lines in the manifest.
- No network calls, analytics, crash reporting, cloud OCR/TTS/STT, remote config or model downloads. All models are bundled.
- Child data lives only in Room on the phone. No logging of child names or words to Logcat in release-like builds.
- Don't add dependencies without the integrator (each new library is a possible network/permission leak).

## Child-safe UX rules (every screen, every string)
1. Never show "wrong", "incorrect", "fail", "test", "score", "dyslexia" or "diagnosis" to a child. Parents see "May need some support", plus "This is not a diagnosis".
2. **No visible timers or countdowns.** Measure time silently.
3. Encouraging, warm, short, sentence case. Ollie the owl is a peer: "You're doing great!", "Let's listen once more together."
4. Screening game: the same calm hold for every tap. A tap that doesn't match gets "Let's listen and try again" and another try; only the first tap is recorded. No red, buzzers or shake animations.
5. No harsh red anywhere — Soft Coral `#E87A5D` for gentle emphasis.
6. No flashing or looping animations; ≤ 400 ms; respect reduced motion.
7. Touch targets ≥ 48 dp. Warm Cream `#FAF7F0` backgrounds, never full-screen white.
8. Speech is soft (rate 0.8) and plays once per dwell.
9. Use tokens from `ui/theme` only (colours, type, spacing). No hard-coded colours in screens.

## Lens rules (Track A, but everyone should know)
- OCR **once per page**, then track. Never OCR every frame.
- The target word is the word **just above the fingertip** (the finger covers the word under it).
- Dwell = 1.5 s, jitter tolerant, one decode per dwell.
- Demo safe mode must always work (`graph.demoSafeMode`).

## Logging decisions — `docs/DECISIONS.md`
Append one line per non-obvious decision, newest at the bottom:
```
| 2026-12-15 14:05 | track-b | Treat ZWJ as part of the conjunct | Fixes क्‍ष rendering on Samsung | — |
```
Columns: time · who (track/integrator) · decision · why · contract change? (link). Contract changes must be approved by the integrator before code changes.

## Developer logs
- No USB debugging on the demo phone: we install APKs only. So every track logs to the in-app buffer `core.debug.DevLog` (pure Kotlin, in memory, last 500 lines, never written to disk or sent anywhere). Track C shows it in a hidden Developer mode screen (TASKS C11).
- Use short tags: `lens`, `language`, `data`, `ui`. Never log a child's name. Words read from a textbook are fine.

## Build notes
- Open the repo root in Android Studio (Ladybug or newer). JDK 17+.
- First build downloads Gradle 8.14.3 + dependencies (needs internet once). After that `./gradlew --offline` works.
- Unit tests are JVM tests (`app/src/test`); contracts and fakes have no Android dependencies.
- Builds are arm64-v8a only (demo phone). Install the debug APK from `app/build/outputs/apk/debug/` by copying it to the phone.
- The Stitch HTML in `docs/design/stitch/` has images stripped; Ollie is `res/drawable-nodpi/ollie_<mood>.png` (see `ui.components.OllieMood`).
