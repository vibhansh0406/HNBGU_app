# AGENTS.md — CampusOne (HNBGU) instructions for coding agents

Read `PRODUCT.md` (who/why) and `DESIGN.md` (tokens, motion, depth) before touching UI. Both are the source of truth.

## Hard constraints
- Native Android: Kotlin, Compose, Hilt, Room, WorkManager, DataStore. minSdk 26, target/compile 35.
- `applicationId` `in.campusone.app` and the signing identity are permanent. Never change them.
- Free tiers only. No paid APIs, no secrets in the client, no card-gated services.
- Offline-first: every screen must work from Room cache. Network failure is a normal state, not an exception.
- Gradle cannot run in the agent sandbox. CI (GitHub Actions) is the build check. Keep edits small, import-complete, and reviewable; say plainly what is unverified.
- Never expose admin, moderator or super-admin routes to students. Role gates stay in the existing checks. The command palette lists student destinations only.

## UI rules
- Colours: `MaterialTheme.colorScheme`, `extendedColors`, `componentColors` only. No screen-local hex for theme roles. Evergreen `#1E634B` is brand/primary action; sage/teal/amber are foreground or semantic accents, not decoration.
- Spacing 4/8/12/16/20/24/32 via `C1Spacing`. Radii via `C1Radius`. Page margins via `C1Spacing.pagePadding(windowSize)`.
- Depth: use `C1Depth` / `Modifier.c1Depth(shape, depth)`. Flat = rows inside cards, Raised = resting cards (default in `C1SurfaceCard`), Floating = palette, menus, hero. Do not stack shadows, do not nest cards.
- Motion: `C1Springs`, `pressScale`, `sessionEntrance` (max 3 per screen), `shimmer` skeletons. No per-card fade-slide cascades, no idle loops. Respect `LocalReducedMotion`.
- States: every data screen has loading (`C1Skeleton*` when geometry is known), empty (`C1EmptyState` with a next action), and error (`C1ErrorState` with retry). Reuse them; do not hand-roll.
- Adaptive: phones (<600dp) use `C1BottomBar`; 600dp and up use `C1NavRail`. Layout decisions read `LocalWindowSize`, never device names. Touch targets >= 48dp.
- Strings: add to `values/strings.xml` AND `values-hi/strings.xml`. No hard-coded user-facing text. Sentence case.
- Copy: practical and student-first. No filler ("Welcome to the amazing…"), no emoji decoration, no fake stats, no implied HNBGU endorsement.

## Unslop checklist (run before every UI commit)
1. Does each new element carry information, or is it decoration? Remove decoration.
2. One memorable moment per screen; everything else quiet.
3. No gradient washes, no identical-card grids with equal weight, no ALL-CAPS eyebrow labels, no `→` appended to buttons.
4. Check light + dark, Hindi, font scale 1.3x, 360dp phone, 800dp tablet.
5. TalkBack: tabs announce "selected", icon-only buttons have content descriptions.

## Command palette contract
- `LocalOpenCommandPalette` is provided once in `CampusOneRoot`. Screens read it; they never own a palette.
- Add a destination by adding a `C1Command` in `C1AppCommands.kt` plus en + hi strings. Put English synonyms in `keywords` so Hindi UI stays searchable.
- Shortcuts (hardware keyboard): Ctrl+K or Ctrl+/ opens, Ctrl+1..5 switch tabs, arrows/Enter/Esc inside the palette.

## Workflow
- One concern per commit, imperative message (`ui: depth tiers for cards`).
- Update `DESIGN.md` when a token, component or motion rule changes. Update `.agent/SESSION_STATE.md` when pausing mid-task.
- Do not redo work listed as done in `.agent/SESSION_STATE.md`.

## Balanced Futurism rules (see DESIGN.md for the table)
- Every full screen root uses `Modifier.c1Atmosphere(...)`, never a flat `background(colorScheme.background)`.
- Glass is selective: nav, sheets, palette, one hero per screen, pills. Rows and forms stay solid.
- One tilt surface and one idle animation per screen at most. Respect `LocalReducedMotion`. No blur on scrolling content.
- Light is primary; always verify the dark counterpart before finishing.
