# CampusOne for Android

[Implementation on GitHub](https://github.com/vibhansh0406/HNBGU_app/commit/fee6b50a59227ae5dde67e4cc4a4ef75538a77e1) · [Compare with the previous layout](https://github.com/vibhansh0406/HNBGU_app/compare/489ebbbd12a624c3cf67b92ccb23d73b284b10b4...fee6b50a59227ae5dde67e4cc4a4ef75538a77e1)

The six illustrations below use sample data. They show the intended layout at 392dp, including the original app mark and the same landscape paths as the Android drawables. Type metrics, system insets and wrapping still need checking in a running build.

## Home, attendance and notices

![Light theme design study of the planner, attendance register and notice board](Planner.svg)

## Sign-in, timetable and study

![Dark theme design study of sign-in, daily timetable and study destinations](Campus.svg)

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
| Search | Try Hindi, a narrow screen, a hardware keyboard and large text | Group and title remain readable. Check keyboard selection and dismiss. |
| System | Test dark mode, reduced motion, TalkBack, offline and a large tablet | Verify contrast, focus order, pending sync, split layouts and fallback to a single column. |

## Verification at `fee6b50`

- Compared the 27 changed implementation and resource files with their GitHub contents at this revision.
- Checked balanced delimiters, duplicate imports and icon imports across 23 Kotlin files. Checked 800 distinct string, plural and drawable names referenced by those files. Matched 54 English and Hindi keys and their format arguments.
- Evaluated the dock sizing formula for 12,610 combinations of width, label measurement and selected tab. This checks geometry only.
- Added two Kotlin regression tests for the seventh day, scoped deadlines, duplicate entries and overdue personal work.
- [GitHub secret scan](https://github.com/vibhansh0406/HNBGU_app/actions/runs/52321573796) passed.

The Android build, Kotlin tests, emulator installation, TalkBack and device rendering remain unverified for this revision. No published release is associated with these illustrations. Previous build results in [Verification.md](Verification.md) belong to the revisions named there.
