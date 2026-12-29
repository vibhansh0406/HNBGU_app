# CampusOne · A day at a glance

## Baseline and directions

Source baseline [fb4a88a](https://github.com/vibhansh0406/HNBGU_app/commit/fb4a88a6e3f9199c09718e5640eab097b92eebb3). [Android CI 51770823239](https://github.com/vibhansh0406/HNBGU_app/actions/runs/51770823239) built, checked signing, ran unit tests and installed on an API 35 emulator. That workflow checks the package path. It does not walk the UI. The local Windows host had no JDK, SDK or running ADB session. This baseline records source structure, not measurements of a device.

| Flow | Existing screen and non-negotiable action | A · Daybook | B · Focus stack |
| --- | --- | --- | --- |
| Home | Profile header, greeting, next hero, study links, agenda, notices, campus | Date and section above a time spine. Current subject sits beside its time. One urgent update or nearest deadline follows, then quiet groups. | A large full-width subject face followed by a horizontal queue of tasks and then links. |
| Next class | One tap opens Timetable. HomePlan owns cancellations and the next slot. | Start, marker, subject and room align. The same time axis continues in the day's list. | Large countdown, room and a separate row of day dots. |
| Exam PDF | Filter or search, open notice, invoke the in-app reader. Back returns through detail. | Dated index, subject, audience, read state, file label. Reader pane next to index when both fit. | Cover sheet with first attachment above metadata. Details expand under it. |
| Attendance | Status buttons act directly. History, catch-up and planner remain available. | Actual ratio, target tick and advice in one line of thought. Today's class rows lead with time, followed by the actions. | Percentage fills the upper half. Status buttons and history follow. |

Choose **A**. Aligned time and status are recognizable across routes, need no horizontal discovery and put marking closer to the thumb. B gives countdown changes room for motion but pushes urgent tasks down, obscures attachment context and spends the most height on numbers. A needs a stacked layout when time and translated labels compete. Use static information first and let marker motion explain a change.

## Shared contracts, before implementation

- Retain the existing app shell, back parents, typed destinations, bindings, entry gates and controller-owned state. No route owns a second source of academic truth. The existing palette, theme selection, launcher, identity and logos stay in place.
- Typography uses the bundled display family for dates, subjects and titles and the text family for actions, metadata and reading. Compact title 21/28, reading 16/24, secondary 14/21, label 13/18 sp. Increase only display and heading steps with room. Avoid fixed text heights. Respect font scale. Use tabular digits on the time axis.
- Use C1Spacing and C1Radius. 4 dp between related lines, 8 between peers, 12 inside index rows, 16 inside main content, 24 between groups. Use a thin divider between records and one main surface per group. Prefer ink on the existing background, semantic status with words, and primary for the next action. Keep elevation on overlays and the active surface. No decorative tiles or gradients.
- Keep public C1* and Flagship* component signatures. C1SectionHeader is a semantic heading with an optional action. C1SurfaceCard stays compatible with current content and callbacks. Use current C1EmptyState, C1ErrorState, C1SkeletonHandoff, C1FreshnessNote, C1SegmentedButton and C1SearchBar where appropriate. Keep independent controls accessible. Strings belong to both values and values-hi.
- Under 600 dp use the bottom bar. From 600 use a rail and cap reading widths. From 840 check actual remaining width and font scale before splitting into panes, use a single pane if constrained. Selection, input and scroll live above any layout fork. Respect IME and system bars. No posture API dependency is added.
- Home and timetable share the academic clock, selected subjects, class statuses and their existing tap destinations. Home has a single live day. Day switching belongs to Timetable. Show what changed above secondary tools when possible. Anchor notice actions to the source row or its reading pane. Staff tools prioritize pending work and readable action labels. Keep filters and editor actions visible. Never treat missing data as zero or a successful sync.

## Motion matrix

| Interaction and purpose | Trigger and elements | Nominal duration and easing | Interruption | Reduced |
| --- | --- | --- | --- | --- |
| Feedback | Press or toggle, only touched control | 150 ms standard or existing press spring | Release or cancel returns to rest | Ripple or immediate state |
| Selection | Change tabs or day, one indicator moves | 220 ms emphasized | Retarget from current position | Snap and selected semantics |
| Day | New actual time or slot, marker moves and matching text changes | 220 ms standard, minute boundaries only | Replace target, no queued ticks | Actual time and status remain |
| Attendance | Ratio changes, foreground arc and target tick | 300 ms decelerate | Retarget, never replay on recomposition | Show exact value |
| Search and menus | Activate the trigger, expand field or anchored surface | 180–220 ms standard | Dismiss restores focus and state | Immediate |
| Loading | Data arrives, matched skeleton gives way to content. Real pending button shows progress. | 150 ms fade | Latest state wins | Direct swap |
| List to reader | Select a notice, preserve row, reveal detail or adjacent pane | 280 ms emphasized, bounded fade fallback | Back clears selection, keep feed position | Immediate reading surface |
| Shell | Peer change or child navigation, fade through or short directional reveal | 280 ms standard | Existing Back and latest target win | No spatial motion |

Use C1Motion.fastMillis, normalMillis and slowMillis for feedback, component and navigation durations. Respect LocalReducedMotion. No new render clock while idle. Durations are proposals until measured. No 3D. Reading a schedule, scanning a file and comparing attendance need one visible axis. Depth would obscure labels, add gestures and make the same information harder to read.

## Evidence behind the direction

These are published descriptions, except for a UCLA store screenshot inspected in the reference pass. No hands-on competitor testing.

- [Michigan](https://www.its.umich.edu/computing/web-mobile/michigan-app) combines personal schedules with reminders. Prioritize the actual next slot.
- [Penn](https://pennlabs.org/products/penn-mobile/) connects schedules to everyday campus utilities. Place utility links within reach after today's work.
- [NYU](https://play.google.com/store/apps/details?id=com.nyu.nyumobile) describes assignments, announcements and alerts. Keep destinations clear on each row.
- [UCLA](https://play.google.com/store/apps/details?id=org.uclaMobile.ohmage) shows search, quick links and a role-specific resource list. Use labeled groups for lookup.
- [Ashoka](https://apps.apple.com/in/app/ashoka-university/id6454841757) describes schedule and attendance in one app. Give the same class a recognizable time label in each view.
- Google’s Android guides for [Calendar](https://support.google.com/calendar/answer/6110849), [Gmail](https://support.google.com/mail/answer/12516) and [Drive](https://support.google.com/drive/answer/2375114) inform date navigation, reversible read state and search. These are documented interactions, not timing or visual evidence.
