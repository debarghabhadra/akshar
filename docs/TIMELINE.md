# 12-hour timeline

**MH** = must-have (live demo), **ST** = stretch, **PI** = pitch-only. Times are hours from kick-off.

| Hour | Phase | Track A (Vision & Lens) | Track B (Language & Audio) | Track C (App & Experience) | Integrator |
|---|---|---|---|---|---|
| 0–1 | **Setup** | Clone, open in Android Studio, run skeleton on phone, create `track-a` | same, `track-b` | same, `track-c` | Skeleton on `main` (this commit), unblock builds |
| 1–5 | **Build on mocks** | MH camera + permission, dwell + locator with tests, overlay on fake engine | MH akshara splitter + tests, English syllables, real `WordDecoder`, TTS | MH design system, Room, onboarding, screening playable | Answer contract questions, watch builds |
| **5** | **First integration** (30 min) | merge → `main` | merge → `main` | merge → `main` | Merge, build, run tests, smoke-test on a phone with fakes swapped where ready |
| 5–8 | **Build** | MH hand tracking, OCR once per page, real engine, Lock Page | MH popover animations, phonetics, voice check | MH profile + QR, teacher view, parent gate | Prepare demo page + stand, record backup assets |
| **8** | **Full integration on a real phone** (45 min) | Real lens over a Hindi page | Real decoder + voice in the popover | Profile shows decode events + screening | Merge, run full manual checklist (TESTING §2) |
| 8–10 | **Polish + bugs** | Demo safe mode replay recorded on the demo page; status hints; page tracking or Lock-Page fallback | Golden lists green; ST read-aloud check if MH all pass | PI screens polish; settings; ST Teach Ollie if MH all pass | Bug triage, copy review (child-safe rules) |
| **10** | **FEATURE FREEZE** | Only bug fixes after this | | | Tag `demo-v1` |
| 10–11 | **Demo rehearsal** | Run DEMO.md 3× on the demo phone in airplane mode | | | Time it (≤ 3:00), fix only blockers |
| 11–11:30 | **Backup video** | Screen-record a full good run (lens + screening + QR) and an over-the-shoulder phone video | | | Video on 2 laptops + 1 phone, offline |
| 11:30–12 | **Pitch** | | | | Final run of PITCH.md + DEMO.md |

## Scope ladder (cut from the bottom if late)
1. MH Live Lens line highlight (A) — **never cut**
2. MH Pause-to-decode + voice (A+B) — **never cut**
3. MH Matra engine colours + ि handling (B) — **never cut**
4. MH Screening game (C)
5. MH Reading profile + QR (C)
6. Demo safe mode replay (A) — required before H10
7. Page tracking (A9) — fallback: Lock Page + manual rescan
8. ST Read-aloud check (B8 + C10)
9. ST Child-as-teacher polish
10. PI screens polish (static already exists)
