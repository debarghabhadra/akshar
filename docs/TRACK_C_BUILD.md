# Track C build tracker — App & Experience

Owner: Track C (branch `track-c`). Updated with every push. Tasks and acceptance criteria are in [`TASKS.md`](TASKS.md); this file says where each one stands and how it was checked.

**Legend:** ✅ done and verified · 🟡 in progress · ⬜ not started · 🔒 needs someone else

## Milestones

| Milestone | Needs | Status |
|---|---|---|
| **H5** | C1–C3 done; full navigation clickable; screening playable end-to-end | ✅ pushed (build + 43 JVM tests green) |
| **H8** | C4–C7 on Room; C11 developer mode; QR scans offline | ✅ pushed (build + 52 JVM tests green; QR decodes on the JVM). Phone scan still to do. |
| **H10** | C8, C9; copy review; C10 if must-haves pass | 🟡 C8, C9, C10 built; copy review is automated; phone run-through left |

## Tasks

| # | Task | Status | Where | How it was checked |
|---|---|---|---|---|
| C1 | Design-system polish | ✅ | `ui/theme`, `ui/components`, `ui/copy` | All tokens from `design_system_tokens.md`; new `Sizes`, reduced-motion helper, Hindi styles; PlayButton, SpeakerButton, AnswerCard, illustrations, pills, chips; bilingual Ollie bubbles. Additive only (Track A's calls still compile). |
| C2 | Onboarding | ✅ | `ui/onboarding` | 3 steps (meet Ollie → first name + age + optional class → stand tip). Saves `ChildProfile`; app starts at Home when a child exists. `OnboardingFormTest`. |
| C3 | Room storage | ✅ | `data/db`, `data/RoomProfileRepository.kt` | Child, screening results, reading events; `observeProfile()` via pure `ProfileAssembler`; `deleteAll()` in one transaction. `LocalStorageMappingTest`. Instrumented Room test not written (optional in TESTING §1.4). |
| C4 | Screening game | ✅ | `ui/screening`, `data/screening` | Language choice → 3 rounds × 3 items (Hindi + English), round intro cards, pictures, unlimited replays, no timer, same response for every answer, result saved. `QuickCheckSessionTest`, `ScreeningScorerTest`, `BundledScreeningContentTest`. |
| C5 | Parent gate | ✅ | `ui/parent` | Two-digit sum on a 64dp keypad; miss → new sum, no red. `ParentGateTest` (random tapping opens < 1 %). |
| C6 | Parent Profile + QR | ✅ | `ui/profile`, `data/qr`, `ui/components/QrCode.kt` | Room data; flag pill + date; strengths; support pills; tricky words; not-a-diagnosis footer; ZXing QR (level H) with Ollie in the middle; Export PDF → Coming soon; Delete all (confirm) → back to onboarding. QR text decodes on the JVM. |
| C7 | Teacher View | ✅ | `ui/teacher` | Stitch layout, tips with icons, strengths, big QR, Save to Phone (MediaStore PNG, Android 10+). |
| C8 | Pitch screens polish | ✅ | `ui/pitch` | Practise hub with icons + Coming soon pills; Letter Trace / My Story / Silent Reading match Stitch, each with Coming soon. |
| C9 | Settings in parent area | ✅ | `ui/settings`, `data/settings` | Demo safe mode (kept across restarts), offline voice check + open TTS settings, Quick Check default language. |
| C10 | Teach Ollie (stretch) | ✅ | `ui/teach` | Mic → `readAloudChecker.check()`; MATCHED → "Ollie learned it!", else "Let's listen once more together"; mic hidden when unavailable. Real result needs Track B's B8. `TeachWordsTest`. |
| C11 | Developer mode | ✅ | `ui/dev` | Tap the version line in Settings 7 times. Live DevLog (newest first, tag filter, clear, copy to clipboard), metrics, demo switch. `DevLogViewTest`. |

## Child-safe checks (every push)
- `ChildSafeCopyTest` scans every string literal in `ui/**`, all `ChildCopy` lines and all Quick Check prompts for wrong / incorrect / fail / test / score / dyslexia / diagnosis. Only the parent footer "This is not a diagnosis…" and the teacher badge "Non-Diagnostic" are allowed.
- No new colours outside `ui/theme`; no new dependencies; no permissions touched.

## Build log

| When (UTC) | Commit | Build | Tests | Notes |
|---|---|---|---|---|
| 2026-12-14 20:47 | `d41a6c1` | ✅ `assembleDebug` | ✅ 43/43 | H5 scope: C1–C4. Built in the cloud with Android SDK 35; no phone attached, so device checks are listed under "Needs a phone". |
| 2026-12-14 21:00 | `65d7ee2` | ✅ `assembleDebug` | ✅ 52/52 | H8 scope: C5–C11. |

## Needs a phone (not possible from the build machine)
- [ ] Onboarding on a real phone: keyboard does not cover the name field; Hindi name renders.
- [ ] Quick Check speaks each prompt once (needs Track B's real speaker; fake is silent).
- [ ] Kill and reopen the app: child and Quick Check result are still there (TESTING §2 row 14).
- [ ] Scan the profile QR with a second phone in airplane mode (TESTING §2 row 13).
- [ ] Save to Phone puts a PNG in Pictures/Akshar.
- [ ] Settings → tap the version line 7 times → Developer mode shows lens logs while Live Lens runs.

## Asks for other tracks
- Integrator: none so far.
- Track B: `Speaker` is used for Quick Check prompts (`speak(spokenPrompt, lang)`), so letters like "क" / "b" should sound natural at rate 0.8.
