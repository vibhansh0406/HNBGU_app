# AGENT PROMPT — CampusOne "Balanced Futurism" rollout

> Status: partly superseded. The background is now flat (`Modifier.c1ScreenBackground()`), liquid glass is bottom-bar only, and palette, pills and illustrations are solid. Keep the motion, tilt and illustration guidance below unless it names atmosphere or glass. Current rules live in `AGENTS.md` and `DESIGN.md`.

You are a senior Android/Compose engineer and motion designer. You CAN run Gradle. Foundation code was written without a compiler.
Read `AGENTS.md`, `DESIGN.md` (Balanced Futurism table), `PRODUCT.md`, `.agent/SESSION_STATE.md`. Do this together with the screen reworks in `AGENT_PROMPT.md` (1-8): that file says WHAT each screen contains, this file says HOW it looks and moves.

## Direction (locked, do not reinterpret)
Premium minimalism, light theme primary, dark as exact counterpart, brand unchanged (Evergreen, Manrope/Inter, C mark). Moderate spatial depth, solid surfaces; liquid glass only in the floating bottom bar. Futuristic but not overwhelming, expressive but not distracting, animated but performance-conscious. The app should feel like a living digital campus with a recognisable personality, not a generic student app and not a tech demo.

## Step 0 — Build gate
`./gradlew assembleDebug lintDebug testDebugUnitTest`. Fix errors in: `theme/Atmosphere.kt`, `motion/SpatialMotion.kt`, `components/C1Illustration.kt`, `C1BottomBar.kt` (floating glass), `C1CommandPalette.kt` (glass sheet), `HomeScreen.kt` (mood, tilt, parallax), the 9 other screens where `.c1Atmosphere()` replaced the flat background, plus earlier-phase files. Smallest fixes only. Commit `fix: build after futurism foundation`.
Then check visually on phone and tablet, light and dark: (1) atmosphere shows behind every screen, no flat gaps; (2) floating bar does not hide content or the last list item; (3) empty states animate gently and stop with "Remove animations"; (4) Home hero tilts without blocking taps or scrolling.

## Pillars: what to build, where, how
1. **Spatial UI / Z-axis.** Three layers only: atmosphere (back), solid content cards (mid, `C1Depth.Raised`), floating glass (front: bottom bar, sheets, palette, hero). Never stack two glass layers. No shadows beyond `C1Depth`.
2. **Liquid glass (selective).** `C1GlassSurface` for: bottom bar, bottom sheets and dialogs (`SHEET`), the next-class hero and exam-countdown hero (`RAISED` with `tint`), status pills. Everything with text input or long lists stays solid. Verify contrast >= 4.5:1 on glass in light and dark.
3. **Fluid animation.** Use `C1Springs` only. Page transitions are continuous: forward = shared-axis, back = predictive back already present. No linear/tween on moving things except opacity.
4. **Shared element transitions.** Use Compose 1.7 `SharedTransitionLayout` + `sharedBounds` for list-to-detail: Notices, Assignments, Notes, Events, Community posts. Card expands into the detail screen, same corner radius morph, content fades in after bounds settle. Fall back to fade-through when `LocalReducedMotion` is on or the API is unavailable.
5. **Morphing UI.** Bottom-bar pill (done), filter chip to active chip, FAB to sheet, attendance button state (Present, Absent, Cancelled) morphing colour and icon, search entry expanding to the command palette.
6. **Ambient visuals / reactive background.** Use `c1Atmosphere(mood, scroll)`. Drive `scroll` from each screen's `LazyListState` as Home does. Moods: Calm default; Alert when attendance is Warning or Critical; Focus when an exam is within 7 days; Success for ~2s after completing an action (marking attendance, submitting assignment) then back to Calm.
7. **Depth and parallax / spatial scrolling.** `c1ScrollParallax` on the first hero item of Home, Exams, Profile. Collapsing large titles already exist: keep them. Background drift comes from atmosphere. No parallax on rows.
8. **Micro-3D.** `c1Tilt()` on exactly one hero per screen (Home next-class card; Exams countdown card). Max 4 degrees. Never on list items.
9. **Motion typography.** `C1RollingNumber` for: attendance "classes you can miss", assignments pending, days to next exam, unread count. Headings that enter use `sessionEntrance` (max 3). No letter-by-letter animation.
10. **Physics interactions.** Swipe-to-act on assignment rows (complete / snooze) with spring-back and resistance beyond 40% width; pull-to-refresh with rubber-band; bottom sheets with momentum fling and snap points. Always haptic on threshold cross (`rememberC1Haptics`).
11. **Interactive illustrations.** `C1EmptyIllustration` is applied to all `C1EmptyState`s. Add context icons per screen (no new art assets). Add a first-run onboarding illustration with the same blob language, driven by step progress (blob rotation and colour).
12. **Spatial navigation.** Phones: floating glass bar (done). Tablets: `C1NavRail`, give it the same glass treatment and keep the pill morph. Destination change = continuous transition, no hard cuts.
13. **Dynamic components.** Components adapt to state: attendance card tints by health, assignment card shows urgency chip within 24 h, notice card shows unread dot and pinned badge, hero swaps content by class state (ongoing, up next, done).
14. **Intelligent dashboard (Home hierarchy by context).**
    - Class ongoing: hero = live class with remaining time; mood Focus.
    - No class now, class later today: hero = next class with countdown.
    - Evening or no classes: hero = tomorrow's first class plus a one-line "tomorrow" summary.
    - Attendance Warning/Critical: attendance block moves above the timeline; mood Alert.
    - Exam within 7 days: exam countdown strip first; mood Focus.
    - Assignment due within 24 h: deadline chip appears in header area.
    - All clear: calm summary, no alerts.
    Implement as one pure function `homeContext(uiState, now): HomeContext` with unit tests; Home renders from it.
15. **Tactile feedback.** `rememberC1Haptics`: tick on nav and chip change, confirm on success, reject on error. Nothing on scroll.
16. **Cinematic micro-interactions.** Success: drawn check mark (path trim) with ring pulse and haptic confirm, under 600 ms, then Success mood. Error: subtle horizontal shake. Upload progress: ring that morphs into a check.
17. **Organic shape language.** `C1BlobShape` for illustration backdrops and one decorative accent on the Home hero. Keep cards, buttons, inputs on `C1Radius`.

## Performance budget (hard)
- No `Modifier.blur`, `RenderEffect`, or backdrop blur anywhere on scrolling content.
- Max one tilt surface and one idle infinite animation per screen; idle loops only in empty states.
- Atmosphere is draw-phase only; do not read scroll state in composition.
- Every effect checks `LocalReducedMotion`.
- Run a Macrobenchmark or GPU profile on Home, Notices, Notes with 200 items: no sustained frame over 16 ms on a mid-range device profile. If a screen janks, remove the effect, not the feature.

## Definition of done
- Build, lint and unit tests pass. Light and dark both checked on 360dp phone and 800dp tablet; Hindi; font scale 1.3x; "Remove animations" on; offline.
- Before/after screenshots and a 10-second screen recording per reworked screen in the PR.
- `DESIGN.md` table updated if any rule changed; `.agent/SESSION_STATE.md` updated before stopping.

## Report format
Per screen: pillars applied (list), one line on what feels different, anything skipped and why (performance, contrast, accessibility). No marketing language.
