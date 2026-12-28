# Android redesign verification

See [the current planner layout](Planner.md) for the new branch. The checkpoints below cover earlier code.

## Student interface checkpoint · 28 December 2026

[Implementation revision](https://github.com/vibhansh0406/HNBGU_app/commit/e779e854d21a5dd28612b7cc41db7ddf93133363) · [Interface decisions](Interface.md) · [GitHub secret scan](https://github.com/vibhansh0406/HNBGU_app/actions/runs/52269683260)

This checkpoint is for review on the redesign branch. The base is [b0a971f](https://github.com/vibhansh0406/HNBGU_app/commit/b0a971f3641aea4e400266f9beba156b68117e3b). There is no release or production rollout.

| Check | Result and scope |
| --- | --- |
| Source | Compared Git blob IDs against the working copy. The Android diff has 26 main Kotlin files, one test file, two static font files, two string tables and three theme resources. One Kotlin file outside the UI package adds only the Android notification display permission check and its two imports. Message transport, backend services, signing and workflows are unchanged. The ViewModel method and property references across the changed screens retained the same 62 distinct names. |
| Resources | The 14 added or revised string keys resolve in both languages with matching format arguments. Sample foreground contrast ratios were 7.14 for white on Evergreen, 5.35 for the light warning pair and 5.71 for secondary text on the light background. |
| Local Android build | Passed `:app:assembleDebug` on JDK 17 and API 35 with the example Google configuration and local debug placeholders. Verified the APK archive, both static Manrope files, alignment and debug signature. The package is `in.campusone.app` with minimum API 26 and target API 35. |
| Unit tests | Passed `:app:testDebugUnitTest` with 167 tests in 28 suites. No skipped tests, failures or errors. |
| Android lint | Passed `:app:lintDebug` offline with 0 errors and 353 warnings. The previous run reported 6 errors. The six fixes cover permission at notification display, API-specific theme attributes, lifecycle updates of sync age and collecting moderator state. |
| Rendering | Captured the 21 base views with API 35 native graphics. Five student destinations at 390 × 844 dp in English, 360 × 800 dp dark, 360 × 800 dp Hindi with text at 130% and 800 × 1024 dp on a tablet, plus the 390 dp sign-in screen. |
| Interaction | All 8 checks in the separate harness passed. Four capture groups, one check of five student flows, and three extra notice checks. The class opened Timetable, Present returned the correct value, Calendar became selected and More opened Notes. A failed PDF request showed one Retry, made one additional request on retry and returned to the list on Back. Checked in English with both motion settings, Hindi at 130% and a 1080 × 840 dp two-pane view. |

The rendering harness invoked Compose semantics actions and used native graphics in Robolectric 4.14.1 with Android API 35, a sample student and a local session. It mounted the actual Compose screens, student index and notice content with synthetic callbacks. It excluded real accounts, real downloads, system bars and production writes. No testing dependency was added to the app. The screenshot matrix used reduced motion. The notice recovery test also ran with the normal transition enabled.

The 353 lint warnings include 203 unused resources, 56 plural candidates and 52 dependency updates. Compared with the preceding lint report at [c93dcce](https://github.com/vibhansh0406/HNBGU_app/commit/c93dcce31da388dd1d3c82c2e3dab0c501c3a071), two more resources were flagged as unused. They are the older `notice_document` string and the `Base.CampusOne.Splash` parent for the unused splash style. No baseline, severity or lint suppression was introduced.

## Recheck locally

- In the Android project run `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug` with a JDK 17 toolchain and the API 35 SDK. The debug build here used the checked-in sample Firebase configuration. Do not use this package to test a production account.
- For a recovery check, open a pinned notice with a PDF in a local fixture. Make the download callback fail. The notice title, one download error and one Retry action should remain visible. Retry should issue exactly one additional request for that attachment. Back should restore the list. Repeat with larger Hindi text and in a wide two-pane view.
- Revoke notification permission on an Android 13 or newer test device. The local notification should be skipped without a prompt. Check the allowed case separately. Smoke-test launch on API 26, 27, 29 and 31 to verify the system bar and launch theme.

## Before release

The local results do not establish a signed upgrade, real account restore, delivery of live documents, production sync, staff authorization, TalkBack reading order, touch ergonomics or smooth motion on hardware. Run those checks with test accounts and a physical phone. The branch push runs the secret scan. Signed Android CI and installation remain separate.

## Route and state coverage

| Route or task | Implementation and preserved interactions | Runtime checks still required |
| --- | --- | --- |
| Launch, sign-in and setup | Existing update gate and Google callbacks. Scrollable setup with the keyboard and a short-height layout. | Required and optional update, offline start, profile restore, keyboard focus |
| Home and navigation | Next class opens Timetable. The strip expands today's slots. Priority appears once. Phone tabs and the tablet rail share labels and counts. | No timetable, future weekday, changed room, delay, cancellation, badge counts over nine, interrupted Back |
| Attendance | Current percentage and target are available as text. A target mark on the scale shows the margin. Existing class check-in, catch-up, history and planner actions remain. | No history, repeated lectures, mark then undo, large text, offline reopen |
| Timetable and Calendar | Day, schedule, week, grid and month remain available. Grid follows available width. Month controls respect motion settings. | Rotate on a selected day, long subject and room labels, holidays, authorized status sheet |
| Notices and PDF | Cache and retry, pinned and dated groups, query and filters, saved items and mark unread. One list stays visible beside the wide reader. Page renders belong to their page number. | Focus an incoming notice, restore cold cache, read a multipage document, zoom, interrupted download on hardware, Back twice |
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

Record equivalent screenshots, tap counts, elapsed time, layout clipping, focus order and frame timing at 360dp and 800dp, plus a wide reader at 840dp or above. Include light and dark, English and Hindi, 1.0× and 1.3× text, a larger accessibility scale, reduced motion, TalkBack and keyboard navigation. Capture real Android UI using synthetic content. The local render set covers the screen sizes listed above. Physical device comparisons, task times, reading order and frame timings remain open.

The existing CI runs the signed build, packaging checks, JVM tests and an API 35 install. An install alone does not exercise these routes. The signed build and device checks remain outstanding. The unused Add controls in Admin Clubs and Admin Directory had empty callbacks. They were removed without adding a new publishing path.
