---
name: CampusOne
description: A student-first campus super-app using the Evergreen Studio design system
colors:
  brand-evergreen: "#1E634B"
  on-brand-evergreen: "#FFFFFF"
  brand-evergreen-container: "#E4F0E7"
  on-brand-evergreen-container: "#163D2E"
  secondary-teal: "#476C78"
  on-secondary-teal: "#FFFFFF"
  secondary-container: "#E3EEF0"
  tertiary-amber: "#B97937"
  on-tertiary-amber: "#3B2615"
  tertiary-container: "#F5E8D4"
  background: "#F6F7F2"
  on-background: "#17231F"
  surface: "#FFFFFF"
  on-surface: "#17231F"
  surface-variant: "#EAF0E9"
  on-surface-variant: "#53665A"
  outline: "#CED7CE"
  outline-variant: "#E2E8E1"
  info: "#367F8D"
  info-container: "#DDEEF0"
  success: "#286B4E"
  success-container: "#DCECE1"
  warning: "#885313"
  warning-container: "#F5EAD5"
  danger: "#B42318"
  danger-container: "#FBE5E2"
typography:
  families:
    display: "Manrope 600 and 700 (bundled, OFL)"
    text: "Inter variable (bundled, OFL)"
    hindi-fallback: "Noto Sans Devanagari (bundled, OFL)"
  display-large: { fontFamily: "Manrope", fontSize: "42sp", fontWeight: 700, lineHeight: "50sp", letterSpacing: "-1sp" }
  display-medium: { fontFamily: "Manrope", fontSize: "36sp", fontWeight: 700, lineHeight: "44sp", letterSpacing: "-0.8sp" }
  headline-large: { fontFamily: "Manrope", fontSize: "28sp", fontWeight: 700, lineHeight: "36sp" }
  headline-medium: { fontFamily: "Manrope", fontSize: "28sp", fontWeight: 700, lineHeight: "35sp" }
  title-large: { fontFamily: "Manrope", fontSize: "21sp", fontWeight: 600, lineHeight: "28sp" }
  title-medium: { fontFamily: "Inter", fontSize: "16sp", fontWeight: 600, lineHeight: "23sp" }
  body-large: { fontFamily: "Inter", fontSize: "16sp", fontWeight: 400, lineHeight: "24sp" }
  body-medium: { fontFamily: "Inter", fontSize: "14sp", fontWeight: 400, lineHeight: "21sp" }
  body-small: { fontFamily: "Inter", fontSize: "13sp", fontWeight: 400, lineHeight: "19sp" }
  label-small: { fontFamily: "Inter", fontSize: "12sp", fontWeight: 500, lineHeight: "17sp" }
rounded: { card: "12dp", control: "10dp", xs: "8dp", sm: "10dp", md: "16dp", lg: "20dp", xl: "24dp", pill: "50%" }
spacing: { xs: "4dp", sm: "8dp", md: "12dp", lg: "16dp", xl: "20dp", xxl: "24dp", xxxl: "32dp" }
---

# CampusOne — Evergreen Studio

## Product character
CampusOne is a practical student super-app: quick to scan between classes, reliable on mid-range Android devices, and useful even when connectivity is poor. **Evergreen Studio** uses deep evergreen as the primary identity, sage as a supporting highlight, muted teal for supporting information, and warm amber for tertiary emphasis. The interface should feel calm, clear and dependable—not like a generic blue dashboard.

## Colour system
Light is the primary palette. Use the matching semantic colors from NightScheme when dark mode is active.

| Role | Light | Intended use |
|---|---|---|
| Primary action / evergreen | `#1E634B` | Main actions, launcher identity and key brand emphasis |
| Primary container | `#E4F0E7` | Selected surfaces, chips and low-emphasis brand fills |
| Secondary / muted teal | `#476C78` | Supporting actions and secondary emphasis |
| Tertiary / warm amber | `#B97937` | Important emphasis, deadlines and featured moments |
| Info | `#367F8D` | Informational status and neutral updates |
| Success | `#286B4E` | Attendance health and completed actions |
| Warning | `#885313` | Pending or attention-needed states |
| Danger | `#B42318` | Errors and destructive actions |
| Background | `#F6F7F2` | App canvas |
| Surface | `#FFFFFF` | Cards, sheets and forms |
| Card / surface variant | `#EAF0E9` | Grouped content and low-emphasis controls |
| Selected surface | `#E4F0E7` | Selected navigation and active controls |
| Text / on-surface | `#17231F` | Primary reading content |
| Secondary text | `#53665A` | Supporting copy and metadata |

Keep most surfaces neutral or soft sage. Do not turn every surface green or substitute sage for the core brand green.

Do not use brand accents as arbitrary decoration. Keep most surfaces neutral or soft sage. Muted teal and amber are semantic/supporting tones, not competing brand identities. Use `MaterialTheme.colorScheme` and `extendedColors`; do not introduce screen-local hex values for theme roles.

### After dark

The night canvas is ink `#10141B`. Use slate `#191F28` for resting surfaces, `#232C38` for grouped actions, and a lighter step for dialogs. Primary and supporting text use `#F1F4F8` and `#B3BFCE`. Reserve sea green `#82E0C0` for action, selection and progress. The selected control sits on deep teal `#19413C`. The dock and rail use the slate surface, with a fine outline around the current destination. The illustration uses moonlit blue ridges, cool water and warm windows. Match its crescent cutout to the page.

## Logo and brand lockup
- The official app mark is the supplied traced C shape; preserve its geometry and proportions.
- The launcher icon uses a solid Evergreen background (`#1E634B`) with the original C mark in white (`#FFFFFF`).
- Use the same white-on-Evergreen tile for the splash, onboarding brand row and in-app header.
- Keep the mark white on Evergreen in both themes. Use the current surface and text colours around the tile.
- Do not recolour the launcher mark blue, place it on a white tile, stretch it, add gradients or apply shadows.
- Android adaptive icons must keep the C mark as a safe-zone foreground and the Evergreen field as a separate background resource. The monochrome layer must preserve the same C silhouette.

## Contrast
Use each semantic foreground/background pair from the theme rather than choosing text colours by eye. Use white on Evergreen for light primary buttons and deep ink on sea green at night. Do not place small white text on the amber tertiary tone. Verify actual text and icon contrast whenever a new surface or badge is introduced.

## Typography
- **Manrope** sets titles, section headings and prominent metrics. Use the bundled 600 and 700 instances for Compose headings to keep their weight on renderers that ignore the variable axis.
- **Inter** is the reading voice for body text, buttons, navigation, labels and forms.
- Hindi uses the bundled **Noto Sans Devanagari** in Material typography.
- Keep body copy at 14–16sp where possible; supporting copy may use 13sp. Do not shrink text to solve layout problems.
- `c1Typography(windowSize)` sets the compact sizes above. Display, headline and large title steps gain 1sp on medium windows and 2sp on large and expanded windows. Body and action labels follow system font scaling at every size.

## Shape, spacing and depth
- Use the 4dp spacing rhythm: 4 / 8 / 12 / 16 / 20 / 24 / 32dp.
- Page margins are 16dp on compact phones and scale with the existing window-size classes.
- Use the existing C1 radii: 8dp / 10dp / 16dp / 20dp / 24dp; pills remain fully rounded.
- Resting cards use a 12dp radius. Controls within them use 10dp. Prefer simple rules when adjacent items have the same actions and importance.
- Depth comes from three tiers (`C1Depth`): Flat (hairline), Raised (resting cards), Floating (palette, menus, hero). Shadows are soft and tinted with `onBackground`, never neutral grey. Tonal surface steps and 1dp borders still do most of the work.
- Interactive targets should be at least 48dp high and have clear spacing.

## Screen inventory (audited repository destinations)
- **Entry and identity:** silent intro, Google sign-in, student onboarding, profile.
- **Primary tabs:** Home, Attendance, Timetable and Notices; More is the feature library.
- **Home** shows the selected day, classes or deadlines, urgent notices, attendance and study shortcuts.
- **Study:** Notes & PYQ, Assignments, Exams & Syllabus.
- **Campus:** Notifications, Events & Clubs, Lost & Found, Campus Directory.
- **Account:** Profile, Settings and Privacy Policy.
- **Administration:** Admin Hub, moderators, subjects, timetable, notices, assignments, exams, clubs, events, lost-and-found and directory management.
- **Super Admin:** users, roles, content, moderation, settings and audit.

No existing destination was removed. The role-gated administration branches remain protected by the existing role/permission checks.

## Information architecture
Keep Home, Attendance, Timetable, Notices and More in the same order for restored state, keyboard shortcuts and TalkBack. The phone dock labels the active tab. On wider devices the rail labels every destination.

**More** is the organised feature library:
- **Study:** Notes & PYQ, Assignments, Exams & Syllabus.
- **Campus:** Events & Clubs, Lost & Found, Campus Directory.
- **Account:** Profile, Settings, Privacy Policy, Sign out.
- **Administration:** admin and super-admin destinations remain visible only to authorised roles. Never expose privileged controls to students.

Home opens on the campus date. A seven-day selector changes the schedule and deadline list together. Keep a single priority notice, then attendance, study shortcuts, remaining notices and campus links.

## Settings behaviour
- Preserve the existing theme preference and light and dark color pairs.
- Language (English / Hindi) uses the existing AppCompat locale mechanism and persists through DataStore.
- Notification master and category switches are persisted and enforced in the FCM message handler.
- Local class, assignment, exam and event reminder switches are persisted and enforced by the periodic reminder worker.
- Account details are read from the authenticated profile; sign-out uses the existing auth flow.
- Privacy Policy opens the existing in-app policy screen. Android's OS notification permission remains controlled by Android.

A setting is not a setting unless it changes app behaviour and survives process restarts. Do not add decorative controls for unsupported features.

## Motion
- Use native Compose animation APIs and the shared `C1Motion` durations/easing. Feature tiles use small semantic-tint icon wells; avoid decorative motion that competes with information.
- Press feedback is subtle (about 0.97 scale plus ripple, 120–160ms).
- Navigation uses a restrained fade and short horizontal movement; preserve state across tab switches.
- Animate progress only when the value changes; do not continuously animate idle dashboards.
- Prefer skeletons when content geometry is known. Use `C1SkeletonHandoff` when known-geometry loading swaps to content; avoid pulsing, bouncing or shimmer that adds no information.
- Shared interaction primitives live in `ui/motion/InteractionMotion.kt`: `toggleSquash` (one-shot selection spring, at most 4%), `magneticHover` (pointer-only pull up to 4dp on primary buttons), `c1PopupOrigin` (origin-scaled pop-in for anchored menus and palette), and `liquidFill` (one-shot clipped fill for binary toggles). They are quiet at rest and no-op or snap under `LocalReducedMotion`.
- Destructive confirmation may add `confirmHoldMillis` to `C1Dialog` / use `C1HoldToConfirmButton`: holding fills the bar, while a normal tap, hardware keyboard and TalkBack still confirm so no action is hold-only.
- Tilt is reserved for one hero surface per screen; `c1Tilt` may lean slightly with pointer velocity, clamped to its degree cap.
- Respect system animator/reduced-motion settings where practical. New motion must honour `LocalReducedMotion`; there is no motion-only information.

### How a change reads

- The dock moves between the five primary pages. Its underline counterpart in sections follows the actual measured label widths, including scrolling tabs. Keep labels, icons and the selected state readable during travel.
- In the planner, the date changes immediately. Move only the new agenda a few dp in the direction of the selection. Keep the illustration and the week fixed. On other pages the same short movement belongs below the selected tab.
- Register marks, saved notices and saved files confirm a change in place. Do not start a success animation on touch down. Keep the count and spoken state accurate while the paint catches up.
- First arrival opens on a close view across the Alaknanda. Pull back through the trees to the bridge and campus as daylight clears the ridge. Use a crescent and lit windows at night. Keep the mark and setup / returning-account actions available. On very short screens or at large text sizes the entire page scrolls. No countdown or idle loop.
- Give the landscape one 2.2 s playhead. Reveal the two title lines in the first 800 ms. Let the birds and reflected light settle last. Remember first use on the device. Tap the illustration to replay. The sun or moon control updates the same appearance preference used by Settings. Rotation and returning from the account picker must not restart it.
- Setup gives each answer its own quiet page (including academic year, which limits the semester options): large question, integrated name input or selected rows, a progress track, explicit Next and back. A short shared-axis transition links steps; reduced motion snaps. Review shows editable answers and the Google requirement, then a signed-in account review confirms only missing/new details. No permission prompt interrupts arrival. Only enter Home once the profile has saved and been read back. Home echoes the scene for 760 ms once per process, leaving dates and classes readable. The far ridge moves more slowly on scroll. Reduced motion shows the final artwork with no parallax.
- For control and data changes, show the final state on first display, after restoration and with reduced motion. A change interrupts the previous motion. Avoid animations on incoming sync data, on every result row or on each keystroke.

## Accessibility and responsiveness
- Use semantic headings (`heading()`) on screen titles and section headers; give non-decorative icons localized content descriptions. The command palette exposes its localized placeholder as the pane title and search-field description.
- Every clickable card, row and segmented cell declares a role: buttons use `Role.Button`, tabs and exclusive segments announce selection, filter/event toggles use `Role.Checkbox`, switches use `Role.Switch`. Merge card/row descendants so TalkBack reads one target with its state (for example read/unread via `stateDescription`).
- Snackbars are polite live regions (`LiveRegionMode.Polite`) so status messages are announced without stealing focus.
- Maintain AA contrast, scalable typography, keyboard focus and clear error messages.
- Compact phones use one column; medium windows may use two columns; larger windows may use three only when content supports it.
- No horizontal overflow, clipped controls or bottom-navigation overlap. Test narrow widths and font scaling. Keep every interactive target at least 48dp, including secondary icon actions such as directory call/email buttons.

## Engineering boundaries
Preserve package `in.campusone.app`, Supabase auth and RLS, role enforcement, existing repositories/ViewModels, FCM, WorkManager, Room and storage contracts. Keep privileged actions server-authorised. Do not add mock production data or unnecessary dependencies. The release certificate is fixed at `50:34:1B:DA:AE:1E:1C:FC:C7:E2:68:93:D3:CF:8A:1F:7A:FC:35:A2`; the release pipeline and secrets are immutable.

## Adaptive navigation

- Use the ink dock below 600dp. The moving selection expands to fit its label. Keep 48dp per target and put the full name below the dock when space runs out. The icon row can scroll in an exceptionally narrow window.
- At 600dp and above use a scrollable 96dp rail with a brand mark, search and five named destinations. Size the content from the remaining width.
- Use `PageSwitch` for mutually exclusive lists and `DateRibbon` for dates. Longer sets and large print can scroll. Selection stays visible when the user changes views. Use localized names and dates.

## Command palette
- Open quick search from the phone header, rail, More or a keyboard. Compact layouts use the full window. Larger layouts use a centered, width-limited dialog. Display the destination and its group together. Include student destinations only.
- Hardware keyboard: Ctrl+1..5 switches tabs; arrows move, Enter runs, Esc closes.
- Filtering matches command title, English `keywords` and group name so localized group labels stay searchable. Command rows are single merged button targets with a 52dp minimum height.
- Add destinations in `C1AppCommands.kt` with localized English and Hindi titles and relevant search terms.

## More
Show the profile once, then quick search and three sections. Study contains course files, assignments and exams. Campus contains events, clubs, lost property and contacts. Account contains profile settings, privacy and authorized staff tools. Preserve the selected section on return.

## Balanced Futurism (visual direction, locked)
Keep Evergreen, Manrope, Inter and the C mark. Lead with one high-contrast task. Use the colour of the page for lists and a quiet solid surface for related actions. Verify the night palette too.

| Layer | Implementation | Where it is allowed |
|---|---|---|
| Background | `Modifier.c1ScreenBackground()` in `theme/Atmosphere.kt` | Root of every full screen. Solid `colorScheme.background`; no gradients, washes or translucent layers |
| Surfaces | Material theme and `C1Depth` | Use solid fills for bottom navigation, command palette, sheets, dialogs and rows. |
| Depth tiers | `C1Depth` / `c1Depth` | Solid cards (Raised), floating layers (Floating) |
| Navigation | `C1BottomBar` and `C1NavRail` | Expand the current destination in the dock. Use a solid selection in the rail. |
| Micro-3D | `Modifier.c1Tilt()` | Optional for a single hero. The academic timeline stays still for reading. |
| Scroll depth | `Modifier.c1ScrollParallax(listState, itemIndex)` | Hero items only |
| Motion typography | `C1RollingNumber` | Show the attendance value immediately. Animate the progress scale on subsequent changes. |
| Organic shape | `C1BlobShape` | Illustrations and one hero accent. Never buttons or inputs |
| Illustrations | `Valley` and `C1EmptyIllustration` | The day and night landscape belongs on entry screens and Home. Use smaller symbols for empty lists. |

Keep blur and idle animation off scrolling surfaces. Respect `LocalReducedMotion` and check the lowest supported Android 8 profile.

## Attendance

Register opens with a dial for the latest overall percentage, a target mark, attended count and text advice. An empty history uses a dash. Mark each occurrence independently and tap a selected option again to undo. Catch-up entries stay with the register.

Subjects opens the per-subject history sheets. Progress owns target changes and trends. A class retains its existing slot key and checked state across these views.

## Shared feedback components

- `C1SearchBar`: single-line search with a leading Search icon, localized placeholder hint and a clear icon button that appears only when text exists (localized `action_clear` label). No duplicate hint label.
- `C1FreshnessNote`: quiet `CloudDone` row showing when local data was last synced from the server. States: just now, N minutes/hours/days ago (plurals), a dated fallback after 7 days, and `saved_on_device` when this install has never synced. Rendered as one merged semantics node; shown on Home, Notice Board and Timetable.
- `C1SegmentedButton`: exclusive selection with `Role.RadioButton` and announced selected state.
- Clickable `C1SurfaceCard`, `C1ElevatedCard`, `C1HeroCard`, `C1FeatureCard`, `C1ListRow`, `C1ListItem`, `C1Avatar`, `HubActionCard`, `HubListRow` and `FlagshipNotificationCard` expose `Role.Button` with ripple feedback; merged card/row content reads as one target and interactive rows keep at least 48dp minimum height.

## Notice and notification surfaces
- The board opens on Inbox, with Unread and Saved alongside it. Pinned, official and category filters can narrow any of these views. Pin urgent information above the date groups according to the existing pin flag. Use separate open, bookmark and attachment targets.
- Show a pinned group, then dated groups with thin rules. Use a visible unread label and expose read state to assistive technology. Keep the bookmark separate from the row action. The body opens detail. The PDF row starts the download in the reader and offers a retry on failure.
- Notice detail: original content first, then intentional in-app PDF loading, retry and the existing original HTTPS link when available. Actions: bookmark toggle, share (`ACTION_SEND`) and mark unread (deletes local read state and syncs it). Do not present the ingestion timestamp as an official revision. In large and expanded windows, keep the list beside the reader if at least 736dp remains after navigation and font scale is at most 1.3×. Otherwise share bounds with the compact list when possible. Preserve search and scroll on return.
- Notification inbox: grouped chronological rows, one accessible mark-all-read action, type label, date, real title/body and explicit unread state. Refresh uses Room data when available, with a cached-data warning after failure.
- Bell count follows the current account on primary headers; system notifications use the existing app mark and Evergreen accent, expanded message, localized category/action and private lock-screen preview. Android controls visibility, channel settings and heads-up placement.
- Use native press feedback and reduced-motion-aware transitions. No animated or duplicate alert overlays.

## Daily screens

- The weekday and date sit in the clear part of the Garhwal illustration. Move them above the image if either line is too wide. Keep the landscape still during reading.
- Home starts on the date in Asia/Kolkata. Read classes in chronological order. Label the current or next class with its time, room and live status. A delayed class has no speculative countdown. A cancellation applies to today's occurrence. Keep completed classes retrievable.
- Show the full seven-day set of eligible deadlines in the picker. Keep overdue personal work under today, after work due today. The separate short preview keeps its original cap.
- A class opens its date in Timetable. Day contains the date picker and the current day's progress. Week offers list and grid. Month contains the existing academic calendar, filters and agenda. Keep the reminder controls below the class list.
- Keep the last successful sync time available on Home, the board and timetable. A failed refresh leaves cached records readable.
- Use a flat list of file titles followed by subject, file information and actions. Assignment deletion requires an explicit confirmation. A notice opens in a reader, while composition moves from the draft to a review of content, audience and priority.

## Course pages

- Keep the course column centered, up to 840dp wide. In Notes, one chronological list reflects semester, category, saved state and search. Count the current results. A bookmark records a choice. Only show a local copy when the file has a local path.
- Keep one actionable row for the next assignment. The completion track refers to the whole personal list. Grouping by subject removes the separate next-deadline heading. A link to a shared task brings that task ahead of the list.
- Exams use a calendar date column with the subject, time and room beside it. In large print stack the date above the text. Use calendar days in India to describe relative dates. Use the entered date and start of the time range for new entries. A date without a time starts at midnight in India. Do not display a guessed time.
- Syllabus groups topics into checklists. Progress uses one segment per item for small groups, a solid line for large groups and the actual completed count for accessibility. Keep each topic independently selectable.

## Owner and admin tools

Start with the review queues and publishing links. Keep profile counts with People, and delivery, safety and monitoring controls with System. The staff hub builds its groups from the authorized action list. Do not render a destination before its role check.

- Reuse the More header. Show review queues before operations. Pending content reports and flagged items are distinct. Moderator management uses registered profiles and server-confirmed role and course-scope changes.
- Profile totals, completed onboarding, enabled accounts and suspended accounts describe account state. Do not label them active users. The user directory count is a loaded list size. Platform counts come from the owner-only overview, independently of that list limit.
- The analytics chart shows seven or thirty calendar days in India, including today. Offer an exact daily breakdown. Failed refreshes keep the last same-account snapshot with its timestamp. Without one, label local counts separately and keep navigation usable.
- Automated notice descriptions quote the listing, article or document. The model selects sentences only. Show the original document or link when no excerpt is available. Preserve the original notice and translation fallback.

## Home layout

Phones use a single scrollable column. With 624dp of usable content in a non-compact window and a font scale at most 1.3, keep the date selector with resources on the left and the selected day's agenda on the right. Retain one shared date selection.

[Review the layouts and verification status](docs/android-redesign/Planner.md).

### Planner and action feedback

Home shows the current attendance ring beside the numeric percentage when data exists. The class tab counts periods for the selected date. Study shortcuts use the same symbols in both layouts. Empty illustrations use two static sheets with a theme-coloured foreground icon.

Shared publication forms retain input while awaiting the server. Show progress and keep the submit action available after a failure. Contact requests show pending, declined or accepted status. Only the requester sees an approved contact on the board.
