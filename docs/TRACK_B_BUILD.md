# Track B build tracker — Language & Audio

Owner: Track B (branch `track-b`). Updated with every push. Tasks and acceptance criteria are in [`TASKS.md`](TASKS.md); this file says where each one stands and how it was checked.

**Legend:** ✅ done and verified · 🟡 in progress · ⬜ not started · 🔒 needs someone else

## Personal build plan

| Order | Task | Why this order |
|---|---|---|
| 1 | B1 akshara splitter + B2 romanisation | Everything else (decoder, card, TTS fallback) is built on it. |
| 2 | B3 English syllable splitter | Second input to the decoder. |
| 3 | B4 `MatraWordDecoder`, switched on in `LanguageModule` | Unblocks Track A's popover and Track C's Teach Ollie with real blocks. **H5 core.** |
| 4 | B6 `AndroidTtsSpeaker`, switched on in `LanguageModule` | Lens and Quick Check speak for real. **H5.** |
| 5 | B7 voice check helper | Small; Track C's Settings already works through the contract. |
| 6 | B5 `MatraBreakdownCard` animations | Visual polish on top of real data. **H8.** |
| 7 | B8 read-aloud check (stretch) | Only after every must-have is green. |

## Milestones

| Milestone | Needs | Status |
|---|---|---|
| **H5** | B1, B3, B4 with tests green; `LanguageModule.wordDecoder()` real; B6 speaking on a phone | ✅ code pushed (build + 55 JVM tests green). Speaking on the phone still to check. |
| **H8** | B5 animations in the lens popover; B2 phonetics; B7 | ✅ pushed (build + 66 JVM tests green). Animation look still to check on the phone. |
| **H10** | Golden lists green; voices verified in airplane mode; B8 if must-haves pass | 🟡 golden lists green; B8 built; phone checks left |

## Tasks

| # | Task | Status | Where | How it was checked |
|---|---|---|---|---|
| B1 | Akshara splitter | ✅ | `language/akshara/DevanagariAksharaSplitter.kt`, `Devanagari.kt` | `DevanagariAksharaSplitterTest`: TESTING §1.1 golden list 30/30; precomposed = decomposed nukta; ZWJ/ZWNJ; । ॥ , ? stripped; empty / Latin / digits → empty; stray matra kept; 3-consonant cluster स्त्री; text rebuilds exactly. |
| B2 | Romanisation | ✅ | `language/akshara/HindiRomanizer.kt` | `ki • taa • b`, `ksha • maa`, `gyaa • n`, `la • r • kii`, `dha • nya • vaa • d`, `pa • tra`, `ja • ga • t` (22 golden words + schwa-deletion cases). |
| B3 | English syllable splitter | ✅ | `language/syllable/HeuristicEnglishSyllableSplitter.kt` | `HeuristicEnglishSyllableSplitterTest`: TESTING §1.2 golden list 30/30 (needs ≥ 27); 18 more primary-school words; case kept; output always rebuilds the word. |
| B4 | `MatraWordDecoder` | ✅ | `language/matra/MatraWordDecoder.kt`, `LanguageModule` | `MatraWordDecoderTest`: किताब equals `FakeWordDecoder.KITAAB` exactly; ि written-first / spoken-after on conjuncts; roles and colours; indexes are permutations; every `DemoPage` word decodes. |
| B5 | `MatraBreakdownCard` body | ✅ code · 🔒 phone | `language/matra/MatraBreakdownCard.kt`, `MatraMotion.kt` | Signature unchanged. 44dp blocks in `MatraSpec` colours, dashed outline on conjuncts, ◌ on ि ं ँ ः, 60 ms stagger, ि starts in its written place then slides 400 ms once, caption "written first, said after", reduced motion = no movement, tap → `onSpeakGlyph`. `MatraMotionTest` covers shifts, timing ≤ 400 ms, contrast and caption copy. |
| B6 | `AndroidTtsSpeaker` | ✅ code · 🔒 phone | `language/speech/AndroidTtsSpeaker.kt`, `SpeechLogic.kt`, `LanguageModule` | `SpeechLogicTest`: best offline voice, never a network voice, en-IN → en-GB → en-US fallback, parts plan with gaps, block → sayable text, repeat guard. Real speech needs the phone. |
| B7 | Voice check helper | ✅ | `language/speech/VoiceCheck.kt` | `VoiceCheck.report(speaker)`, `allReady`, `openVoiceSettings(context)` (TTS settings → engine install screen). Builds; needs a phone to tap through. |
| B8 | Read-aloud check (stretch) | ✅ code · 🔒 phone | `language/readaloud/OfflineReadAloudChecker.kt`, `ReadAloudMatcher.kt`, `LanguageModule` | On-device recogniser only (Android 12+). `ReadAloudMatcherTest`: exact / in a sentence / split words → MATCHED; nukta, ँ≈ं, ZWJ, case, punctuation ignored; near misses → CLOSE; silence → NOTHING_HEARD; errors never "wrong". |
| B9 | Natural built-in voices | ✅ code · 🔒 phone | `language/speech/NeuralSpeaker.kt`, `NeuralSpeechLogic.kt`, `LanguageModule`, `docs/VOICES.md` | `NeuralSpeechLogicTest`: silence trimmed to 20 ms lead-in and 60 ms tail, edge fades, loudness capped, exact syllable gaps, every language and rate has a speed, build and app agree on the espeak-ng files. Real speech needs the phone. |

## Build log

| When (UTC) | Commit | Build | Tests | Notes |
|---|---|---|---|---|
| 2026-12-14 21:45 | `b1e42fe` | ✅ `assembleDebug` | ✅ 55/55 | H5 scope: B1–B4, B6, B7. Built in the cloud with Android SDK 35. |
| 2026-12-14 21:50 | `c156ca8` | ✅ `assembleDebug` | ✅ 66/66 | H8 scope: B5, plus stretch B8. APK has no INTERNET permission (`aapt dump permissions`). |

## Needs a phone (not possible from the build machine)
- [ ] Live Lens on किताब: hears "किताब" in hi-IN at the soft rate (TESTING §2 row 5).
- [ ] English word in en-IN (row 7).
- [ ] Airplane mode: both voices still speak (row 1). Parent Settings shows both voices as ready.
- [ ] Spare phone with the hi-IN voice removed: no crash, Hindi word is said from its phonetic line (row 16); Developer mode shows `language` warnings.
- [ ] Developer mode → metric `language.voices` shows `hi-IN=yes, en-IN=yes`.
- [ ] Popover on किताब: blocks appear one by one, ि starts left of क and slides right once, caption fades in; with "Remove animations" on, everything shows at once (row 5).
- [ ] Conjunct word (क्ष / त्र / ज्ञ) is one block with a dashed outline (row 6).
- [ ] Teach Ollie on Android 12+: saying the word gives "Ollie learned it!"; in airplane mode it still works if the on-device language pack is installed, otherwise the mic is hidden.

## Asks for other tracks
- Track A: `onSpeakGlyph` can pass `glyph.text` straight to `speaker.speak(…, lang)`; the speaker turns a lone ि into इ and ं into अं. Calling `speak` twice for the same dwell is harmless (dropped within 600 ms).
- Track C: Teach Ollie already asks for RECORD_AUDIO on the mic tap, which fits: `isAvailable` doesn't need the permission, and `check` returns UNAVAILABLE without it.
- Track C: `VoiceCheck.report(graph.speaker)` gives the voice name per language and `VoiceCheck.openVoiceSettings(context)` falls back to the engine's install screen, if you want to swap them into Settings. Before the TTS engine finishes starting, `isVoiceAvailable` returns false.
- Integrator: none so far. No contract changes needed.
