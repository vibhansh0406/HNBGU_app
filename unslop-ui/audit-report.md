# CampusOne × Unslop Audit Report

**Baseline:** `unslop-ui/.screenshots/baseline/2026-12-23_09-50/`  
**Audited:** 2026-12-23  
**Reference:** `.agents/skills/unslop-ui/skills/unslop/references/signs.md`

**Method.** Each captured web page was checked against the sign groups in `signs.md` (surfaces/color, type, icons, spacing, copy, components, landing pages/heroes, visuals, motion, template look). Android findings use `android/layouts.md` and the Compose source because no Android device, emulator, or AVD was available for real screenshots. Android ratings are therefore source-based and provisional until device captures exist.

**Scope note.** Upstream `unslop` is an agent workflow, not a runtime library. Its story-video attributes/classes are not part of this audit and must not ship. The ten effects discussed below are the local drafts in `website/motion-fx.css`; they are not upstream `unslop` features.

---

## Executive Summary

**Overall verdict: Light slop on the website; None on native Android screens; Light on the external forms opened from Android.** No page warrants a redesign. CampusOne already has a clear brand world, a specific student-first message, consistent line icons, real sample-data previews, readable form flows, and a coherent responsive layout.

| Surface | Slop level | Summary |
| --- | --- | --- |
| `/early-access` | **Light** | Clean and accessible form; inherits the shared gradient hero, pill controls, and small-text tracking. |
| `/app-review` | **Light** | Well-structured rating flow; same shared-shell signs plus a denser pill/chip rhythm. |
| `/submitted` | **Light** | Visually restrained, but the direct-visit fallback is generic and ambiguous; same shared-shell signs. |
| `/404` | **N/A → Light** | No 404 page exists. The route returns the homepage; the captured screen is audited as Home. |
| Android Home | **None** | Closely follows Evergreen Studio and unslop hierarchy. No visual rewrite recommended. |
| Android Settings | **None** | Quiet, grouped, and token-driven. Only accessibility/localization hardening is recommended. |
| Android → Early Access | **Light** | Not native; opens the external `/early-access` page. |
| Android → App Review | **Light** | Not native; opens the external `/app-review` page. |

### Priority findings

1. **Functional trust issues come before visual polish.** `/404` returns HTTP 200 with the homepage instead of a missing-page experience. `/submitted` opened directly shows a generic “CampusOne forms” card, not a receipt; the confirmed receipt state was not captured because it depends on `sessionStorage`.
2. **The website's remaining slop is surface styling, not structure.** The shared shell uses radial/linear gradient washes, a glowing sun/dot, glass treatments, and pill-shaped controls for nearly every action. These are light-signs and fit a polish pass, not a rebuild.
3. **Copy, icons, and sample-data demos are strong.** No emoji icons, gradient text, purple gradients, fake statistics, uppercase tracked labels, stock robots, or invented social proof were found.
4. **Android native screens are already unslopped in the ways that matter.** Solid `c1ScreenBackground()`, neutral surfaces, a single Evergreen hero, `C1Spacing`, and reduced-motion hooks align with the brand. Unslop should not override Android's locked `DESIGN.md` exceptions (one hero tilt, one idle loop, glass bottom bar).
5. **Only 2 of the 10 motion effects should ship, and both adapted.** Tap-pill glide for the language toggle and an origin-aware mobile menu fit the product. Magnetic buttons, tilt, liquid heart, hold-confirm, search expand, and button-progress should be rejected or omitted; squash and skeleton are deferred.

---

## Website Audit

### Shared-shell signs

These affect multiple pages and are the main reason each page is rated Light rather than None.

| Sign from `signs.md` | Where it appears | Assessment | Recommended fix |
| --- | --- | --- | --- |
| Radial color washes / multi-hue gradients | `.sky` (`radial-gradient` + `linear-gradient`), `#experience`, `#download`, `.garwhal` in `website/style.css` | Low severity. Green/sage family only, no purple/blue cliché; still contrary to the flat Evergreen canvas. | Replace the multi-stop sky with a flat paper/sage tint; keep the valley artwork. Use a solid deep-green section background with neutral tonal steps instead of radial washes. |
| Colored glows | `.eyebrow i` halo shadow; `.sun` box-shadow in `.garwhal` | Low. Functional status-dot idea is fine; the large sun glow is decorative. | Remove the eyebrow halo or use a plain dot. Keep the sun as a solid disc with no large colored shadow. |
| Glass cards with inner highlights/shadows | `.scrolled .top`, `.btn.secondary`, `.dl-card` (`backdrop-filter` + inset highlight + colored shadow) | Low–moderate. `.dl-card` is the clearest “glassmorphism” sign; it also costs blur on low-end phones. | Use solid/semi-opaque paper surfaces with a hairline and one soft neutral shadow. Keep the existing `prefers-reduced-transparency` fallback. |
| Every control a full pill | `.btn`, `.options button`, `.chips .choice > span`, language/menu controls | Low. The site is consistent, so this reads as house style rather than chaos, but it is still the template “everything pill” risk. | Reserve full pills for tags/status and one primary CTA. Move ordinary buttons and compact choices to 12–14px radii; keep the primary Evergreen CTA recognizable. |
| Negative tracking on small text | Small controls/labels use `letter-spacing: -.01em` to `-.015em` (e.g. `.btn`, `.role b`, `.chips .choice > span`) | Low. Display tracking on large headlines is appropriate; small-text tracking is a listed sign. | Set tracking to `0` below heading sizes. Keep Hindi rules at zero tracking (already present in `forms.css`). |
| Too many in-between weights | `450`, `500`, `540`, `550`, `560`, `580`, `600`, `620`, `650`, `700` across shared CSS | Low. Visually coherent, but it is token drift rather than a designed scale. | Consolidate to a small documented set (for example 450 body, 550 labels/nav, 650 emphasis, 700 brand/display). Do not move to 800/900. |
| Off-grid one-off spacing | `forms.css`: `.45rem`, `.55rem`, `.9rem`, `.95rem`; `style.css`: `2.6rem` tile, `.875rem` gaps | Low. Not visibly broken, but values sit off the 4px rhythm. | Normalize to 4px-scale tokens during the polish pass; keep 2px nudges only where needed for optical alignment. |
| Visual repetition | `assets/valley.webp` appears in the hero, the Garhwal band, and the mobile menu background | Suggestion, not a violation. It builds a recognisable world. | Keep the valley as the signature asset but do not add it to more sections; let typography and product demos carry the rest. |

**Existing motion is mostly disciplined.** `style.css` and `forms.css` use purposeful entrance/step transitions, the landing reveal is one short staggered rise, the busy spinner is state feedback, and both files disable animations/transitions under `prefers-reduced-motion`. No shipping page currently references `motion-fx.css`, and `motion-fx.js` does not exist.

### `/early-access` — Light

**Strengths**
- Asymmetric split hero and a single white form card; clear focal point and good desktop/mobile reflow.
- Task-specific headline and supporting copy (“Join CampusOne”; “Try new features…”), no hype or exclamation marks.
- No gradient text, emoji icons, fake counters, or invented social proof.
- Line icons share size/stroke; role rows have real descriptions and generous 48px+ targets.
- Primary action is singular and visually dominant.

**Signs**
- Shared `.sky` radial/linear wash and glass-on-scroll header.
- Full-pill primary/back/next buttons, language control, and (on later steps) pill choices.
- Small-text negative tracking on buttons/labels and several off-grid gaps in `forms.css`.
- Soft colored card shadow (`rgba(12, 54, 39, …)`) rather than a neutral shadow.

**Recommendations**
1. Flatten `.sky` to a single quiet tint in this shared form shell; keep the valley art for the homepage only or mask it so the form card stays the focus.
2. Set small-control tracking to `0` and normalize `forms.css` gaps to the 4px scale.
3. Move `.card` shadow to a neutral/sage-tinted soft shadow with lower spread; keep the existing 24px radius and hairline.
4. Leave the role-row structure, copy, icons, focus rings, and step flow unchanged.

### `/app-review` — Light

**Strengths**
- Rating stars, optional section choices, and the Yes/Maybe/No row are all meaningful inputs, not decoration.
- Amber is used semantically for rating fill; it does not become a competing brand color.
- Copy explains what feedback is wanted instantly; no generic “Tell us what you think” filler.
- Mobile card holds the full step without clipping; targets are comfortably sized.

**Signs**
- All shared-shell signs listed above.
- Denser pill pattern: section chips are full pills and Yes/Maybe/No controls are also full-width pill segments. It is acceptable for chips, but the page has the highest concentration of pills in the baseline.
- `.chips .choice > span` uses `font-weight: 600` plus negative tracking at `.875rem`, and star tiles use a separate 14px radius; radius hierarchy is slightly ad hoc.
- A small `3px` translate on the button icon hover is harmless, but the shadow/glass sibling styles are the bigger inconsistency.

**Recommendations**
1. Keep stars at 14px radius and chips rounded (they read as chips), but use 12px-radius segmented buttons for Yes/Maybe/No to stop every control reading as a capsule.
2. Remove negative tracking from the chip and rating labels.
3. Apply the same flattened shell and neutral card shadow as `/early-access`.
4. Do not change the rating semantics, optional-section behavior, or focus-visible states.

### `/submitted` — Light

**Strengths**
- Minimal, quiet card; no extra illustration or noisy confirmation chrome.
- Same accessible header/footer and line icons; button label is plain and direct.

**Signs**
- Direct visit shows the generic heading “CampusOne forms” with “Choose Early Access or App review to continue.” There is no `<h1>` and the copy describes navigation rather than the page's state. This is a UX/copy issue more than a slop sign, but it makes the screen feel like an unfinished placeholder.
- Three competing actions in the fallback card: “Back to CampusOne”, “Join Early Access”, “Write an app review”.
- Shared `.sky` wash, glass-on-scroll header, pill CTA, and small-text negative tracking.
- The confirmed receipt state was not captured; only the no-session fallback is represented in the baseline.

**Recommendations**
1. Make the no-session state explicit: a real page heading (“Submission receipt”), one sentence saying no recent submission was found, and two actions at most. Keep the existing confirmation state when `sessionStorage` is present.
2. Capture the real receipt variants later so they can be audited separately.
3. Apply the shared-shell fixes; no layout redesign needed.

### `/404` — N/A (renders Homepage; captured surface is Light)

**Finding:** `/404` is not a missing page in production or local fallback. It returns HTTP 200 with `index.html`; the capture is the homepage. There is therefore no 404 design to rate.

**Recommended 404 fix:** add a branded `404.html` (or equivalent Pages configuration) using the existing header/footer, a plain “Page not found” heading, and at most two next actions (Home, Early Access). Reuse the valley at low emphasis or omit imagery; do not add a new illustration or a fake search feature.

**Homepage section audit (what the `/404` capture actually shows):**

| Section | Slop level | Evidence and recommendation |
| --- | --- | --- |
| Hero: “Your campus, in one place.” | **Light** | Strong asymmetric copy/visual balance, specific student copy, and one real brand scene. Signs: `.sky` radial + linear wash, `.mountains` overlay gradients, halo dot. Keep the valley scene; flatten sky layers and remove the halo. |
| “A campus day, in five parts.” | **Light** | Ordered editorial list is specific and calm; the only inherited sign is the section's deep radial wash. Flatten to solid deep Evergreen or a subtle single-tone step. |
| “Try it before you install.” (demos) | **None** | Real product demonstrations labelled as sample data: attendance ring, heat grid, library rows, weekly agenda. Data graphics have a clear job; no generic glass chart filler. Keep intact. Watch pill-heavy `.options button`s during the shared radius pass. |
| “Built here. For us.” (Garhwal band) | **Light** | Distinct sense of place and one memorable art moment, not generic AI scenery. Signs: multi-stop cream-to-green gradient, oversized glowing `.sun`. Keep the band; make the sun a flat disc and simplify the background to a tonal paper/sage shift. |
| “Made for our campus.” | **None** | Plain cards with real routes (Early Access, App Review), clear titles, and consistent icons. No fake testimonials or avatar rows. Keep. |
| Download / QR section | **Light** | QR is useful and real; dark section gives a good change of pace. Strongest sign: `.dl-card` glass card with `backdrop-filter: blur(20px)`, inset sheen, and a heavy colored shadow. Use a solid deep-green raised surface with a 1px translucent hairline and neutral shadow. |
| FAQ and footer | **None** | Sentence-case questions, quiet disclosure rows, clear footer identity and independence disclaimer. Keep. |

**Website-level recommendation:** stay in **Light polish mode**. Fix `/404` and the `/submitted` fallback first, then apply the shared-shell cleanup. Do not redesign the information architecture, demos, copy voice, or valley motif.

---

## Android Audit

**Capture limitation:** no Android screenshots were available in the baseline. Ratings below are based on `android/layouts.md` and the Compose source. They should be re-checked with a device/emulator before any visual change is merged.

### 1. Home — None

**Why it passes**
- Root uses solid `Modifier.c1ScreenBackground()`; no gradient, wash, or translucent layer sits behind content.
- The width cap (`1120dp`), page margins, `C1Spacing`, and paired-column threshold (`624dp` available width, font scale ≤ 1.3) create deliberate rhythm and a defined compact fallback.
- `NextClassHero` is the single bright Evergreen focal point; attendance, agenda, notices, events, and links stay on neutral `C1SurfaceCard`s with semantic accents only where they mean something.
- Icons are one Material line set, aligned in fixed boxes; no emoji, uppercase labels, frosted cards, or fake chart filler.
- Motion is purposeful and reduced-motion aware (`AnimatedContent` countdown falls back to static text). Skeletons are used only for loading announcements.

**Recommendations (polish only, not slop fixes)**
1. Audit the paired grid at 1.3× font scale and in Hindi on a real device; the breakpoint code already anticipates this.
2. In source, a few `FontWeight.Bold` usages remain in small content titles (for example in `CampusBuzzSection`). Consider aligning those to the documented Manrope weight tokens, but do not change the overall hierarchy.
3. No visual redesign and no added motion. The existing `c1Tilt()` hero exception and `C1BottomBar` glass treatment are locked `DESIGN.md` choices, not slop.

### 2. Settings — None

**Why it passes**
- Solid screen background, a single `primaryContainer` profile block, and neutral grouped cards for appearance, notifications, reminders, updates, web links, privacy, and account.
- Every section uses `C1Spacing`, standard Material switches/chips, and line icons with short helper copy. No decorative gradients, glass, badges, or upsell language appear in the layout.
- Destructive Sign out is separated in the account card and uses the semantic error color.
- Settings rows map to real persisted behavior; no decorative “fake settings” were found.

**Recommendations (hardening, not visual slop)**
1. `SettingsActionRow` uses a fixed `height(64.dp)`. Change it to `heightIn(min = 64.dp)` with vertical padding so long Hindi subtitles or 1.3× font scale cannot clip.
2. Several section titles/subtitles in `SettingsScreen.kt` are hardcoded English (Notifications, Academic reminders, App updates, web card labels, Privacy & support, Account, footer copy). Move them to `values/strings.xml` and `values-hi/strings.xml` as required by project rules.
3. Keep the profile card as the only tinted block. Do not add accent fills to the repeated action cards during polish.

### 3. Early Access Form (external browser) — Light

- **Not a native Android screen.** The Settings row “Join early access” opens `https://campusonehnbgu.pages.dev/early-access` in the external browser.
- Its mobile baseline is the same website capture audited above: clean stacked hero and three-option Step 1 card, full-width Continue button.
- **Level:** Light, inherited from the shared website shell. **Recommendations:** the shared `.sky`/pill/shadow/tracking fixes only. No Compose screen exists to restyle.

### 4. App Review Form (external browser) — Light

- **Not a native Android screen.** The Settings row “Write a review” opens `https://campusonehnbgu.pages.dev/app-review` in the external browser.
- Mobile Step 1 shows five star buttons, section chips, Yes/Maybe/No choices, and Continue. It is clear and task-focused.
- **Level:** Light, inherited from the shared website shell plus the denser chip/pill rhythm noted for `/app-review`. **Recommendations:** the website fixes above. Do not add a native duplicate of this flow.

---

## Integration Plan

### Current state

- The ten effects live in `website/motion-fx.css`, but **no HTML page links that stylesheet**, and **`motion-fx.js` does not exist**. Adding the stylesheet alone has no visible effect.
- `motion.js` (homepage) and `site.js`/`forms.js` (subpages) currently own menu, language, and form state. A new motion layer must observe those existing `aria-pressed` / `aria-expanded` / `data-fx` states rather than replace them.
- `motion-fx.css` is a draft, not ship-ready: it animates `width`/`padding`, uses a large squash, includes a `6s` width progress animation, and has an infinite `fx-wave` loop. Those must be removed or rewritten before production.

### Decision for all 10 requested effects

| # | Effect (local draft) | Best integration point | Decision | Reason / guardrails |
| --- | --- | --- | --- | --- |
| 1 | Toggle squash (`fx-squash`) | `.menu` or `.options button` | **Defer — do not add** | The global `button:active { transform: scale(.97) }` already covers press feedback. The draft's `.90/.86` squash is bouncy and visually noisy. If ever revisited, cap at ≤3% scale with no overshoot. |
| 2 | Hold to confirm (`fx-holding`) | Submit button on form pages | **Reject** | The site has no high-stakes destructive action. A press-and-hold gesture hurts keyboard, screen-reader, motor-accessibility, and quick mobile completion. Keep the existing validation + `aria-busy` state. |
| 3 | Magnetic button (`fx-magnetic`) | `.btn.primary` (“Download app”) | **Reject** | Moving CTAs under the pointer is explicit unslop-friendly? No — `signs.md` calls for removing hover motion beyond a few pixels. It fights the calm, dependable Evergreen character and adds pointer jitter. |
| 4 | Tap pill glide (`fx-pill-host` / `.fx-pill`) | `.lang` toggle on every page | **Apply (adapted)** | Best fit: the EN/हिंदी toggle already has two buttons and `aria-pressed` state. Use a transform-based pill, recalc after fonts load, language change, and resize. Preserve the existing sage active style as the no-JS/reduced-motion fallback. Do not also add squash to the same control. Optionally apply to one `.options` group on the homepage only if it can share one host; do not add it to every filter row. |
| 5 | Skeleton handoff (`.fx-skel`) | Homepage QR image or future real content images | **Defer** | The only `<img>` on the landing page is the 132px inline `assets/scan.svg` QR; it has no network loading state to mask. Do not add a fake shimmer to a decorative/static asset. Revisit only when real app screenshots or remote images are added. |
| 6 | Button to progress (`.fx-progress`) | Submit buttons on `/early-access`, `/app-review` | **Omit** | `forms.js` already exposes a truthful busy state via `aria-busy`, a disabling style, status messages, and a spinner that is deliberately retained under reduced motion. The draft animates `width` over 6 seconds without real progress data. If real upload progress is ever exposed, use a `scaleX` transform and stop on completion/error. |
| 7 | Origin-aware menu (`fx-origin-in`) | Mobile `#menu` overlay opened by `.menu` | **Apply (adapted)** | Good semantic fit: the menu opens from the hamburger. Set the origin from the button rect, but use opacity + a small 6–8px rise/fade rather than the draft's `scale(.9)` pop. Respect reduced motion and close-state cleanup. |
| 8 | Search expand (`.fx-search`) | None | **Not applicable** | The public site has no search field. Do not invent a search feature just to host an effect. Revisit only if site search is actually added. |
| 9 | Velocity tilt (`.fx-tilt`) | Hero valley art or demo cards | **Reject** | Tilt on scroll/pointer is decoration, adds GPU work on low-end phones, and conflicts with the calm brand and reduced-motion expectations. Android already reserves tilt for one hero surface under its own token rules. |
| 10 | Liquid heart (`.fx-heart`) | Any card/CTA | **Reject** | There is no “like” or favourites feature on the site; adding one would imply social functionality outside product truth. Its `fx-wave` animation is also an infinite idle loop, directly against the motion rules. |

**Net result:** 2 adapted effects, 2 deferred, 6 rejected/omitted/not applicable.

### If the two approved effects are implemented later

1. Add a small shared `website/motion-fx.js` loaded with `defer` after `site.js`/`forms.js` (or after `motion.js` on the homepage). It should only add `data-fx="on"` after it has successfully initialized and only when `prefers-reduced-motion: reduce` does not match.
2. Listen for changes to the reduced-motion media query and remove `data-fx` when the user enables it. Respect the existing global reduced-motion CSS as a second safety net.
3. Initialise the language pill after `document.fonts.ready` and recompute its geometry via `ResizeObserver`; keep the existing `aria-pressed` attributes and visible keyboard focus treatment.
4. For the mobile menu, record the hamburger button's viewport rect when opening and set the two origin custom properties. Animate only `transform` and `opacity`; never animate `width`, `height`, `top`, or `padding`.
5. Keep the current CSS active states as the baseline. With JavaScript disabled, fonts still loading, or reduced motion enabled, the page must look and work exactly as it does today.
6. Do not copy upstream story attributes/classes (`.s1`, `.swap`, `data-gap`, `data-slop`, etc.) into production. Any adapted code or text from the skill should retain the CC BY 4.0 credit to Damir Sokolovsky (`@heydamir`).

### Android parity

Do not port these DOM effects into Compose. Android already has appropriate native equivalents: `C1Springs`/press-scale for touch feedback, the travelling pill in `C1BottomBar`, and `LocalReducedMotion` guards. No new motion work is needed for Home or Settings.

---

## Brand Alignment

| Evergreen Studio principle (`DESIGN.md`) | Unslop audit | Verdict |
| --- | --- | --- |
| Evergreen `#1E634B` primary, sage surfaces, teal and amber as supporting/semantic tones; light is primary. | Website and app keep the palette restrained; no purple/blue AI gradients or rainbow accents. Rating stars use amber semantically. | **Keep.** Cleanup should only remove decorative washes/glows, not recolor the brand. |
| Flat solid screen roots; no gradients/washes/translucent layers; depth from surfaces, hairlines, and tinted shadows. | Android already complies. Website `.sky`, `#experience`, `#download`, `.garwhal`, and `.dl-card` drift toward layered gradients/glass. | **Website polish aligns with brand; Android unchanged.** |
| Glass is reserved for the floating bottom bar on Android; forms, rows, and sheets are solid. | The website uses glass on `.scrolled .top`, `.btn.secondary`, and `.dl-card`; none is required for hierarchy. | **Remove website glass.** Keep Android bottom-bar glass as an explicit brand exception. |
| Logo: flat Evergreen tile with white C mark; no gradients, glow, or tile effects. | Logo is already a flat mark in header, footer, and PNG/QR contexts. | **Keep unchanged.** Do not let any new 404 or fallback page restyle it. |
| Manrope display, Inter body, Noto Sans Devanagari; 4dp spacing; documented radii and depth tiers. | Android uses `C1Spacing`/`C1Radius` well. Website is mostly coherent but has scattered in-between weights, tracking, and off-grid values. | **Tokenize website drift.** Do not apply unslop's generic 400–600 weight cap over Android's documented Manrope 700 display style. |
| Motion should be calm, useful, and reduced-motion aware; no idle loops or decorative hover scale. | Shipping pages are disciplined; the unlinked motion-fx draft contains bouncy, width-animating, and infinite-loop effects. | **Adopt only the 2 adapted effects.** Reject the rest. |
| One memorable moment per screen; product demos use real material; no fake proof or invented features. | Valley scene and sample-data demos are real, specific moments. Phone screenshot remains honest (“illustrative example”). | **Keep the valley and demos.** Do not add more decorative visuals; never add a fake heart/social feature. |
| Practical, student-first copy; independent student project by VEDA LAB, unaffiliated with HNBGU. | Website copy is direct and footer disclaimer is present. `/submitted` direct-visit copy is the only generic fallback. | **Keep voice; clarify the submitted fallback.** |
| Android exceptions locked by `DESIGN.md`: one `c1Tilt()` hero, one `C1BlobShape` idle accent, `C1GlassSurface` bottom bar. | Generic unslop would flag these as tilt/glass/idle motion. | **Brand rules win.** `unslop` explicitly says to keep a real existing brand; do not strip these locked elements. |

### Recommended order of work

1. **Functional first:** fix `/404` fallback and clarify `/submitted` direct-visit state; capture the actual receipt states on the next baseline.
2. **Low-risk website brand alignment:** flatten sky/radial washes, replace `.dl-card` and scrolled-header glass with solid surfaces + hairlines, soften shadows, normalize spacing/tracking tokens.
3. **Motion only after that:** integrate the two adapted effects behind reduced-motion/no-JS fallbacks; reject the other eight.
4. **Android:** keep Home and Settings visually as-is; fix Settings row height and move hardcoded strings to en/hi resources. Capture real device screenshots at normal and 1.3× font scale before closing the Android audit.

---

*Audit inspired by Unslop by Damir Sokolovsky ([@heydamir](https://x.com/heydamir)), CC BY 4.0. Baseline evidence and this report make no production file changes.*
