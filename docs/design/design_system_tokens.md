---
name: "Akshar"
description: "Low-glare, dyslexia-friendly design system for an offline bilingual (Hindi & English) reading companion for Indian children ages 6–10, parents, and teachers."
---

# Akshar — Design System

## Overview

Akshar is a calm, encouraging, stigma-free offline reading companion designed for Android mobile (`390 × 844`) and built for Indian children (ages 6–10) with reading difficulties or dyslexia, alongside their parents and teachers. The interface prioritizes low-glare reading comfort, generous letter and line spacing, tactile clarity, and non-clinical warmth.

The visual language pairs **warm tactile minimalism** with **gentle educational playfulness**: soft cream paper-like grounds prevent harsh screen glare, crisp white cards with warm sand borders organize choices without visual crowding, and a friendly flat-vector owl mascot wearing round glasses acts as a supportive peer rather than an authority figure.

### Do's and Don'ts
- **Do** use Warm Cream (`#FAF7F0`) for all full-screen backgrounds to reduce visual glare and crowding.
- **Do** maintain at least `48px × 48px` touch targets for all child-facing interactive controls.
- **Do** pair color-coded matra/syllable blocks and status indicators with clear labels, icons, or shapes.
- **Don't** use pure stark white (`#FFFFFF`) for full-screen backgrounds.
- **Don't** use harsh red for errors or clinical/deficit framing; use Soft Coral (`#E87A5D`) for gentle matra differentiation and support tags.

## Colors

The palette is engineered for low-glare readability and calm focus. **Calm Teal** anchors primary actions and active finger-tracking halos, **Warm Amber** drives progress indicators and primary CTAs, **Soft Coral** highlights matras and gentle support areas without punitive red, and **Sage Green** communicates reading strengths and on-device privacy.

- **Background & Surface:** Warm Cream (`#FAF7F0`) serves as the full-screen canvas; Crisp White (`#FFFFFF`) with a soft sand border (`#EAE4D7`) elevates cards and popovers.
- **Primary (`#1D7A74`) & Primary Soft (`#E6F4F1`):** Calm Teal for audio triggers, active tracing states, and focus rings, paired with a soft mint-teal tint for selected cards and privacy badges.
- **Secondary (`#F4A236`) & Secondary Soft (`#FFF8EC`):** Warm Amber for progress bars, action buttons, and reward moments, paired with a warm cream tint for the Teacher Support QR card and gentle highlights.
- **Semantic Accents:** Soft Coral (`#E87A5D`) for matra differentiation and support tags; Sage Green (`#4A9E6B`) for strengths, offline privacy indicators, and syllable blocks.
- **Text Hierarchy:** Deep Charcoal (`#1F2933`) softens contrast compared to pure black; Muted Slate (`#52606D`) supports helper copy, step counters, and phonetic guides.

```yaml
colors:
  background: "#FAF7F0"
  on-background: "#1F2933"
  surface: "#FFFFFF"
  on-surface: "#1F2933"
  surface-border: "#EAE4D7"
  primary: "#1D7A74"
  on-primary: "#FFFFFF"
  primary-soft: "#E6F4F1"
  on-primary-soft: "#003734"
  secondary: "#F4A236"
  on-secondary: "#1F2933"
  secondary-soft: "#FFF8EC"
  on-secondary-soft: "#482A00"
  soft-coral: "#E87A5D"
  on-soft-coral: "#3C0800"
  sage-green: "#4A9E6B"
  on-sage-green: "#00210F"
  text-primary: "#1F2933"
  text-secondary: "#52606D"
  camera-scrim: "#141414"
  on-camera-scrim: "#FAF7F0"
```

## Typography

Typography is tuned for open-aperture legibility and bilingual Hindi/English clarity. **Lexend** provides rounded, open-counter English letterforms that reduce mirror-letter confusion, while **Noto Sans Devanagari** renders Hindi words and matras with clean stroke separation. Every text style uses generous letter spacing (`0.04em` equivalent) and a minimum `1.5x` line height to prevent visual crowding.

```yaml
typography:
  display-reading:
    fontFamily: "Noto Sans Devanagari"
    fontSize: 32px
    fontWeight: 700
    lineHeight: 48px
    letterSpacing: 1.28px
  reading-word:
    fontFamily: "Noto Sans Devanagari"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 42px
    letterSpacing: 1.12px
  headline-lg:
    fontFamily: "Lexend"
    fontSize: 22px
    fontWeight: 600
    lineHeight: 33px
    letterSpacing: 0.88px
  headline-md:
    fontFamily: "Lexend"
    fontSize: 20px
    fontWeight: 700
    lineHeight: 30px
    letterSpacing: 0.8px
  title-md:
    fontFamily: "Lexend"
    fontSize: 18px
    fontWeight: 700
    lineHeight: 27px
    letterSpacing: 0.72px
  title-sm:
    fontFamily: "Lexend"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0.64px
  body-md:
    fontFamily: "Lexend"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0.6px
  label-lg:
    fontFamily: "Lexend"
    fontSize: 14px
    fontWeight: 500
    lineHeight: 21px
    letterSpacing: 0.56px
  label-md:
    fontFamily: "Lexend"
    fontSize: 13px
    fontWeight: 500
    lineHeight: 20px
    letterSpacing: 0.52px
  label-sm:
    fontFamily: "Lexend"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0.48px
```

## Layout & Spacing

The layout uses a **single-column mobile fluid grid** targeting `390 × 844` Android viewports with `20px` horizontal screen padding. Cards are stacked vertically with `16px` gaps or paired side-by-side (`14px` gap) for letter comparison, keeping ample breathing room around each tap target.

- **Touch Targets:** Minimum `48px × 48px` for all buttons, answer cards (`84px` height), and audio triggers (`72px` primary play button).
- **Responsive Adaptation:** On wider tablet viewports (`>= 768px`), content remains centered in a `480px` max-width reading column so line lengths never exceed comfortable tracking limits.

```yaml
spacing:
  chip-gap: 8px
  action-gap: 12px
  grid-gap: 14px
  stack-gap: 16px
  card-padding: 16px
  screen-padding: 20px
  card-padding-lg: 20px
  touch-target: 48px
```

## Elevation & Depth

Hierarchy relies on **tonal warmth and soft, diffused ambient shadows** rather than heavy drop shadows or stark dividers.

- **Cards & Popovers:** Crisp White (`#FFFFFF`) surfaces sit over Warm Cream (`#FAF7F0`) with a `1px solid #EAE4D7` hairline border and soft diffused shadow (`0 4px 16px rgba(31, 41, 51, 0.06)`).
- **Active Selection:** Selected answer cards or active tracing panels switch to a `2px solid #1D7A74` border and, where appropriate, a Primary Soft (`#E6F4F1`) fill.
- **Live Lens AR Overlay:** Uses a translucent dark glass pill (`rgba(20, 20, 20, 0.65)` with backdrop blur) and a `rgba(0, 0, 0, 0.48)` dimming mask around a clear `72px` active reading spotlight.

## Shapes

All interactive surfaces use generous, friendly corner radii to feel approachable and tactile for young readers.

- **Cards & Panels:** `20px` radius (`rounded-lg`) for answer cards, tracing cards, QR cards, and matra popovers.
- **Buttons:** `14px` radius (`rounded`) for primary and secondary action buttons.
- **Speech Bubbles & Inner Containers:** `16px` radius (`rounded-md`) for mascot speech bubbles.
- **Syllable Blocks & QR Frame:** `12px` radius (`rounded-sm`) for `44px × 44px` matra blocks and the white QR code frame.
- **Pills & Circular Controls:** `9999px` (`rounded-full`) for privacy badges, support tags, progress tracks, and circular audio triggers.

```yaml
rounded:
  sm: 12px
  DEFAULT: 14px
  md: 16px
  lg: 20px
  full: 9999px
```

## Motion & Micro-interaction

Motion is calm, predictable, and supportive—never jarring or distracting for children with reading sensitivities. Interactive taps respond promptly, audio triggers emit gentle concentric ripple rings, and floating matra popovers enter with a smooth deceleration curve. Loops and rapid flashing animations are avoided, and `prefers-reduced-motion` is always respected.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  ripple-pulse:
    duration: 400ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  popover-enter:
    duration: 220ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  popover-exit:
    duration: 150ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

Akshar speaks like a patient, encouraging reading buddy—never clinical, judgmental, or test-like.

- **Tone of Voice:** Warm, encouraging, and clear. Example: *"You're doing great! Which sound came first?"* Never *"Incorrect answer"* or *"Dyslexia deficit detected."*
- **Capitalisation:** Sentence case for prompts, helper text, and mascot bubbles; Title Case for screen titles (`Parent Reading Profile`, `Letter Trace`) and short button labels (`Lock Page`, `Export PDF`, `Share Local QR`).
- **Terminology:** Use *"Support Areas"* instead of *"Weaknesses"* or *"Deficits"*; *"Reading Strengths"* instead of *"Passed Metrics"*; *"Offline • On-Device Private"* to reassure parents.
- **Button Labels:** Short, concrete verb phrases (`Hear Sound`, `Clear`, `Next`, `Lock Page`, `Export PDF`, `Share Local QR`).
- **Empty & Error States:** Avoid error states during child screening; gently prompt another listen (*"Let's listen once more together"*). For parent/teacher actions, state clearly what happens locally with zero cloud uploads.

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Badge** → `@components/badge.html` — `badge-numeric`, `badge-dot`
- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`
