# Akshar — Architecture

Single Gradle module `:app`, Kotlin + Jetpack Compose, minSdk 26, compile/target 35. One package tree per track so three people never edit the same file.

## 1. Packages and owners

```
app/src/main/java/com/aksharlens/
├── AksharApp.kt, MainActivity.kt      Integrator (MainActivity body: Track C)
├── core/
│   ├── contracts/   FROZEN. Shared interfaces + data classes (pure Kotlin, no android.*)   Integrator
│   ├── fakes/       Working fakes of every contract + DemoPage (recorded page + finger path)  Integrator
│   └── di/AppGraph  Manual DI; calls each track's *Module object                           Integrator
├── lens/            TRACK A  Vision & Lens
│   ├── LensModule.kt        ← Track A swaps fakes for real impls here
│   ├── camera/  ocr/  tracking/  hand/  overlay/  dwell/  demo/
│   └── ui/LiveLensScreen.kt (frozen signature)
├── language/        TRACK B  Language & Audio
│   ├── LanguageModule.kt    ← Track B swaps fakes for real impls here
│   ├── akshara/  syllable/  speech/  readaloud/
│   └── matra/MatraBreakdownCard.kt (frozen signature)
├── ui/              TRACK C  App & Experience (theme = design system, navigation, all other screens)
│   └── theme/ components/ navigation/ home/ onboarding/ screening/ profile/ teacher/ parent/ pitch/ teach/
└── data/            TRACK C  Room, screening content/scoring, QR
    └── DataModule.kt        ← Track C swaps fakes for real impls here
```

Tests mirror this: `app/src/test/java/com/aksharlens/{core,lens,language,data}/…`.

**Cross-track UI entry points (signatures frozen):**
- `lens.ui.LiveLensScreen(graph: AppGraph, onExit: () -> Unit)` — called by Track C's nav.
- `language.matra.MatraBreakdownCard(word: DecodedWord, onSpeakWord, onSpeakGlyph, modifier)` — used by Track A (lens popover) and Track C (Teach Ollie).
- `ui.theme.*` and `ui.components.*` — read-only for A and B (Track C owns; additive changes only).

## 2. Data flow: camera frame → overlay

```
CameraX Preview ──────────────────────────────────────────────► PreviewView (screen)
CameraX ImageAnalysis (RGBA 1280x960, 4:3, KEEP_ONLY_LATEST)
   │
   ├─(every frame, ~30 fps)──► MediaPipe HandLandmarker (LIVE_STREAM, GPU→CPU fallback)
   │                              └─ landmark 8 (index tip) → FingerTip (normalised, upright)
   │
   ├─(every frame, cheap)────► PageTracker
   │                              ├─ no page yet / page lost >1 s / rescan() → request OCR
   │                              └─ page known → estimate transform (optical flow on a few
   │                                 corner features, or none when Lock Page is on)
   │
   └─(ONCE per page)─────────► ML Kit TextRecognition v2: Devanagari recogniser
                                  (also returns Latin) → PageText (lines, words, boxes)
                                  [~300–900 ms on a mid phone; runs off the analysis thread]

FingerTip + PageText(+transform) ─► WordLocator
       activeLine = nearest line ABOVE the fingertip
       focusedWord = word on that line closest in x  (the finger hides the word under it)
                     │
                     ├─► LensState (StateFlow)  ─► LiveLensScreen overlay (dim mask, line strip, halo)
                     └─► DwellDetector (1.5 s, jitter tolerant) ─► DwellEvent.Completed(word)
                                                         │
LiveLensScreen: WordDecoder.decode(word.text) ─► DecodedWord ─► MatraBreakdownCard (above the word)
                Speaker.speak(word, hi-IN | en-IN, rate 0.8)
                ProfileRepository.recordReadingEvent(DECODE_REQUESTED)  (local Room)
```

**Coordinates.** All contract geometry is normalised to the *upright analysis image* (0..1). Track A's overlay maps it to view pixels using the PreviewView scale type (FILL_CENTER: scale = max(viewW/imgW, viewH/imgH), then centre-crop offset). Analysis and preview must use the same aspect ratio (4:3) so the mapping is exact.

**Why OCR once:** ML Kit Devanagari is far too slow for per-frame use on a ₹10k phone, and per-frame OCR makes boxes jump. One pass + cheap tracking gives a stable overlay. "Lock Page" disables tracking entirely for a fixed stand (most reliable demo mode).

**Script detection:** the Devanagari recogniser also reads Latin, so one pass covers bilingual pages. If English accuracy is poor, run the Latin recogniser on the same frame in parallel (still once per page) and merge by box overlap. Track A decides by hour 5.

## 3. Threading

| Work | Thread | Notes |
|---|---|---|
| Compose UI, overlay drawing | Main | Reads `LensState` StateFlow; draws in one `Canvas` |
| CameraX ImageAnalysis callback | single `analysisExecutor` | Never blocks: hand-off only |
| MediaPipe HandLandmarker | its own internal thread (LIVE_STREAM, `detectAsync`) | Result listener posts FingerTip |
| ML Kit OCR | ML Kit's executor (Task API) → `Dispatchers.Default` | At most one OCR in flight; frame copied to Bitmap once |
| Page tracking | `Dispatchers.Default` | Skip frames if busy |
| Dwell + locator | `Dispatchers.Default`, single-threaded flow | Pure functions, unit-tested |
| TTS | Built-in Piper voices on sherpa-onnx, one voice thread (`NeuralSpeaker`); Android TTS only as fallback | `speak()` returns immediately |
| Room | Room's IO executor (suspend DAO) | |

Backpressure: `STRATEGY_KEEP_ONLY_LATEST` + "drop if busy" flags. Target: overlay ≥ 15 fps, hand ≥ 15 fps, OCR ≤ 1 s once per page.

## 4. Model files and sizes

| Model | How it ships | Size (approx.) | Owner |
|---|---|---|---|
| MediaPipe `hand_landmarker.task` (float16) | `app/src/main/assets/models/` (committed, uncompressed) | **7.8 MB** (7,819,105 bytes, sha256 `fbc2a300…`) | A |
| ML Kit Text Recognition v2 **Latin** | bundled AAR `com.google.mlkit:text-recognition:16.0.1` | ~4 MB per ABI *(verify with APK Analyzer)* | A |
| ML Kit Text Recognition v2 **Devanagari** | bundled AAR `com.google.mlkit:text-recognition-devanagari:16.0.1` | ~4–6 MB per ABI *(verify)* | A |
| Piper voices en_US-lessac-medium, hi_IN-rohan-medium (int8) + sherpa-onnx | Fetched at build time with SHA-256 checks into `assets/tts/` (docs/VOICES.md) | about 38 MB in the APK (two models, espeak-ng data, engine) | B |
| Vosk small Hindi + Indian English models (Teach Ollie) | `assets/vosk/` (not in git: fetched and SHA-256 checked at build time by `fetchVoskModels`, unpacked by `prepareVoskAssets`) | about 134 MB unpacked | B |
| Fonts: Lexend (variable), Noto Sans Devanagari (variable) | `res/font/` | 0.17 MB + 0.64 MB | C |

Bundled (not Play-services "unbundled") ML Kit models are used on purpose so the app works on first launch in airplane mode.

## 5. Storage

Room DB `akshar.db` (Track C): `child`, `screening_result`, `reading_event`. `allowBackup=false` and data-extraction rules exclude everything, so nothing goes to cloud backup. No INTERNET permission (explicitly stripped with `tools:node="remove"`).

## 6. Dependency injection

`AppGraph` (created in `AksharApp`) exposes contract-typed singletons, built lazily by each track's module object:
`LensModule` (A), `LanguageModule` (B), `DataModule` (C). A track goes "real" by changing *only its own module file*. `AppGraph.demoSafeMode: MutableStateFlow<Boolean>` switches Live Lens to the replay engine.

## 7. Versions (gradle/libs.versions.toml)

AGP 8.11.1 · Gradle 8.14.3 · Kotlin 2.2.21 · KSP 2.2.21-2.0.5 · Compose BOM 2025.05.01 · CameraX 1.4.2 · ML Kit text-recognition 16.0.1 · MediaPipe tasks-vision 0.10.21 · Room 2.7.1 · Navigation 2.9.0 · ZXing core 3.5.3. JDK 17+ (Android Studio's bundled JBR is fine).
