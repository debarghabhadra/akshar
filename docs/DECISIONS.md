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
| 2026-12-15 | track-c | Child-facing copy lives in `ui/copy/Copy.kt` (Kotlin) as English + a simple Hindi line, not `res/values/strings.xml`. Ollie bubbles show both. | One place to review copy; a JVM test (`ChildSafeCopyTest`) scans it and every `ui` string literal for banned words. Matches Track A's choice. | — |
| 2026-12-15 | track-c | Reading Profile shows only what was measured: no strengths or support areas before the first Quick Check (the fake showed Stitch demo values). "Tricky matras" is added when 2+ tricky words carry ि/ी. | Honest summary for parents; rule is explainable. | — |
| 2026-12-15 | track-c | Quick Check: child picks Hindi or English first; each round starts with an intro card; the correct option never sits in the same position twice in a row; if an item is answered twice the last answer counts. | Brief asks for English selectable and round intros; random tapping on one spot is not rewarded. | — |
| 2026-12-15 | track-c | Quick Check finish screen shows the same three stars to every child, plus a "For grown-ups" button through the parent gate. The flag is only in the parent profile. | Child-safe rule 1 and 4. | — |
| 2026-12-15 | track-c | Answer-card pictures use Material icons on a soft round tile (`illustrationFor(iconKey)`), not image files. | No new assets or dependencies; offline; consistent style. | — |
| 2026-12-15 | track-c | Added `docs/TRACK_C_BUILD.md` (Track C build tracker), with the user's go-ahead. | Track C's status, checks and asks in one place. | — |
| 2026-12-15 | track-c | Parent gate is a two-digit sum (answer 11–18) typed on a keypad; a miss shows a new sum with no red. | Random tapping opens it about 1 time in 100 (tested); a 3-button choice would open 1 in 3. | — |
| 2026-12-15 | track-c | Grown-up settings (demo safe mode, developer mode, Quick Check language) are kept in private SharedPreferences (`data/settings/LocalSettings`). `MainActivity` copies the saved demo flag into `graph.demoSafeMode` at start. | Survives restarts without touching `AppGraph`; "Delete all data" clears them too. | — |
| 2026-12-15 | track-c | Voice check uses `Speaker.isVoiceAvailable()` from the contract and opens the system TTS settings; Track B's B7 helper can replace it later. | Works today on fakes and on the real speaker. | — |
| 2026-12-15 | track-c | Save to Phone draws the card + QR to a PNG and saves it with MediaStore to Pictures/Akshar on Android 10+; on 8–9 it says "show this screen instead". | Needs no storage permission (manifest unchanged). | — |
| 2026-12-15 | track-c | Teach Ollie hides the mic when `readAloudChecker.isAvailable()` is false and asks for RECORD_AUDIO only when the child taps the mic. Words come from the child's own tricky Hindi words first. | Stretch S1/S2 without new permissions; never says "wrong". | — |
