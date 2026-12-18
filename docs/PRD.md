# Akshar — Product Requirements (12-hour hackathon build)

**One line:** an offline Android app that helps Indian children (6–10) with dyslexia read their *own* Hindi and English textbooks, on low-cost phones, in airplane mode, with no child data leaving the phone.

**Users**
- **Child (6–10)** reads a printed textbook with the phone on a stand above the page.
- **Parent** runs the short screening game with the child and reads a plain summary.
- **Teacher** scans a QR card from the parent's phone to get classroom tips. No app needed, no internet needed.

**Sources of truth:** `design.md` (copied in [`docs/design/design.md`](design/design.md)) and the Stitch screens ([`docs/design/stitch/`](design/stitch/)). Deviations are listed in [`DESIGN_CHANGES.md`](DESIGN_CHANGES.md).

---

## 1. Must-have features (live demo)

### M1. Live Lens
> *As a child, I put my book under the phone and point at a line, so that only that line stands out and the rest of the page goes quiet.*

Acceptance criteria
- [ ] Opens from Home ("Open Live Lens") into a full-screen camera view within 2 s on a mid-range phone.
- [ ] Back camera, portrait. Works with the phone on a stand about 25–35 cm above an A4/A5 textbook page.
- [ ] OCR runs **once per page** (ML Kit v2, Devanagari + Latin), not every frame. A new OCR pass runs only when the page changes (tracking lost for more than 1 s) or the child taps **Lock Page** off and on.
- [ ] The page is dimmed with `rgba(0,0,0,0.48)` except a clear strip over the **active line** (the line just above the index fingertip).
- [ ] Highlight follows the finger at **≥ 15 fps** overlay updates, without jitter (line changes only after the finger is on a new line for ≥ 150 ms).
- [ ] Top bar shows "Akshar" and the badge `Offline • Airplane Mode`.
- [ ] **Lock Page** freezes the page layout (no re-OCR) so a wobbly stand does not reset the overlay.
- [ ] If there is no text, no hand, or too little light, Ollie says a short friendly hint (e.g. "Let's move the book a little closer"). No error dialogs.

### M2. Pause-to-decode
> *As a child, when I'm stuck on a word I just rest my finger under it, and the app shows me its sounds and says it softly.*

Acceptance criteria
- [ ] Target word = the word whose box is **just above** the fingertip (the finger covers the word under it). Tie-break: horizontally closest to the fingertip x.
- [ ] Dwell of **1.5 s** (± 0.2 s) on the same word, with the fingertip moving less than ~4 % of frame width, triggers decode. Moving away cancels with no message.
- [ ] **No visible countdown or timer.** (Optional: the word's halo slowly brightens — no numbers, no ring that "runs out".)
- [ ] A popover appears **above the word** with coloured syllable/matra blocks (design: 44 × 44 px blocks, 20 px card radius, downward pointer) and the phonetic line (e.g. `ki • taa • b`).
- [ ] The word is spoken at a **soft, slow** rate (TTS rate 0.8, pitch 1.0) in hi-IN or en-IN depending on script. Speaker button repeats it; tapping a block speaks that part.
- [ ] Popover enter animation 220 ms, exit 150 ms (design.md motion tokens). Respects "remove animations" system setting.
- [ ] Every decode is logged locally as a `ReadingEvent` (used for "tricky words" in the profile).

### M3. Matra engine
> *As a child, I see the consonant and the matra as separate coloured pieces, always in the same colours, so I learn how the sound is built.*

Acceptance criteria
- [ ] Splits a Devanagari word into **aksharas** (orthographic syllables) using Unicode rules: consonant (+ nukta) (+ halant + consonant)* (+ matra) (+ anusvara/chandrabindu/visarga); independent vowels are their own akshara.
- [ ] Each akshara shows **consonant part** and **matra** as separate blocks. Colours are **consistent**: matra is always Soft Coral `#E87A5D`; consonant blocks cycle Teal → Amber → Sage per akshara so syllable boundaries are visible; modifiers (ं ँ ः) are a small Sage-outlined badge.
- [ ] **Left-side ि:** the block row is in **spoken order** (क then ि), and a short animation (≤ 400 ms) slides ि from its written position on the left to after the consonant. Caption: "written first, said after".
- [ ] **Conjuncts** क्ष, त्र, ज्ञ, श्र (and any C + ् + C cluster) stay as **one** consonant block, marked with a dashed outline and spoken as a unit.
- [ ] A standalone matra is drawn on a dotted circle (◌ि) so it is never shown as a "broken" glyph.
- [ ] English words are split into syllables (vowel-group heuristic + common exceptions) and use the same block style, alternating Teal/Amber/Sage.
- [ ] Unit tests cover the 30-word golden list in [`TESTING.md`](TESTING.md).

### M4. Screening game ("Quick Check")
> *As a parent, I play a short sound game with my child to see if they may need some reading support.*

Acceptance criteria
- [ ] Three short mini-rounds, **3 items each** (≈ 4–5 minutes total): **Letter naming** (hear a sound, tap the letter), **Rhyme** (which word rhymes?), **Sound match** (which word starts with / matches the sound?). Hindi by default, English selectable.
- [ ] Layout follows the Stitch "Find" screen: back arrow, amber progress bar, "Round 2 of 3" label, speaker button, 72 px play button, three 84 px answer cards, Ollie with a speech bubble.
- [ ] **No right/wrong feedback during the game.** Every tap gets the same warm response ("Nice listening!") and moves on. Replays are unlimited and silently counted.
- [ ] Response time is recorded silently; **no timer is ever shown.**
- [ ] Result is a gentle flag only: **"On track"** or **"May need some support with …"**. The words "dyslexia", "diagnosis", "fail", "wrong", "test" never appear on screen.
- [ ] Result is saved locally and shows up in the Reading Profile.
- [ ] Scoring rule (transparent, documented in code): a round with ≤ 1 of 3 correct → that round becomes a Support Area; two or more Support Areas → "May need some support". A footer says "This is not a diagnosis. Talk to a teacher or specialist if you are worried."

### M5. Reading profile + teacher QR
> *As a parent, I see a plain summary of what my child is good at and where they need help, and I can show a QR card to the teacher.*

Acceptance criteria
- [ ] Layout follows Stitch "Share": child avatar + name + age, **Reading Strengths** (sage checkmarks), **Support Areas** (coral-on-cream pills), **Teacher Support QR Card**, footer `100% Private • Stored Locally`.
- [ ] Data comes from Room (local). Nothing is sent anywhere. The app has **no INTERNET permission.**
- [ ] QR encodes a **short plain-text** classroom card (child first name, class, 2–3 tips, strengths, "Not a diagnosis"). Any phone camera can read it offline. Max ~300 characters so the QR stays scannable at 160 px.
- [ ] Teacher view screen (Stitch "Teacher View") shows the same card full screen.
- [ ] Parent area sits behind a simple "parent gate" (hold the button for 2 s, or a sum like 7 + 5), as on the Home screen's "Parent" button.
- [ ] "Delete all data" in the parent area wipes Room.

## 2. Stretch (only after hour 8 integration passes)
- **S1. Read-aloud check ("Teach Ollie")**: child reads the *one expected word*; on-device Vosk speech recognition (models in the APK) compares the hypothesis with the expected word. Outcomes: "Ollie learned it!" or "Let's listen once more together". Never "wrong". If offline recognition is not available, the screen hides the mic and offers "Hear Hint".
- **S2. Child-as-teacher character**: Ollie "doesn't know" a tricky word and asks the child to teach it (Stitch "Teach Ollie" screen).

## 3. Pitch-only screens (static UI, no logic, clearly labelled "Coming soon" in the parent area)
- **Silent Reading Check** (eye tracking) — Stitch `silent_gaze_reading_check`. *Update 2026-12-15: now live (on-device face landmarks, nothing saved).*
- **My Story** (AI-generated stories) — Stitch `my_story_personalized`.
- **Letter Trace** with haptics — Stitch `practise_letter_trace`. *Update 2026-12-15: now live.*

## 4. Out of scope (explicitly not doing in 12 hours)
- Any network call, cloud OCR, cloud TTS, analytics, crash reporting, login or accounts.
- Real eye tracking, real story generation, real tracing/haptics logic.
- Languages other than Hindi and English (no Odia/Bengali/Tamil yet), Urdu/RTL.
- Handwriting recognition; reading from a screen instead of print.
- Clinical diagnosis or any score presented as a diagnosis.
- Multiple child profiles (one child per phone for the demo; the schema allows more).
- Tablet layouts, landscape, dark theme (camera screen is already dark).
- PDF export (button shown, shows "Coming soon"; QR is the sharing path).
- Accessibility services / screen-reader tuning beyond content descriptions and 48 dp targets.
- Play Store release, signing, ProGuard.

## 5. Child-safe UX rules (apply to every screen, every string)
1. **Never say "wrong", "incorrect", "fail", "test", "score", "dyslexia" or "diagnosis"** on any child-facing screen. Parents see "May need some support", never a label.
2. **No visible timers or countdowns.** Time is measured silently, only for the parent summary.
3. **Encouraging tone always**: Ollie is a peer, not a teacher. Copy is sentence case, short, warm: "You're doing great!", "Let's listen once more together."
4. **Gentle retry** in the screening game: the same calm hold for every tap, then "Let's listen once more together" and another try when it doesn't match. Only the first tap is recorded. No red, no buzzer, no shake animation.
5. **No harsh red anywhere.** Use Soft Coral `#E87A5D` for gentle emphasis.
6. **No flashing or looping animation**; max animation 400 ms; respect reduced-motion.
7. **Touch targets ≥ 48 dp**; answer cards 84 dp tall.
8. **Warm Cream `#FAF7F0` backgrounds**, never full-screen pure white.
9. **Audio is soft**: TTS rate 0.8, never auto-play more than once per dwell.
10. **Privacy is visible**: offline badge on Lens, Profile and QR screens. No INTERNET permission in the manifest.

## 6. Non-functional requirements
- minSdk 26, runs on a ~₹10k phone (4 GB RAM, Snapdragon 6-series / Helio G-series class).
- Cold start < 3 s; Lens overlay ≥ 15 fps; decode popover < 300 ms after dwell completes.
- APK < 80 MB (ML Kit bundled models + MediaPipe hand model).
- Works fully in airplane mode from first install (all models bundled, including Ollie's voices — see [`VOICES.md`](VOICES.md)).
