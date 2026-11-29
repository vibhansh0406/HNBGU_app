# CampusOne UI/UX upgrade: agent guide

Target: `CampusOne/` Android app (Kotlin 2.0.20, Compose BOM 2024.11.00, Material3 1.4.0-alpha04, min SDK 26).
Scope: UI layer only. Do not touch `data/`, `domain/`, `di/`, `service/`, `worker/`, `widget/`, `supabase/`.

> **Status: this code has NOT been compiled.** It was written against the uploaded sources without an Android SDK.
> After each phase run `./gradlew assembleDebug`, fix import or signature issues, and commit.
> If a Compose API differs in BOM 2024.11 (e.g. an opt-in annotation), fix locally; do not change the design.

All paths below are relative to `CampusOne/app/src/main/java/in/campusone/app/`.
The `code/` folder in this package mirrors that layout under `ui/`.

---

## 1. What is wrong today (verified in the code)

| # | Finding | Where |
|---|---------|-------|
| 1 | Google sign-in cancel/fail leaves the button disabled forever: `isSigningIn` is set to true and never reset | `MainActivity.kt` lines ~353, 429 |
| 2 | Sign-in logo tile uses `primaryContainer` + tinted mark; DESIGN.md says white C on fixed Evergreen in both themes | `MainActivity.kt` `SignInScreen` |
| 3 | Attendance ring never animates on first appearance (`animateFloatAsState` starts at its target); stroke is also centred on the canvas edge so it bleeds out by half its width | `ui/components/AttendanceRing.kt` |
| 4 | Header bell badge is square (`.background()` before `.clip()`), and `unreadCount` is only passed from the More hub, never from Home or Attendance | `FlagshipDesignComponents.kt` ~L194, `HomeScreen.kt`, `FlagshipAttendanceScreen` |
| 5 | More hub is an `if (activeScreen == X) { ...; return }` chain: every sub-screen is a hard cut with no transition | `StudyAndCampusScreens.kt` L271-1150 |
| 6 | Almost no motion outside Home/Attendance/Onboarding (grep: 0 animation calls in Notices, Timetable, Community, Settings, all admin screens) | `ui/screens/**` |
| 7 | Home repeats itself: hero "Later today" list duplicates `TodaySchedulePreview` directly below it | `HomeScreen.kt` `NextClassCard` |
| 8 | Quick-action tiles each run a fade+slide entrance every time the Home tab is entered (generic "AI template" motion) | `HomeScreen.kt` `QuickActionTile` |
| 9 | Two parallel card/header systems (`C1SurfaceCard` vs `FlagshipCard`); only the first has press feedback | `C1Components.kt`, `FlagshipDesignComponents.kt` |
| 10 | `C1SurfaceCard` merges descendants for every card, including non-clickable ones with buttons inside; TalkBack can collapse them into one node | `C1Components.kt` L595 |
| 11 | `C1Button` loading spinner uses `onPrimaryContainer` on Evergreen (low contrast) | `C1Components.kt` ~L1425 |
| 12 | Two skeletons, each with its own infinite transition and a hard-coded 400px gradient: out of sync, wrong scale | `C1Skeleton`, `C1LoadingSkeleton` |
| 13 | Tracked-out ALL-CAPS labels used as eyebrows ("UP NEXT", "ONGOING NOW", "ACADEMIC WORKSPACE", "NEXT DEADLINE", "SYLLABUS COMPLETION") | `strings.xml`, `StudyAndCampusScreens.kt` L1021-1023, 2006, 2010, 2501 |
| 14 | Hard-coded English in `FlagshipAttendanceScreen` ("Attendance", "Overall attendance", "Safe zone", "Required: ...") while the app ships Hindi | `FlagshipDesignComponents.kt` L380+ |
| 15 | "More" tab uses a MenuBook icon (reads as "library") | `MainActivity.kt` bottom bar |
| 16 | Fonts: `Font(R.font.x_variable, weight)` and no ExtraBold entry although `FontWeight.ExtraBold` is used. **Verify on device** whether headings look flat; the pinned version in `C1Fonts.kt` is safe either way | `C1DesignSystem.kt` L499-511 |

---

## 2. Design direction (keep it this narrow)

**Identity:** one signature motif, the **Garhwal ridgeline** (HNBGU sits in the Himalayan foothills). It appears on the splash, sign-in and Home hero only. Everything else stays calm, neutral and Evergreen.

**One orchestrated moment per surface:**
- App open: ridges rise, mark springs in, attribution fades.
- Home: header, hero, attendance card enter once per session (`sessionEntrance`), never again on tab return.

**Motion that answers the user:** press scale, bottom-bar pill travel, ring fill, countdown roll, attendance haptics, screen transitions.

**Not allowed:** fade-slide on every list row or card, idle loops (except the live dot while a class is ongoing), bounce on text, parallax everywhere.

**Radius hierarchy** (use existing tokens): hero 24dp (`C1Radius.xl`), cards 16dp, controls 12dp, chips pill.
**Copy:** sentence case, no tracked-out caps. "Up next", "Ongoing now", "Academic workspace".

---

## 3. Execution order

Do the phases in order. Commit after each. Build must pass before the next.

### Phase 0: foundation

**0.1 Copy new files** (create folders if missing):

| From (`code/`) | To |
|---|---|
| `ui/motion/Motion.kt` | `ui/motion/Motion.kt` |
| `ui/motion/MotionModifiers.kt` | `ui/motion/MotionModifiers.kt` |
| `ui/motion/ScreenTransitions.kt` | `ui/motion/ScreenTransitions.kt` |
| `ui/theme/C1Fonts.kt` | `ui/theme/C1Fonts.kt` |
| `ui/components/AttendanceRing.kt` | **overwrite** `ui/components/AttendanceRing.kt` |
| `ui/components/C1BottomBar.kt` | `ui/components/C1BottomBar.kt` |
| `ui/components/RidgeBackdrop.kt` | `ui/components/RidgeBackdrop.kt` |
| `ui/screens/HomeHero.kt` | `ui/screens/HomeHero.kt` |
| `ui/screens/BrandScreens.kt` | `ui/screens/BrandScreens.kt` |

**0.2 Fonts.** In `ui/theme/C1DesignSystem.kt` delete the two blocks `val CampusOneDisplayFamily = FontFamily(...)` and `val CampusOneTextFamily = FontFamily(...)` (around lines 499-511) and any imports that become unused. The same names now live in `C1Fonts.kt`.

**0.3 Reduced motion.** In `ui/theme/Theme.kt`, inside `CampusOneTheme`, add one line to the `CompositionLocalProvider(...)` list:

```kotlin
LocalReducedMotion provides rememberReducedMotion(),
```
Imports: `in.campusone.app.ui.motion.LocalReducedMotion`, `in.campusone.app.ui.motion.rememberReducedMotion`.

**0.4 Build.** Fix any import errors. The ring now takes an optional `targetPercentage`; existing callers still compile.

---

### Phase 1: app shell (`MainActivity.kt`)

**1.1 Bottom bar.** Replace the whole `bottomBar = { Column { HorizontalDivider ... NavigationBar { ... } } }` block with:

```kotlin
bottomBar = {
    val destinations = listOf(
        C1NavDestination(Icons.Default.Home, Icons.Outlined.Home, stringResource(R.string.nav_home)),
        C1NavDestination(Icons.Default.CheckCircle, Icons.Outlined.CheckCircle, stringResource(R.string.nav_attendance)),
        C1NavDestination(Icons.Default.Schedule, Icons.Outlined.Schedule, stringResource(R.string.nav_timetable)),
        C1NavDestination(Icons.Default.Campaign, Icons.Outlined.Campaign, stringResource(R.string.nav_notices), coreState.unreadNoticeCount),
        C1NavDestination(Icons.Filled.GridView, Icons.Outlined.GridView, stringResource(R.string.nav_more), unreadNotifications)
    )
    C1BottomBar(
        destinations = destinations,
        selectedIndex = currentTab.ordinal,
        onSelect = { currentTab = BottomNavTab.entries[it] }
    )
}
```
Imports: `C1BottomBar`, `C1NavDestination`, `androidx.compose.material.icons.filled.GridView`, `androidx.compose.material.icons.outlined.GridView`. Enum order (HOME, ATTENDANCE, TIMETABLE, NOTICES, MORE) matches. After this, `C1NavItem` and the `MenuBook` icon imports are unused in this file.

**1.2 Tab transition.** Replace the whole `transitionSpec = { ... }` of the `AnimatedContent(targetState = currentTab ...)` with:

```kotlin
transitionSpec = fadeThrough<BottomNavTab>(),
```
Import `in.campusone.app.ui.motion.fadeThrough`. Remove now-unused `slideInHorizontally`, `spring`, `C1Motion` imports if nothing else uses them.

**1.3 Splash to root crossfade.** In `setContent`, replace:

```kotlin
if (showSplash) { SplashScreen() } else { CampusOneRoot(...) }
```
with:
```kotlin
AnimatedContent(
    targetState = showSplash,
    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
    label = "splashToRoot"
) { splash ->
    if (splash) BrandSplash() else CampusOneRoot( /* same arguments as before */ )
}
```
Change `delay(800)` to `delay(900)`. Imports: `BrandSplash`, `fadeIn`, `fadeOut`, `tween`, `togetherWith`.

**1.4 Sign-in screen + bug fix.**
- In `CampusOneRoot`, replace `SignInScreen(onGoogleSignIn = ..., isSigningIn = ...)` with `BrandSignIn(onGoogleSignIn = ..., isSigningIn = ...)` (same parameters).
- **Fix the stuck button.** Move the flag to the Activity so the launcher callback can clear it:
  1. In `MainActivity` add `private var signInInFlight by mutableStateOf(false)`.
  2. `val onGoogleSignIn = { signInInFlight = true; googleSignInLauncher.launch(authManager.getSignInIntent()) }`
  3. At the **top** of the `registerForActivityResult` callback body add `signInInFlight = false` only for the failure/cancel branches: when `result.data == null`, when `task.isSuccessful` is false, and when `authManager.signInWithGoogle(...)` returns failure. Leave it true while the Supabase call is running on success.
  4. Pass `isSigningIn = signInInFlight` into `CampusOneRoot` (new parameter) and delete the local `isSigningIn` state and its guard in `CampusOneRoot`.
- Delete the old `SignInScreen` and `SplashScreen` composables once unused.

**1.5 Build and run.** Check: splash animates once, sign-in button re-enables after cancelling the Google picker, pill slides between tabs, no layout overlap with the gesture bar.

---

### Phase 2: Home (`ui/screens/HomeScreen.kt`)

**2.1 Hero.** In `HomeScreen`, replace the `NextClassCard(uiState = uiState, onOpenTimetable = onOpenTimetable)` call with `NextClassHero(uiState = uiState, onOpenTimetable = onOpenTimetable)`. Delete the private `NextClassCard` composable (lines ~229-408) and `dayShort` only if nothing else in the file uses it (the "Campus buzz"/"Today schedule" code may).

**2.2 One entrance moment.** Wrap only the first three `item {}` contents:

```kotlin
item(key = "header") { Box(Modifier.sessionEntrance("home.header", 0)) { HomeHeader(uiState) } }
item(key = "hero")   { Box(Modifier.sessionEntrance("home.hero", 1))   { NextClassHero(uiState, onOpenTimetable) } }
item(key = "att")    { Box(Modifier.sessionEntrance("home.att", 2))    { AttendanceSummaryCard(uiState.overallInsight, onOpenAttendance) } }
```
Give every other `item` a stable `key = "..."` string. No entrance on the rest.

**2.3 Remove tile entrance.** In `QuickActionTile` delete `var entered`, the `LaunchedEffect`, and the `AnimatedVisibility` wrapper; keep only the `C1SurfaceCard` inside. (Press feedback already exists.)

**2.4 Bell badge.**
- Add `unreadNotifications: Int = 0` to `HomeScreen` and pass it to `FlagshipAppHeader(unreadCount = unreadNotifications)`.
- In `MainActivity` pass `unreadNotifications = unreadNotifications` to `HomeScreen`. Do the same for `FlagshipAttendanceScreen` (add the same parameter, forward to its header).
- In `FlagshipAppHeader` (`FlagshipDesignComponents.kt` ~L194) fix modifier order:

```kotlin
Modifier
    .align(Alignment.TopEnd)
    .padding(4.dp)
    .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
    .clip(CircleShape)
    .background(MaterialTheme.colorScheme.error),
```
and wrap the `if (unreadCount > 0) { Box ... }` in `AnimatedVisibility(visible = unreadCount > 0, enter = scaleIn(spring(dampingRatio = 0.45f)) + fadeIn(), exit = scaleOut() + fadeOut())`. Centre the text with `contentAlignment = Alignment.Center`.

**2.5 Attendance card.** Where `AnimatedAttendanceRing(...)` is called for the overall percentage, pass `targetPercentage = uiState.profile.targetAttendancePct` so the required threshold shows as a notch.

---

### Phase 3: component fixes (`ui/components/C1Components.kt`)

**3.1 Card semantics.** In `C1SurfaceCard`:
```kotlin
val base = modifier.fillMaxWidth().let { if (onClick != null) it.semantics(mergeDescendants = true) {} else it }
```

**3.2 One card system.** Make `FlagshipCard` (in `FlagshipDesignComponents.kt`) a thin wrapper so it gets press feedback:
```kotlin
@Composable
fun FlagshipCard(
    modifier: Modifier = Modifier,
    containerColor: Color = componentColors.cardBackground,
    contentPadding: PaddingValues = PaddingValues(C1Spacing.lg),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) = C1SurfaceCard(
    modifier = modifier,
    onClick = onClick,
    contentPadding = contentPadding,
    containerColor = containerColor,
    content = content
)
```
Do this only after 3.1 (otherwise non-clickable cards would start merging semantics).

**3.3 Press animation.** In `C1SurfaceCard`, `C1Button`, replace the `tween(fastMillis)` scale animation with `animationSpec = C1Springs.press()` so the release rebounds.

**3.4 Button spinner contrast.** In `C1Button` loading branch:
```kotlin
color = when (intent) {
    C1ButtonIntent.PRIMARY -> Color.White
    C1ButtonIntent.DANGER -> MaterialTheme.colorScheme.onErrorContainer
    else -> MaterialTheme.colorScheme.primary
}
```

**3.5 Skeletons.** Replace the body of both `C1Skeleton` and `C1LoadingSkeleton` with:
```kotlin
Box(modifier = modifier.shimmer(shape))
```
Delete their local infinite transitions and gradient code. Import `in.campusone.app.ui.motion.shimmer`.

---

### Phase 4: More hub transitions (`StudyAndCampusScreens.kt`)

The hub is an early-`return` chain, so it cannot be wrapped as-is. Mechanical refactor:

1. Rename the existing `MoreHubScreen` to `private fun MoreHubBody(...)`. Add two parameters at the top: `activeScreen: MoreSubScreen, onNavigate: (MoreSubScreen) -> Unit`.
2. Delete `var activeScreen by rememberSaveable { mutableStateOf(MoreSubScreen.HUB) }` inside it.
3. Replace every `activeScreen = X` with `onNavigate(X)` (grep the function; includes `screenParent[activeScreen] ?: MoreSubScreen.HUB`). Keep `rememberSaveable` dialog flags (`showRoleRequest`, etc.) where they are.
4. Move the deep-link `LaunchedEffect(deepLink)`, `LaunchedEffect(focusPostId)` and the `BackHandler` to the new outer function (they must run once, not per transition instance). The `BackHandler` calls `onNavigate`.
5. Add the new public `MoreHubScreen` with the **original signature**:

```kotlin
@Composable
fun MoreHubScreen(/* original parameters unchanged */) {
    var activeScreen by rememberSaveable { mutableStateOf(MoreSubScreen.HUB) }
    LaunchedEffect(deepLink) { if (deepLink != null) { activeScreen = deepLink; onDeepLinkConsumed() } }
    LaunchedEffect(focusPostId) {
        if (focusPostId != null) {
            activeScreen = MoreSubScreen.COMMUNITY
            communityViewModel.openPost(focusPostId)
            onFocusPostConsumed()
        }
    }
    BackHandler(enabled = activeScreen != MoreSubScreen.HUB) {
        activeScreen = screenParent[activeScreen] ?: MoreSubScreen.HUB
    }
    AnimatedContent(
        targetState = activeScreen,
        transitionSpec = sharedAxisX { from, to ->
            to != MoreSubScreen.HUB && screenParent[from] != to
        },
        label = "moreHub"
    ) { screen ->
        MoreHubBody(
            activeScreen = screen,
            onNavigate = { activeScreen = it },
            /* pass through every original parameter */
        )
    }
}
```
6. Test: open each sub-screen, back via system back and via the in-screen back arrow, deep link from a notification, rotate the device mid-transition, sign out from the hub.

If a sub-screen misbehaves because two instances compose during the transition, tell the user which one; do not drop the transition silently.

---

### Phase 5: lists, copy, strings

**5.1 List placement motion.** In every `LazyColumn` of data rows (Notices, Assignments, Notes, Community feed, Directory, admin lists):
```kotlin
items(list, key = { it.id }) { row -> RowContent(row, Modifier.animateItem()) }
```
`animateItem()` (foundation 1.7) animates insert, remove and reorder. No entrance animation on rows.

**5.2 Copy.**
- `res/values/strings.xml`: `next_class_badge` "Up next", `ongoing_class_badge` "Ongoing now". (Hindi file already fine.)
- `StudyAndCampusScreens.kt` L1021-1023: "Academic workspace", "Account and preferences", "Campus operations".
- L2006, 2010, 2501: sentence case, remove `letterSpacing = 0.8.sp` ("Next deadline", "Upcoming", "Syllabus completion").
- Move the hard-coded strings in `FlagshipAttendanceScreen` ("Attendance", "Overall attendance", "Safe zone", "Recovery needed", "Tracking", "Required:", "classes attended") into `strings.xml` and `values-hi/strings.xml`.

**5.3 Attendance marking feedback.** Where a mark is saved (`onMarkAttendance`), call `rememberC1Haptics().confirm()` instead of raw `HapticFeedbackType` calls; use `.tick()` for the future-class steppers.

---

### Phase 6 (optional, only after 0-5 ship)

- Predictive back: `android:enableOnBackInvokedCallback="true"` in the manifest, then `PredictiveBackHandler` in `MoreHubScreen` driving scale/translation from progress.
- Collapsing large titles on Notices/Timetable (scale + alpha in `graphicsLayer`, driven by `LazyListState`).
- Shared-element transition notice card to detail (`SharedTransitionLayout`, experimental in this BOM).

---

## 4. Acceptance checklist

- [ ] `./gradlew assembleDebug` passes; `lintDebug` has no new errors.
- [ ] Cold start: ridges rise, mark springs, crossfade into sign-in or Home; no flash of wrong colours.
- [ ] Cancel the Google picker: button is usable again.
- [ ] Home: header/hero/attendance enter once; switching tabs and back shows content instantly.
- [ ] Hero shows live dot only while a class is ongoing; day strip marker matches the clock; countdown rolls each minute.
- [ ] Ring fills from 0 on first view, shows the target notch, number never overshoots.
- [ ] Bottom bar: single pill travels, haptic tick on change, badge pops in, TalkBack announces "Tab, selected".
- [ ] More hub: forward and back transitions, deep links from notifications still open the right screen.
- [ ] Settings, Developer options, Animator duration scale = off: no infinite loops, everything still correct.
- [ ] Dark and light themes, font scale 1.3x, 360dp wide phone, Hindi locale: no clipping or overlap.
- [ ] No jank on a mid-range device (profile Home scroll; the ridge is drawn once per size, the shimmer reads state in draw only).

## 5. Add to DESIGN.md (Motion section)

- Springs: spatial (0.8 damping), snappy, effects (no bounce), press (0.55). Defined in `ui/motion/Motion.kt`.
- Tabs fade through; hierarchy uses shared axis X.
- One orchestrated entrance per surface, once per session (`sessionEntrance`).
- Idle loops only for live state (ongoing class dot). Reduced-motion switches them off.
- Ridgeline motif: splash, sign-in, Home hero only.
