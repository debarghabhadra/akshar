# 3-minute live demo script

**Setup (before going on stage):** demo phone fully charged, **airplane mode ON** (Wi-Fi and Bluetooth off), brightness 70 %, Do Not Disturb on, app already opened once (so the built-in voices and, if the APK includes them, the Teach Ollie speech models are unpacked), and one word spoken in each language to check the voices offline. Demo page recorded on this phone (hold Ollie on the lens screen with the demo page in view) so safe mode replays the real page. Phone on the stand ~30 cm above the **demo Hindi textbook page** (open at the page with "वह किताब पढ़ रहा है।"). Clip lamp on. Screen mirrored to the projector (USB / scrcpy on the laptop, which is also offline). Second phone ready to scan the QR. Backup video queued on the laptop. Child profile "Aarav, 7" already created; one screening already played so the profile is not empty.

**Roles:** *Presenter* talks. *Driver* moves the finger (acts as the child). *Backup* watches the screen and calls "safe mode" if needed.

| Time | On screen | Driver does | Presenter says (approx.) |
|---|---|---|---|
| 0:00–0:15 | Phone status bar (airplane icon) → Home "Hi, Aarav!" | Pull down quick settings to show airplane mode, then close | "This is Akshar. Airplane mode is on — nothing you'll see touches the internet. This is Aarav's home screen; Ollie is his reading buddy." |
| 0:15–0:30 | Tap **Open Live Lens** → camera over the real Hindi textbook | Tap | "Aarav reads his own school book, not a special app book. The phone sits on a ₹100 stand." |
| 0:30–0:55 | Page dims; the line under the finger lights up | Slide finger slowly under line 2 | "Crowded pages are hard for dyslexic readers. We dim the page and light up only the line under his finger. We read the page once, then track it, so it stays steady." |
| 0:55–1:25 | Finger rests under **किताब** → popover: क · ि · त · ा · ब, ि slides from left to after क; voice says "किताब" softly | Rest finger ~2 s, then tap the coral ि block | "When he pauses, the word breaks into pieces. Consonants are teal, amber, sage; the matra is always coral. Look at this ि — it's **written before** the क but **said after** it. That's exactly where Hindi readers get stuck, and no English-first reading app handles it." |
| 1:25–1:40 | Finger rests under a conjunct word (e.g. a क्ष / त्र word on the page) | Rest finger | "Joined letters like क्ष stay together as one block, the way teachers teach them." |
| 1:40–1:55 | Move to the English line, rest under **book** | Rest finger | "Same lens on the English line — syllables in English, and an Indian English voice." |
| 1:55–2:20 | Back → Home → **Quick Check** → play 2 items | Tap play, tap an answer, tap another | "For parents, a 5-minute sound game: letters, rhymes, sounds. There's no 'wrong', no timer — every answer gets the same warm 'Nice listening!'." *(Skip ahead — say "after nine of these…")* |
| 2:20–2:45 | Parent (lock) → password → **Parent Reading Profile**: strengths, support areas, tricky words, QR card | Tap through | "The parent sees a plain summary — strengths first, then 'support areas', never a diagnosis. Words Aarav paused on are listed here." |
| 2:45–2:55 | Second phone scans the QR (also in airplane mode) → text card appears | Scan | "The teacher scans this offline and gets three classroom tips. No server, no account, no upload." |
| 2:55–3:00 | Back to Live Lens | — | "Akshar: his own book, his own language, his own phone. Thank you." |

## If something goes wrong
- **Camera/overlay misbehaves (> 5 s):** Backup says "safe mode". Driver: Back → Parent (lock) → grown-up password → Settings → Demo safe mode on → Live Lens. Presenter: "Here's a recording of the same page running on the same engine" — badge shows "Demo". Continue the script.
- **No voice:** keep going; tap the speaker button once more. Ollie's voices are built into the app; if one cannot load, the app uses the phone's own voice (Developer mode shows `language.voices`).
- **OCR wrong word:** tap Lock Page off and on (re-reads the page), or move on to the next word.
- **App crash:** reopen (≤ 3 s). Twice → play the backup video from 0:30.

## Rehearsal checklist (H10–11)
- [ ] 3 full runs, timed, ≤ 3:00 each
- [ ] One run with a forced switch to demo safe mode at 0:45
- [ ] One run by the second presenter
- [ ] Backup video recorded from a good run; plays offline on 2 laptops + 1 phone
