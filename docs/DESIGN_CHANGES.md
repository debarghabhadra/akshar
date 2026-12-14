# Design changes vs design.md / Stitch

design.md (`docs/design/design.md`), the token file (`docs/design/design_system_tokens.md`) and the Stitch screens (`docs/design/stitch/*.html`, images stripped; mascot extracted to `res/drawable-nodpi/ollie_owl.png`) are the source of truth. This file lists every place we deliberately differ.

## Kept as-is
- **All colour tokens** (Warm Cream background, Teal primary, Amber CTA/progress, Soft Coral for matras/support, Sage for strengths/privacy, Charcoal/Slate text) → `ui/theme/Color.kt`.
- **Typography**: Lexend + Noto Sans Devanagari, 0.04em tracking, ≥1.5 line height, full type scale with the token names → `ui/theme/Type.kt`. Fonts bundled (offline).
- **Spacing, radii, motion tokens** (20 dp screen padding, 20/16/14/12 dp radii, 48 dp targets, 84 dp answer cards, 72 dp play button, 220/150 ms popover) → `ui/theme/Dimens.kt`.
- **Screens and layout**: Home launchpad, Find (screening), Live Lens (glass top bar, offline badge, 72 dp clear strip, dim mask, popover with 44 dp blocks + speaker + phonetic line, Ollie / language pill / Lock Page), Parent Profile with QR card, Teacher View card, Teach Ollie, and the three pitch screens.
- **Voice & tone** rules, "Support Areas" / "Reading Strengths" terminology, button labels.
- **Ollie the owl** as a peer, not an authority.

## Changed (and why)

| # | What | design.md / Stitch | Ours | Reason |
|---|---|---|---|---|
| 1 | Matra block colours | Colour by position: क teal, ि coral, ता amber, ब sage | **Matra always coral**; consonant blocks cycle teal→amber→sage *per akshara*; ता is split into त + ा | Brief requires "consonant and matra shown apart with consistent colours". Position colouring makes the same matra change colour from word to word. design.md already reserves coral for matras. |
| 2 | Block order for ि | क, ि (spoken order, static) | Spoken order **plus** a ≤400 ms slide of ि from its written (left) position, caption "written first, said after" | Brief: handle left-side ि explicitly. Teaches the written/spoken mismatch. |
| 3 | Standalone matra glyph | bare `ि` | `◌ि` (dotted circle) | A bare combining mark renders as a broken glyph on some phones. |
| 4 | Screening step label | "3 of 5" (5 steps) | "Round 2 of 3", 3 rounds × 3 items | Brief scopes 3 mini-rounds. Progress bar shows steps only, never time. |
| 5 | Screening selection feedback | Selected card turns teal (implies an answer state) | Teal selection for 0.7 s, then the **same** "Nice listening!" for every answer | Child-safe rule: no right/wrong signal. |
| 6 | Home "Quick Check" subtitle | "5-min sound game" | kept, but the game is ~4–5 min | — |
| 7 | Popover speaker button | 40 px | **48 dp** | Touch-target minimum from the same design.md. |
| 8 | Live Lens owl | 52 px peeking owl | 52 dp, also used for status hints ("Let's move the book a little closer") | Replaces error states; demo reliability. |
| 9 | Pitch screens | Look live | Same layouts + a **"Coming soon"** pill | Honesty with judges; no logic behind them. |
| 10 | Export PDF | Live button | Visible, shows "Coming soon" | Out of scope for 12 h; QR is the sharing path. |
| 11 | Live Lens badge in demo safe mode | — | Adds "• Demo" to the offline badge | Never pass a replay off as live. |
| 12 | Parent gate | "Parent" pill with lock icon | Same pill → simple grown-up check screen | Keeps children out of the parent area. |
| 13 | Dark glass / dim mask exact alpha | rgba(20,20,20,0.65) / rgba(0,0,0,0.48) | Same values; Stitch HTML used /75 and /55 — we follow design.md | design.md is the written spec. |
| 14 | Tablet column | 480 px max width | Same; portrait only | Build speed. |
| 15 | Material icons | Material Symbols Outlined (web font) | `material-icons-extended` (Compose) | Native equivalent; same glyphs. |

Any further change: add a row here and a line in `DECISIONS.md`.
