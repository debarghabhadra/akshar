# Akshar — UI/UX Design Specification

## 1. Product Overview
- **App Name:** Akshar
- **Platform:** Android Mobile (`390 × 844` viewport)
- **Track:** Smart Education (Offline, On-Device AI)
- **Target Users:** Indian children (ages 6–10) with reading difficulties/dyslexia, plus their parents and teachers.
- **Core Goal:** A calm, encouraging, stigma-free offline reading companion that works over real Hindi & English textbooks.

---

## 2. Global Design System

### Color Palette (Low-Glare, Dyslexia-Friendly)
Never use pure stark white (`#FFFFFF`) for full-screen backgrounds or harsh red for errors.
- **App Background:** `#FAF7F0` (Warm Cream — reduces visual glare and crowding)
- **Surface / Card Background:** `#FFFFFF` (Crisp White with soft border `#EAE4D7`)
- **Primary Brand Color:** `#1D7A74` (Calm Teal — buttons, active highlights, focus rings)
- **Primary Soft Tint:** `#E6F4F1` (Selected cards, subtle badges)
- **Secondary Accent:** `#F4A236` (Warm Amber — progress bars, primary CTAs, rewards)
- **Secondary Soft Tint:** `#FFF8EC` (QR card container, gentle highlights)
- **Soft Coral (Matra / Gentle Alert):** `#E87A5D` (Used for matra differentiation & gentle support tags; never harsh error red)
- **Sage Green (Success / Privacy):** `#4A9E6B` (Strengths, offline privacy badge, syllable blocks)
- **Primary Text:** `#1F2933` (Deep Charcoal — softer contrast than pure black)
- **Secondary Text:** `#52606D` (Muted Slate)

### Typography
- **Primary Font:** `Lexend` or `Nunito` (rounded, open-aperture, dyslexia-friendly sans-serif)
- **Hindi / Devanagari Font:** `Noto Sans Devanagari` (clean, high-legibility matras)
- **Letter Spacing:** `0.04em` (generous tracking to prevent letter crowding)
- **Line Height:** `1.5x` minimum
- **Type Scale:**
  - Screen Title: `20px` Bold
  - Prompt / Heading: `22px` SemiBold
  - Hindi / Reading Word: `28px`–`32px` Bold
  - Body / Helper Text: `15px` Regular
  - Micro Badges / Captions: `12px` Medium

### Layout, Spacing & Shapes
- **Screen Padding:** `20px` horizontal
- **Card Radius:** `20px`
- **Button Radius:** `14px` (or full pill `999px` for tags/badges)
- **Touch Targets:** Minimum `48px × 48px` (child-friendly large tap zones)
- **Elevation:** Soft, diffused shadows (`0 4px 16px rgba(31, 41, 51, 0.06)`)
- **Mascot:** A cute, flat-vector friendly owl wearing round glasses (warm brown & cream tones). Appears as a supportive peer/buddy, never an authority figure.

---

## 3. Screen Specifications

### Screen 1: Find (Play-Based Screening Check)
**Purpose:** A stress-free 10-minute game to spot early reading/phonics struggles without feeling like a test.

- **Top Navigation Bar:**
  - Left: Back arrow icon (`24px`, `#1F2933`).
  - Center: Thin rounded progress bar (`8px` height, `#EAE4D7` track, `#F4A236` fill at 60%).
  - Right: Step label `3 of 5` (`13px`, `#52606D`) + circular speaker icon button.
- **Prompt Section (Centered):**
  - Heading: `"Which word matches the sound?"` (`20px` SemiBold).
  - Audio Trigger: Large `72px` circular button in `#1D7A74` with white play icon and two subtle concentric ripple rings (`#E6F4F1`).
- **Answer Cards (Vertical Stack, `16px` gap):**
  - 3 full-width tappable cards (`84px` height, `20px` radius, `16px` horizontal padding).
  - **Card 1 (Selected State):** `#E6F4F1` background, `2px solid #1D7A74` border. Left: `किताब` (`28px` Bold). Right: Flat-vector open book icon (`48px`).
  - **Card 2 (Default State):** `#FFFFFF` background, `1px solid #EAE4D7` border. Left: `सितार` (`28px` Bold). Right: Flat-vector sitar icon (`48px`).
  - **Card 3 (Default State):** `#FFFFFF` background, `1px solid #EAE4D7` border. Left: `किसान` (`28px` Bold). Right: Flat-vector farmer icon (`48px`).
- **Bottom Mascot Bar:**
  - Left: Owl mascot illustration (`64px`).
  - Right: White speech bubble (`16px` radius, subtle shadow) with text: `"You're doing great! Which sound came first?"`

---

### Screen 2: Live Lens (AR Textbook Reading & Matra Engine)
**Purpose:** Real-time camera overlay over a physical Hindi/English textbook that dims visual clutter, tracks the child's finger, and breaks down tricky words/matras.

- **Camera Background:**
  - Full-screen live camera feed showing an open printed Indian textbook page with bilingual lines (`वह किताब पढ़ रहा है।` / `The boy reads his book.`).
  - Dimming Overlay: Semi-transparent dark mask (`rgba(0, 0, 0, 0.48)`) covering the entire page *except* the active reading strip.
- **Top Floating Bar:**
  - Translucent dark glass pill (`rgba(20, 20, 20, 0.65)`, backdrop blur) containing:
    - Left: White back arrow.
    - Center: `"Akshar"` (`16px` SemiBold, white).
    - Below title: Small pill badge `✈ Offline • Airplane Mode` (`11px`, `#E6F4F1` text on dark glass).
- **Active Reading Spotlight (Middle of Screen):**
  - Horizontal un-dimmed clear window (`72px` height) across the textbook page highlighting the active line: `वह किताब पढ़ रहा है।`
  - Soft glowing `#1D7A74` touch halo positioned on the word `किताब` indicating the child's resting fingertip.
- **Floating Matra Breakdown Popover (Anchored above the active word):**
  - Crisp white card (`20px` radius, strong soft shadow, small downward pointer arrow).
  - **Top Row (4 Color-Coded Syllable/Matra Blocks, `8px` gap):**
    - Block 1: `क` (Background `#1D7A74`, white bold text, `44px × 44px`, `12px` radius)
    - Block 2: `ि` (Background `#E87A5D`, white bold text, `44px × 44px`, `12px` radius)
    - Block 3: `ता` (Background `#F4A236`, white bold text, `44px × 44px`, `12px` radius)
    - Block 4: `ब` (Background `#4A9E6B`, white bold text, `44px × 44px`, `12px` radius)
    - Right of blocks: Circular `#E6F4F1` speaker button (`40px`) with `#1D7A74` sound icon.
  - **Bottom Row:** Centered phonetic guide `ki  •  taa  •  b` (`14px` Medium, `#52606D`).
- **Bottom Floating Controls:**
  - Bottom-Left: Small owl mascot peeking up (`52px`).
  - Bottom-Center: Dark glass pill toggle `Hindi + English`.
  - Bottom-Right: Pill button `Lock Page` (`#1D7A74` background, white text).

---

### Screen 3: Practise (Tactile Letter Tracing & Haptics)
**Purpose:** Multi-sensory tracing for commonly confused mirror letters (`b/d`, `p/q`, `घ/ध`) combining visual stroke guides, audio phonemes, and haptic vibration.

- **Top Navigation Bar:**
  - Left: Close (`×`) icon.
  - Center: Title `"Letter Trace"` + thin `#F4A236` progress bar (`50%` filled).
  - Right: `Card 4 of 8` (`13px`, `#52606D`).
- **Header:**
  - Centered segmented pill: `b  vs  d` (`#FFF8EC` background, `#F4A236` border).
  - Subtitle: `"Trace the letter with your finger"` (`16px` Medium, `#1F2933`).
- **Main Tracing Area (2 Side-by-Side Tall Cards, `14px` gap):**
  - **Left Card (Active):** `#FFFFFF` background, `2px solid #1D7A74` border, `20px` radius.
    - Center: Giant dotted lowercase `b` (`140px`) with numbered directional arrows (`1` straight vertical down, `2` clockwise loop) and a glowing `#1D7A74` finger-trace trail partially completed.
    - Bottom inside card: Pill button `🔊 b /b/` (`#E6F4F1` fill, `#1D7A74` text).
  - **Right Card (Inactive):** `#FFFFFF` background, `1px solid #EAE4D7` border, `20px` radius, slightly muted opacity (`0.75`).
    - Center: Giant dotted lowercase `d` (`140px`) with numbered directional arrows (`1` counter-clockwise loop, `2` straight vertical down).
    - Bottom inside card: Pill button `🔊 d /d/` (`#FAF7F0` fill, `#52606D` text).
- **Haptic Status Pill:**
  - Centered below left card: Small subtle pill `(( )) Haptic Pulse Active` (`12px`, `#1D7A74`).
- **Bottom Action Panel (White/Cream Card, `20px` radius):**
  - Top row: `Practice: 4/10 letters` on left + two small gold star/medal icons on right.
  - Bottom row (3 buttons, `10px` gap):
    - `Hear Sound` (Outlined `#EAE4D7`)
    - `Clear` (Outlined `#EAE4D7`)
    - `Next` (Solid `#F4A236`, white bold text)

---

### Screen 4: Share (Parent Reading Profile & Teacher QR)
**Purpose:** Private, on-device summary for parents with an optional offline QR code for teachers—zero cloud uploads.

- **Top Navigation Bar:**
  - Left: Back arrow.
  - Center: Title `"Parent Reading Profile"` (`18px` Bold).
  - Below Title: Centered privacy pill badge `● Offline • On-Device Private` (`#E6F4F1` background, `#1D7A74` text, `12px` Medium).
- **Child Summary Card (`#FFFFFF`, `20px` radius, `16px` padding):**
  - Header Row: Circular child avatar (`44px`) + `"Aarav • Age 7"` (`18px` Bold).
  - **Section 1 — Reading Strengths:**
    - Label: `"Reading Strengths"` (`13px` SemiBold, `#52606D`).
    - Two clean items with `#4A9E6B` checkmarks: `✓ Phoneme recognition`, `✓ English short vowels`.
  - **Section 2 — Support Areas (Non-clinical, gentle):**
    - Label: `"Support Areas"` (`13px` SemiBold, `#52606D`).
    - Two soft pill tags (`#FFF8EC` fill, `#E87A5D` text): `Tricky matras (ि vs ी)`, `Letter reversals (b/d)`.
- **Teacher Support QR Card (`#FFF8EC` background, `1.5px solid #F4A236` border, `20px` radius, `20px` padding):**
  - Centered Title: `"Teacher Support QR Card"` (`16px` Bold, `#1F2933`).
  - Center: Crisp `160px × 160px` square QR code on a white padded box (`12px` radius) with a tiny owl emblem in the center.
  - Helper Text: `"Scans completely offline to show classroom tips (1.5x line spacing, extra matra time). No data leaves this phone."` (`13px`, `#52606D`, centered).
- **Bottom Action Row:**
  - Two equal-width buttons (`12px` gap):
    - Left: `Export PDF` (White fill, `1.5px solid #F4A236` border, `#1F2933` text).
    - Right: `Share Local QR` (Solid `#F4A236` fill, white bold text).
  - Footer Badge: Centered micro-pill `100% Private • Stored Locally` (`11px`, `#52606D`).