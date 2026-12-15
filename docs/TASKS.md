# Work split — three tracks

Rules for everyone: read `docs/TEAM_RULES.md` first. Edit **only your packages** (and your test folder). Contracts in `core/contracts` are frozen. You go "real" by editing your own `*Module.kt`. Everything already runs on fakes, so you never wait for another track.

Hour marks are from kick-off (H0). Milestones: **H5** first integration on mocks, **H8** full integration on a real phone, **H10** feature freeze.

---

## Track A — Vision & Lens

**Owns:** `com.aksharlens.lens.**`, `app/src/test/java/com/aksharlens/lens/**`, `app/src/main/assets/models/`, `app/src/main/assets/demo/`.
**Consumes (via contracts):** `WordDecoder`, `Speaker` (Track B, fakes until real), `ProfileRepository.recordReadingEvent` (Track C), `MatraBreakdownCard` composable (Track B), theme/components (Track C).
**Provides:** `LiveLensScreen`, `LensEngine` (live + replay), `DwellDetector`, `WordLocator`.

| # | Task | Acceptance criteria |
|---|---|---|
| A1 ✅ | CAMERA permission flow inside `LiveLensScreen` | Friendly Ollie explainer, then system dialog; denial shows "Ask a grown-up to allow the camera" + Settings button. No crash. |
| A2 ✅ | CameraX Preview + ImageAnalysis (`lens/camera`) | Back camera, 4:3 for both use cases, `KEEP_ONLY_LATEST`, PreviewView under the overlay. Steady 30 fps preview on a mid phone. |
| A3 ✅ | `StableDwellDetector` (`lens/dwell`) + tests | 1.5 s ± 0.2 s; tolerates ≤ 4 % frame-width jitter and ≤ 200 ms dropouts; one Completed per dwell; all tests in TESTING §1.3 pass. |
| A4 ✅ | Word-above-fingertip locator (`lens/tracking`) + tests | Picks the line whose bottom is just above the tip (≤ 1.5 line heights); word nearest in x; handles first/last word and gaps. |
| A5 ✅ | MediaPipe hand tracking (`lens/hand`) | `HandLandmarker` LIVE_STREAM from `assets/models/hand_landmarker.task`, numHands = 1, landmark 8 → `FingerTip` in upright normalised coords, ≥ 15 fps. |
| A6 ✅ | OCR once per page (`lens/ocr`) | ML Kit Devanagari (+Latin if needed) → `PageText`; runs only on first stable frame, on `rescan()`, or after page lost > 1 s. Never per frame. |
| A7 ✅ | Overlay (`lens/overlay`, `lens/ui`) | Correct image→view mapping; dim mask 0.48 except active line strip; teal halo on focused word; popover anchored above the word and kept on-screen. |
| A8 ✅ | `CameraLensEngine` wiring + Lock Page | Implements `LensEngine`; Lock Page stops tracking/OCR and keeps the overlay fixed. |
| A9 ✅ | Page tracking between OCR passes (`lens/tracking`) | Small page shifts (≤ 3 cm) keep boxes aligned; big shift → PAGE_LOST → re-OCR. If short on time: Lock Page + rescan button is the fallback. |
| A10 ✅ | Demo safe mode `ReplayLensEngine` (`lens/demo`) | Plays `assets/demo/page.jpg` + recorded finger path through the **same** overlay; toggled by `graph.demoSafeMode`; badge says "Demo". Record the path on the real demo page by hour 8. |
| A11 ✅ | Status hints | LOOKING_FOR_PAGE / LOW_LIGHT / NO_HAND / PAGE_LOST → one short Ollie line, never an error dialog. |
| A12 ✅ | Feed developer logs | `DevLog` tag `lens`: camera bound/errors, OCR start/end with ms and word count, status changes, page lost/rescan, MediaPipe delegate (GPU/CPU) and errors. Metrics: `lens.fps`, `lens.handFps`, `lens.ocrMs`, `lens.status`. |

**Milestones**
- **H5:** A1–A4 done; preview live; fake engine drives the real overlay code; dwell + locator tests green.
- **H8:** A5–A8 on a real phone over a Hindi textbook page: finger → line highlight → 1.5 s → popover + voice.
- **H10:** A10 replay recorded on the demo page; A9 or Lock-Page fallback; A11 hints. Freeze.

---

## Track B — Language & Audio

**Owns:** `com.aksharlens.language.**`, `app/src/test/java/com/aksharlens/language/**`.
**Consumes:** contracts only (`AksharaParts`, `Glyph`, `Syllable`, `DecodedWord`, `ColourRole`, `MatraSpec`, `Speaker`, `ReadAloudChecker`); theme/components from Track C.
**Provides:** `WordDecoder`, `AksharaSplitter`, `EnglishSyllableSplitter`, `Speaker`, `ReadAloudChecker`, and the body of `MatraBreakdownCard`.

| # | Task | Acceptance criteria |
|---|---|---|
| B1 ✅ | `DevanagariAksharaSplitter` (`language/akshara`) + tests | Splits per Unicode: C(+nukta)(+्C)*(+matra)(+ं/ँ/ः); independent vowels; final halant; ZWJ/ZWNJ ignored; strips । and punctuation. Golden list (TESTING §1.1) 100 % pass. |
| B2 ✅ | Romanisation for the phonetic line | `कि→ki`, `ता→taa`, `ब→b` (word-final schwa deletion), `क्ष→ksh`, `ज्ञ→gy`. Output like design: `ki • taa • b`. |
| B3 ✅ | `HeuristicEnglishSyllableSplitter` (`language/syllable`) + tests | Vowel-group heuristic, silent-e, -le, common prefixes/suffixes (re-, -ing, -ed, -tion), exception map. ≥ 90 % of the golden list (TESTING §1.2). |
| B4 ✅ | `MatraWordDecoder` (`language/matra`) | Detects script; builds `DecodedWord` with Glyphs: consonant/conjunct + matra apart, `colourSlot` per akshara, `writtenIndex`/`spokenIndex` (ि written first), modifiers as MODIFIER. Same output as `FakeWordDecoder.KITAAB` for किताब (test it). |
| B5 ✅ | `MatraBreakdownCard` body | 44 dp blocks, `MatraSpec` colours, dashed outline for CONJUNCT, staggered 60 ms entry, ि slide ≤ 400 ms + caption "written first, said after", reduced-motion respected, tap block → `onSpeakGlyph`. Signature unchanged. |
| B6 ✅ | `AndroidTtsSpeaker` (`language/speech`) | hi-IN / en-IN voices, rate 0.8, `speakParts` with gaps, status `VOICE_MISSING` when a voice isn't installed (no crash), works in airplane mode with pre-installed voices. |
| B7 ✅ | Voice check helper | Function used by Track C's parent area: lists installed hi-IN / en-IN voices and opens TTS settings to install. |
| B8 (stretch) ✅ | `OfflineReadAloudChecker` (`language/readaloud`) | `SpeechRecognizer` with `EXTRA_PREFER_OFFLINE`, expected-word match after normalisation (strip matras' nukta variants, case), returns MATCHED/CLOSE/TRY_AGAIN/NOTHING_HEARD/UNAVAILABLE. Never "wrong". |

**Milestones**
- **H5:** B1, B3, B4 done with tests green; `LanguageModule.wordDecoder()` returns the real decoder; B6 speaking on a phone.
- **H8:** B5 animations in the real lens popover; B2 phonetics; B7.
- **H10:** Golden lists green; voices verified in airplane mode on the demo phone; B8 only if all must-haves pass. Freeze.

---

## Track C — App & Experience

**Owns:** `com.aksharlens.ui.**`, `com.aksharlens.data.**`, `MainActivity.kt` body, `app/src/main/res/**` (except fonts already added), `app/src/test/java/com/aksharlens/data/**`.
**Consumes:** `ScreeningContent`, `ScreeningScorer`, `ProfileRepository`, `TeacherCardEncoder` (own), `Speaker` + `WordDecoder` + `ReadAloudChecker` (Track B), `LiveLensScreen` (Track A), `MatraBreakdownCard` (Track B).
**Provides:** design system (`ui/theme`, `ui/components`), navigation, all non-lens screens, storage.

| # | Task | Acceptance criteria |
|---|---|---|
| C1 ✅ | Design-system polish | Every token in `design_system_tokens.md` available; components match Stitch (cards, pills, buttons, progress, Ollie bubble). Additive only — A and B use them. |
| C2 ✅ | Onboarding | 3 steps: meet Ollie, child first name + age (parent), stand setup tip. Saves `ChildProfile`. Skipped on next launch if a child exists. |
| C3 ✅ | Room storage (`data/db`) + `RoomProfileRepository` | Child, screening results, reading events persist across restarts; `observeProfile()` combines them; `deleteAll()` works. |
| C4 ✅ | Screening game polish (`ui/screening`, `data/screening`) | 3 rounds × 3 items Hindi (+ English set), round intro card, illustrations for iconKeys, unlimited replays, no timer, same response for every answer, result saved. |
| C5 ✅ | Parent gate | Simple grown-up check; child can't pass by tapping randomly. |
| C6 ✅ | Parent Profile + QR | Matches Stitch "Share"; real QR (ZXing `QRCodeWriter` → Bitmap, 160 dp, owl in centre with high error correction); flag text + "This is not a diagnosis…" footer; tricky words list; Delete all data. |
| C7 ✅ | Teacher View | Matches Stitch "Teacher View"; same text as the QR; "Save to Phone" saves a PNG to Pictures (MediaStore, no permission on API 29+). |
| C8 ✅ | Pitch screens polish | Letter Trace, My Story, Silent Reading match Stitch, each with "Coming soon". |
| C9 ✅ | Settings in parent area | Demo safe mode toggle (`graph.demoSafeMode`), voice check (Track B's helper), language default. |
| C10 (stretch) ✅ | Teach Ollie | Mic → `readAloudChecker.check()`; MATCHED → "Ollie learned it!", else "Let's listen once more together". |
| C11 ✅ | Developer mode (parent area) | Hidden switch (tap the version line 7 times in parent Settings). Shows a live log screen from `core.debug.DevLog.entries` (newest first, filter by tag, clear, copy to clipboard), the `DevLog.metrics` values (e.g. lens fps, OCR ms), and the demo safe mode toggle. Grown-up only, behind the parent gate. Nothing leaves the phone: no file export, no sharing intents. |

**Milestones**
- **H5:** C1–C3 done; full navigation clickable on a phone; screening playable end-to-end on fakes.
- **H8:** C4–C7 on Room; QR scans with a second phone in airplane mode.
- **H8:** C11 developer mode, so the team can read logs on the demo phone (APK installs only, no USB debugging).
- **H10:** C8, C9; copy review against child-safe rules; C10 only if must-haves pass. Freeze.

---

## Integrator (tech lead)
- Owns `core/**`, `AksharApp.kt`, Gradle files, `docs/TEAM_RULES.md`, `docs/**` (others may append to `DECISIONS.md`).
- Merges `track-a`, `track-b`, `track-c` into `main` at H5, H8, H10 (and on request), runs build + tests, fixes integration glue only.
- Decides on any contract change request (log in `DECISIONS.md`).

## Post-merge additions (2026-12-15, cloud build)
| ID | Task | Done when |
|---|---|---|
| P1–P2 ✅ | Letter Trace (`ui/practise/trace`) | 8 lookalike-letter cards (b/d, p/q, घ/ध, ब/व, भ/म); trace inside the letter, stroke guides, tick haptics, letter sound when 70 % is covered. |
| P3–P4 ✅ | Gaze tracker (`lens/gaze`) | Front camera + bundled `assets/models/face_landmarker.task`; look-left/look-right calibration; counts lines followed, re-reads, long pauses. |
| P5 ✅ | Silent Reading Check (`ui/practise/silent`) | Child reads a short Hindi or English passage; grown-ups (behind the parent gate) see a gentle summary with "This is not a diagnosis". |
| P6 ✅ | Letter Trace for every letter (`ui/practise/trace`) | 4 sets, look-alike card only for mix-ups, stroke guides for a-z + Hindi mix-ups, pen demo before each card. |
| S1–S3 ✅ | Skill memory + lesson planner (`data/progress`) | Signals from every activity; 60 % weak, 30 % review, 1 new; easier after two hard tries. |
| S4–S5 ✅ | Today with Ollie (`ui/practise/lesson`) | Spot the letter, Hear and find, Matra match, Build the word, Trace; card on Practise hub and Home. |
| S6 ✅ | Parent Progress page (`ui/profile/ParentProgressScreen`) | Support areas with examples and home tips, getting easier, area by area, tricky words by reason, week summary; teacher card tips. |
