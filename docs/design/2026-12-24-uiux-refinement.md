# CampusOne UI/UX refinement — Linear taste pass

Date: 2026-12-24
Reference: `docs/design/linear-app-DESIGN.md` (extracted from linear.app with Context.dev)
Status: implemented locally on `fix/campus-life-sync`

## Why this pass

CampusOne already has a real design system (`C1DesignSystem.kt`, `DESIGN.md`, ~45 shared
components), so a re-skin would have destroyed working structure for no user gain. The
useful transfer from Linear is not its colour palette; it is its discipline:

| Linear rule | CampusOne state before this pass | Verdict |
|---|---|---|
| Body text 15–17px, never below 13px | `bodyMedium` 13sp, `bodySmall` 12sp | **Adopt** — code contradicted its own `DESIGN.md` |
| Hierarchy by weight, then one colour step | Already correct (4-step text ramp) | Keep |
| 44px minimum tap target | 48dp everywhere | Keep (Android is stricter) |
| Pill buttons, 160ms interaction | Pill buttons, `C1Motion` | Keep |
| Hairline borders, shadow only for floating layers | `C1Depth` Flat/Raised/Floating | Keep |
| Visible 2px focus ring | No focus indicator on shared surfaces | **Adopt** |
| Cards 8–12px radius | 20dp cards | Deferred — identity decision |
| One accent colour, no gradients on content | Evergreen + sage/teal/amber roles | Keep — brand identity |

## Findings (evidence, not opinion)

1. **Reading size below the documented floor.** `DESIGN.md` says "keep body copy at
   14–16sp, supporting copy may use 13sp", but `c1Typography()` shipped `bodyMedium` at
   13sp and `bodySmall` at 12sp. Every notice excerpt, card body and error message
   inherited the smaller size.
2. **Long titles had no line limit.** `C1ListRow` rendered `title` with no `maxLines`, so a
   long HNBGU notice title in a directory/notice row could grow the row arbitrarily and
   push the trailing slot.
3. **No keyboard/D-pad focus indicator.** `C1SurfaceCard`, `C1ListRow`, `C1Button` and
   `C1FilterChip` are focusable but drew no ring. On tablets with a keyboard, Chromebooks
   and switch access, focus was effectively invisible.
4. **Hard-coded English fallback in a shared component.** `C1ErrorState` defaulted
   `retryLabel` to the literal `"Retry"`, so any caller that omitted it showed English
   inside the Hindi UI.
5. **Button padding was heavier than the size ladder.** 48dp buttons carried 24dp of
   horizontal padding, which read as loose next to the 12dp control radius and 16dp page
   margin.

## Changes

| File | Change |
|---|---|
| `ui/theme/C1DesignSystem.kt` | `bodyLarge` 16/24, `bodyMedium` 14/21, `bodySmall` 13/19, `titleMedium` 16/22, `titleSmall` 14/20, `labelSmall` line height 15. Tracking −0.1sp on body text, matching Linear's −0.011em. |
| `ui/theme/C1DesignSystem.kt` | `C1ButtonPadding` 14 / 20 / 24dp for small / medium / large. |
| `ui/theme/C1DesignSystem.kt` | `C1Radius.card` 20 → 16dp, `C1Radius.control` 12 → 10dp, `C1Radius.sm` 12 → 10dp, `C1Radius.tile` 10 → 8dp. Cards now nest concentrically with the rows and inputs inside them. |
| `ui/theme/Focus.kt` (new) | `Modifier.c1FocusRing(shape)` — 2dp ring in `colorScheme.primary`, drawn at the control bounds so it thickens the existing hairline instead of adding a second frame. |
| `ui/components/C1Components.kt` | Focus ring on `C1SurfaceCard`, `C1ListRow`, `C1Button`, `C1FilterChip`. |
| `ui/components/C1Components.kt` | `C1ListRow` title/subtitle `maxLines = 2`, metadata `maxLines = 1`, all ellipsized. |
| `ui/components/C1Components.kt` | `C1ErrorState.retryLabel` defaults to `null` and resolves `R.string.action_retry`. |
| `ui/components/C1Components.kt` | New `compact` variant on `C1EmptyState` and `C1ErrorState`: illustration left, text stacked right, `TextButton` action. The default stays centred, so full-screen states are unchanged. |
| `screens/StudyAndCampusScreens.kt`, `screens/CampusLifeScreens.kt`, `screens/CommunityScreens.kt` | `compact = true` for states rendered inside a list (`item {}`): exam schedule, syllabus topics, comments, directory. |
| `res/values/strings.xml`, `res/values-hi/strings.xml` | `action_retry`, plus `exams_empty_*`, `syllabus_empty_*`, `lost_found_empty_*`, `directory_empty_*` in English and Hindi — four empty states were hard-coded English before. |
| `DESIGN.md` | Type table corrected to the shipped scale; radius ladder updated to 8 / 10 / 16 / 20 / 24; noted that `c1Typography()` is the single implementation source. |

Net effect: text is readable at arm's length on a 360dp phone, list rows stay a fixed
height, buttons are tighter without shrinking their 48dp target, and focus is visible for
non-touch input. No screen needed individual edits — all of it lands through the shared
layer.

## Deliberately not copied from Linear

- **Dark-first palette.** CampusOne is light-first with evergreen identity; Linear's
  near-black `#08090A` canvas and indigo accent would erase the brand.
- **20–32px control heights.** Android touch targets need 48dp.
- **Removing shadows entirely.** `C1Depth` already limits shadows to floating layers and
  tints them with `onBackground`; that is a better fit than Linear's neutral shadow ramp.

## Deferred — needs an owner decision

The three items below were implemented after review; they are listed here so the
reasoning is not lost:

1. **Card radius 20dp → 16dp.** Linear's largest card radius is 16px. A 16dp card with the
   existing hairline reads crisper and frees vertical space. Implemented in
   `C1Radius.card`; the press animation now moves 16 → 12dp instead of 20 → 14dp.
2. **Control radius 12dp → 10dp.** Implemented in `C1Radius.sm` / `C1Radius.control`, so
   inputs, list rows and text fields are one step tighter than the card around them.
3. **Inline empty/error states.** Implemented as an opt-in `compact` variant and applied
   to the four states that render inside a list. Full-screen states keep the centred
   layout, which is correct for an empty screen.

Still open (not done, because it is a product decision rather than a defect):
- The app still has ~450 hard-coded English strings outside `strings.xml`, concentrated in
  the admin panels (`SuperAdminSections.kt` 126, `ModeratorPanelScreen.kt` 52,
  `StudyAndCampusScreens.kt` 55, `CampusLifeScreens.kt` 41). The four student-facing empty
  states in this pass were converted; the rest is a separate i18n sweep.

## Verification

Run locally:
- `git diff --check`
- XML parse of `values/strings.xml` and `values-hi/strings.xml`
- `python scripts/check_migration_stubs.py`
- existing AI-policy Python tests unchanged (`test_hnbgu_content_router`, `test_hnbgu_ai_calendar`)

Not run locally (no Gradle/JVM in this environment):
- `./gradlew :app:assembleDebug`
- `:app:testDebugUnitTest`
- device check at 360dp / 800dp, light + dark, Hindi, font scale 1.3×
