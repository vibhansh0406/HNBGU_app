# CampusOne UI/UX upgrade — session resume state

## Where we are
- **Branch:** `security/hardening-2026-11` (current HEAD)
- **Last commit:** `fb02249 Fix MotionModifiers addRect overload and MainActivity signInInFlight reference`
- **Phases 0–5:** DONE and committed (ancestors of HEAD): `cf13ba7` (Phase 0-4), `c55f558`, `d497193`, `1a0adae`, `9be44c0` (Phase 5), plus build-fix commits `6b9d930`, `864526d`, `7c53a68`, `7da00e1`, `fb02249`.
- **Phase 6:** NOT started. Nothing from Phase 6 exists in the repo yet.

## What is already applied (do not redo)
- Phase 0: `Motion.kt`, `MotionModifiers.kt`, `ScreenTransitions.kt`, `C1Fonts.kt`, `AttendanceRing.kt` (overwritten), `C1BottomBar.kt`, `RidgeBackdrop.kt`, `HomeHero.kt`, `BrandScreens.kt`; font blocks removed from `C1DesignSystem.kt`; `LocalReducedMotion` added to `Theme.kt`.
- Phase 1: `MainActivity.kt` — bottom bar with `C1BottomBar`/`C1NavDestination` (GridView icon), `fadeThrough` tab transition, splash↔root `AnimatedContent` crossfade (delay 900), `BrandSignIn`/`BrandSplash`, `signInInFlight` flag moved to Activity (button re-enables on cancel), `isSigningIn` param on `CampusOneRoot`. Old `SignInScreen`/`SplashScreen` deleted.
- Phase 2: `HomeScreen.kt` — `NextClassHero`, `sessionEntrance` on header/hero/attendance, stable keys on other items, tile entrance removed, bell badge param + clip fix, `targetPercentage` on ring. `MainActivity` passes `unreadNotifications`.
- Phase 3: `C1Components.kt` — card semantics `mergeDescendants` only when clickable, `C1Springs.press()` press animation, button spinner contrast, skeletons → `shimmer`. `FlagshipCard` wraps `C1SurfaceCard`.
- Phase 4: More hub refactored → `MoreHubBody(activeScreen, navigateTo, ...)` internal, 64 `navigateTo(X)` calls, `MoreHubHost.kt` generated (public `MoreHubScreen` with original signature). `MainActivity` unchanged.
- Phase 5: `animate_items.py` (54 lists → `animateItem()`), `copy_cleanup.py` (sentence-case), `attendance_strings.py` (39 hard-coded strings → `attf_*` en+hi), stepper haptics.

## What remains — Phase 6 (in order, one commit each)

### 6.1 Predictive back — DONE (commit 68c1b4c `ui: phase 6.1 predictive back`)
### 6.2 Title collapse — DONE (commit 6e90b13 `ui: phase 6.2 title collapse`)
### 6.3 Notices container transform — DONE (commit 42b1432 `ui: phase 6.3 notice shared transition`)

## Phase 6 COMPLETE — all three steps committed on branch `feat/ui-phase-6`, plus 1 refine commit

### Commits
- `68c1b4c` — ui: phase 6.1 predictive back
- `6e90b13` — ui: phase 6.2 title collapse
- `42b1432` — ui: phase 6.3 notice shared transition
- `c347e80` — ui: phase 6 refine - fix missing import and import order

### Refinements made
- Added missing `import androidx.compose.animation.rememberSharedContentState` in `NoticeSharedTransition.kt`
- Fixed import order in `NoticeBoardScreen.kt` (`C1LoadingState` before `rememberTitleCollapse`)
- All files pass brace-balance check (except MainActivity.kt which was already unbalanced per ktscan.py due to backtick package name — pre-existing, not caused by my changes)

## Source files available (attachments, NOT yet in repo)
- `.andcode-attachments/PredictiveBack.kt` (6.1)
- `.andcode-attachments/TitleCollapse.kt` (6.2)
- `.andcode-attachments/NoticeSharedTransition.kt` (6.3) — `NoticeSharedTransition-1.kt` is a duplicate
- `.andcode-attachments/MoreHubHost.generated.kt` (Phase 4 reference, already applied)
- `.andcode-attachments/StudyAndCampusScreens.diff` (Phase 4 reference)
- Phase 4/5 scripts already run: `refactor_more_hub.py`, `animate_items.py`, `copy_cleanup.py`, `attendance_strings.py`
- **Missing:** Phase 6 Python scripts (`enable_predictive_back.py`, `patch_header_collapse.py`, `refactor_notice_shared.py`) are NOT in attachments.

## Attendance v2 — shipped on `feat/attendance-v2` (untested locally)
- One record per class: slot key is `t<HHmm>` (duplicates suffixed `_2`), log id stays `subjectId_date_slotId`. Legacy `manual*` logs are matched oldest-first to unmarked classes so history is not lost.
- `AttendanceCheckIn` (domain, pure) + `AttendanceCheckInTest` cover today's classes, toggling, catch-up and legacy matching.
- `AttendanceHubScreen` replaces `AttendanceScreen`/`FlagshipAttendanceScreen`: today check-in with Present/Absent/Cancelled (tap again to clear), mark-unmarked-as-present, 7-day catch-up with all-present/holiday, subject history sheet with edit/delete, extra class, 4-week rhythm, what-if planner. All strings `att2_*` in en + hi.
- Sync: `markAttendanceBatch` writes `isSynced = false`, pushes only when signed in with cloud attendance enabled, marks synced only on server success; deletes queue in DataStore (`pendingAttendanceDeletes`) and flush only with a filter.
- Not run here: Gradle build, unit tests, device QA. CI must verify `assembleDebug`/`testDebugUnitTest`; manual: font scale 1.3x, 320dp, TalkBack, Hindi.

## Build environment (read-only here)
- No Java (`java: command not found`), no Android SDK (`sdk.dir=/path/to/your/android/sdk` placeholder, `ANDROID_HOME` empty).
- `./gradlew assembleDebug` / `lintDebug` / `assembleRelease` **cannot run** in this session.
- First build expected to need small import/API fixes (per guide). Fix locally, keep design as written.

## Definition of done (from AGENT_GUIDE_P0-3.md §4 + AGENT_GUIDE_P4-6.md Final QA)
- `assembleDebug` + `lintDebug` pass, no new lint errors; `assembleRelease` (R8) passes.
- Cold start: ridges rise, mark springs, crossfade into sign-in/Home; no colour flash.
- Cancel Google picker: button usable again.
- Home: header/hero/attendance enter once per session; instant on tab return.
- Ring fills from 0 on first view, target notch shows, no overshoot.
- Bottom bar: single pill travels, haptic tick, badge pops, TalkBack "Tab, selected".
- More hub: forward/back transitions; notification deep links land right; admin guard holds.
- Light/dark, Hindi locale, font scale 1.3x, 360dp: no clipping/overlap; no English on attendance screen.
- Animator duration scale off: no loops.
- TalkBack: buttons in non-clickable cards separately focusable.
- `DESIGN.md` Motion section added (guide §5).

## Next physical action
Start Phase 6.1: copy `PredictiveBack.kt` into `ui/motion/`, then apply the host wrap (hand-apply since `enable_predictive_back.py` is missing), commit, and report that the build could not be compiled locally (no SDK/Java).

---

## 2026-12-24 — UI/UX taste pass (Linear reference) on `fix/campus-life-sync`

- Read the Context.dev taste skill and saved it at `.agents/skills/context-dev-taste/SKILL.md`.
- Wrote `docs/design/linear-app-DESIGN.md` from Linear's shipped CSS (no API key, so no screenshots/brand endpoint).
- Commit `202257a1` `ui: raise reading scale, tighten buttons, add focus rings`: body 16/14/13sp, titleMedium 16sp, button padding 14/20/24dp, `Modifier.c1FocusRing` on card/row/button/filter chip, `C1ListRow` truncation, `C1ErrorState` retry string from resources.
- Commit `ba08e076` reverts the AI notice brief integration at the owner's request.
- Rationale and deferred identity options: `docs/design/2026-12-24-uiux-refinement.md`.
- Not verified: Gradle build/unit tests and device screenshots (no Java/Gradle here). CI `verify` is the build check.
