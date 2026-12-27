# Android redesign verification

**Source checkpoint** [0e32f6a](https://github.com/vibhansh0406/HNBGU_app/commit/0e32f6a15709354a94f1dbeecd16f7c537ed1b80) on `ui/full-native-redesign-2026-12-27`, based on [fb4a88a](https://github.com/vibhansh0406/HNBGU_app/commit/fb4a88a6e3f9199c09718e5640eab097b92eebb3). The [design decision](Direction.md) records the reference pass, alternatives and motion goals. This is a branch for testing. No release or deployment.

## Evidence

- [Baseline verification](https://github.com/vibhansh0406/HNBGU_app/actions/runs/51770823239) is for the base revision. [The last failing build](https://github.com/vibhansh0406/HNBGU_app/actions/runs/52099360892) reported missing Compose imports in Home and onboarding and a composition-local read in the timetable list builder. [bc850b6](https://github.com/vibhansh0406/HNBGU_app/commit/bc850b6fdb4855571fd0b2ed3ed181a29920becc) addresses those diagnostics.
- [Secret scan](https://github.com/vibhansh0406/HNBGU_app/actions/runs/52163052066) passed at the source checkpoint. Compared the 60 changed paths to the local review copy by Git blob ID. The changes are limited to Android presentation, resources, tests and design documentation. No repository, ViewModel, schema, push, signing or workflow file changed.
- Parsed both locale sets. All 142 new resource keys occur in English and Hindi, all 143 newly referenced string or plural keys resolve in both, and changed format arguments match. No base keys were removed. This checks resource structure only.
- Checked paired delimiters on 51 changed Kotlin files, all five tab cases, references to all 38 More enum values and the 15 student commands. The 38 include compatibility and redirect entries. The palette has no staff commands. The set of ViewModel method names referenced by the changed source matches baseline. No whitespace errors in the Android diff.
- Added four JUnit cases in `DaybookLayoutTest` for grid sizing, notice panes, restored portal visibility and review redirects. The source checks above do not execute Kotlin, render Compose or measure frame time.

## Route and state coverage

| Route or task | Implementation and preserved interactions | Runtime checks still required |
| --- | --- | --- |
| Launch, sign-in and setup | Existing update gate and Google callbacks. Scrollable setup with the keyboard and a short-height layout. | Required and optional update, offline start, profile restore, keyboard focus |
| Home and navigation | Next class opens Timetable. The strip expands today's slots. Priority appears once. Phone tabs and the tablet rail share labels and counts. | No timetable, future weekday, changed room, delay, cancellation, badge counts over nine, interrupted Back |
| Attendance | Current percentage and target are available as text. The arc follows changes. Existing class check-in, catch-up, history and planner actions remain. | No history, repeated lectures, mark then undo, large text, offline reopen |
| Timetable and Calendar | Day, schedule, week, grid and month remain available. Grid follows available width. Month controls respect motion settings. | Rotate on a selected day, long subject and room labels, holidays, authorized status sheet |
| Notices and PDF | Cache and retry, pinned and dated groups, query and filters, saved items and mark unread. One list stays visible beside the wide reader. Page renders belong to their page number. | Focus an incoming notice, restore cold cache, read a multipage document, zoom, failed download, Back twice |
| Inbox | Filters and mark-all are in the scroll area. Returning to a filtered list retains position. Existing tap targets use the same destination callback. | Empty, refreshing, stale, offline and read/unread state. Use local synthetic inputs only. |
| More, study and account | Search, materials, offline bookmarks, assignment filters, exams, syllabus, profile, settings and privacy retain their callbacks. Study actions and dialogs reflow. | Large Hindi text, document controls, keyboard and profile changes |
| Events, clubs, lost items and directory | The active campus pages share search, wrapping filters, scrollable forms and clear-filter actions. | Empty filters, RSVP, follow, claim, report and correction controls with synthetic data |
| Staff and owner | Queue priority, scrollable editor forms, import-history retry, moderator groups, analytics and monitor history. Existing navigation performs review routing. Restricted bodies wait for the matching presentation state. | Role matrix, permission loss, paging, stale data and cancel paths. No live writes or push tests. |

Students and CRs must not see either administrative portal. A CR retains existing scoped actions. Approved moderators and administrators retain their permitted staff destinations. The owner portal requires a loaded owner identity. Review links redirect to the existing eligible route. No backend authorization claim is implied by these presentation checks.

## Repeatable comparison

Use the same synthetic section and fixed campus time in both builds. Include a current lecture, a changed room, a later class, an unread exam notice with two PDF pages, attendance history and one assignment. Repeat with an empty cache and a populated cache while offline.

| Start | Task | Expected completion |
| --- | --- | --- |
| Home | Find the next room and check today's remaining slots | Current room visible and strip expands without leaving Home |
| Notices | Find an exam PDF, go to page two and return | Correct page number and document, then same filtered list and scroll |
| Attendance | Mark a single occurrence, then tap the same value | Previous state restored without changing another lecture |
| Timetable | Switch weeks or days and open a calendar date | Correct scope, date and event details |
| More | Locate a saved paper and return to its subject | Local document available and navigation preserved |

Record equivalent screenshots, tap counts, elapsed time, layout clipping, focus order and frame timing at 360dp and 800dp, plus a wide reader at 840dp or above. Include light and dark, English and Hindi, 1.0× and 1.3× text, a larger accessibility scale, reduced motion, TalkBack and keyboard navigation. Capture real Android UI using synthetic content. No screenshots, user-task timings, device runs or frame-time measurements were collected at this checkpoint.

The existing CI runs the signed build, packaging checks, JVM tests and an API 35 install. An install alone does not exercise these routes. A fresh build must pass before this branch can be treated as verified. The existing Add controls in Admin Clubs and Admin Directory have empty callbacks in the base. This branch does not invent new publishing paths for them.
