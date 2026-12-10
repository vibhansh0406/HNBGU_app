# CampusOne UI/UX upgrade — session resume state

## Where we are
- Branch: `ui/system-v2` (draft PR #27, base `main`). Never push `main`, never merge.
- Last commits: `20c432c` real study refresh state, `8cffa52` campus screens `C1StateHost`, `2a2a1f6` Settings/More i18n, `3bf45de` success confirmations + assignment undo. CI (`verify` = `gradle assembleRelease`) is green on all of them.
- Gradle cannot run in the agent sandbox. CI is the build check; run `gh pr checks 27`.

## Done on this branch (do not redo)
- UI system v2 foundation: `C1Button` (spinner keeps size, tap debounce), `C1Dialog`/`C1ConfirmDialog`, `C1ActionBar`, `C1ButtonRow`, `C1DataTable`, `C1StateHost`, `C1Fab`, `C1ListRow`, `C1SuccessCheck`, `C1AnimatedCount`.
- Raw widgets migrated: no raw `AlertDialog`/`Button`/`TextButton`/`FloatingActionButton` in screens. Remaining ones are `AppGateScreens.kt` (protected), `C1Components.kt`/`C1Layouts.kt` internals.
- Dead duplicates deleted (zero call sites): `C1TopBar`, `C1ToggleButton`, `C1LoadingSkeleton`, `C1SegmentedButton` + `C1SegmentedButtonColors`, `C1ListItem`, `C1SearchBar`. `C1Skeleton` is kept because `C1SkeletonRows` uses it.
- Step 7 (study split): `NotesAndPyqScreen.kt`, `AssignmentsScreen.kt`, `ExamsSyllabusScreen.kt`, `PrivacyPolicyScreen.kt` extracted from `StudyAndCampusScreens.kt`; `MoreHubScreen.kt` was extracted earlier. `StudyAndCampusScreens.kt` now only holds `MoreSubScreen`, `screenParent`, `requestableRoles`.
- Step 3 (partial): attendance history uses `C1DataTable` in `AttendanceScreen.kt` (new `attendance_col_subject/date/status` strings, en + hi). `C1AnimatedCount` on the attendance percentage. Exam schedule uses `C1DataTable` in `ExamsSyllabusScreen.kt` (new `exams_col_*` strings, en + hi). Admin timetable import history uses `C1DataTable` in `AdminTimetableScreen.kt` (new `timetable_imports_*`, `action_delete` strings, en + hi). GPA rows are editable forms (grade dropdown, credits input), not tabular — do not force them into `C1DataTable`.
- Step 4: `StudyAndCampusUiState.isLoading` / `dataRefreshError` are now real (`StudyRefreshState` enum + `_studyRefreshState` flow combined into `uiState`; `refreshStudyAndCampus()` runs `ensureStudyAndCampusSeeded(forceRefresh = true)` and compares `repository.syncFailureCount()` before/after, rethrowing `CancellationException`). Wired into `AssignmentsScreen`, `TimetableScreen` retry, `NotesAndPyqScreen` (`C1StateHost` + PTR + skeletons), and `FlagshipCampusScreens` Events/Clubs, Lost & Found, Directory (`C1StateHost`, `campus_empty_*` / `campus_refresh_error_*` strings). Known limitation: Timetable uses `CoreUiState`; `refreshTimetable()` emits failure messages but does not expose a refresh flag, so its PTR spinner is not driven during refresh.
- Step 5 (done): success confirmation rows (`C1SuccessCheck` + `rememberC1Haptics().confirm()`) after attendance mark (`AttendanceScreen`), subject save (`AdminSubjectsScreen`), timetable publish/import (`AdminTimetableScreen`), notes upload (`NotesAndPyqScreen`), assignment save (`AssignmentsScreen`). `AdminViewModel.successMessages` and `StudyAndCampusViewModel.successMessages` carry the success signal; existing `_statusMessages`/`_messages` stay for failures (mostly still unconsumed). Undo delete in `AdminAssignmentsScreen`: hide id via `hiddenAssignmentIds`, `animateItem()`, `showUndo` (`C1Feedback.kt`, first use), commit `viewModel.deleteAssignment` only when undo not pressed — safe because remote delete is deferred until the VM call. Community deletes stay remote-first (no undo); Lost & Found resolve does not remove from list. MoreHub keeps `AnimatedContent` + `sharedAxisX`.
- Step 6 (partial, follows Step 5): lazy lists have keys; most screens collect with `collectAsStateWithLifecycle`; directory call/email tap targets are 48dp; all icon-only actions use `C1IconButton`, which enforces `C1Height.touch` (48dp) and takes a content description. Settings screen and More hub titles/role-request dialog fully localized (en + hi). Manual-only checks remain: 1.3x font scale and 320dp width on a device (no emulator in sandbox).
- Step 7: `CommunityScreens.kt` split — `NotificationsScreen.kt` and `StudentProfileScreen.kt` extracted; hub file keeps its feature code. Local `ConfirmDialog` wrapper replaced with `C1ConfirmDialog(destructive = true)`.

## Remaining (in order)
1. Step 6: manual device checks only — font scale 1.3x, 320dp phone, TalkBack pass, Hindi walkthrough. Cannot run locally; do on a device before undrafting PR #27.
2. Step 5 follow-up (optional): route remaining `_statusMessages`/`_messages` successes (assignment share, exam save, GPA save, admin failure toasts) through `successMessages` where a screen can show them; Community deletes stay remote-first, so no undo there.
3. Step 3 cleanup (optional): old `CampusLifeScreens.kt` list functions are unreachable from `MoreHubScreen`; leave until a dedicated cleanup PR.
4. Do not touch: signing/release workflows, Supabase SQL, Room entities/migrations, sync repositories, `AppGate`.

## Rules that bit us before
- One concern per commit, whole files only, and check `gh pr checks 27` after every push.
- Keep public composable names and existing parameters; new parameters only as optional with defaults.
- Every new user-facing string goes to `values/strings.xml` AND `values-hi/strings.xml`.
