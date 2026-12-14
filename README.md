# Akshar

Offline Android app that helps Indian children with dyslexia read their own Hindi and English textbooks. Phone on a stand over the page → the line under the finger lights up → rest the finger on a word and it splits into coloured syllables/matras and is spoken softly. No internet permission; no child data leaves the phone.

**Team: read [`docs/TEAM_RULES.md`](docs/TEAM_RULES.md) first**, then [`docs/TASKS.md`](docs/TASKS.md) for your track.

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug   # Windows: gradlew.bat ...
./gradlew :app:installDebug                           # phone connected over USB
```

| Doc | What |
|---|---|
| [PRD](docs/PRD.md) | Requirements, acceptance criteria, child-safe UX rules |
| [ARCHITECTURE](docs/ARCHITECTURE.md) | Packages, camera→overlay data flow, threading, models |
| [DESIGN_CHANGES](docs/DESIGN_CHANGES.md) | What we kept/changed from design.md + Stitch |
| [TASKS](docs/TASKS.md) | Track A / B / C work split and milestones |
| [TIMELINE](docs/TIMELINE.md) | 12-hour plan |
| [TESTING](docs/TESTING.md) | Required unit tests, phone checklist, definition of done |
| [RISKS](docs/RISKS.md) | Fallbacks + demo safe mode |
| [DEMO](docs/DEMO.md) / [PITCH](docs/PITCH.md) | 3-minute demo script, pitch outline |
| [DECISIONS](docs/DECISIONS.md) | Decision log |

Third-party assets: Lexend and Noto Sans Devanagari fonts (SIL Open Font License, from google/fonts); MediaPipe `hand_landmarker.task` (Apache 2.0).
