# Pitch — Akshar

> Every number marked **[SOURCE NEEDED]** must be checked and cited (or removed) before we present. Do not say a number on stage that isn't sourced.

## 1. Problem (30 s)
- Millions of Indian children struggle to read, and many of them have dyslexia that is never noticed. Estimates of dyslexia among Indian school children range from **5–15 %** **[SOURCE NEEDED — prevalence studies vary widely; cite one peer-reviewed Indian study]**.
- With roughly **25 crore school children** in India **[SOURCE NEEDED — UDISE+ latest report]**, even the low end is crores of children.
- Foundational reading is already a crisis: only about **1 in 5 Class 3 children can read a Class 2 text** **[SOURCE NEEDED — ASER 2022/2024 report, exact figure]**.
- Specialist help (special educators, assessments) is scarce and expensive, mostly in big cities **[SOURCE NEEDED — number of RCI-registered special educators / cost of assessment]**.
- Children are labelled "slow" or "lazy", and they read their textbooks *alone at home*.

## 2. Why existing tools fail for Indian scripts (30 s)
- Most dyslexia/reading apps are **English-first**; they colour English syllables but don't understand **Devanagari aksharas**.
- Hindi is hard in a specific way: the **ि matra is written before the consonant but said after it**; **conjuncts** like क्ष, त्र, ज्ञ change shape completely; matras sit above, below, left and right.
- Generic text-to-speech or "scan and read" apps read the *whole page aloud* — they don't teach decoding, and they need the cloud.
- They need **internet, new devices, or their own content** — not the child's own NCERT/state-board textbook on a ₹10,000 phone.
- Screening tools feel like **tests** and use clinical labels, which scares children and parents.

## 3. Solution (45 s — the live demo carries this)
**Akshar** turns the phone into a reading buddy for the child's own textbook:
1. **Live Lens** — dims the page and lights up the line under the child's finger.
2. **Pause-to-decode** — rest the finger on a word: it splits into coloured pieces and is spoken softly.
3. **Matra engine** — consonant and matra shown apart with consistent colours; left-side ि animated; conjuncts kept together.
4. **Quick Check** — a 5-minute sound game (letters, rhymes, sounds) that gives parents a gentle "may need support" flag — never a diagnosis.
5. **Reading profile + teacher QR** — plain summary for parents; a QR card the teacher scans offline for classroom tips.

Ollie the owl is a peer, not a teacher. No timers. Never "wrong".

## 4. Tech (30 s)
- 100 % on-device: **CameraX** + **ML Kit Text Recognition v2 (Devanagari + Latin)** run **once per page**, then the page is tracked so the overlay stays stable; **MediaPipe Hand Landmarker** finds the index fingertip; we pick the word **just above** the fingertip (the finger hides the one under it).
- Our own **Unicode akshara engine** for Devanagari (matras, nukta, conjuncts, left-side ि) and an English syllable splitter.
- Built-in **offline voices** in Hindi and English (Piper on sherpa-onnx) and offline speech recognition (Vosk); **Room** for local storage; **QR** generated on the phone.
- Runs on minSdk 26 phones (~ ₹10k class) **[SOURCE NEEDED — share of Indian Android phones on Android 8+ / ≤ 4 GB RAM]**.

## 5. Privacy (15 s)
- The app has **no internet permission** at all — we remove it from the manifest.
- Camera frames are processed in memory and never saved; child data stays in a local database with backup disabled.
- Sharing with a teacher is a QR the parent chooses to show — no server, no account.
- Aligned with India's **DPDP Act 2023** expectations for children's data (verifiable parental consent, no tracking) **[SOURCE NEEDED — cite the relevant DPDP section on children's data]**.

## 6. Impact (20 s)
- Works where children actually read: at home, with their own book, without internet.
- Earlier flags → earlier support, at near-zero cost per child.
- Designed to extend to more Indian scripts that share the akshara structure (Bengali, Odia, Gujarati, Marathi, Tamil…) — the engine is script rules, not one language.
- Pilot plan: 2 schools + 1 therapy centre, measure reading fluency (words correct per minute) over 8 weeks **[target, not a result — say so]**.

## 7. Business model (20 s)
- **Free for parents** — forever. The child-facing app and parent profile cost nothing.
- **Paid for schools** — per-school licence: classroom dashboard (aggregated on the teacher's device, still offline), bulk QR intake, teacher training. Indicative ₹X per student per year **[PRICE TO DECIDE]**.
- **Paid for therapy centres and special educators** — practice plans, progress reports, multi-child management. Indicative ₹Y per month per therapist **[PRICE TO DECIDE]**.
- Later: CSR / state education-department partnerships for government schools **[SOURCE NEEDED for any market-size claim]**.

## 8. Roadmap (if asked)
Read-aloud check for one expected word (on-device speech), child-as-teacher mode, letter tracing with haptics, silent reading with eye tracking, personalised stories — all offline. Validation with special educators before any wider screening claims.

## 9. Lines to avoid
- Don't say the app **diagnoses** dyslexia. Say it **flags** children who **may need support**.
- Don't claim accuracy numbers we haven't measured.
- Don't show stats without a source on the slide.

## Statistics to source (checklist)
- [ ] Dyslexia prevalence in Indian school children
- [ ] Number of school children in India (UDISE+)
- [ ] ASER foundational reading figure (Class 3 reading Class 2 text)
- [ ] Availability/cost of specialist assessment and special educators
- [ ] Share of Indian smartphones that are low-cost / Android 8+
- [ ] DPDP Act 2023 children's-data provision
- [ ] Any market-size number for schools / therapy centres
