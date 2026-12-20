# Akshar (अक्षर)

An **offline** Android app that helps Indian children aged 6–10 who find reading hard (including children with dyslexia) read their own Hindi and English textbooks.

The phone sits on a stand over the page. Three things happen:

1. The line under the child's finger lights up and the rest of the page dims.
2. When the finger rests on a word for a moment, the word splits into coloured syllables and matras.
3. Ollie the owl says the word softly.

Practice games and a parent progress page sit around the reader. Everything runs on the phone, and the app has **no internet permission**.

Team Schrödinger's Cats · Smart Education track · iQOO hackathon 2026

---

## Features

| Area | What it does |
|---|---|
| **Live Lens** | The rear camera reads the page once (ML Kit, Hindi and English). MediaPipe follows the fingertip, and the line under it is highlighted. A 1.5 s dwell on a word opens the syllable and matra card and speaks the word. There is a torch button and an exposure lock for dim rooms. |
| **Silent Reading** | The front camera (MediaPipe Face Landmarker) follows the eyes during quiet reading. It notes lines followed, look-backs and long pauses. Frames are processed in memory and never saved. |
| **Letter Trace** | English a–z. Each letter takes three rounds: follow the arrow, start at the dot, then from memory. There is a small vibration per finished stroke, and look-alikes (b/d, p/q) are shown side by side. |
| **Show Ollie my writing** | A grown-up photographs the child's handwriting. Ollie reads it, and slips become the next practice words. |
| **Learning through play** | Teach Ollie (the child reads a word aloud and offline speech recognition listens), Write what you hear, Build the word, and Today with Ollie lessons that adapt to tricky skills. |
| **Parents** | Reading profile and progress behind a 4-digit grown-up code, with "This is not a diagnosis" on every report page. Delete all data wipes everything the app keeps (see Privacy). |
| **Developer mode** | Debug builds only: a hidden screen showing in-app logs and timings, so the phone can be debugged without USB. Not available in release builds. |
| **Demo safe mode** | Replays a built-in practice page if the camera can't be used. In debug builds with Developer mode on, a grown-up can also record a page for the demo. Demo pages never go into the child's report. |

## Hardware prerequisites

- **Android phone:** Android 8.0 (API 26) or newer, **arm64-v8a**. We developed and tested on an iQOO.
  - Uses the rear camera (autofocus recommended), front camera, microphone, speaker and vibration motor.
  - About **500 MB free space**: the release APK is about 203 MiB (212 MB) with the offline speech models, voices and handwriting models (measured 20 Dec 2026); the speech models and voice data unpack on first use.
- **Optional:** a phone stand or a stack of books, so the rear camera looks down at the page from about 25–35 cm.
- **Text-to-speech:** nothing to install. Ollie's Hindi and English voices are built into the app ([docs/VOICES.md](docs/VOICES.md)). The phone's own TTS engine is used only if a built-in voice cannot load.
- **Build machine:** Windows, macOS or Linux; JDK 17 or newer; Android SDK platform 35 and build-tools 35.0.0. Android Studio is not required.

## Models and APIs

Every model is **bundled in the APK and runs on the phone**. The app uses **no cloud APIs**: no OpenRouter or other LLM credits, no cloud OCR, TTS or speech-to-text, and no analytics. The manifest removes `INTERNET` and `ACCESS_NETWORK_STATE`.

| Model / library | Used for | Where it runs | Source and licence |
|---|---|---|---|
| ML Kit Text Recognition v2, **bundled** Devanagari + Latin (16.0.1) | Reading the page, once per page | On device | Google ML Kit (bundled variant, no download) |
| MediaPipe Hand Landmarker `assets/models/hand_landmarker.task` (7.5 MB) | Fingertip position | On device, GPU delegate with CPU fallback | Google MediaPipe, Apache 2.0 |
| MediaPipe Face Landmarker `assets/models/face_landmarker.task` (3.6 MB) | Eye direction in Silent Reading | On device, GPU delegate with CPU fallback | Google MediaPipe, Apache 2.0 |
| Vosk `vosk-model-small-hi-0.22` (`assets/vosk/hi`, 79 MB) | Hindi speech recognition in Teach Ollie | On device | alphacephei.com/vosk, Apache 2.0 |
| Vosk `vosk-model-small-en-in-0.4` (`assets/vosk/en`, 55 MB) | Indian English speech recognition | On device | alphacephei.com/vosk, Apache 2.0 |
| Piper voices `en_US-lessac-medium` and `hi_IN-rohan-medium`, int8 (`assets/tts`, 37 MB) on sherpa-onnx 1.13.8 | Ollie's voice in English and Hindi | On device | Voices: non-commercial licences (Lessac, IIT Madras IndicTTS); sherpa-onnx Apache 2.0 with espeak-ng GPL-3.0. See [docs/VOICES.md](docs/VOICES.md) |
| Recorded Ollie lines and letter sounds (`assets/voice`, `assets/audio`) | Fixed lines in a recorded voice (Hindi lines in a female voice) | On device, played from the APK | Made with ElevenLabs on the free plan (non-commercial). See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) |
| PaddleOCR PP-OCRv5 English recogniser `assets/handwriting/ppocr_en_rec.onnx` on ONNX Runtime 1.28 | Reading a photo of the child's English writing | On device (memory-mapped, CPU) | PaddleOCR, Apache 2.0; ONNX Runtime, MIT |
| Our TFLite models `assets/handwriting/lines*.tflite`, `assets/letters/*.tflite` on TensorFlow Lite 2.17 | Finding writing lines; reading single English letters and Hindi aksharas | On device | Trained by the team; TensorFlow Lite, Apache 2.0 |
| OpenCV 4.13 | Cropping and straightening a photo of a writing page | On device | Apache 2.0 |
| Android TextToSpeech (hi-IN, en-IN) | Fallback only, if a built-in voice can't load | On device (system engine) | Android platform |
| Akshara / matra splitter, handwriting matcher, line locator | Syllables, writing check, fingertip-to-line mapping | On device, pure Kotlin | Our code |

Nothing needs to be downloaded at runtime. On first use, the Vosk models and the voices' espeak-ng data are copied from the APK's assets into the app's private storage. The voices and the sherpa-onnx library are fetched once at build time, with checksums (see [docs/VOICES.md](docs/VOICES.md)).

## Setup and build

```bash
git clone https://github.com/debarghabhadra/akshar.git
cd akshar

# Tell Gradle where the Android SDK is (or set ANDROID_HOME)
echo "sdk.dir=/path/to/android-sdk" > local.properties        # Windows: sdk.dir=C\:\\path\\to\\android-sdk

# Teach Ollie speech models and the built-in voices are not in git. The first build fetches
# them (vosk-model-small-hi-0.22, vosk-model-small-en-in-0.4 from alphacephei.com, Piper voices
# from the sherpa-onnx releases), checks their SHA-256 sums and caches them in .voices/.
# Offline: copy the zips into .voices/ by hand. Do not put models in app/src/main/assets/vosk/.

# Unit tests + debug APK + lint
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug   # Windows: gradlew.bat ...

# Instrumented smoke tests (needs a device or emulator)
./gradlew :app:connectedDebugAndroidTest
```

### Signed release build

Release builds are never signed with the public debug key. Put the team key next to `settings.gradle.kts`:

- `akshar-release.jks` (the keystore)
- `keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`

Both are in `.gitignore`; never commit them. Then run `./gradlew :app:assembleRelease`. Without the key the release APK is left unsigned. Keep the key safe: an app signed with a different key cannot be installed over this one.

- The first build downloads Gradle 8.14.3 and the dependencies, so it needs internet once. After that, `./gradlew --offline` works.
- The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
- Optional smaller APK: `./gradlew :app:assembleSlim` writes `app/build/outputs/apk/slim/app-slim.apk`, about 24 MB smaller (R8 removes unused code and resources). The debug and release builds are unchanged. Try every screen on the phone before using it for a demo.
- The speech models are unpacked into `app/build/generated/voskAssets/` at build time (`prepareVoskAssets`). If an APK ever lacks them, Teach Ollie hides the mic and offers Hear Hint. `VoskJsonTest.bothModelsAreBundled` checks they were unpacked.
- If you have only command-line tools, install the SDK pieces with:
  ```bash
  sdkmanager "platforms;android-35" "build-tools;35.0.0"
  ```

### Install on a phone

**Option 1: copy the APK** (no USB debugging needed, which is how we test):

1. Copy `app-debug.apk` to the phone.
2. Open it and allow "Install unknown apps" for the file manager.
3. The phone may warn that the app is from an unknown developer, because it is a debug-signed build. Choose to install anyway.

**Option 2: USB debugging.** Run `./gradlew :app:installDebug`.

On first start, choose English, Hindi or both, then allow the camera (and the microphone for Teach Ollie).

## Verifying quality

- **Unit tests:** JVM tests in `app/src/test` cover the contracts, OCR line mapping, fingertip refinement, akshara splitting, writing checks, adaptive lessons and the Vosk JSON parsing.
  - Run them with `./gradlew :app:testDebugUnitTest`.
  - The reports are in `app/build/reports/tests/`.
- **Instrumented tests:** `app/src/androidTest` has smoke tests (app start, Room read/write, the language choice is saved, Delete all data). Run them with `./gradlew :app:connectedDebugAndroidTest`.
- **CI:** GitHub Actions (`.github/workflows/android.yml`) runs the unit tests, lint and a debug build on every push and pull request, then the smoke tests on an emulator.
- **Lint:** `./gradlew :app:lintDebug` reports 0 errors (a few style warnings remain). `app/lint.xml` ignores version-bump hints and `ChromeOsAbiSupport`. The 16 KB page-size check (`Aligned16KB`) is on: every native library in the APK is 16 KB aligned.
- **Permissions check:**
  ```bash
  aapt2 dump permissions app/build/outputs/apk/debug/app-debug.apk
  ```
  This should list only CAMERA, RECORD_AUDIO and VIBRATE, plus Android's internal dynamic-receiver permission.
- **Offline check:** put the phone in airplane mode. Every feature still works.

## Architecture

```
Rear camera ─ CameraX ─┬─ ML Kit OCR (once per page) ─┐
                       └─ MediaPipe Hand ─ fingertip ─┴─ line + word locator ─ akshara splitter ─ matra card + TTS
Front camera ─ MediaPipe Face ─ gaze lines, look-backs ─┐
Microphone ─ Vosk (hi / en-IN) ─ Teach Ollie ───────────┼─ skill memory (private file) + Room ─ lessons, parent page
Touch / vibration ─ Letter Trace, Write what you hear ──┘
```

| Package | What it holds |
|---|---|
| `com.aksharlens.core` | Frozen contracts, fakes, DI graph, `DevLog` |
| `com.aksharlens.lens` | Camera, OCR, hand and gaze tracking |
| `com.aksharlens.language` | Akshara/matra splitting, TTS, read-aloud check |
| `com.aksharlens.ui` / `com.aksharlens.data` | Compose screens, Room and progress |

More detail is in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md). The decision log is [`docs/DECISIONS.md`](docs/DECISIONS.md).

## Privacy and child safety

- **No network:** the internet permission is removed from the merged manifest, there are no network calls, and no remote config, analytics or model downloads. Every model ships inside the APK.
- **Permissions:** camera, microphone and vibration only. Each is asked for when a feature needs it, and every feature has a way to carry on without it.
- **No cloud backup:** `allowBackup="false"` and backup/device-transfer rules exclude all app data.
- **Camera and microphone:** frames and audio are processed in memory and never saved. The only exception is a demo page a grown-up records on purpose in Developer mode, which exists only in debug builds.
- **What is kept, all in the app's private storage on this phone:**

  | What | Why |
  |---|---|
  | Child's first name, age, class | Parent report |
  | Quick Check results, words read in Live Lens, practice history | Lessons that adapt, parent report |
  | Handwriting shapes learned from the child, last checked writing page | Reading the child's own writing |
  | Settings, the grown-up code (salted PBKDF2-SHA256, 210,000 rounds) | App settings, parent area lock |
  | Last crash report, if the app ever closes on an error: time, error type and message, and the code lines it went through (kept at most 7 days) | Debug builds can copy it for the team; never sent, and never shown in release builds |

- **Delete all data** (parent area) removes all of the above, every other file and setting the app keeps, the app's cache, the teacher cards Akshar saved to Pictures, and the files it saved to `Download/Akshar-*`. Only the speech-model copy unpacked from the APK stays, which holds no child data. The app then starts again from the language picker.
- **Grown-up code:** after 5 wrong codes the pad waits 30 seconds, doubling up to 15 minutes, so it can't be guessed quickly.
- **Release builds** are signed with the team's own key (never the public debug key) and have no Developer mode.
- **For children:** the app never shows a score, a timer or the word "wrong".
- **For parents:** report pages say "This is not a diagnosis".

## Licence

Akshar's own code is under the [Apache License 2.0](LICENSE). Third-party libraries, models, fonts and audio keep their own licences: see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Third-party assets

- Fonts: Lexend, Noto Sans Devanagari, Mukta, Baloo 2, Andika and OpenDyslexic (SIL Open Font License).
- Models: MediaPipe `hand_landmarker.task` and `face_landmarker.task` (Apache 2.0), and the Vosk small Hindi and Indian English models (Apache 2.0).
- Voices: Piper `en_US-lessac-medium` and `hi_IN-rohan-medium` (non-commercial licences) on sherpa-onnx (Apache 2.0), which includes espeak-ng (GPL-3.0) and ONNX Runtime. Details and attribution: [docs/VOICES.md](docs/VOICES.md).
- Hindi voice notice (required by IIT Madras): COPYRIGHT 2016 TTS Consortium, TDIL, Meity represented by Hema A Murthy & S Umesh, DEPARTMENT OF Computer Science and Engineering and Electrical Engineering, IIT Madras. ALL RIGHTS RESERVED. The full notices and licence texts are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and in the app (Parent Settings, Licences).
- Libraries: Google ML Kit Text Recognition v2 (bundled), MediaPipe Tasks, Vosk Android, ZXing, OpenCV, TensorFlow Lite, ONNX Runtime, AndroidX and Kotlin.
- Handwriting: the English line reader uses PaddleOCR's PP-OCRv5 recognition model (Apache 2.0), alongside our own trained TFLite line and letter models.
- Recorded audio: Ollie's lines and the letter sounds were made with ElevenLabs on the free plan (non-commercial, credited in the app's Settings). Voices and audio will be replaced with commercially licensed ones before any public release.
