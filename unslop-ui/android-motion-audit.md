# CampusOne Android Motion Audit

**Audited:** 2026-12-23  
**Branch:** `feat/universal-motion`  
**Scope:** `CampusOne/app/src/main/java/in/campusone/app/ui/` (motion package, shared components, affected screens)  
**Rules applied:** `AGENTS.md`, `DESIGN.md` (Evergreen Studio / Balanced Futurism), `PRODUCT.md`  
**Verification:** static review only. Gradle, lint, unit tests and device checks are pending CI (no Android SDK / Java in this sandbox).

## 1. What was already in place

- `ui/motion/Motion.kt` already defined `C1Springs` (`spatial`, `snappy`, `effects`, `press`), `LocalReducedMotion`, `rememberReducedMotion`, `C1Haptics` (`tick`, `confirm`) and the once-per-session `EntranceGate`.
- `ui/motion/MotionModifiers.kt` already provided `pressScale`, shared-clock `shimmer` (draw-phase only, static under reduced motion) and `sessionEntrance` (played once per session, snap under reduced motion).
- `ui/motion/SpatialMotion.kt` provided `c1Tilt`, `c1ScrollParallax` and `C1RollingNumber`.
- `C1BottomBar` already had a travelling selection pill. `C1NavRail` only cross-faded the pill colour per slot.
- Shared components already had `pressScale` on most tappables, `C1Button(loading = ...)` and `C1Skeleton*` primitives, but no shared interaction effects connecting them.

## 2. Findings and gaps addressed

| Area | Before | After |
| --- | --- | --- |
| Toggle feedback | Filter chips, toggle buttons and segmented options only rippled; no state-change acknowledgement | Shared one-shot `toggleSquash` spring, capped at 4% so labels stay optically stable |
| Destructive confirm | Every `C1Dialog` confirm was a normal single-tap button | Opt-in `confirmHoldMillis` renders `C1HoldToConfirmButton` with a hold-to-fill bar and confirm haptic |
| Primary button feel | `C1Button` only pressed in place | Pointer-only `magneticHover` on `PRIMARY` intent, capped at 4dp |
| Tablet navigation | `C1NavRail` pill faded between slots | Travelling pill driven by measured slot height, matching `C1BottomBar` |
| Loading handoff | `NextClassHero` swapped skeleton/content with a hard branch | `C1SkeletonHandoff` crossfades the known-geometry hero skeleton into content |
| Async actions | Update gate screens used raw `Button` / `TextButton` and could not show in-flight state | Gates use `C1Button(loading = ...)`; existing `BrandSignIn` loading retained |
| Menus / palette | Dropdowns and palette appeared as a flat pop | `c1PopupOrigin` scales/fades anchored menus and the top-anchored command palette |
| Search focus | `C1SearchBar` border was static when focused | Reduced-motion-aware focus expansion (1.2% scale) and border emphasis; palette uses origin pop |
| Hero tilt | `c1Tilt` only followed finger position | Clamped pointer-velocity influence on the same bounded spring, still one tilt surface per screen |
| RSVP / follow toggles | Material `FilterChip` with default selection colour | `C1LiquidToggleChip` liquid fill on Going / Interested, tokenized selected content |

## 3. The ten effects

| # | Effect | Shared implementation | Wired into | Reduced motion | Accessibility / notes |
| --- | --- | --- | --- | --- | --- |
| 1 | Toggle squash | `Modifier.toggleSquash` in `ui/motion/InteractionMotion.kt` | `C1FilterChip`, `C1ToggleButton`, `C1IconToggleButton`, `C1SegmentedButton`, `C1LiquidToggleChip` | Returns modifier unchanged | One-shot spring on selection only; uses `C1Springs.press()`; selected chip text uses `compColors.chipContentSelected` |
| 2 | Hold-to-confirm | `C1HoldToConfirmButton` + `C1Dialog(confirmHoldMillis = ...)` | More hub sign-out (`StudyAndCampusScreens.kt`), Settings sign-out (`SettingsScreen.kt`), admin lost-and-found permanent deletes (`AdminLostFoundScreen.kt`, `ModeratorPanelScreen.kt`) | Fill snaps on press and clears instantly, still requires the hold delay | Normal tap, hardware keyboard (Enter/Space/D-pad center) and TalkBack `onClick` all confirm; disabled state publishes `disabled()` and blocks input |
| 3 | Magnetic button | `Modifier.magneticHover` | `C1Button` when `intent == C1ButtonIntent.PRIMARY` | Returns modifier unchanged | Mouse pointer only; touch and keyboard never move the target; offset capped at 4dp |
| 4 | Tap pill glide | `C1NavRail` pill offset via `animateDpAsState` | `C1NavRail` (tablet/foldable >= 600dp); `C1BottomBar` phone pill retained | `snap()` instead of `C1Springs.snappy()` | Uses measured first-slot height; role `Tab` / `Button`, selected semantics and badges unchanged; width/padding unchanged |
| 5 | Skeleton handoff | `C1SkeletonHandoff` composable | `NextClassHero` in `HomeHero.kt` | `EnterTransition.None togetherWith ExitTransition.None` | Crossfade only; hero geometry is known; `sessionEntrance` removed from hero to avoid stacking entrance + tilt on the same surface |
| 6 | Button-to-progress | `C1Button(loading = ...)` | `FullScreenMessage` and `OptionalUpdateDialog` in `AppGateScreens.kt`; existing `BrandSignIn` usage retained | Spinner is native indeterminate progress; no new motion added | Loading disables clicks and exposes busy progress; update dialog still preserves Cancel/Later and disabled behaviour |
| 7 | Origin-aware menu | `Modifier.c1PopupOrigin` | `C1CommandPalette`, Settings profile dropdown, NoticeBoard category and moderation menus, Onboarding course menu, Study & Campus moderation/campus/course menus | Starts and stays at rest (scale 1, alpha 1) | Scales from menu origin; content/semantics unchanged; does not consume input |
| 8 | Search expand | `c1PopupOrigin` + `C1SearchBar` focus animation | `C1CommandPalette`, `C1SearchBar` (focus border + 1.2% scale), `HubSearchEntry` via existing `pressScale` | Focus state uses `snap()`; palette opens at rest | Text field keeps existing `OutlinedTextField` semantics and clear action; only transform/colour change |
| 9 | Velocity tilt | `Modifier.c1Tilt(maxDegrees, velocityInfluence)` | `NextClassHero` via `C1SkeletonHandoff` modifier | Returns modifier unchanged | Still never consumes pointers and releases when scrolling starts; velocity clamped to +/-0.45 and total angle capped at `maxDegrees`; one tilt surface per screen |
| 10 | Liquid heart | `Modifier.liquidFill` + `C1LiquidToggleChip` | Going / Interested RSVP pills in `FlagshipCampusScreens.kt` and `CampusLifeScreens.kt`; Follow converted to `C1FilterChip` | `liquidFill` snaps to selected/unselected | Resting state is static, one-shot swell only on change; selected fill/border/content use `componentColors` tokens (light `#1E634B` / white, dark `#9BD3B5` / `#0C2A1D`) |

## 4. Constraints check

- **Product scope / permissions:** no change to `applicationId`, signing, manifest permissions, Gradle dependencies, role gates, navigation destinations or feature availability.
- **Retired features:** `CommunityScreens.kt`, `FlagshipGpaScreen.kt` and other retired-product files were not read for edits, wired or promoted. Existing dropdowns there were deliberately left untouched.
- **Tokens:** motion runs through `C1Springs`, `LocalReducedMotion`, `C1Spacing`, `C1Radius`, `C1Height`, `MaterialTheme.colorScheme` and `componentColors`; no screen-local hex was introduced.
- **Strings:** no new user-facing strings or string resources were added; `values/strings.xml` and `values-hi/strings.xml` are untouched. Existing legacy hardcoded copy was not expanded or rewritten. (Pre-existing resource gap: English has 739 named strings, Hindi 707; 32 keys are missing in Hindi. None were introduced by this change.)
- **Motion discipline:** every new animation is event-driven, one-shot, and short-circuits or snaps under `LocalReducedMotion`. No idle animation loops were added. The hero no longer stacks `sessionEntrance` with `c1Tilt`; it uses the skeleton handoff instead.
- **Touch targets:** `C1HoldToConfirmButton` and `C1LiquidToggleChip` keep `heightIn(min = C1Height.touch)`.

## 5. Deliberate skips / residual findings

- **Role request submit progress:** `MoreHubBody` role request has no in-flight state exposed by its state/ViewModel; adding one would be a product/state change. The submit button was therefore not converted to button-to-progress. Role choice chips were migrated to `C1FilterChip` for toggle squash.
- **Legacy Material 3 chips:** many older screens still use raw `FilterChip` (for example remaining category rows in `StudyAndCampusScreens.kt`, `FlagshipCampusScreens.kt`, `CampusLifeScreens.kt`, `NoticeBoardScreen.kt`). They were not mass-migrated because `C1FilterChip` changes label typography and migrating every row would enlarge the diff beyond the motion pass. They retain prior behaviour until migrated.
- **`C1EmptyIllustration` (pre-existing):** runs a 9-second blob rotation loop in empty states and honours `LocalReducedMotion`. It predates this work and was left unchanged, but it should be reviewed against the "no idle loops" guidance in `DESIGN.md` in a follow-up.
- **`C1Badge(pulse = true)` (pre-existing):** uses an infinite repeat animation without consulting `LocalReducedMotion`; no active call site was found in the UI tree during this audit. Left unchanged.

## 6. Files touched

**Motion primitives**
- `ui/motion/InteractionMotion.kt` (new): `toggleSquash`, `magneticHover`, `c1PopupOrigin`, `liquidFill`, `C1SkeletonHandoff`.
- `ui/motion/SpatialMotion.kt`: velocity-aware `c1Tilt` using `animateFloatAsState(C1Springs.spatial())`.

**Shared components**
- `ui/components/C1HoldToConfirmButton.kt` (new).
- `ui/components/C1LiquidToggleChip.kt` (new).
- `ui/components/C1Components.kt`: chip/toggle/segmented squash and ripple, selected content tokens, `C1Button` magnetic hover, `C1Dialog` hold opt-in, `C1SearchBar` focus expansion.
- `ui/components/C1NavRail.kt`: travelling pill.
- `ui/components/C1CommandPalette.kt`: origin pop-in.

**Screens**
- `ui/screens/HomeHero.kt`, `HomeScreen.kt`: skeleton handoff + velocity tilt on hero; no stacked hero entrance.
- `ui/screens/AppGateScreens.kt`: loading buttons on update gates/dialog.
- `ui/screens/SettingsScreen.kt`: sign-out converted to `C1Dialog` with hold-to-confirm; profile dropdown origin; language chips to `C1FilterChip`.
- `ui/screens/StudyAndCampusScreens.kt`: More hub sign-out hold-to-confirm; role chips; moderation/campus/course menu origin.
- `ui/screens/admin/AdminLostFoundScreen.kt`, `ui/screens/admin/ModeratorPanelScreen.kt`: permanent delete confirmation hold-to-confirm.
- `ui/screens/NoticeBoardScreen.kt`: category and moderation menu origin.
- `ui/screens/OnboardingScreen.kt`: course menu origin.
- `ui/screens/FlagshipCampusScreens.kt`, `ui/screens/CampusLifeScreens.kt`: liquid RSVP toggles; follow toggle migrated to `C1FilterChip`.

**Docs**
- `DESIGN.md`: documents the shared interaction primitives, hold-to-confirm fallback rule and single-surface tilt.
- `unslop-ui/android-motion-audit.md` (this file).

## 7. Verification status

Completed statically:
- Reviewed all changed and new Kotlin files for imports, Compose/Material 3 API signatures available in Compose BOM `2024.11.00` / Material 3 `1.4.0-alpha04` / Kotlin `2.0.20`.
- `git diff --check` passes (no whitespace errors).
- Confirmed no changes under `website/`, `.agents/`, signing config, manifest, Gradle files or `res/values*/strings.xml`; no strings were added, so the pre-existing 32-key English/Hindi string gap is unchanged (both XML files parse successfully).
- Confirmed each new animation consults `LocalReducedMotion`; confirmed no touch-target size reductions and no new idle loops.

Pending CI / device verification (sandbox has no Android SDK or Java):
- `cd CampusOne && ./gradlew :app:assembleDebug`
- `cd CampusOne && ./gradlew :app:lintDebug`
- Unit/UI tests and TalkBack / keyboard / light-dark / Hindi / font-scale 1.3x checks on a device or emulator.
