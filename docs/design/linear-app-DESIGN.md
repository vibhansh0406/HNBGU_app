---
name: Linear
domain: linear.app
description: >
  Design reference extracted from linear.app with the Context.dev taste skill.
  Every value below was read from Linear's rendered page and its shipped CSS
  custom properties, not estimated from screenshots.
source:
  page: https://linear.app
  stylesheets: https://static.linear.app/web/_next/static/css/*.css
  extracted: 2026-12-24
  method: context.dev keyless web/scrape + raw stylesheet parse
colors:
  dark:
    bg-primary: "#08090A"
    bg-secondary: "#1C1C1F"
    bg-tertiary: "#232326"
    bg-quaternary: "#28282C"
    bg-marketing: "#010102"
    bg-translucent: "#FFFFFF0D"
    border-primary: "#23252A"
    border-secondary: "#34343A"
    border-tertiary: "#3E3E44"
    border-translucent: "#FFFFFF0D"
    border-translucent-strong: "#FFFFFF14"
    text-primary: "#F7F8F8"
    text-secondary: "#D0D6E0"
    text-tertiary: "#8A8F98"
    text-quaternary: "#62666D"
    brand-bg: "#5E6AD2"
    brand-text: "#FFFFFF"
    focus-ring: "#5E6AD2"
  light:
    bg-primary: "#FFFFFF"
    bg-secondary: "#F9F8F9"
    bg-tertiary: "#F4F2F4"
    bg-quaternary: "#EEEDEF"
    bg-quinary: "#E9E8EA"
    bg-translucent: "#00000005"
    border-primary: "#E9E8EA"
    border-secondary: "#E4E2E4"
    border-tertiary: "#DCDBDD"
    text-primary: "#282A30"
    text-secondary: "#3C4149"
    text-tertiary: "#6F6E77"
    text-quaternary: "#86848D"
    link: "#7070FF"
    brand-bg: "#7070FF"
    brand-text: "#FFFFFF"
    focus-ring: "#00000066"
  accents:
    blue: "#4EA7FC"
    green: "#27A644"
    indigo: "#5E6AD2"
    orange: "#FC7840"
    red: "#EB5757"
    teal: "#00B8CC"
    yellow: "#F0BF00"
    product-security: "#7A7FAD"
    product-plan: "#68CC58"
    product-build: "#D4B144"
typography:
  family-ui: >
    "Inter Variable", "SF Pro Display", -apple-system, BlinkMacSystemFont,
    "Segoe UI", Roboto, Oxygen, Ubuntu, Cantarell, "Open Sans",
    "Helvetica Neue", sans-serif
  family-mono: '"Berkeley Mono", ui-monospace, "SF Mono", Menlo, monospace'
  family-serif-display: '"Tiempos Headline", ui-serif, Georgia, Cambria, serif'
  weights:
    light: 300
    regular: 400
    medium: 510
    semibold: 590
    bold: 680
  scale:
    tiny:  { size: "10px", line-height: "1.5",  tracking: "-0.015em" }
    micro: { size: "12px", line-height: "1.4",  tracking: "0" }
    mini:  { size: "13px", line-height: "1.5",  tracking: "-0.01em" }
    small: { size: "14px", line-height: "21px", tracking: "-0.013em" }
    regular: { size: "15px", line-height: "1.6", tracking: "-0.011em" }
    large: { size: "17px", line-height: "1.6",  tracking: "0" }
  titles:
    title-1: "17px / 1.4"
    title-2: "20px / 1.33"
    title-3: "24px / 1.33"
    title-4: "32px / 1.125"
    title-5: "40px / 1.1"
    title-6: "48px / 1"
    title-7: "56px / 1.1"
    title-8: "64px / 1.06"
    title-9: "72px / 1"
  mobile:
    body: "15px / 24px"
    title: "20px / 28px"
    label: "20px / 20px"
    link: "13px / 24px"
radii:
  xs: 4px
  sm: 6px
  md: 8px
  lg: 12px
  xl: 16px
  2xl: 24px
  3xl: 32px
  circle: 50%
  pill: 9999px
spacing:
  page-padding-inline: 24px
  page-max-width: 1024px
  prose-max-width: 624px
  header-height: 72px
  header-blur: 20px
  min-tap-size: 44px
  hairline: 1px
  scrollbar: 6px
  scrollbar-active: 10px
elevation:
  dark:
    tiny: "0 0 0 transparent"
    low: "0 2px 4px rgba(0,0,0,0.1)"
    medium: "0 4px 24px rgba(0,0,0,0.2)"
    high: "0 7px 32px rgba(0,0,0,0.35)"
  light:
    tiny: "0 1px 1px rgba(0,0,0,0.09)"
    low: "0 1px 4px -1px rgba(0,0,0,0.09)"
    medium: "0 3px 12px rgba(0,0,0,0.09)"
    high: "0 7px 24px rgba(0,0,0,0.06)"
motion:
  quick: 100ms
  regular: 250ms
  interaction: 160ms
  easing: "cubic-bezier(0, 0, 0.2, 1) (ease-out-quad)"
  hover-property: "border, background-color, color, box-shadow, opacity, filter, transform"
components:
  button:
    radius: pill (9999px), or 4px in compact toolbars
    weight: 510
    transition: "160ms ease-out-quad"
    disabled: "opacity 0.5, cursor not-allowed"
    sizes:
      xs: { height: 24px, font: 12px, icon: 12px, padding: "0 10px", gap: 4px }
      sm: { height: 32px, font: 13px, icon: 16px, padding: "0 12px", gap: 8px }
      md: { height: 40px, font: 13px, icon: 16px, padding: "0 14px", gap: 8px }
      lg: { height: 40px, font: 15px, icon: 18px, padding: "0 16px", gap: 6px }
      xl: { height: 44px, font: 16px, icon: 18px, padding: "0 20px", gap: 6px }
  focus-ring: { width: 2px, offset: 2px, color: "var(--focus-ring-color)" }
---

# Linear — DESIGN.md

## Overview

Linear's surface is a **near-black canvas with hairline structure**. Almost nothing is separated by shadow; structure comes from 1px borders one step lighter than the surface behind them, and from text weight rather than from color. The page reads as one continuous plane with quiet cards laid on it, not as a stack of floating panels.

Three ideas carry the whole system:

1. **Restraint over decoration.** One accent (`#5E6AD2` indigo) is used for primary action and focus. Everything else is a grey ramp. There is no gradient wash, no glass, no glow on content.
2. **Typography does the hierarchy.** Inter Variable at weights 400/510/590/680, with negative tracking (-0.011em at 15px) so text looks set, not scaled. Colour steps down through four text tiers instead of getting smaller.
3. **Small, exact geometry.** A 4–6–8–12–16–24–32 radius ladder, 1px hairlines, 44px minimum tap targets, 160ms interactions. Density is high but never cramped: 24px page padding, 1.6 body leading.

The tone is technical and calm. It never sells; it states.

## Colors

### Dark (default)
| Role | Value | Use |
|---|---|---|
| Background | `#08090A` | App canvas |
| Surface 2 | `#1C1C1F` | Cards, menus, panels |
| Surface 3 | `#232326` | Inputs, nested controls |
| Surface 4 | `#28282C` | Hover / pressed rows |
| Border 1 | `#23252A` | Card edges on the canvas |
| Border 2 | `#34343A` | Emphasised dividers |
| Border 3 | `#3E3E44` | Focused input outline |
| Text 1 | `#F7F8F8` | Titles, primary copy |
| Text 2 | `#D0D6E0` | Body |
| Text 3 | `#8A8F98` | Metadata, labels |
| Text 4 | `#62666D` | Disabled, placeholder |
| Brand | `#5E6AD2` | Primary button, focus ring, links |

### Light
| Role | Value | Use |
|---|---|---|
| Background | `#FFFFFF` | App canvas |
| Surface 2 | `#F9F8F9` | Cards |
| Surface 3 | `#F4F2F4` | Inputs |
| Surface 4 | `#EEEDEF` | Hover / pressed |
| Border 1 | `#E9E8EA` | Card edges |
| Border 2 | `#E4E2E4` | Dividers |
| Border 3 | `#DCDBDD` | Input outlines |
| Text 1 | `#282A30` | Titles |
| Text 2 | `#3C4149` | Body |
| Text 3 | `#6F6E77` | Metadata |
| Text 4 | `#86848D` | Disabled |
| Brand | `#7070FF` | Primary action |

Light borders are deliberately faint (~1.2:1 against white). They read as a crease, not a frame. If a border needs to carry meaning, use Border 3, never a heavier weight.

**Rules**
- Never introduce a second accent hue. Product colours (`#68CC58` plan, `#D4B144` build, `#7A7FAD` security) appear only inside their own product marks.
- Status uses the accent ramp (`#27A644`, `#F0BF00`, `#EB5757`, `#4EA7FC`) as *text or 1px stroke*, not as a filled block.
- Translucent borders (`#FFFFFF14` dark, `#00000014` light) are for overlays and sticky headers only.

## Typography

Inter Variable, weights 400 (body), 510 (labels, buttons), 590 (subtitles), 680 (headings). Line height is generous relative to size: 1.6 at body, 1.4 at micro.

| Token | Size | Leading | Tracking | Use |
|---|---|---|---|---|
| micro | 12px | 1.4 | 0 | Badges, counters |
| mini | 13px | 1.5 | -0.01em | Buttons, dense rows |
| small | 14px | 21px | -0.013em | Secondary body |
| regular | 15px | 1.6 | -0.011em | Body copy |
| large | 17px | 1.6 | 0 | Lead paragraphs |
| title-1 | 17px | 1.4 | — | Section headers |
| title-2 | 20px | 1.33 | — | Page titles |
| title-3 | 24px | 1.33 | — | Dialog titles |
| title-4+ | 32–72px | 1.0–1.125 | — | Marketing only |

**Rules**
- Negative tracking is applied from 13px upward and removed at 10px and at display sizes. Do not add positive tracking to small caps; Linear has no all-caps eyebrow labels.
- Weight is the hierarchy signal, then size. Colour tier changes one step at a time, never two.
- Mobile body is 15/24, mobile titles 20/28. Body never drops below 13px.
- Prose is capped at 624px. Long text gets a measure, not a wider column.

## Layout

- 24px inline page padding, 1024px content max, 624px prose max.
- 72px sticky header, 20px backdrop blur, 1px translucent bottom border.
- Vertical rhythm is 4px based; section gaps are 32–64px, list gaps 8–12px.
- Density: list rows are 32–40px, table rows 36px. The interface fits a lot without feeling tight because borders are 1px and text is 13–15px.
- 44px minimum tap target, even when the visual control is 24–32px (padding carries the rest).
- Two-column and three-column layouts appear only above 1024px. Mobile is single column, full width, 24px gutters.

## Elevation & Borders

- **Default: no shadow.** Cards are `bg-secondary` + 1px `border-primary`. The shadow tokens resolve to `0 0 0 transparent` on the marketing surfaces.
- Shadows exist only for genuinely floating layers (menus, popovers, command palette): light `0 3px 12px rgba(0,0,0,0.09)`, dark `0 4px 24px rgba(0,0,0,0.2)`.
- Never stack a border and a shadow on the same resting surface.
- Focus is a **2px ring with 2px offset** in the brand colour, drawn outside the control. It is always visible for keyboard and D-pad navigation, and never replaced by a colour change alone.

## Components

**Button** — pill radius (9999px) or 4px in compact toolbars, weight 510, height 24/32/40/44 by size, horizontal padding 10/12/14/20, gap 4–8px. Transition 160ms ease-out-quad over border, background, colour, shadow, opacity, filter and transform. Disabled is `opacity: 0.5`, never a new colour. Primary is brand fill with white text; secondary is surface-3 fill with text-2; tertiary is transparent with text-3 that steps to text-1 on hover.

**Card** — surface-2, 1px border-1, 8–12px radius, 16–24px padding. No shadow. Interactive cards lift to surface-4 on hover and never scale.

**Input** — surface-3, no visible border until focus, then 1px border-3 plus the focus ring. Caret takes the brand colour. Height 46px on marketing forms, 32–36px in app panels.

**Menu / popover** — surface-2 at 80% with backdrop blur, 1px `#FFFFFF14` border, 8px radius, shadow-medium, 6px inner padding, 32px rows.

**Badge / kbd** — 20px tall, 5px radius, micro text, surface-3 fill, text-3.

**Divider** — 1px border-1, full bleed inside cards, inset by the card padding elsewhere.

## Do's and Don'ts

**Do**
- Build hierarchy with weight and the four-step text ramp before reaching for size or colour.
- Separate surfaces with a 1px border one step lighter than the surface, not with a shadow.
- Keep one accent. Let greys do the work.
- Use 160ms ease-out for interaction, 250ms for entrances, 100ms for hover-out.
- Keep body at 15px/1.6 with -0.011em tracking; cap prose at 624px.
- Reserve pills for buttons and badges; give cards 8–12px.

**Don't**
- Don't add gradients, glows, glass or noise to content surfaces.
- Don't use all-caps labels, letter-spaced eyebrows, or emoji as iconography.
- Don't fill status chips with saturated colour; use the colour as text or a 1px stroke.
- Don't stack shadow on border, or border on border (double-frame).
- Don't scale cards or rows on press. Feedback is a surface step plus 160ms transition.
- Don't drop body text below 13px or line height below 1.4 to fit more on screen.
