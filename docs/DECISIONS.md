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
| 2026-12-15 | track-b | Akshara splitter NFC-normalises input, so precomposed nukta letters (ड़ U+095C) become ड + ़ — the spelling the fakes and docs already use. | OCR may give either form; both now give identical blocks. | — |
| 2026-12-15 | track-b | A final-halant akshara (जगत् → त्) keeps the halant in `AksharaParts.consonant` ("त्") and is one HALANT block. | No separate field for a halant in `AksharaParts`; one readable block beats a lone ् sign. | — |
| 2026-12-15 | track-b | Phonetic line is plain ASCII (aa, ii, uu, ksh, gy) with schwa deletion: last akshara drops "a" unless it is a conjunct or the only one; middle akshara drops it in V C[a] C V when single consonant. | Matches design ("ki • taa • b"), readable by parents. | — |
| 2026-12-15 | track-b | TTS never uses a voice that needs the network; English falls back en-IN → en-GB → en-US → en. If no Hindi voice, status is VOICE_MISSING and the word is said from its phonetic line with the English voice. | Privacy rule; the child still hears something and the UI can show the Ollie voice hint. | — |
| 2026-12-15 | track-b | `AndroidTtsSpeaker.speak` drops the same text asked again within 600 ms. | "Plays once per dwell" even if the lens or a double tap fires twice. Replays after that work. | — |
| 2026-12-15 | track-b | `AndroidTtsSpeaker` turns a lone block into something sayable: matra → its vowel (ि → इ), ं → अं, त् → त. | `onSpeakGlyph` callers can pass `glyph.text` as is. | — |
| 2026-12-15 | track-b | Added `docs/TRACK_B_BUILD.md` (Track B build tracker), same style as Track C's. | Track B's status, checks and asks in one place. | — |
| 2026-12-15 | track-b | `MatraBreakdownCard` keeps one akshara's blocks together on a row (4dp inside, 8dp between aksharas) and slides ि with `graphicsLayer` translation, so the card's size never changes during the animation. | ि and its consonant can't wrap apart; Track A's popover placement (which measures the card) stays stable. | — |
| 2026-12-15 | track-b | Read-aloud check uses only the on-device recogniser (`createOnDeviceSpeechRecognizer`, Android 12+). Elsewhere `isAvailable` is false and `check` returns UNAVAILABLE. | `EXTRA_PREFER_OFFLINE` alone can still send audio to the cloud; a child's voice must never leave the phone. | — |
| 2026-12-15 | track-b | Read-aloud DevLog lines hold the expected word and the outcome only, never what the recogniser heard. | What a child says may include names. | — |
