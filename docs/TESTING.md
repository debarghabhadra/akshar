# Testing and definition of done

Run before every push (from the repo root):

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug      # Windows: gradlew.bat ...
```

Unit tests are plain JVM tests in `app/src/test/java/com/aksharlens/<your track>/`. Contracts and fakes are pure Kotlin, so tests need no emulator.

## 1. Unit tests that must exist

### 1.1 Akshara splitter (Track B) — `language/akshara/DevanagariAksharaSplitterTest`
Golden list (word → aksharas). 100 % must pass.

| # | Word | Expected aksharas | What it checks |
|---|---|---|---|
| 1 | किताब | कि · ता · ब | left ि, aa matra |
| 2 | पढ़ | प · ढ़ | nukta |
| 3 | कमल | क · म · ल | inherent a |
| 4 | क्षमा | क्ष · मा | conjunct क्ष |
| 5 | त्रिभुज | त्रि · भु · ज | conjunct त्र + left ि |
| 6 | ज्ञान | ज्ञा · न | conjunct ज्ञ |
| 7 | श्रम | श्र · म | conjunct श्र |
| 8 | विद्यालय | वि · द्या · ल · य | mid-word conjunct |
| 9 | हिंदी | हिं · दी | anusvara on ि akshara |
| 10 | चाँद | चाँ · द | chandrabindu |
| 11 | दुःख | दुः · ख | visarga |
| 12 | अनार | अ · ना · र | independent vowel |
| 13 | ईख | ई · ख | independent long vowel |
| 14 | स्कूल | स्कू · ल | initial cluster |
| 15 | बच्चे | ब · च्चे | geminate |
| 16 | मिठाई | मि · ठा · ई | vowel after vowel |
| 17 | प्रकृति | प्र · कृ · ति | ृ matra |
| 18 | पत्र | प · त्र | final conjunct |
| 19 | जगत् | ज · ग · त् | final halant |
| 20 | कौआ | कौ · आ | au matra |
| 21 | ऋषि | ऋ · षि | vowel ऋ |
| 22 | घर | घ · र | simple |
| 23 | लड़की | ल · ड़ · की | nukta mid-word |
| 24 | गेंद | गें · द | e + anusvara |
| 25 | छोटी | छो · टी | o matra |
| 26 | सड़क | स · ड़ · क | nukta |
| 27 | धन्यवाद | ध · न्य · वा · द | य-conjunct |
| 28 | उल्लू | उ · ल्लू | geminate + uu |
| 29 | ज़मीन | ज़ · मी · न | nukta initial |
| 30 | क्षत्रिय | क्ष · त्रि · य | two conjuncts |

Also: same results for **decomposed nukta** (ड + ़) and **precomposed** (ड़ U+095C); words with trailing `।`, `,` are stripped; ZWJ/ZWNJ ignored; empty string → empty list; Latin input → empty list.
Plus `MatraWordDecoderTest`: decode("किताब") equals `FakeWordDecoder.KITAAB` glyphs (text, role, writtenIndex, spokenIndex).

### 1.2 English syllable splitter (Track B) — `language/syllable/HeuristicEnglishSyllableSplitterTest`
≥ 90 % (27/30) must pass; failures listed in the test as known.

book · the · boy · cake · school · jumped (1 syllable) — read·ing · teach·er · hap·py · gar·den · rab·bit · ta·ble · lit·tle · play·ing · win·dow · pic·nic · bas·ket · ti·ger · ap·ple · morn·ing · sun·day · chil·dren · o·pen · wa·ter · mon·key · pen·cil · re·turn — but·ter·fly · el·e·phant · ba·na·na

### 1.3 Dwell detection (Track A) — `lens/dwell/StableDwellDetectorTest`
Feed synthetic samples with an injected clock:
1. Same word, still finger for 1.6 s → exactly one `Completed` at 1.5 s (± 1 frame).
2. Same word for 1.0 s → no `Completed`.
3. Jitter of ±3 % frame width around the word for 1.6 s → `Completed`.
4. Finger moves to the next word at 1.0 s → `Cancelled`/`Started`, and completion timer restarts.
5. Dropout: `word = null` for 150 ms in the middle → still `Completed` (no reset).
6. Dropout of 400 ms → reset, no `Completed` at 1.5 s.
7. Holding for 5 s → still only one `Completed` (no repeat speech).
8. After `reset()`, a new dwell completes again.

Also `lens/tracking/WordLocatorTest`: fingertip under word N picks word N on the line above; between two lines picks the upper; far below all lines → null; first/last word of a line.

### 1.4 Track C
- `data/ScreeningScorerTest`: PRD M4 rule (all matched → ON_TRACK; two weak rounds → MAY_NEED_SUPPORT; strengths for 3/3 rounds).
- `data/TeacherCardEncoderTest`: output ≤ 300 chars, contains "Not a diagnosis", no age/surname.
- `data/RoomProfileRepositoryTest` (instrumented, optional): save → observe round-trip.
- Copy check: a test that scans `strings` used by screening for banned words (wrong, incorrect, fail, test, dyslexia, diagnosis) — except the parent footer.

### 1.5 Integrator
`core/ContractsSmokeTest`: demo page, matra colour rule, ि spoken order. Must stay green on `main`.

## 2. Manual test checklist (real phone, airplane mode ON)

The demo phone is not connected over USB. Install `app-debug.apk` by copying it to the phone, and read logs in the app's Developer mode (TASKS C11), not Logcat.

Setup: phone on a stand ~30 cm above the page, back camera down, screen brightness 70 %. Use the demo Hindi page and one English page.

| # | Condition | Steps | Pass when |
|---|---|---|---|
| 1 | **Airplane mode** | Enable before launch; run the whole demo | Nothing fails; no "no internet" anywhere |
| 2 | **Bright room** (window / tube light) | Open Lens on Hindi page | Text found ≤ 2 s; highlight follows finger |
| 3 | **Dim room** (one lamp, ~50 lux) | Same | Either works or Ollie says a light hint; no crash; torch toggle if Track A added it |
| 4 | **Angled page** (~20° tilt) | Same | Line highlight still on the right line |
| 5 | **Hindi page** | Rest finger under किताब 2 s | Popover shows क ि त ा ब with ि animation; hears "किताब" in hi-IN |
| 6 | **Conjunct word** | Rest under a क्ष/त्र/ज्ञ word | Conjunct is one dashed block; spoken correctly |
| 7 | **English page** | Rest under "book" / a 2-syllable word | Syllable blocks; en-IN voice |
| 8 | **Glare / shiny page** | Tilt toward light | Ollie hint or still works |
| 9 | **Finger moves fast** | Sweep across line | No popover spam; highlight smooth |
| 10 | **Two hands / no hand** | Remove hand | Highlight fades; NO_HAND hint after 3 s |
| 11 | **Page turn** | Turn page | Re-OCR within ~2 s, or Lock Page → unlock rescans |
| 12 | **Screening** | Play all 9 items, answer some "off" | An "off" tap: Ollie says "Let's listen and try again" at once (never "Nice listening!"), the sound plays again, that card fades; the matching tap moves on. No timer; result in profile counts first taps only |
| 13 | **Profile + QR** | Parent gate → profile → scan QR with a 2nd phone in airplane mode | Text card readable; no URL |
| 14 | **Restart** | Kill app, reopen | Child, screening, tricky words still there |
| 15 | **Demo safe mode** | Toggle in parent settings → Lens | Replay runs, badge says Demo |
| 16 | **TTS voice missing** | Built-in voices (docs/VOICES.md) are the default; to test the fallback, use a build where a voice fails to load | Popover still shows; the phone's voice is used, or Ollie says the voice is missing; no crash |
| 17 | **Low-end phone** (≤ 4 GB RAM) | Lens for 3 min | No ANR; phone warm but usable; overlay ≥ 15 fps |
| 18 | **Permissions** | Deny camera once | Friendly screen, recover via Settings |
| 19 | **Child-safe copy** | Read every screen | No "wrong/incorrect/fail/test/dyslexia/diagnosis" on child screens |
| 20 | **No network permission** | `aapt dump permissions app-debug.apk` or Play Console-style check | No INTERNET |

## 3. Definition of done (per task)
1. Meets its acceptance criteria in `TASKS.md`.
2. Only files in your owned packages changed (plus `docs/DECISIONS.md` lines).
3. `./gradlew :app:testDebugUnitTest :app:assembleDebug` passes locally.
4. New logic has unit tests (required: splitters, dwell, locator, scorer).
5. Runs on a real phone in airplane mode.
6. Follows the child-safe UX rules (PRD §5) and design tokens; no new colours outside `ui/theme`.
7. No new permissions, no network calls, no analytics SDKs.
8. Small commit(s) on your track branch with a clear message; any non-obvious choice logged in `DECISIONS.md`.

**Release done (H10):** all MH acceptance criteria pass on the demo phone, manual checklist rows 1, 2, 5, 6, 7, 12, 13, 15 pass, backup video recorded.
