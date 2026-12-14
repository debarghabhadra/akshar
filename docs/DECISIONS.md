# Decision log

Append one row per non-obvious decision, newest at the bottom. Contract changes need integrator approval first.

| When | Who | Decision | Why | Contract change? |
|---|---|---|---|---|
| 2026-12-14 | integrator | No separate idea doc was attached; the kickoff brief is treated as the idea doc, design.md + Stitch as the design source. | Only design.md and the Stitch zip were provided. | — |
| 2026-12-14 | integrator | Single `:app` module, package `com.aksharlens`, ownership by package (`lens` A, `language` B, `ui` + `data` C, `core` integrator). | Fastest build; zero-conflict parallel work. | — |
| 2026-12-14 | integrator | Contracts are pure Kotlin (no `android.*`), geometry normalised to the upright analysis image (0..1). | JVM unit tests without emulator; one coordinate system for all tracks. | Initial freeze |
| 2026-12-14 | integrator | Each track switches fakes→real only in its own module object (`LensModule`, `LanguageModule`, `DataModule`); `AppGraph` never edited by tracks. | Avoid merge conflicts in shared DI. | — |
| 2026-12-14 | integrator | Matra colour rule: matra always Soft Coral; consonant blocks cycle Teal/Amber/Sage per akshara; blocks in spoken order with ि slide animation; conjunct = one block. | "Consistent colours" requirement; see DESIGN_CHANGES #1–3. | `MatraSpec` |
| 2026-12-14 | integrator | Screening = 3 rounds × 3 items; flag rule: round ≤ 1/3 → SupportArea, ≥ 2 SupportAreas → "May need some support". | Simple, transparent, explainable to judges; not a diagnosis. | `ScreeningScorer` doc |
| 2026-12-14 | integrator | Teacher QR encodes ≤ 300 chars of plain text, no URL. | Scans offline with any camera; small QR at 160 dp. | `TeacherCardEncoder.MAX_CHARS` |
| 2026-12-14 | integrator | Bundled ML Kit models (not Play-services unbundled) and MediaPipe model committed in `assets/models/` (7.8 MB). | Works on first launch in airplane mode. | — |
| 2026-12-14 | integrator | INTERNET and ACCESS_NETWORK_STATE explicitly removed via `tools:node="remove"`; `allowBackup=false`. | Libraries can merge INTERNET in; makes "no data leaves the phone" provable. | — |
| 2026-12-14 | integrator | Navigation uses string routes (navigation-compose 2.9) instead of type-safe routes. | Avoids the serialization plugin; faster to build. | — |
| 2026-12-14 | integrator | compileSdk/targetSdk 35, AGP 8.11.1, Kotlin 2.2.21, Gradle 8.14.3. | Stable combination; works with current Android Studio. Bump only via integrator. | — |
| 2026-12-14 | integrator | UI copy in English with Hindi reading content; Hindi UI strings later. | Build speed; judges read English. | — |
| 2026-12-14 | integrator | Pitch-only screens and Export PDF show a "Coming soon" pill. | Honesty in demo. | — |
| 2026-12-14 | integrator | App always starts at onboarding in the skeleton; Track C will skip it when a child exists. | Simple skeleton. | — |
| 2026-12-15 | integrator | App name is "Akshar" (was "Akshar" + "Lens") in UI, docs and design copies. Package id stays `com.aksharlens`. | Requested by Prabhat; changing the package would touch every file for no visible gain. | — |
| 2026-12-15 | integrator | Build only `arm64-v8a` (`ndk.abiFilters` in `app/build.gradle.kts`). | Demo phone is an iQOO IV2201 (arm64); the all-ABI debug APK was ~118 MB. | — |
| 2026-12-15 | integrator | Live Lens OCR uses only the ML Kit Devanagari recogniser (it also reads Latin). Add the Latin recogniser only if English accuracy is poor on the phone. | One OCR pass per page stays fast; smaller APK. | — |
| 2026-12-15 | integrator | Track A builds Lock Page (OCR once, frozen overlay) first as the H5 path; slight-shift page tracking comes on top for H8, Lock Page stays the fallback. | Dependable demo path first. | — |
| 2026-12-15 | integrator | Demo phone is tested by installing APKs only (no USB debugging). Added `core.debug.DevLog` (in-memory log + metrics) and Track C task C11 (hidden Developer mode screen). | Prabhat doesn't want his phone connected over USB; the team still needs logs. | New `core.debug` package (not in `contracts`) |
| 2026-12-15 | track-a | Lens copy (Ollie hints, permission screen) is written in `lens/ui` Kotlin, not `res/values/strings.xml`. | `res/**` belongs to Track C; avoids cross-track edits during the hackathon. Track C can move them later. | — |
| 2026-12-15 | track-a | Dwell keeps going when the locator flickers to a neighbour word, as long as the tip stays within 4 % of the start point or of the dwelled word's box, on the same row (≤ 0.6 line heights). | Hindi words are short; a shaking tip on a word edge must not restart the 1.5 s. | — |
| 2026-12-15 | track-a | Tapping a word on screen opens the same popover (backup input, RISKS R4). The preview is bound by the screen, the analysis use case by the engine (separate CameraX binds). | Works even when hand tracking fails; keeps camera code out of the fake engine. | — |
| 2026-12-15 | track-a | All live-lens decisions (when to OCR, lock, status, line/word, dwell) live in the pure-Kotlin `lens.pipeline.LensPipeline`; `CameraLensEngine` only feeds it frames and fingertips under one lock. | Unit-testable without a phone, which we can't connect over USB. | — |
| 2026-12-15 | track-a | Analysis frames are RGBA ~1280x960; per frame we make a 0.5x upright copy for MediaPipe and a 1/8-size grey copy for light, stillness and tracking. OCR uses the full-size upright frame, once. OCR waits while the frame is dim or moving. | Hand model needs little resolution; OCR needs a lot; nothing heavy on the main thread. | — |
