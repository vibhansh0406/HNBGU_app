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
  warning: "#9C641F"
  warning-container: "#F5EAD5"
  danger: "#B42318"
  danger-container: "#FBE5E2"
typography:
  families:
    display: "Manrope variable (bundled, OFL)"
    text: "Inter variable (bundled, OFL)"
    hindi-fallback: "Noto Sans Devanagari (bundled, OFL)"
  display-large: { fontFamily: "Manrope", fontSize: "42sp", fontWeight: 700, lineHeight: "50sp", letterSpacing: "-1sp" }
  display-medium: { fontFamily: "Manrope", fontSize: "36sp", fontWeight: 700, lineHeight: "44sp", letterSpacing: "-0.8sp" }
  headline-large: { fontFamily: "Manrope", fontSize: "28sp", fontWeight: 700, lineHeight: "36sp" }
  headline-medium: { fontFamily: "Manrope", fontSize: "25sp", fontWeight: 600, lineHeight: "33sp" }
  title-large: { fontFamily: "Manrope", fontSize: "21sp", fontWeight: 600, lineHeight: "28sp" }
  title-medium: { fontFamily: "Inter", fontSize: "16sp", fontWeight: 600, lineHeight: "23sp" }
  body-large: { fontFamily: "Inter", fontSize: "16sp", fontWeight: 400, lineHeight: "24sp" }
  body-medium: { fontFamily: "Inter", fontSize: "14sp", fontWeight: 400, lineHeight: "21sp" }
  body-small: { fontFamily: "Inter", fontSize: "13sp", fontWeight: 400, lineHeight: "19sp" }
  label-small: { fontFamily: "Inter", fontSize: "12sp", fontWeight: 500, lineHeight: "17sp" }
rounded: { xs: "8dp", sm: "10dp", md: "16dp", lg: "20dp", xl: "24dp", pill: "50%" }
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
| Warning | `#9C641F` | Pending or attention-needed states |
| Danger | `#B42318` | Errors and destructive actions |
| Background | `#F6F7F2` | App canvas |
| Surface | `#FFFFFF` | Cards, sheets and forms |
| Card / surface variant | `#EAF0E9` | Grouped content and low-emphasis controls |
| Selected surface | `#E4F0E7` | Selected navigation and active controls |
| Text / on-surface | `#17231F` | Primary reading content |
| Secondary text | `#53665A` | Supporting copy and metadata |

Keep most surfaces neutral or soft sage. Do not turn every surface green or substitute sage for the core brand green.

Do not use brand accents as arbitrary decoration. Keep most surfaces neutral or soft sage. Muted teal and amber are semantic/supporting tones, not competing brand identities. Use `MaterialTheme.colorScheme` and `extendedColors`; do not introduce screen-local hex values for theme roles.

## Logo and brand lockup
- The official app mark is the supplied traced C shape; preserve its geometry and proportions.
- The launcher icon uses a solid Evergreen background (`#1E634B`) with the original C mark in white (`#FFFFFF`).
- Use the same white-on-Evergreen tile for the splash, onboarding brand row and in-app header.
- In-app logo tiles remain fixed to the core brand colours; surrounding surfaces and text stay on the light palette.
- Do not recolour the launcher mark blue, place it on a white tile, stretch it, add gradients or apply shadows.
- Android adaptive icons must keep the C mark as a safe-zone foreground and the Evergreen field as a separate background resource. The monochrome layer must preserve the same C silhouette.

## Contrast
Use each semantic foreground/background pair from the theme rather than choosing text colours by eye. Keep primary button text white on Evergreen. Do not place small white text on the amber tertiary tone. Verify actual text and icon contrast whenever a new surface or badge is introduced.

## Typography
- **Manrope** is the display voice for screen titles, section headings and prominent metrics.
- **Inter** is the reading voice for body text, buttons, navigation, labels and forms.
- **Noto Sans Devanagari** is the bundled Hindi fallback.
- Keep body copy at 14–16sp where possible; supporting copy may use 13sp. Do not shrink text to solve layout problems.
- `c1Typography(windowSize)` sets the compact sizes above. Display, headline and large title steps gain 1sp on medium windows and 2sp on large and expanded windows. Body and action labels follow system font scaling at every size.

## Shape, spacing and depth
- Use the 4dp spacing rhythm: 4 / 8 / 12 / 16 / 20 / 24 / 32dp.
- Page margins are 16dp on compact phones and scale with the existing window-size classes.
- Use the existing C1 radii: 8dp / 10dp / 16dp / 20dp / 24dp; pills remain fully rounded.
- Corners nest concentrically: a 16dp card holds 10dp rows and inputs, so the inner corner is always tighter than the surface around it.
- Depth comes from three tiers (`C1Depth`): Flat (hairline), Raised (resting cards), Floating (palette, menus, hero). Shadows are soft and tinted with `onBackground`, never neutral grey. Tonal surface steps and 1dp borders still do most of the work.
- Interactive targets should be at least 48dp high and have clear spacing.

## Screen inventory (audited repository destinations)
- **Entry and identity:** silent intro, Google sign-in, student onboarding, profile.
- **Primary tabs:** Home, Attendance, Timetable and Notices; More is the feature library.
- **Home:** student greeting/profile, next class, attendance summary, quick actions, announcements and upcoming assignments/exam at-a-glance.
- **Study:** Notes & PYQ, Assignments, Exams & Syllabus.
- **Campus:** Notifications, Events & Clubs, Lost & Found, Campus Directory.
- **Account:** Profile, Settings and Privacy Policy.
- **Administration:** Admin Hub, moderators, subjects, timetable, notices, assignments, exams, clubs, events, lost-and-found and directory management.
- **Super Admin:** users, roles, content, moderation, settings and audit.

No existing destination was removed. The role-gated administration branches remain protected by the existing role/permission checks.

## Information architecture
Primary bottom navigation remains **Home / Attendance / Timetable / Notices / More**. This keeps the four highest-frequency academic destinations one tap away and avoids a risky rewrite of the existing state-based navigation.

**More** is the organised feature library:
- **Study:** Notes & PYQ, Assignments, Exams & Syllabus.
- **Campus:** Events & Clubs, Lost & Found, Campus Directory.
- **Account:** Profile, Settings, Privacy Policy, Sign out.
- **Administration:** admin and super-admin destinations remain visible only to authorised roles. Never expose privileged controls to students.

Home starts with the next class and the day strip. Show the priority notice once, then the agenda, other notices, attendance and study shortcuts.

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
- Phones below 600dp use `C1BottomBar`. Show the short caption through 1.3× font scale and use icons above it. Keep the full localized name, selected tab and exact unread count in semantics. The same rule applies to rail semantics. Calculate the rail indicator position from the measured heights of all preceding labels.
- Tablets and foldables (>= 600dp): `C1NavRail` (88dp) with the same destinations, pill language and badges, brand tile on top, search entry above the tabs. The content column keeps its 1120dp max width.

## Command palette
- Header search icon (phones) or Ctrl+K / Ctrl+/ (keyboard) opens a quick-jump palette, `C1CommandPalette`, for student-level destinations only. Admin routes are never listed.
- Hardware keyboard: Ctrl+1..5 switches tabs; arrows move, Enter runs, Esc closes.
- Filtering matches command title, English `keywords` and group name so localized group labels stay searchable. Command rows are single merged button targets with a 52dp minimum height.
- New destinations are added in `C1AppCommands.kt` with en + hi strings and English `keywords`. Include the More hub tab as `tab_more` (`MenuBook`).

## More hub (finder, not poster)
Order: profile strip (one row) → search entry (opens the command palette) → Study group → Campus group → Account group → role-gated Administration. Study and Campus use compact rows inside a single surface for each group; counts remain visible via plurals. One tint per group (brand foreground for Study, teal for Campus). No ALL-CAPS labels, no nested cards. Timetable and Attendance are not repeated here; they are bottom tabs.

## Balanced Futurism (visual direction, locked)
Premium minimalism first. Light is the default. Verify the night palette as well. Brand identity (Evergreen, Manrope/Inter, C mark) is unchanged. Flat solid background, moderate depth, solid surfaces. Liquid glass is reserved for the floating bottom bar; everything else is solid. Futuristic but not overwhelming; animated but performance-conscious.

| Layer | Implementation | Where it is allowed |
|---|---|---|
| Background | `Modifier.c1ScreenBackground()` in `theme/Atmosphere.kt` | Root of every full screen. Solid `colorScheme.background`; no gradients, washes or translucent layers |
| Liquid glass | `C1GlassSurface` + `C1GlassVariant` in `theme/Glass.kt` | Floating bottom bar only. Command palette, sheets, dialogs, pills and illustrations use solid `Surface` + `C1Depth`. Not list rows, not forms |
| Depth tiers | `C1Depth` / `c1Depth` | Solid cards (Raised), floating layers (Floating) |
| Spatial navigation | Floating glass `C1BottomBar` (phones), `C1NavRail` (tablets) | App shell |
| Micro-3D | `Modifier.c1Tilt()` | Optional for a single hero. The academic timeline stays still for reading. |
| Scroll depth | `Modifier.c1ScrollParallax(listState, itemIndex)` | Hero items only |
| Motion typography | `C1RollingNumber` | Use for secondary changes only. Show the actual attendance number immediately. Only the ring animates. |
| Organic shape | `C1BlobShape` | Illustrations and one hero accent. Never buttons or inputs |
| Illustrations | `C1EmptyIllustration` (inside `C1EmptyState`) | Static empty states |

Budgets: no blur or `RenderEffect` on scrolling content; at most one tilt surface and one idle loop per screen; every effect checks `LocalReducedMotion`; glass relies on the solid background, not backdrop blur. Test on a 2 GB RAM Android 8 device profile.

## Attendance
Hierarchy: overall standing -> today (check-in) -> unmarked past classes -> subjects -> insights.
One record per class (slot key `tHHmm`). Tapping the selected status clears it. Status colors: present = success container, absent = error container, cancelled = neutral. No per-row cards for lists of classes: one card, dividers between rows.

## Shared feedback components

- `C1SearchBar`: single-line search with a leading Search icon, localized placeholder hint and a clear icon button that appears only when text exists (localized `action_clear` label). No duplicate hint label.
- `C1FreshnessNote`: quiet `CloudDone` row showing when local data was last synced from the server. States: just now, N minutes/hours/days ago (plurals), a dated fallback after 7 days, and `saved_on_device` when this install has never synced. Rendered as one merged semantics node; shown on Home, Notice Board and Timetable.
- `C1SegmentedButton`: exclusive selection with `Role.RadioButton` and announced selected state.
- Clickable `C1SurfaceCard`, `C1ElevatedCard`, `C1HeroCard`, `C1FeatureCard`, `C1ListRow`, `C1ListItem`, `C1Avatar`, `HubActionCard`, `HubListRow` and `FlagshipNotificationCard` expose `Role.Button` with ripple feedback; merged card/row content reads as one target and interactive rows keep at least 48dp minimum height.

## Notice and notification surfaces
- Notice feed: visible All / Pinned / Unread / Official / Saved filters; pinned group before the chronological remainder. The Saved filter reads `saved_notice_ids` from DataStore (no Room migration) and shows bookmarked notices with the same card toggle.
- Feed grouping: pinned first, then Today / This week / Earlier date-group headers. Cards keep always-bold titles in every state; read state is conveyed by surface/border/depth plus `stateDescription`. Each card offers a bookmark toggle with localized save/remove label.
- Notice detail: original content first, then intentional in-app PDF loading, retry and the existing original HTTPS link when available. Actions: bookmark toggle, share (`ACTION_SEND`) and mark unread (deletes local read state and syncs it). Do not present the ingestion timestamp as an official revision. In large and expanded windows, keep the list beside the reader if at least 736dp remains after navigation and font scale is at most 1.3×. Otherwise share bounds with the compact list when possible. Preserve search and scroll on return.
- Notification inbox: grouped chronological rows, one accessible mark-all-read action, type label, date, real title/body and explicit unread state. Refresh uses Room data when available, with a cached-data warning after failure.
- Bell count follows the current account on primary headers; system notifications use the existing app mark and Evergreen accent, expanded message, localized category/action and private lock-screen preview. Android controls visibility, channel settings and heads-up placement.
- Use native press feedback and reduced-motion-aware transitions. No animated or duplicate alert overlays.

## Daily screens

- Use the identity header, local date, greeting and section. The class heading opens the timetable. Show the campus countdown for today unless the start changed. The separate day strip expands in place. A future weekday belongs to the next class. Missing data keeps the surface neutral.
- Show `C1FreshnessNote` on Home, Notice Board and Timetable using the persisted last successful sync timestamp; the Home header keeps it quiet beneath the title row.
- Home and Today share a duration-based timeline with a text count of completed classes. A completed time slot says nothing about attendance. Use static status labels and animate minute changes only when motion is enabled. Read the campus clock at minute boundaries. Disable spatial motion and size transitions in reduced motion mode.
- Today puts the class list before reminders. Align start and end times in the leading column, stack for larger type, and reserve the solid primary fill for the ongoing class. Use an outlined card for the upcoming class. Use the remaining grid width divided by the font scale, with a minimum scale of one. Show a single column under 320dp, two under 640dp and three above that. Keep calendar navigation immediate when motion is disabled.
- Attendance opens at the saved value. Animate subsequent changes only. Surface the target and the number of classes the student can miss or needs to attend. With no history, offer guidance instead of a zero reading.
- Use the same wrapping unread, category, pin and priority labels on Home and the notice board. Keep the full preview and attachment context on the board. Filters expose their selected state to accessibility services.

## Owner and admin tools

- Reuse the More header. Show review queues before operations. Pending content reports and flagged items are distinct. Moderator management uses registered profiles and server-confirmed role and course-scope changes.
- Profile totals, completed onboarding, enabled accounts and suspended accounts describe account state. Do not label them active users. The user directory count is a loaded list size. Platform counts come from the owner-only overview, independently of that list limit.
- The analytics chart shows seven or thirty calendar days in India, including today. Offer an exact daily breakdown. Failed refreshes keep the last same-account snapshot with its timestamp. Without one, label local counts separately and keep navigation usable.
- Automated notice descriptions quote the listing, article or document. The model selects sentences only. Show the original document or link when no excerpt is available. Preserve the original notice and translation fallback.

## Home section colors

Use solid Evergreen for the next-class hero when a class is available. Keep attendance, notices, agenda and campus event cards on the theme surface with subtle borders. Use neutral icon wells and text for secondary actions. Reserve Evergreen containers for the live class and selected controls. Keep attendance health, overdue dates and notice priority in their existing semantic colors. Apply the same hierarchy in light and dark themes.

## Home layout

Keep the existing header and a compact, expandable day strip. The first two agenda entries should avoid repeating the featured class. Show one priority notice below the class, then group remaining notices with a visible retry for cached data. Keep attendance and study links on one neutral surface. Move long labels to rows. Pair the agenda and announcements when at least 624dp remains after navigation and margins and font scale is at most 1.3×.
