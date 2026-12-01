# AGENT PROMPT — CampusOne UI/UX 10x (read fully, then execute in order)

> Visual language for every screen below is defined in `AGENT_PROMPT_FUTURISM.md` (Balanced Futurism). Do both together.

You are a senior Android/Compose engineer and product designer working in this repo. You CAN run Gradle. The previous passes were written without a compiler, so step 0 is mandatory.

Read first: `AGENTS.md`, `PRODUCT.md`, `DESIGN.md`, `.agent/SESSION_STATE.md`. Obey them. Do not change applicationId, signing, role gates, or the free-tier constraint.

## Goal
Make the existing screens easy to FIND things in and distinctive rather than generic. Layout rework only: every existing feature stays. Palette stays Evergreen Studio. Users are mostly on phones and tablets, often offline.

## Step 0 — Build gate (do before any design work)
1. `./gradlew assembleDebug lintDebug testDebugUnitTest`. Fix every error from the recent passes. Files to suspect: `ui/theme/Depth.kt`, `ui/components/C1NavRail.kt`, `C1CommandPalette.kt`, `C1AppCommands.kt`, `C1HubComponents.kt`, `MainActivity.kt` (rail/palette wiring), `StudyAndCampusScreens.kt` (hub body), `FlagshipDesignComponents.kt` (header search icon). Resolve icon imports, plurals, and experimental-API opt-ins with the smallest change.
2. Verify: Ctrl+K opens the palette on a tablet emulator with keyboard; header search icon opens it on phone; rail shows at >= 600dp; More hub tiles navigate correctly and Back returns to the hub.
3. Commit: `fix: build after phase 7-8`.

## Cross-cutting rules (every screen)
- Findability: each list screen with > 6 items gets (a) a search field or filter chips at the top, (b) grouping with section headers that show counts, (c) a visible "jump" (Today, Up next, Unread). Put the most urgent item first.
- One memorable moment per screen; everything else quiet. No equal-weight card stacks. No nested cards. No ALL-CAPS eyebrows, no decorative gradients, no emoji decoration, no `→` on buttons.
- Depth: `C1Depth` tiers only. Raised for resting cards, Floating for sheets/palette, Flat inside cards.
- Type: Manrope for titles and key numbers (attendance %, days to exam, classes you can miss). Inter for reading.
- Tablet (>= 600dp): list-detail two-pane where there is a list plus a detail (Notices, Notes, Assignments, Community). Day grid for Timetable. Content max width stays.
- States: skeleton (known geometry), empty with next action, error with retry, offline note. Reuse `C1*State` components.
- Motion: only `C1Springs`, `pressScale`, `sessionEntrance` (max 3 per screen), shared `shimmer`. Honour `LocalReducedMotion`.
- Strings in `values/` AND `values-hi/`. Sentence case. Plurals for counts.
- Touch targets >= 48dp. TalkBack labels on icon-only buttons.

## Screen specs (one commit each, in this order)
1. **Home.** Order: header (search icon present) → Next class hero (the memorable moment) → today's remaining classes as a compact timeline → attendance, shown prominently only for subjects below target (otherwise one calm summary line) → latest notices (3) → upcoming assignment/exam strip. Delete shortcut tiles that duplicate the bottom tabs.
2. **Attendance.** Headline number = classes you can still miss overall. Subjects sorted by risk, each row: subject, percentage, "can miss N" or "attend next N". Search appears above 6 subjects. Marking present/absent happens in one tap from the row or a bottom sheet; haptic confirm; undo snackbar.
3. **Timetable.** Day chips with a "Today" jump; current slot highlighted, next slot labelled; empty-day state; week/day toggle; tablet shows a week grid.
4. **Notices.** Search + filter chips (All, Pinned, Unread, Official); date groups (Today, Yesterday, Earlier) with counts; unread dot; pinned block first; keep the container transform; tablet list-detail.
5. **Study — Notes vault.** Subject chips, search, sort (Recent, Subject), file-type icon, upload progress inline, offline-available badge. **Assignments:** segmented Today / Upcoming / Overdue / Done with counts. **Exams:** next exam countdown card, then schedule, then syllabus progress per subject.
6. **More hub, Settings, Profile.** Hub is already reworked (profile strip, search entry, tiles, grouped account card): extend the same pattern to Settings (grouped cards, in-screen search over settings, immediate effect) and Profile. Admin screens: adopt `HubGroupCard` rows and section headers; no layout rewrite beyond that.
7. **Onboarding.** Max 3 steps with a progress indicator; course, semester, section as large selectable chips; every step skippable or editable later; Google sign-in state clear.
8. **Community, Events and clubs, Lost and found, Directory.** Apply the findability rules above (search, filters, grouped lists, counts). Directory: pin emergency contacts first, one-tap call.

## Definition of done (each screen)
- `assembleDebug` and `lintDebug` pass; unit tests pass.
- Checked: light and dark, Hindi, font scale 1.3x, 360dp phone, 800dp tablet, animator scale off, offline (airplane mode), TalkBack.
- Before/after screenshots in the PR description. Update `DESIGN.md` for any new token or component and `.agent/SESSION_STATE.md` before stopping.

## Report format
For each screen: what changed (3 bullets), how a user now finds things faster (1 line), anything skipped and why. No marketing language.
