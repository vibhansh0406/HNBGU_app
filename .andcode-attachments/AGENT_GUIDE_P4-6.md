# CampusOne UI/UX upgrade: agent guide (Phases 4-6)

Prerequisite: Phases 0-3 from `docs/AGENT_GUIDE_P0-3.md` are applied, the app builds, and `git status` is clean.
Work on a branch. **Commit after every numbered step.** If a step breaks the build and you cannot fix it in a few
minutes, `git revert` that commit and report it; do not leave the tree half-edited.

> **Status of the tooling.** The Python scripts were run end to end against the uploaded source (Phase 4, then 5, then 6)
> and every Kotlin file stayed brace-balanced. **Nothing has been compiled** (no Android SDK was available).
> Expect a few import or signature fixes on the first build. Fix them locally and keep the design as written.

All scripts: Python 3 only (no pip installs). Run them from the `CampusOne/` directory (the one that contains `app/`):

```
python3 <package>/phaseN/tools/<script>.py --dry-run     # report only, writes nothing
python3 <package>/phaseN/tools/<script>.py               # apply
```
Each script refuses to write when its anchors are not found or the result is unbalanced.
Kotlin source paths below are relative to `app/src/main/java/in/campusone/app/`.

---

## Phase 4: More hub as an animated navigation host

**Goal:** sub-screens slide in and out (shared axis) instead of hard-cutting, with correct back direction.

**4.1 Run** `phase4/tools/refactor_more_hub.py`. It
- renames the old `MoreHubScreen` to `internal fun MoreHubBody(activeScreen, navigateTo, ...)` and removes its local
  `activeScreen` state, the `deepLink` / `focusPostId` effects and the `BackHandler` (those move to the host);
- rewrites all 64 `activeScreen = X` assignments to `navigateTo(X)`;
- makes `screenParent` `internal`;
- creates `ui/screens/MoreHubHost.kt` containing the public `MoreHubScreen(...)` with the **original signature**,
  so `MainActivity.kt` needs no change.

`phase4/reference/` holds the exact generated host and the full diff, produced from the uploaded source, for review.

**4.2 Build.** Likely fixes: an unused-import warning, nothing else expected.

**4.3 Test (all must pass):**
- Open every More item from the hub; forward slide in, hub reappears with a back slide.
- System back and the in-screen back arrow from: Notes/PYQ, Assignments, Exams, Settings, Profile, Admin panel,
  an admin sub-screen (returns to Admin panel, not hub), a Super Admin sub-screen (returns to Super Admin).
- Notification tap deep links (notice, assignment, post, exam, admin, role request) still land on the right screen.
- Rotate the device on a sub-screen; sign out from the hub; open Role Request dialog and rotate (dialog state survives).
- A non-admin account must never reach `ADMIN_*` or `SUPER_ADMIN*` (the existing guard effect still runs).

**Known behaviour, not a bug:** during a transition two copies of a screen are composed for ~300 ms.
If a screen misbehaves because of that (duplicate one-shot effect), make the effect key on the screen id, and report it.

---

## Phase 5: lists, copy, strings

**5.1 List motion.** `phase5/tools/animate_items.py --dry-run`, review, then run.
Wraps `items(list, key = {...}) { x -> ... }` bodies in `Box(Modifier.animateItem()) { ... }` for lists that sit
directly in a `LazyColumn` (54 lists on the uploaded source). Chip rows (`LazyRow`) and lists without `key` are skipped.
- Review the `no key` lines it prints; each of those lists needs a stable id as `key` before it should animate.
- `animateItem()` needs foundation 1.7+ (the BOM 2024.11 in this project has it). On an older foundation use `animateItemPlacement()`.
- Test: add, delete and reorder in Notices, Assignments, Notes, Community, an admin list. No flicker, no jumps.

**5.2 Copy.** `phase5/tools/copy_cleanup.py`.
Sentence-cases the tracked-out ALL-CAPS labels (`TODAY AT A GLANCE`, `NEXT DEADLINE`, `SYLLABUS COMPLETION`,
`SELECTED PROGRAMME`, `LIVE FORECAST`, the More-hub module subtitles, the `UPCOMING` pill) and the two strings
`next_class_badge`, `ongoing_class_badge`. It then prints a **manual pass** list (multi-line cases such as
`OnboardingScreen.kt` eyebrow and `FlagshipDesignComponents.kt` `group.uppercase()`): for each, drop `.uppercase()` and
`letterSpacing`, use sentence case, keep `labelSmall`/`labelMedium`.

**5.3 Hindi-safe attendance screen.** `phase5/tools/attendance_strings.py`.
Moves 39 hard-coded strings of `FlagshipAttendanceScreen` into `strings.xml` (`attf_*`) and `values-hi/strings.xml`
(Hindi included, written in `phase5/res/`). Plain `"x" + n + "y"` concatenations become format strings
(`%1$d of %2$d`). If a replaced `stringResource(...)` ends up inside a non-composable lambda (`remember { }`,
`derivedStateOf`), hoist it above the lambda. Have a Hindi reader glance at `values-hi` wording.

**5.4 Steppers (optional, 5 min).** Marking attendance already gives haptics. Add a light tick to the projection
stepper buttons: where `ProjectionStepper(onMinus = ..., onPlus = ...)` is called, prefix both lambdas with
`rememberC1Haptics().tick()` (create `val haptics = rememberC1Haptics()` once at the top of the screen).

---

## Phase 6: the premium layer

Do 6.1, 6.2, 6.3 in this order, one commit each.

**6.1 Predictive back.** Requires Phase 4.
1. Copy `phase6/code/ui/motion/PredictiveBack.kt` to `ui/motion/PredictiveBack.kt`.
2. Run `phase6/tools/enable_predictive_back.py`. It wraps the host's `AnimatedContent` in `PredictiveBackNav`, removes the
   plain `BackHandler`, and adds `android:enableOnBackInvokedCallback="true"` to `<application>`.
3. Test on Android 14+ (or 13 with Developer options > Predictive back animations): drag back inside any More sub-screen.
   The whole screen shrinks and rounds while dragging; release commits the shared-axis back transition; cancel springs back.
   Also verify that **other** back behaviours still work: tab to Home, dialogs, Community inner screens, `NoticeDetail`.
4. If some inner screen's own `BackHandler` stops working, report which one (do not remove the manifest flag silently).

**6.2 Brand row morphs into the page title on scroll** (Notices, Timetable, Attendance).
1. Copy `phase6/code/ui/components/TitleCollapse.kt` to `ui/components/TitleCollapse.kt`.
2. Run `phase6/tools/patch_header_collapse.py`. It replaces `FlagshipAppHeader` with a version that takes optional
   `collapsedTitle` and `collapseProgress` (all other call sites are untouched) and **also fixes the round, popping
   notification badge** (this overwrites a hand-patched badge from Phase 2.4, which is intended), then wires the three
   screens with `rememberLazyListState()` and `LazyColumn(state = listState)`.
3. Test: scroll Notices, Timetable, Attendance; "CampusOne HNBGU" fades up and the page title fades in; scroll back, it reverses.
   Pass `unreadCount` from `HomeScreen`/Attendance headers if you did not in Phase 2.4.
4. The script skips a screen that already has its own `listState` and says so; wire that one by hand with the same three edits.

**6.3 Notices container transform (experimental API).**
1. Copy `phase6/code/ui/screens/NoticeSharedTransition.kt` to `ui/screens/NoticeSharedTransition.kt`.
2. Run `phase6/tools/refactor_notice_shared.py`. It hoists the list state (so the scroll position survives opening a
   notice), replaces the early-return `NoticeDetail` block with `NoticeSharedHost { ... }`, and tags the list card and the
   detail root with `noticeSharedBounds(id)`.
3. Test: tap a notice, the card grows into the detail; back shrinks it into the same row; open a notice from a
   notification (no shared animation expected, but it must open); scroll far down, open, go back, same scroll position.
4. `SharedTransitionLayout` is `@ExperimentalSharedTransitionApi` in compose-animation 1.7. If the API differs and you cannot
   fix it quickly, **revert only this commit**; nothing else depends on it.

---

## Troubleshooting (expected first-build issues)

| Symptom | Fix |
|---|---|
| `Unresolved reference: PredictiveBackHandler` | activity-compose must be >= 1.8 (project has 1.9.3). Sync Gradle. |
| `Unresolved reference: animateItem` | foundation < 1.7: use `animateItemPlacement()`. |
| `ExperimentalSharedTransitionApi` unresolved | compose-animation < 1.7; skip 6.3. |
| `@Composable invocations can only happen from the context of a @Composable function` after 5.3 | Hoist the `stringResource(...)` out of the non-composable lambda into a `val` above it. |
| `Unresolved reference: Box` in a screen after 5.1 | Add `import androidx.compose.foundation.layout.Box`. |
| Duplicate declaration `CampusOneDisplayFamily` | Phase 0.2 was skipped: delete the old font families in `C1DesignSystem.kt`. |
| `MoreHubBody` visibility error | The script marks it `internal`; check no other module depends on it. |

## Final QA (whole project, Phases 0-6)

- [ ] `./gradlew assembleDebug` and `./gradlew lintDebug` pass; no new lint errors.
- [ ] Light, dark, Hindi locale, font scale 1.3x, 360dp width: no clipping, no overlap, no English left on the attendance screen.
- [ ] Developer options > Animator duration scale = off: no loops, all screens correct.
- [ ] TalkBack: bottom tabs announce "Tab, selected"; buttons inside non-clickable cards are separately focusable.
- [ ] Scroll Home, Notices, a long admin list on a mid-range phone: smooth; the ridge and shimmer do not drop frames.
- [ ] Notification deep links (all target types) still work from a cold start and while the app is open.
- [ ] Release build: `assembleRelease` (R8) passes; nothing in the new code uses reflection.
- [ ] Update `DESIGN.md` with the Motion section from `docs/AGENT_GUIDE_P0-3.md` section 5.
