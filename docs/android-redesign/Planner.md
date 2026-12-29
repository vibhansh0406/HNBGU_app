# CampusOne for Android

[Android review and builds](https://github.com/vibhansh0406/HNBGU_app/pull/161) · [Compare the interaction changes](https://github.com/vibhansh0406/HNBGU_app/compare/c6a88c1870addf1d2de5346e62589d63b3fb84d2...ui/campusone-new-layout-20261228)

The nine illustrations below use sample data. They show the intended layout at 392dp, including the original app mark and the same landscape paths as the Android drawables. Type metrics, system insets and wrapping still need checking in a running build.

## Home, attendance and notices

![Light theme design study of the planner, attendance register and notice board](Planner.svg)

## Sign-in, timetable and study

![Dark theme design study of sign-in, daily timetable and study destinations](Campus.svg)

## Notes, assignments and exams

![Dark theme study of the file list, assignment queue and exam schedule](Study.svg)

## What to try

| Starting point | Action | Expected result |
| --- | --- | --- |
| Home | Pick a day with a class, then tap the class | Timetable opens on the chosen date. Today’s room changes and cancellations stay on today. |
| Home | Choose Deadlines on the last day of a busy week | Eligible assignments and exams remain visible after eight earlier records. |
| Attendance | Mark a class, undo, then switch to Subjects | Only that occurrence changes. The subject sheet opens with the existing history. |
| Attendance | Set a target under Progress | The marker and advice reflect the saved value. An empty register has no percentage. |
| Timetable | Switch between Day, Week and Month | The week list, grid, holiday filters, monthly paging and reminders remain accessible. |
| Notices | Select Saved, filter to official notices and open a PDF | The in-app reader opens. Back preserves the list. An unavailable document offers retry. |
| Notices | Open a draft using an authorized account | Check text and attachment first, then review audience and priority before publishing. |
| More | Open Campus, choose a service and return | The selected section survives. Account shows only authorized destinations. |
| Notes | Select a semester, search, then switch to saved files | The count follows the filtered list. Clear filters recovers the full library. A bookmark alone does not claim a download. |
| Assignments | Mark the next item, then group by subject | The same task appears once. The completion track follows the count. Deleting requires confirmation. |
| Exams | Enter a date with the picker and a start time in a permitted test account | The day matches the campus calendar. An invalid date or start time keeps the save action disabled. |
| Syllabus | Check one topic, then return from Exams | The subject and overall counts follow saved changes. Each tab retains its own scroll position. |
| Motion | Interrupt a tab transition, select a date, mark attendance and save a notice | One selection remains, each action is reversible and reduced motion removes travel. |
| Search | Try Hindi, a narrow screen, a hardware keyboard and large text | Group and title remain readable. Check keyboard selection and dismiss. |
| System | Test dark mode, reduced motion, TalkBack, offline and a large tablet | Verify contrast, focus order, pending sync, split layouts and fallback to a single column. |

## Verification history

[Android build 52372948074](https://github.com/vibhansh0406/HNBGU_app/actions/runs/52372948074) verified the night palette and interaction revision `93fe7f3`, including unit tests and installation on an Android 15 emulator. The job disables system animations. It does not evaluate motion, type wrapping or TalkBack. See the latest draft checks for subsequent revisions.

### Earlier checks at `fee6b50`

- Compared the 27 changed implementation and resource files with their GitHub contents at this revision.
- Checked balanced delimiters, duplicate imports and icon imports across 23 Kotlin files. Checked 800 distinct string, plural and drawable names referenced by those files. Matched 54 English and Hindi keys and their format arguments.
- Evaluated the dock sizing formula for 12,610 combinations of width, label measurement and selected tab. This checks geometry only.
- Added two Kotlin regression tests for the seventh day, scoped deadlines, duplicate entries and overdue personal work.
- [GitHub secret scan](https://github.com/vibhansh0406/HNBGU_app/actions/runs/52321573796) passed.

The earlier checks did not include a running app. No published release is associated with these illustrations. Previous build results in [Verification.md](Verification.md) belong to the revisions named there.
