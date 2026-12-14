# Track C build tracker — App & Experience

Owner: Track C (branch `track-c`). Updated with every push. Tasks and acceptance criteria are in [`TASKS.md`](TASKS.md); this file says where each one stands and how it was checked.

**Legend:** ✅ done and verified · 🟡 in progress · ⬜ not started · 🔒 needs someone else

## Milestones

| Milestone | Needs | Status |
|---|---|---|
| **H5** | C1–C3 done; full navigation clickable; screening playable end-to-end | ✅ on `track-c` (build + 50 JVM tests green) |
| **H8** | C4–C7 on Room; C11 developer mode; QR scans offline | ⬜ |
| **H10** | C8, C9; copy review; C10 if must-haves pass | ⬜ |

## Tasks

| # | Task | Status | Where | How it was checked |
|---|---|---|---|---|
| C1 | Design-system polish | ✅ | `ui/theme`, `ui/components`, `ui/copy` | All tokens from `design_system_tokens.md`; new `Sizes`, reduced-motion helper, Hindi styles; PlayButton, SpeakerButton, AnswerCard, illustrations, pills, chips; bilingual Ollie bubbles. Additive only (Track A's calls still compile). |
| C2 | Onboarding | ✅ | `ui/onboarding` | 3 steps (meet Ollie → first name + age + optional class → stand tip). Saves `ChildProfile`; app starts at Home when a child exists. `OnboardingFormTest`. |
| C3 | Room storage | ✅ | `data/db`, `data/RoomProfileRepository.kt` | Child, screening results, reading events; `observeProfile()` via pure `ProfileAssembler`; `deleteAll()` in one transaction. `LocalStorageMappingTest`. Instrumented Room test not written (optional in TESTING §1.4). |
| C4 | Screening game | ✅ | `ui/screening`, `data/screening` | Language choice → 3 rounds × 3 items (Hindi + English), round intro cards, pictures, unlimited replays, no timer, same response for every answer, result saved. `QuickCheckSessionTest`, `ScreeningScorerTest`, `BundledScreeningContentTest`. |
| C5 | Parent gate | ⬜ | `ui/parent` | |
| C6 | Parent Profile + QR | 🟡 | `ui/profile`, `data/qr` | Encoder + ZXing matrix done and tested (QR decodes back to the same text on the JVM). Screen not yet wired. |
| C7 | Teacher View | ⬜ | `ui/teacher` | |
| C8 | Pitch screens polish | ⬜ | `ui/pitch` | |
| C9 | Settings in parent area | ⬜ | `ui/parent` | |
| C10 | Teach Ollie (stretch) | ⬜ | `ui/teach` | Needs Track B's `ReadAloudChecker` for real results; works on the fake. |
| C11 | Developer mode | ⬜ | `ui/dev` | |

## Child-safe checks (every push)
- `ChildSafeCopyTest` scans every string literal in `ui/**`, all `ChildCopy` lines and all Quick Check prompts for wrong / incorrect / fail / test / score / dyslexia / diagnosis. Only the parent footer "This is not a diagnosis…" and the teacher badge "Non-Diagnostic" are allowed.
- No new colours outside `ui/theme`; no new dependencies; no permissions touched.

## Build log

| When (UTC) | Commit | Build | Tests | Notes |
|---|---|---|---|---|
| 2026-12-14 20:47 | `d41a6c1` | ✅ `assembleDebug` | ✅ 50/50 | H5 scope: C1–C4. Built in the cloud with Android SDK 35; no phone attached, so device checks are listed under "Needs a phone". |

## Needs a phone (not possible from the build machine)
- [ ] Onboarding on a real phone: keyboard does not cover the name field; Hindi name renders.
- [ ] Quick Check speaks each prompt once (needs Track B's real speaker; fake is silent).
- [ ] Kill and reopen the app: child and Quick Check result are still there (TESTING §2 row 14).

## Asks for other tracks
- Integrator: none so far.
- Track B: `Speaker` is used for Quick Check prompts (`speak(spokenPrompt, lang)`), so letters like "क" / "b" should sound natural at rate 0.8.
