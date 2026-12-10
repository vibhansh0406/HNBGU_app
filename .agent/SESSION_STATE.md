# CampusOne UI/UX upgrade — session resume state

## Where we are
- Branch: `ui/system-v2` (draft PR #27, base `main`). Never push `main`, never merge.
- Last commits: `ead8604` NotesAndPyqScreen split, `a1ac4b3` AssignmentsScreen split, `8236bd3` ExamsSyllabusScreen + PrivacyPolicyScreen split, `1a8ac9e` legacy component cleanup, `6233005` attendance C1DataTable. CI (`verify` = `gradle assembleRelease`) is green on all of them.
- Gradle cannot run in the agent sandbox. CI is the build check; run `gh pr checks 27`.

## Done on this branch (do not redo)
- UI system v2 foundation: `C1Button` (spinner keeps size, tap debounce), `C1Dialog`/`C1ConfirmDialog`, `C1ActionBar`, `C1ButtonRow`, `C1DataTable`, `C1StateHost`, `C1Fab`, `C1ListRow`, `C1SuccessCheck`, `C1AnimatedCount`.
- Raw widgets migrated: no raw `AlertDialog`/`Button`/`TextButton`/`FloatingActionButton` in screens. Remaining ones are `AppGateScreens.kt` (protected), `C1Components.kt`/`C1Layouts.kt` internals.
- Dead duplicates deleted (zero call sites): `C1TopBar`, `C1ToggleButton`, `C1LoadingSkeleton`, `C1SegmentedButton` + `C1SegmentedButtonColors`, `C1ListItem`, `C1SearchBar`. `C1Skeleton` is kept because `C1SkeletonRows` uses it.
- Step 7 (study split): `NotesAndPyqScreen.kt`, `AssignmentsScreen.kt`, `ExamsSyllabusScreen.kt`, `PrivacyPolicyScreen.kt` extracted from `StudyAndCampusScreens.kt`; `MoreHubScreen.kt` was extracted earlier. `StudyAndCampusScreens.kt` now only holds `MoreSubScreen`, `screenParent`, `requestableRoles`.
- Step 3 (partial): attendance history uses `C1DataTable` in `AttendanceScreen.kt` (new `attendance_col_subject/date/status` strings, en + hi). `C1AnimatedCount` on the attendance percentage. Exam schedule uses `C1DataTable` in `ExamsSyllabusScreen.kt` (new `exams_col_*` strings, en + hi). Admin timetable import history uses `C1DataTable` in `AdminTimetableScreen.kt` (new `timetable_imports_*`, `action_delete` strings, en + hi). GPA rows are editable forms (grade dropdown, credits input), not tabular — do not force them into `C1DataTable`.
- Step 4 (partial): `AssignmentsScreen` and `TimetableScreen` use `C1StateHost`; Assignments has `PullToRefreshBox`.
- Step 6 (partial): lazy lists have keys; most screens collect with `collectAsStateWithLifecycle`.
- Step 7: `CommunityScreens.kt` split — `NotificationsScreen.kt` and `StudentProfileScreen.kt` extracted; hub file keeps its feature code. Local `ConfirmDialog` wrapper replaced with `C1ConfirmDialog(destructive = true)`.

## Remaining (in order)
1. Step 3: migrate remaining hand-built icon + title + subtitle clickable rows to `C1ListRow`, grouped in one `C1SurfaceCard` with `C1ListDivider` (most remaining rows are informational `C1SurfaceCard(onClick)` entries; verify intent per screen before changing).
2. Step 4: `C1StateHost` (loading/empty/error) for `NotesAndPyqScreen` resources, Events & Clubs, Lost & Found, Directory. Pull-to-refresh needs a real refresh path in the ViewModel; do not add a fake trigger, do not touch sync repositories.
3. Step 5: `C1SuccessCheck` + `rememberC1Haptics().confirm()` after publish/save/import/attendance-mark; undo snackbar for destructive deletes; shared-axis More sub-screen transitions where missing.
4. Step 6: accessibility sweep: non-decorative icons still on `contentDescription = null`, Settings/More English-only strings to en + hi, 48dp targets, font scale 1.3x, 320dp.
5. Step 7 (done): Community split complete; `CampusLifeScreens.kt` and `FlagshipCampusScreens.kt` keep their feature grouping.
6. Do not touch: signing/release workflows, Supabase SQL, Room entities/migrations, sync repositories, `AppGate`.

## Rules that bit us before
- One concern per commit, whole files only, and check `gh pr checks 27` after every push.
- Keep public composable names and existing parameters; new parameters only as optional with defaults.
- Every new user-facing string goes to `values/strings.xml` AND `values-hi/strings.xml`.
