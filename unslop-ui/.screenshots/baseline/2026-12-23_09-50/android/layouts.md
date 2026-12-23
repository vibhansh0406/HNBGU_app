# Android baseline — 2026-12-23_09-50

## Capture status

**No Android screenshots were produced in this run.** The available `adb` reports
no connected devices; `emulator` is not on `PATH`; no Android SDK or AVD was
found under `%LOCALAPPDATA%\Android\Sdk` or `%USERPROFILE%\.android\avd`; and the
Gradle build cannot run in this environment. These layout notes come from the
current Compose source and are not a substitute for screenshots.

To capture real images later, install and boot an emulator or connect a device,
open the four destinations below, then use `adb exec-out screencap -p > file.png`
(or Android Studio's Layout Inspector / screenshot tool).

## 1. Home

Source: `CampusOne/app/src/main/java/in/campusone/app/ui/screens/HomeScreen.kt:100`,
`HomeHero.kt:71`, `FlagshipDesignComponents.kt:148`

- **Root:** full-screen `Column` with `Modifier.c1ScreenBackground()`; body width
  is capped at `1120.dp` and horizontally centred.
- **Top chrome:** `FlagshipAppHeader` — 40dp brand mark, “CampusOne” wordmark,
  campus name below it; right side has command-palette search, inbox/notifications
  button with unread badge, and profile avatar.
- **Scroll body:** `LazyColumn` with page margins, top `sm`, bottom `xxl`, and
  `md` spacing between major sections.
- **Greeting/header:** “Namaste, <first name>”; date (shown beside the greeting
  only at font scale ≤ 1.05, otherwise merged into the subtitle) and a subtitle
  with course, semester and section.
- **Wide layout:** when the window is not `COMPACT`, available width after page
  margins is at least `624.dp`, and font scale is ≤ 1.3, sections form two equal
  columns:
  - row 1: `NextClassHero` | `StudyTools`
  - row 2: `SmartAgendaSection` | `AnnouncementsSection`
  - row 3: upcoming events | campus links (when events exist)
- **Compact / large-font layout:** the same sections stack vertically in that
  order; upcoming events appear only when there are events.
- **NextClassHero:** elevated/floating card; status pill (“Ongoing class”,
  “Next class” or day label), subject name, time/room rows, timetable arrow and
  a horizontal day strip. Empty state: “No classes scheduled today” plus a
  timetable hint. Countdown text stays static when reduced motion is on.
- **StudyTools:** attendance card with title, percentage, horizontal progress
  bar, target/advice text; divider; three shortcuts (Assignments, Exams,
  Notes/PYQs) in one row when labels fit, otherwise stacked rows.
- **SmartAgendaSection:** section header with expand/collapse or timetable action.
  Rows are at least 64dp tall: icon tile, kind + date, title, optional details,
  and “Live” marker. Shows two entries until expanded. Empty text: “Nothing else
  on your agenda.”
- **Announcements:** section header with “View all”; up to three notices sorted
  pinned-first then newest. Rows contain label chips/date, title, and author.
  Handles loading skeleton, saved-data warning with retry, error/retry, and
  empty state.
- **CampusBuzzSection:** up to two upcoming events, each with a date block and
  title/club/date/venue metadata.
- **Campus links:** Lost & Found and Directory rows.

## 2. Settings

Source: `CampusOne/app/src/main/java/in/campusone/app/ui/screens/SettingsScreen.kt:83`

- **Root:** full-screen `LazyColumn` with `c1ScreenBackground()`, horizontal
  `lg` padding and `lg` vertical spacing. No top app bar; starts with a large
  “Settings” heading and the subtitle “Make CampusOne work the way you do.”
- **Profile card:** `primaryContainer` surface with account icon, name, email,
  role label, and an “Edit academic profile” button. The edit sheet/dialog has
  profile fields and dropdown fields for campus/course/semester/section.
- **Appearance card:** dark-theme switch and language chips (English / हिंदी).
- **Notifications:** section heading/subtitle plus one card of switch rows
  (icon, title, subtitle, switch): All notifications, College announcements,
  Section notices, Examination updates, Assignment updates, Study material.
  A final action row opens Android notification settings when pop-up
  notifications are blocked.
- **Academic reminders:** heading/subtitle and one card of switch rows for
  Upcoming classes, Assignment deadlines, Exams, Campus events.
- **App updates:** heading/subtitle and one action card row: “Download latest
  CampusOne version”, which opens the GitHub Releases page externally.
- **CampusOne on the web:** one card of action rows: Official website, Join
  early access, Write a review, System status. Each opens the external browser.
- **Privacy & support:** card rows for Send feedback (system share intent) and
  Privacy policy.
- **Account:** card row for Sign out (red/error style) and confirmation dialog.
- **Footer:** palette icon, “CampusOne”, version name/code, and “Made for your
  campus”.

## 3. Early Access Form

**Not a native Android screen.** In Settings, “Join early access” opens
`https://campusonehnbgu.pages.dev/early-access` in the external browser
(`SettingsScreen.kt:299-314`; URL in `res/values/strings.xml:796`).

External-browser baseline: `../website/early-access-mobile-2026-12-23_09-50.full.png`
(and desktop counterpart). At mobile width it stacks the CampusOne header,
“Join CampusOne” hero, and a card showing Step 1 of 3: three selectable rows
(Early Access, Moderator, Core team), each with icon, title, description and
radio control, followed by a full-width Continue button. Later steps and the
submission receipt are in `website/early-access.html` + `website/forms.js`.

## 4. App Review Form

**Not a native Android screen.** In Settings, “Write a review” opens
`https://campusonehnbgu.pages.dev/app-review` in the external browser
(`SettingsScreen.kt:300,316-320`; URL in `res/values/strings.xml:797`).

External-browser baseline: `../website/app-review-mobile-2026-12-23_09-50.full.png`
(and desktop counterpart). At mobile width it stacks the header, “Review
CampusOne” hero, and a card showing Step 1 of 3: five star-rating buttons,
section chips (Dashboard, Notices, Timetable, Attendance, Resources, Profile),
a “Would you keep using CampusOne?” choice row (Yes / Maybe / No), and a
full-width Continue button. Later steps and the receipt are in
`website/app-review.html` + `website/forms.js`.
