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
- Step 5 (done): success confirmation rows (`C1SuccessCheck` + `rememberC1Haptics().confirm()`) after attendance mark (`AttendanceScreen`), subject save (`AdminSubjectsScreen`), timetable publish/import (`AdminTimetableScreen`), notes upload (`NotesAndPyqScreen`), assignment save (`AssignmentsScreen`). `AdminViewModel.successMessages` and `StudyAndCampusViewModel.successMessages` carry the success signal; `_statusMessages` stays as the global snackbar for detail text, and `AdminViewModel.messages` is now consumed by the `MoreHubScreen` snackbar host so failures are visible. Undo delete in `AdminAssignmentsScreen`: hide id via `hiddenAssignmentIds`, `animateItem()`, `showUndo` (`C1Feedback.kt`, first use), commit `viewModel.deleteAssignment` only when undo not pressed — safe because remote delete is deferred until the VM call. Community deletes stay remote-first (no undo); Lost & Found resolve does not remove from list. MoreHub keeps `AnimatedContent` + `sharedAxisX`. Follow-up done: exam save (`ExamsSyllabusScreen`) and semester save (`FlagshipGpaScreen`) show `C1SuccessCheck` rows; `exam_saved`/`gpa_saved` added en + hi.
- Step 6 (partial, follows Step 5): lazy lists have keys; most screens collect with `collectAsStateWithLifecycle`; directory call/email tap targets are 48dp; all icon-only actions use `C1IconButton`, which enforces `C1Height.touch` (48dp) and takes a content description. Settings screen and More hub titles/role-request dialog fully localized (en + hi). Manual-only checks remain: 1.3x font scale and 320dp width on a device (no emulator in sandbox).
- Step 7: `CommunityScreens.kt` split — `NotificationsScreen.kt` and `StudentProfileScreen.kt` extracted; hub file keeps its feature code. Local `ConfirmDialog` wrapper replaced with `C1ConfirmDialog(destructive = true)`.

## Remaining (in order)
1. Step 6: manual device checks only — font scale 1.3x, 320dp phone, TalkBack pass, Hindi walkthrough. Cannot run locally; do on a device before undrafting PR #27.
2. Step 3 cleanup (optional): old `CampusLifeScreens.kt` list functions are unreachable from `MoreHubScreen`; leave until a dedicated cleanup PR.
3. Do not touch: signing/release workflows, Supabase SQL, Room entities/migrations, sync repositories, `AppGate`.

## Rules that bit us before
- One concern per commit, whole files only, and check `gh pr checks 27` after every push.
- Keep public composable names and existing parameters; new parameters only as optional with defaults.
- Every new user-facing string goes to `values/strings.xml` AND `values-hi/strings.xml`.

<<<<<<< HEAD
## Renovation batch 1 (local, uncommitted — verify via CI `verify`)
- Owner decision (2026-12-17): GPA screen and other owner-removed sections stay removed; do not restore. Community hub entry still exists in code (`MoreHubScreen.kt:492`) — left live; owner to confirm if it should be removed.
- Foundation: `C1SpacingValues` + `spacingFor(C1WindowSize)` in `C1DesignSystem.kt`; `LocalSpacing` provided in `CampusOneTheme` (`Theme.kt`), accessor `spacing`. Static `C1Spacing` kept for compat; no repo-wide sweep. New screens should read `LocalSpacing.current`.
- Notifications unified: `NotificationsScreen.kt` is now canonical (filters with counts, Today/Yesterday/Week/Earlier grouping, type tints, unread summary, PTR, `C1StateHost`, keyed+contentType items, en+hi strings). `MoreHubScreen.kt:333` repointed. `FlagshipNotificationsScreen`+card deleted from `FlagshipDesignComponents.kt` (now 820 lines). VM has no notifications error field — failure still surfaces via snackbar messages flow; `C1StateHost` Error branch unused until VM exposes one.
- Next in order: Dashboard (clock/strings) → Attendance (state host) → Timetable → Notices/Notes/Assignments batch → Exams/Events/LostFound/Directory/Profile → Community → Admin. Dead code pending separate commits: `AttendanceScreen.kt`, `CampusLifeScreens.kt` functions + dead `when` arms in `MoreHubScreen`.
- Not yet done: detekt raw-dp rule (warning), `kotlinx-collections-immutable` + `@Immutable` UiState migration, compiler metrics, Paparazzi harness.
- Batch 2 (local, uncommitted): Dashboard — 60s `nowMillis` ticker in `HomeScreen` root fed to campus-buzz filter + exam days-left (wall-clock reads removed from composition); year/summary/buzz strings localized (`home_year_*`, `home_academic_summary`, `home_campus_buzz_*`, en+hi). Timetable — `today` state ticker (label + default day roll over at midnight unless user manually picked a day), `LaunchedEffect(availableDays)` key fix (was size+hashCode), scope label localized (`timetable_scope_*`). Next: Attendance state host.
- Batch 3 (local, uncommitted): Attendance (`FlagshipAttendanceScreen`) — wrapped in `C1StateHost` (loading skeleton when `isLoading`, `C1EmptyState` when no subjects; inline subjects-empty card removed), `names` remembered, `last28` keyed on a `today` ticker state, subject list keyed by `subjectId` + `contentType`. All hardcoded English in the screen localized (mark buttons, legend, can-miss/recover line, simulator, rhythm incl. locale weekday letters, stepper labels + TalkBack descriptions); ~25 new `attendance_*` keys en+hi, plus missing hi entries for `attendance_present/absent/cancelled`. Next: Notices/Notes/Assignments batch.
- Batch 4 (local, uncommitted): Notices — `searched`/`displayedNotices` remembered, subtitle + unread/updates pills localized (`notices_subtitle`, `notices_unread_count`, `notices_updates_count`), bottom padding `96.dp` → `C1Height.touch * 2`, composer dropdown rows keyed+contentType. Notes-PYQ — `savedOffline`/`filtered` remembered (sort no longer runs per keystroke), FAB description localized (`notes_upload_fab`); ~30 dialog/category literals remain for a later pass. Assignments — `now` ticker state (overdue/today buckets roll live), all derivations remembered, dialog sample subject tag `"OS • CS302"` removed (starts empty). Notifications grouping now keys on a `today` ticker too. Consistency sweep standings: raw `fontSize` only in `FlagshipCampusScreens` (54) + dead GPA screen; literals worst in `SuperAdminSections` (110), `ModeratorPanelScreen` (53), `FlagshipCampusScreens` (53); nested Scaffolds remain in Notices/Notes/Assignments/Exams/Timetable pending nav-shell batch. Next: Exams → FlagshipCampus (Events/LostFound/Directory) → Profile/Onboarding → Admin → Community.
- Batch 5 (local, uncommitted): Exams — `now` ticker (days-left rolls live), topics counts + `examRows` + `bySubject` remembered, all literals localized (`exams_tab_*`, `exams_schedule_*`, `exams_empty_*`, `exams_past/one_day_left/days_left`, `exams_syllabus_*`, `exams_field_*`, `exams_subject_progress`, en+hi). StudentProfile — header/section/labels/semester chips/save localized (reused `profile_course/semester/section/save`, new `profile_academic_*`, `profile_campus`, `profile_sem_short`, `profile_default_name`); role chip still shows enum name (consistent app-wide, queued). Onboarding — all step titles/notes/field labels+placeholders/email validation localized (`onboarding_verify_*`, `onboarding_setup_*`, `onboarding_student_name`, `onboarding_google_email`, `onboarding_email_invalid`, `onboarding_programme_not_selected`, en+hi); private `ProfileField` keeps raw `OutlinedTextField` (placeholder param not supported by `C1TextField`) — queued with nav-shell batch. Next: FlagshipCampus (Events/LostFound/Directory) — biggest remaining debt (54 raw sp, 53 literals, 75 raw dp, 3 index-keyed chip rows).
- Batch 6 (local, uncommitted): FlagshipCampus full token pass — all 54 `fontSize` → `MaterialTheme.typography` styles (0 remain app-wide in live screens), layout dp → `C1Spacing`/`pagePadding(windowSize)` tokens, ~55 literals localized (`campus_*` keys en+hi, `attendance_view_all` + `action_cancel` + `due_today`/`in_days` reused). Filters remembered in all 4 screens (overview/events/clubs/LostFound/directory incl. emergency/regular/grouped); 3 chip LazyRows keyed by value + `contentType`; LostFound type chips localized via `when`; RSVP chips get 48dp touch height; dialog fields swapped `OutlinedTextField` → `C1TextField` (added optional `minLines` param to `C1TextField`); search fields keep `OutlinedTextField` (no placeholder support in `C1TextField`) with token shape. Emoji club logos kept as `Text` (`logoEmojiOrUrl` may be URL or emoji). Next: Admin batch → Community → nav-shell (nested Scaffolds) → dead-code deletion commits.
- Batch 7 (local, uncommitted): Community section REMOVED per owner (2026-12-17): hub tile gone, `CommunityHubScreen` route removed, POST deep links land on More hub (`MoreSubScreen.HUB` in both MainActivity routers), `focusPostId` effect now only consumes, stale `COMMUNITY` saved state renders HUB. `CommunityScreens.kt` + enum value kept dormant (no file deletion). Dead `when` arms removed in MoreHubBody (CampusLife Events/LostFound/Directory arms were unreachable behind early returns). Timetable empty `Scaffold()` wrapper removed. Admin: user-list/role-request filters remembered (SuperAdminSections, AdminUsersScreen); AdminHub action labels localized via `labelRes` (`admin_hub_*` en+hi), Back description + panel title localized. Remaining: admin screen literals (~250 across 14 files, staff-only) + `C1StateHost` adoption in admin, Notes dialog literals (~30), nested Scaffolds in Notes/Assignments/Exams/Notices (nav-shell batch), dead files `AttendanceScreen.kt`/`CampusLifeScreens.kt` (owner decision to delete).
=======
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
>>>>>>> origin/main
