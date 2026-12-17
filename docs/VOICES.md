# Built-in voices

Ollie speaks with natural voices that ship inside the APK and run on the phone. Nothing is downloaded at run time, no system voice needs installing, and the app still has no `INTERNET` permission.

| Language | Voice | File in the APK | Size (int8 model) | Licence |
|---|---|---|---|---|
| English | Piper `en_US-lessac-medium` (female, US) | `assets/tts/en/` | 18.6 MB (13.6 MB in the APK) | Blizzard 2013 Lessac dataset licence: **non-commercial use only** |
| Hindi | Piper `hi_IN-rohan-medium` (male) | `assets/tts/hi/` | 18.3 MB (13.7 MB in the APK) | IIT Madras IndicTTS licence: **non-commercial use only**, with attribution |
| Both | espeak-ng pronunciation data, English and Hindi only | `assets/tts/espeak-ng-data/` | 0.9 MB (0.5 MB in the APK) | GPL-3.0 (espeak-ng) |
| Engine | sherpa-onnx 1.13.8 Android AAR (ONNX Runtime + espeak-ng, arm64 only) | `lib/arm64-v8a/` | 27 MB (10.7 MB in the APK) | Apache-2.0 (sherpa-onnx, ONNX Runtime) with GPL-3.0 espeak-ng linked in |

**Before any commercial release** both voices must be replaced or licensed, and the GPL-3.0 espeak-ng part reviewed. All three Hindi Piper voices (rohan, pratham, priyamvada) are non-commercial. For English, `en_GB-cori-medium` (public domain) is the commercial-safe swap (see "Changing a voice").

Attribution: Hindi voice trained on the Indic TTS database, IIT Madras (https://www.iitm.ac.in/donlab/indictts). English voice trained on the Lessac Blizzard 2013 data (https://www.cstr.ed.ac.uk/projects/blizzard/2013/lessac_blizzard2013/). Voices by the Piper project, converted to ONNX int8 by sherpa-onnx (https://github.com/k2-fsa/sherpa-onnx). Each voice's `MODEL_CARD` is in the APK next to the model.

## How it is built

The AAR and the two voices are not committed. `./gradlew` fetches them once into `.voices/` (git-ignored) from the official sherpa-onnx GitHub releases and checks each against a fixed SHA-256 (task `fetchVoices`, in `app/build.gradle.kts`). `prepareVoiceAssets` then unpacks only the model, `tokens.txt`, `MODEL_CARD` and the English and Hindi espeak-ng files into `app/build/generated/voiceAssets/tts/`, which is an assets folder of the app.

- Without internet, put these three files in `.voices/` by hand: `sherpa-onnx-1.13.8.aar`, `vits-piper-en_US-lessac-medium-int8.tar.bz2`, `vits-piper-hi_IN-rohan-medium-int8.tar.bz2` (same names as in the release).
- If a checksum fails, upstream replaced the file. Check the new file, then update the SHA-256 in `app/build.gradle.kts`.
- Android Studio may show the `com.k2fsa.sherpa.onnx` imports in red until the first build has fetched the AAR. Build once and sync again.
- Native libraries are now stored compressed in the APK (`useLegacyPackaging = true`), which makes the APK about 40 MB smaller. Android unpacks them once at install.

## How it works on the phone

`language/speech/NeuralSpeaker.kt` implements the `Speaker` contract (unchanged):

- Both voices load on a background thread when the speaker is first used, each with a one-word warm-up. A word asked for meanwhile plays as soon as its voice is ready.
- The espeak-ng files are copied once to app storage (`noBackupFilesDir/voices`). sherpa-onnx ends the process if espeak-ng cannot start, so the copy is checked file by file before any voice is created.
- One thread does all synthesis and playback. A new request replaces the one playing, `stop()` cuts the sound at once, and the same text within 600 ms is dropped, as before.
- If a voice fails to load, that language falls back to Android TextToSpeech (`AndroidTtsSpeaker`) for the rest of the session. DevLog then shows `language.voices: hi-IN=phone`.
- Some native errors in sherpa-onnx end the whole process instead of throwing. A marker file (`voices/loading-<lang>`) counts loads that never finished. After two in a row, that language stays on the phone's voice, so the app can't crash on every start. Clear the app's data to try the built-in voice again.

## Tuning (plan task 29)

All numbers are in `language/speech/NeuralSpeechLogic.kt`, with tests in `NeuralSpeechLogicTest`.

| What | Value | Why |
|---|---|---|
| Speed, SOFT (default) | English 0.62, Hindi 0.72 | About 185 and 155 words a minute. At speed 1.0 Lessac reads ~260 and Rohan ~190 words a minute, too fast for a child. |
| Speed, SLOW (syllables) | English 0.55, Hindi 0.6 | Only used by `speakParts`; the gaps between parts do most of the slowing. |
| Speed, NORMAL | English 0.8, Hindi 0.9 | |
| Silence before speech | 20 ms | The models add 50 to 170 ms of silence of their own; it is trimmed so speech starts right after the tap. |
| Silence after speech | 60 ms | Lets the word's ending fade naturally. |
| Edge fade | 5 ms | Trimmed edges never click. |
| Loudness | Peak at -1 dBFS, gain at most 3× | The two voices come out at different loudness. |
| Gap between syllables | `gapMs` from the caller (default 250 ms) | Exact gap between parts, plus the 60 ms tail and 20 ms lead-in. |

Synthesis of one word takes about 0.1 s on a laptop CPU with 2 threads (real-time factor 0.15 to 0.25). It hasn't been measured on the phone yet.

## Changing a voice

1. Pick an int8 Piper voice from https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models and note its SHA-256.
2. Update its `VoiceDownload` (URL, file, SHA-256) in `app/build.gradle.kts`, and the model's file name in the `missing` check.
3. Update `NeuralVoices` in `NeuralSpeechLogic.kt` (model asset path, display name, speeds). Check the voice's `.onnx.json`: its espeak voice must be one of the bundled ones (`en`, `en-us`, `hi`). For example, `en_GB-alba` uses `en-gb-x-rp`, which would need `lang/gmw/en-GB-x-rp` added to both espeak lists.
4. Bump `NeuralVoices.ESPEAK_VERSION` if the espeak files change.

## How the voices were picked (17 Dec 2026)

Ten int8 Piper voices were compared with the same sherpa-onnx engine. The intelligibility check spoke each word or sentence at speed 0.8 and had Whisper small (multilingual, int8) transcribe it. The table gives the character error rate.

| Voice | Licence | Single words (23 English / 26 Hindi) | Sentences (6) |
|---|---|---|---|
| en_US-lessac-medium | non-commercial | 1.4% (22/23 exact) | 2.3% |
| en_US-hfc_female-medium | CC BY-NC-SA 4.0 | 5.7% (21/23) | 2.3% |
| en_US-amy-medium | see mimic3-voices | 6.4% (20/23) | 0.0% |
| en_GB-cori-medium | public domain | 12.1% (17/23) | 0.0% |
| en_GB-alba-medium | CC BY 4.0 | 13.5% (16/23) | 2.3% |
| en_GB-jenny_dioco-medium | custom | 18.4% (16/23) | 9.1% |
| en_US-kristin-medium | public domain | 22.0% (17/23) | 2.3% |
| hi_IN-rohan-medium | IndicTTS, non-commercial | 61.2% (3/26) | 7.8% |
| hi_IN-pratham-medium | CC BY-NC-SA 4.0 | 59.5% (3/26) | 11.8% |
| hi_IN-priyamvada-medium | CC BY-NC-SA 4.0 | 62.8% (0/26) | 14.7% |

Whisper small is weak on lone Hindi words, so the Hindi single-word numbers mostly measure the recogniser. Rohan was picked on its sentences. Hindi single words must be checked by ear on the phone.

## Still to check on the phone

- First word after app start: how long until it plays (both voices load then).
- Hindi single words and single aksharas (Matra card taps): clear enough?
- Speeds above: comfortable for a 6 to 10 year old?
- Teach Ollie: the mic must not hear Ollie's own voice.
- Fast double taps and rapid word changes in Live Lens: the newest word should always win, with no stutter.
- Memory with both voices loaded next to the camera, OCR and Vosk.
