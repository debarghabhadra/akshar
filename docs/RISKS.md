# Risks and fallbacks

| # | Risk | Likelihood | Impact | Detection | Fallback |
|---|---|---|---|---|---|
| R1 | **Bad light** (dim classroom, glare on glossy pages) | High | OCR misses, hand landmarks drop | `LOW_LIGHT` from mean luma of the analysis frame; low OCR word count | 1) Ollie: "Let's find a brighter spot". 2) Torch toggle (`CameraControl.enableTorch`) in the lens bar. 3) Lock exposure after the first good OCR. 4) Bring a small USB/clip lamp to the demo. |
| R2 | **OCR misses or misreads words** (Devanagari matras, small print) | High | Wrong word decoded | Word count low, confidence, words with no Devanagari letters on a Hindi line | 1) Analysis at 1280×720 or higher for the single OCR frame (take a still with `ImageCapture` at full res for OCR only). 2) Ask the child to bring the phone closer (hint). 3) Use the demo page (known-good print, large font). 4) Demo safe mode. |
| R3 | **Slow phone** (OCR > 2 s, low fps, heat) | Medium | Laggy overlay | fps counter in debug overlay | 1) OCR once per page only (design). 2) Hand tracking at 640×480 and every 2nd frame. 3) Lock Page stops tracking. 4) MediaPipe GPU delegate, CPU fallback. 5) Demo on the fastest team phone. |
| R4 | **Hand tracking lag / misses** (finger on paper, partial hand, skin tone, sleeves) | Medium | Highlight jumps or lags | NO_HAND while a hand is visible | 1) Lower `minHandDetectionConfidence` to 0.3, `minTrackingConfidence` 0.3. 2) Smooth tip with EMA (α≈0.5) and keep the last tip for 200 ms. 3) Line changes only after 150 ms (hysteresis). 4) Fallback input: **tap a word on screen** to decode it (same popover path). |
| R5 | **TTS voice missing** (hi-IN not installed, airplane mode). *Since 17 Dec the voices are built into the APK (docs/VOICES.md); the phone's TTS is only a fallback, so this risk is now a voice failing to load.* | Medium | Silent decode | `Speaker.status == VOICE_MISSING`, `isLanguageAvailable` | 1) Before the event: install Google TTS Hindi + English (India) voices and "download" them for offline use on every demo phone. 2) In-app voice check in parent settings (Track B). 3) If missing: popover still shows, Ollie says "My voice is sleeping — ask a grown-up to turn it on". 4) Last resort: bundle 10 pre-recorded WAVs for the demo words in `assets/demo/audio/`. |
| R6 | **Camera fails / phone stand wobble / live demo breaks** | Medium | Demo dead | Anything | **Demo safe mode** (below). |
| R7 | **Build breaks at integration** (merge conflicts, version clash) | Medium | Lost hours | CI-style local build at each merge | Package ownership + frozen contracts; merge at H5/H8/H10 only via integrator; keep the last green APK on 2 phones. |
| R8 | **Gradle/Android SDK download on venue Wi-Fi** | Medium | Can't build | First build at H0 | Each laptop runs the first build at home/hotspot before the event so caches exist; `--offline` builds after that. |
| R9 | **ML Kit Devanagari quality on Indian textbook fonts** | Medium | Misread matras | Test page at H1 | Choose a clean NCERT-style page for the demo; Lock Page; accept that the lens shows our decode of the OCR text. |
| R10 | **Judges ask about diagnosis / clinical claims** | Medium | Credibility | — | Say clearly: screening is a *flag*, not a diagnosis; built with child-safe rules; next step is validation with special educators (PITCH). |
| R11 | **Privacy challenge** ("does anything upload?") | Low | Trust | — | Manifest strips INTERNET; show airplane mode; Room only; backup disabled. |
| R12 | **APK too large** to sideload quickly | Low | Slow install | APK Analyzer | Install from USB; split ABIs if > 100 MB. |

## Demo safe mode (R6)

Goal: if the live camera fails on stage, the same Live Lens UI keeps working in < 5 seconds.

- **What it is:** `ReplayLensEngine` (Track A, `lens/demo/`) implements the same `LensEngine` contract. It shows a **pre-recorded photo of the demo page** (`assets/demo/page.jpg`) instead of the camera preview and replays a **recorded finger path** (`assets/demo/finger_path.json`: `[{t, x, y}]`, normalised) plus the **pre-computed `PageText`** for that photo (`assets/demo/page_text.json`). Dwell, decoding, colours, animation and voice all run for real on top of it.
- **How to record (hour 8–10):** on the demo page, in live mode, a debug button dumps the current `PageText` and the next 20 s of `FingerTip`s to app files; copy them into `assets/demo/` with `adb pull`. Until then the built-in `DemoPage` fake is used.
- **How to switch on:** Parent area → Settings → "Demo safe mode" (Track C), or Developer mode. (A long-press on the lens title was planned but is not built.) The badge reads "Offline • Airplane Mode • Demo" — we never present a replay as live.
- **Rehearse it:** at least one of the three rehearsals (H10–11) switches to safe mode mid-demo.
- **Last line of defence:** the backup screen recording (H11) on two laptops and a phone.
