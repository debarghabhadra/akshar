# Third-party notices

Akshar's own source code is licensed under the [Apache License 2.0](LICENSE). The app also bundles
or builds with the third-party software, models, fonts and audio below. Each keeps its own licence.

## Libraries

| Component | Version | Licence |
|---|---|---|
| AndroidX (Core, Activity, Lifecycle, Navigation, Compose, CameraX, Room, ExifInterface) | see `gradle/libs.versions.toml` | Apache 2.0 |
| Kotlin standard library, kotlinx.coroutines | 2.2.21, 1.10.2 | Apache 2.0 |
| Google ML Kit Text Recognition v2 (bundled Devanagari + Latin) | 16.0.1 | ML Kit Terms of Service |
| MediaPipe Tasks Vision | 0.10.26.1 | Apache 2.0 |
| Vosk Android | 0.3.75 | Apache 2.0 |
| sherpa-onnx (fetched at build time) | 1.13.8 | Apache 2.0 |
| espeak-ng data (inside the Piper voices, used by sherpa-onnx) | | GPL-3.0 |
| ONNX Runtime Android | 1.28.0 | MIT |
| TensorFlow Lite | 2.17.0 | Apache 2.0 |
| OpenCV | 4.13.0 | Apache 2.0 |
| ZXing core (teacher card QR) | 3.5.3 | Apache 2.0 |

## Models

| Model | Licence |
|---|---|
| MediaPipe `hand_landmarker.task`, `face_landmarker.task` | Apache 2.0 |
| Vosk `vosk-model-small-hi-0.22`, `vosk-model-small-en-in-0.4` (fetched at build time) | Apache 2.0 |
| Piper `en_US-lessac-medium` voice (fetched at build time) | Blizzard/Lessac dataset licence, non-commercial |
| Piper `hi_IN-rohan-medium` voice (fetched at build time) | IIT Madras IndicTTS licence, non-commercial |
| PaddleOCR PP-OCRv5 English recogniser `ppocr_en_rec.onnx` and its dictionary | Apache 2.0 |
| Our handwriting line and letter models (`assets/handwriting/*.tflite`, `assets/letters/*.tflite`) | Trained by the Akshar team, Apache 2.0 (see `ml/` for data sources) |

## Fonts

Lexend, Noto Sans Devanagari, Mukta, Baloo 2 and Andika: SIL Open Font License 1.1.
OpenDyslexic: SIL Open Font License 1.1.

## Recorded audio

Ollie's recorded lines (`assets/voice/`) and the letter and syllable sounds (`assets/audio/alphabet/`)
were made with ElevenLabs on the free plan. That plan allows non-commercial use only, with credit,
which the app gives in Settings. These recordings must be replaced with commercially licensed audio
before any commercial or public store release. See [docs/VOICES.md](docs/VOICES.md).
