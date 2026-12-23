# CampusOne Android Audit — Findings

**Audited:** 2026-12-23  
**Scope:** `CampusOne/app/src/main/java/in/campusone/app/` (138 Kotlin files, 42,182 lines — full tree scanned, targeted files read in full), `CampusOne/app/src/main/res/values/strings.xml`, `CampusOne/app/src/main/res/values-hi/strings.xml`  
**Rules applied:** `DESIGN.md` (Evergreen Studio), `AGENTS.md`, `PRODUCT.md`, `.codex/skills/00-ROUTER.md`, `.codex/skills/00-campus-context.md`, `.codex/skills/11-unslop-polisher.md`, `.codex/skills/03-ui-ux-designer.md`, `.codex/skills/ext-android-rules.md`  
**Changes made:** none to production code. This is a static audit only.

**Method and limits**

- Read `SettingsScreen.kt`, `C1AppCommands.kt`, `C1CommandPalette.kt`, `MainActivity.kt`, `strings.xml` and `values-hi/strings.xml`, plus the UI/campus/admin/viewmodel files cited below.
- Tokenised every Kotlin string literal in the source tree, then manually checked the files reported here. Scanner "literal candidates" include some non-copy literals (format patterns, internal keys), so only `SettingsScreen.kt` counts are hand-curated; other counts are triage counts, not exact copy totals.
- `./gradlew :app:lintDebug`, `assembleDebug`, unit tests and device checks were **not run**: no Java/Android SDK/device is available in this sandbox (also recorded in `.agent/SESSION_STATE.md`). Findings are source-grounded, not CI or runtime results.
- The user-called `strings-hi.xml` is `CampusOne/app/src/main/res/values-hi/strings.xml`.

## Summary

| Area | Severity | Headline finding |
| --- | --- | --- |
| Settings screen — hardcoded copy | **High** | `SettingsScreen.kt` contains **80 user-facing literal occurrences (76 distinct strings)** vs only **15 `stringResource` calls**; only the dark-theme row and the web-links card are resource-backed. |
| Settings screen — role label | **Medium** | Line 173 renders `profile.role.name.replace("_", " ")` — raw uppercase enum text such as `STUDENT` / `MODERATOR`, not localised. |
| Settings screen — fixed row height | **High** | `SettingsActionRow` uses `.height(64.dp)` (line 562), affecting all **9** action rows; long Hindi subtitles / 1.3× font scale can clip. |
| Command palette | **Medium** | All `cmd_*` visible strings exist in en + hi, but the palette is missing a command for the fifth tab (`MORE`), does not search group labels, and has a dead `cmd_community` key. |
| Strings resources | **High** | **45** English keys are missing in `values-hi` (**17 referenced** at runtime, including 4 URLs, plus 28 unused); **144** keys are unused in both locales; `hub_role_sub` in Hindi still mentions retired Teacher and Club Admin roles. |
| Cross-app hardcoded UI | **High** | Active `FlagshipCampusScreens.kt` (Campus overview, Events & Clubs, Lost & Found, Directory) has **0** resource lookups and 92 literal candidates; `AppGateScreens.kt` hardcodes bilingual copy with a private `tr(en, hi)` helper; several other screens/ViewModels are partially or fully hardcoded. |

**What is already good and should be preserved:** Settings follows the Evergreen Studio component hierarchy (`LazyColumn` + `c1ScreenBackground()`, `C1SurfaceCard`, `C1SectionHeader`, `C1Spacing`, theme colors, no gradients/glass), all 15 plurals exist in both locales, there are zero duplicate keys, zero placeholder mismatches, zero plural-quantity mismatches, all 18 `cmd_*` keys exist in both locales, and the command palette's visible titles/groups already use `stringResource`. `HomeScreen.kt` and `AttendanceHubScreen.kt` are resource-driven; their only literal candidates are date-format patterns.

---

## 1. Settings Screen Issues

### 1.1 Hardcoded user-facing strings — 80 literal occurrences

`SettingsScreen.kt` has 98 string literals in total; after excluding data keys (`announcement`, `notice`, `exam`, `assignment`, `study_material`, `class`, `event`, `en`, `hi`, section codes `A/B/C`), the URL, MIME type and `_`, **80 are user-facing literal occurrences (76 distinct strings)**. Only **15 `stringResource` calls** exist, covering dark theme (`settings_dark_theme`, `settings_dark_theme_summary`) and the web card (`settings_web_*`, `url_*`).

| Region (lines) | Count | Hardcoded copy found | Suggested resource keys |
| --- | --- | --- | --- |
| Header & profile card (135–190) | 5 | `Settings`; `Make CampusOne work the way you do.`; `CampusOne student`; `Account details unavailable`; `Edit academic profile` | `settings_title`, `settings_subtitle`, `settings_student_fallback`, `settings_account_unavailable`, `settings_edit_profile` |
| Appearance / language (205–207) | 4 | `Language`; `App language`; `English`; `हिन्दी` | `settings_language_title`, `settings_language_subtitle`, `settings_language_english`, `settings_language_hindi` (endonyms; may be `translatable="false"`) |
| Notifications header (215–216) | 3 | `Notifications`; `Choose which updates reach this device`; `Control the updates CampusOne sends to this device` | `settings_notifications_title`, `settings_notifications_subtitle`; drop line 216 or give it distinct actionable copy |
| Notification switches + pop-up row (221–244) | 16 | `All notifications` / `Master switch for CampusOne notifications`; `College announcements` / `University-wide updates`; `Section notices` / `Updates from your class and faculty`; `Examination updates` / `Exam schedules and changes`; `Assignment updates` / `New assignments and deadlines`; `Study material` / `New notes and resource uploads`; `Pop-up notifications are enabled` / `Enable pop-up notifications`; `Android allows CampusOne alerts. Set each channel to Alerting for heads-up banners.`; `Android is blocking CampusOne alerts on this device. Open system settings to allow them.` | `settings_notif_<name>_title` / `_subtitle` for the six switches; `settings_popup_enabled_title`, `settings_popup_enabled_subtitle`, `settings_popup_blocked_title`, `settings_popup_blocked_subtitle` |
| Academic reminders header (259–260) | 3 | `Academic reminders`; `Helpful reminders generated on your device`; `Local reminders generated on this device` | `settings_reminders_title`, `settings_reminders_subtitle`; drop line 260 or rewrite to add new information |
| Reminder switches (265–274) | 8 | `Upcoming classes` / `Remind me before a scheduled class`; `Assignment deadlines` / `Reminders for pending work`; `Exams` / `Reminders before examinations`; `Campus events` / `Reminders for events you joined` | `settings_reminder_classes_title` / `_subtitle`; `settings_reminder_assignments_*`; `settings_reminder_exams_*`; `settings_reminder_events_*` |
| App updates (279–291) | 5 | `App updates`; `Get the verified Android installer from the official release page`; `Download latest CampusOne version`; `Open the official GitHub Releases page. Install only the signed APK asset.`; `Open CampusOne releases` (chooser title) | `settings_updates_title`, `settings_updates_subtitle`, `settings_update_download_title`, `settings_update_download_subtitle`, `settings_update_chooser_title` |
| Web section (296–327) | 0 | All copy uses `stringResource(R.string.settings_web_*)`; the only gap is the four `url_*` keys missing in hi (see §3.2) | Reuse existing keys; mark URLs `translatable="false"` |
| Privacy & support (329–345) | 11 | `Privacy & support`; `Get help and understand your data`; `Send feedback`; `Share feedback using an app on your device`; `CampusOne feedback`; share-body fragments `CampusOne `, ` (`, `)\n\nFeedback:\n`; `Send feedback` (chooser title); `Privacy policy`; `How CampusOne handles your information` | `settings_support_title`, `settings_support_subtitle`, `settings_feedback_title`, `settings_feedback_subtitle`, `settings_feedback_subject`, `settings_feedback_body` (format placeholders for version name/code), `settings_feedback_chooser`, `settings_privacy_title`, `settings_privacy_subtitle` |
| Account (348–351) | 4 | `Account`; `Manage access to this device`; `Sign out`; `Sign out of this device` | `settings_account_title`, `settings_account_subtitle`, `settings_signout_title`, `settings_signout_subtitle` |
| Footer (358–360) | 3 | `CampusOne`; `Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})`; `Made for your campus` | reuse `app_name`; add `settings_version_format` (`Version %1$s (%2$d)`); `settings_footer_tagline` |
| Edit profile dialog (371–436) | 13 | `Edit academic profile`; `Your changes are saved to your HNBGU account and restored on your next install.`; `Full name`; `Campus`; `Course`; `Semester`; `Semester $it`; `Section`; `Section A`; `Section B`; `Section C`; `Save changes`; `Cancel` | reuse `settings_edit_profile`, `profile_save`, `profile_name`, `profile_college`, `profile_course`, `profile_semester`, `profile_section`, `action_cancel` (all exist in en + hi); add `settings_edit_saved_hint`, `settings_semester_option` (`%1$d`), `settings_section_a/b/c` |
| Sign-out dialog (444–450) | 4 | `Sign out?`; `You can sign in again at any time. Your campus data remains linked to your account.`; `Sign out`; `Cancel` | `settings_signout_dialog_title`, `settings_signout_dialog_message`, `settings_signout_confirm`, `action_cancel` (or reuse `hub_sign_out_dialog_*` once those are added to hi) |
| Dropdown helper (477) | 1 | `Change` | `settings_change` |

All line numbers refer to `CampusOne/app/src/main/java/in/campusone/app/ui/screens/SettingsScreen.kt`.

Additional detail:

- `SettingsActionRow` chooser title at line 291 and `Intent.createChooser` title at line 342, feedback subject/body at lines 339–340, and dialog copy at lines 444–450 all use literals in non-visual code paths. These still need string resources/format arguments.
- `build.gradle`-style version interpolation inside a literal (line 359) is not translatable and order is fixed; use a format resource so Hindi can reorder words around `%1$s` and `%2$d`.
- Copy redundancy: line 215's subtitle and line 216's helper say nearly the same thing ("Choose which updates reach this device" / "Control the updates CampusOne sends to this device"); the same happens at lines 259–260 ("Helpful reminders generated on your device" / "Local reminders generated on this device"). Keep one subtitle and use the second line only if it adds actionable detail.

### 1.2 Role label is a raw enum

`SettingsScreen.kt:173`:

```kotlin
Text(
    profile.role.name.replace("_", " "),
    style = MaterialTheme.typography.labelMedium,
    ...
)
```

`UserRole` (`domain/model/CoreModels.kt:6-7`) has `ADMIN, MODERATOR, CR, STUDENT` (no underscores), so the profile card shows uppercase English tokens (`STUDENT`, `MODERATOR`, `CR`, `ADMIN`). That breaks sentence case, Hindi localisation and the "no hard-coded user-facing text" rule.

Existing localized role labels already exist in both locales: `role_student`, `role_cr`, `role_moderator`, `role_admin`. Map explicitly with `when (profile.role)` (see §4), or add `settings_role_*` keys if the Settings wording should differ from onboarding wording.

### 1.3 `SettingsActionRow` fixed 64dp height

`SettingsScreen.kt:552-574`:

```kotlin
Row(
    modifier = Modifier
        .fillMaxWidth()
        .height(64.dp)                 // line 562 — fixed
        .clickable(onClick = onClick)
        .padding(horizontal = C1Spacing.xs),
    ...
) {
    Icon(icon, contentDescription = null, ...)
    Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, ...)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, ...)
    }
}
```

- **Affected calls (9):** pop-up notifications (line 239), download update (282), the four web rows (303, 309, 315, 321), Send feedback (332), Privacy policy (345), Sign out (351).
- **Why it fails:** `bodyLarge` is 16sp/24sp and `bodySmall` is 13sp/19sp (`DESIGN.md`). Two lines at 1.3× font scale are already close to 64dp; any wrapped Hindi title/subtitle (for example the web hints at lines 305/311/317/323) exceeds the Row's fixed height and is clipped/overlapped because the texts have no `maxLines` constraint and the Row cannot grow.
- **Fix:** use `heightIn(min = 64.dp)` with vertical padding; let the Row grow with content. Keep the 64dp minimum so the touch target remains comfortably above the 48dp rule. See §4 for the snippet and verification steps.
- No other fixed-height row exists in `SettingsScreen.kt`; the other `height()` calls are spacers.

### 1.4 Other Settings observations

- `openWebLink()` (lines 542–549) catches every failure with `runCatching` and gives no feedback if no browser can open the URL. Either document that silent failure is intentional or show a localized inline error/snackbar.
- `androidx.compose.foundation.layout.PaddingValues(...)` is written as a fully qualified name eight times (lines 148, 196, 220, 264, 281, 302, 331, 350) instead of importing `PaddingValues`. Housekeeping only.
- Settings already complies with `DESIGN.md` colour/depth rules: no hex colours, no gradients, no glass, cards and section headers use `C1SurfaceCard` / `C1SectionHeader`, and spacing uses `C1Spacing`. No visual redesign is needed.

---

## 2. Command Palette Issues

### 2.1 What is already localized

- `C1CommandPalette.kt` has **no hardcoded user-visible copy**; its only string literal is the animation label `"commandRow"`.
- `C1AppCommands.kt` uses `stringResource` for all 14 command titles and all 4 groups. All **18 `cmd_*` keys exist in both `values/strings.xml` and `values-hi/strings.xml`** (`cmd_open`, `cmd_placeholder`, `cmd_empty`, four `cmd_group_*`, ten command title keys, plus unused `cmd_community`).
- The palette lists student destinations only; no admin/super-admin routes are present, matching `AGENTS.md`.

### 2.2 Missing command for the fifth tab (`MORE`)

- `BottomNavTab` has five tabs including `MORE` at ordinal 4 (`ui/navigation/CampusDestination.kt:4-6`).
- `MainActivity.kt:601-607` builds five navigation destinations, the fifth being `nav_more` with `Icons.Filled.MenuBook`.
- `c1GlobalShortcuts` handles `Ctrl+1..5` via `digits = [One, Two, Three, Four, Five]` (`C1CommandPalette.kt:287, 298-301`).
- `rememberAppCommands()` only adds four tab commands — `tab_home`, `tab_attendance`, `tab_timetable`, `tab_notices` (`C1AppCommands.kt:40-43`) — with `key(1)` … `key(4)`. There is **no `tab_more` command** and `key(5)` is never used.

**Impact:** the palette cannot jump to the "Hub & Campus" tab root, and rail shortcut labels stop at `Ctrl+4` even though `Ctrl+5` works.

**Fix:** add a `tab_more` command using the existing localized `nav_more` title (present in en + hi) or a new `cmd_more` key, with `Icons.Filled.MenuBook`, `key(5)` and `{ onTab(4) }`. See §4.

### 2.3 Group labels are shown but not searchable

`C1CommandPalette.kt:87-96`:

```kotlin
val title = c.title.lowercase()
val hay = title + " " + c.keywords.lowercase()
if (!tokens.all { hay.contains(it) }) null
```

`C1CommandPalette.kt:266-271` displays `command.shortcut ?: command.group` on the right, so users see "Study", "Campus", "Account" and "Go to" as visible labels, but `filterCommands` never searches `c.group`.

| Query | Current results | Missing results the user would expect |
| --- | --- | --- |
| `study` | Only `more_notes` (because its keywords contain "study") | `more_assignments`, `more_exams` — both are in the "Study" group |
| `campus` | Only `more_directory` (title contains "Campus directory") | `more_events`, `more_lostfound` — both are in the "Campus" group |
| `account` | Only `more_profile` (keyword contains "account") | `more_notifications`, `more_settings`, `more_privacy` — all in the "Account" group |

**Fix:** include the group label in the haystack:

```kotlin
val hay = title + " " + c.group.lowercase() + " " + c.keywords.lowercase()
```

Because `c.group` is already `stringResource(cmd_group_*)`, this also makes Hindi group labels searchable without new resources.

### 2.4 Hardcoded `keywords` and shortcut labels

- `C1AppCommands.kt:40-53` contains **14 hardcoded English keyword strings** (e.g. `"dashboard today next class"`, `"bunk present absent percentage safe"`, `"language hindi reminders"`). Per `AGENTS.md` and `DESIGN.md`, English synonyms in `keywords` are deliberate so Hindi titles remain searchable with English terms; these are search metadata, not visible copy. They do not need to move to `strings.xml`, but the coverage is sparse and inconsistent: for example `more_events` has `"club fest meetup"` (no "campus"), `more_directory` has `"hod phone contact helpline proctor"` (no "faculty"), and no command has "hub"/"more" keywords. Expand aliases as search metadata rather than translating them.
- `C1AppCommands.kt:38`: `fun key(n: Int) = if (showShortcuts) "Ctrl+$n" else null` creates a visible shortcut label with a literal. Move the format to a resource (e.g. `cmd_shortcut_ctrl` = `Ctrl+%1$d`, `translatable="false"`) or keep it explicitly documented as a non-localized shortcut notation.
- `MainActivity.kt:796` passes `showShortcuts = railMode`. Global shortcuts in `c1GlobalShortcuts` are active regardless of window size, so a phone with a hardware keyboard can use `Ctrl+1..5` but never sees shortcut labels in the palette. Decide whether shortcut hints should be shown on any hardware-keyboard device; this is a consistency issue, not a missing translation.

### 2.5 Dead `cmd_community` resource

- `cmd_community` exists in `values/strings.xml` (line 441) and `values-hi/strings.xml` (line 387), but **no command uses it** (`C1AppCommands.kt` has no community entry).
- The community feed is discontinued: `StudyAndCampusScreens.kt:279-284` redirects `MoreSubScreen.COMMUNITY` to the hub with a comment saying not to reopen it; `PRODUCT.md:68` declares GPA and Community/social feed retired.
- **Fix:** delete `cmd_community` from both locale files. Do not add a Community command just to use the string.

### 2.6 Other palette notes

- When `showShortcuts` is true, `C1CommandPalette` shows `command.shortcut ?: command.group`. Because tab commands get `Ctrl+1..4` (and should get `Ctrl+5`), their group label "Go to" is replaced by the shortcut label; that is intended.
- Accessibility: the search `TextField` relies on `placeholder` only, with no explicit semantics label/title for the dialog. Adding a localized content description or heading for the palette/search field (both locales) would improve TalkBack; not a slop issue, minor enhancement.

---

## 3. Strings Resource Gaps

### 3.1 Parity snapshot

Files:

- `CampusOne/app/src/main/res/values/strings.xml` — **739 `<string>` keys**, 15 `<plurals>` entries
- `CampusOne/app/src/main/res/values-hi/strings.xml` — **694 `<string>` keys**, 15 `<plurals>` entries

| Check | Result |
| --- | --- |
| Duplicate keys | 0 in either file |
| Keys only in hi | 0 |
| Keys in en missing in hi | **45** (17 referenced in code/XML, 4 of those are URLs; 28 are unused in code) |
| Placeholder mismatches (`%1$s` vs `%1$d`, ordering, etc.) | 0 |
| Plurals missing in hi | 0 (all 15 present; quantities match) |
| Identical en/hi values | 3 — all numeric-only formats: `att2_target_value` (`%1$d%%`), `att2_time_range` (`%1$s–%2$s`), `home_attendance_percent` (`%1$.1f%%`) |

The translation base is otherwise healthy: no placeholder drift, no missing plurals and no English text left identical in Hindi except numeric formats. The problem is missing keys and hardcoded Kotlin strings bypassing the resource files.

### 3.2 Missing in `values-hi` but referenced at runtime (17 keys)

These display English fallback text in Hindi locale until added to `values-hi/strings.xml`.

**13 localizable keys:**

| Key | English value | Used at |
| --- | --- | --- |
| `attendance_on_edge` | On the edge | `AttendanceHubScreen.kt:417` |
| `splash_veda_attribution` | Developed by VEDA Labs | `BrandScreens.kt:92` |
| `hub_greeting_default` | Welcome to CampusOne | `StudyAndCampusScreens.kt:361, 386` |
| `hub_account` | Account | `StudyAndCampusScreens.kt:463` |
| `hub_settings_title` | Settings | `StudyAndCampusScreens.kt:474` |
| `hub_settings_subtitle` | App preferences and language | `StudyAndCampusScreens.kt:475` |
| `hub_sign_out_title` | Sign Out | `StudyAndCampusScreens.kt:485` |
| `hub_administration_title` | Administration | `StudyAndCampusScreens.kt:498` |
| `hub_role_requests_title` | Role Requests | `StudyAndCampusScreens.kt:540` |
| `hub_request_role_title` | Request a Role | `StudyAndCampusScreens.kt:547` |
| `hub_sign_out_dialog_title` | Sign Out | `StudyAndCampusScreens.kt:613` |
| `hub_sign_out_dialog_confirm` | Sign Out | `StudyAndCampusScreens.kt:615` |
| `hub_sign_out_dialog_message` | You will be signed out of Google and Supabase on this device. Your profile data is kept safely on the server. | `StudyAndCampusScreens.kt:624` |

Most of these are the More hub's Account section, Administration heading, role-request section and sign-out dialog. In Hindi locale those labels currently render in English. The `hub_sign_out_dialog_*` keys can serve the Settings sign-out dialog as well once localized.

**4 URL keys (locale-neutral):**

`url_official_website`, `url_early_access_form`, `url_app_review_form`, `url_system_status` — used at `SettingsScreen.kt:298-301`. None has `translatable="false"` in `values/strings.xml`. URLs should not require Hindi copies; mark them `translatable="false"` in the default file (or add identical entries) so `MissingTranslation` lint stops flagging them. They currently fall back to default values correctly at runtime.

### 3.3 Missing in `values-hi` and unused in code (28 keys)

These are not referenced by any Kotlin/XML lookup, so translating them is not urgent; either delete them from `values/strings.xml` (and don't add to hi) or translate them if a planned feature needs them.

| Group | Keys |
| --- | --- |
| Sign-in | `sign_in_subtitle` |
| Old hub copy (14) | `hub_quick_actions`, `hub_timetable_sub`, `hub_attendance_sub`, `hub_community_events`, `hub_campus_resources`, `hub_up_next`, `hub_next_class`, `hub_tap_view_timetable`, `hub_attendance_title`, `hub_overall_attendance`, `hub_todays_schedule`, `hub_todays_classes`, `hub_announcements`, `hub_no_announcements` |
| General | `action_refresh` |
| Admin timetable (5) | `admin_timetable_upload`, `admin_timetable_history`, `admin_timetable_template_hint`, `admin_timetable_no_imports`, `admin_timetable_no_imports_hint` |
| Attendance (6) | `attendance_overall_card`, `attendance_present`, `attendance_absent`, `attendance_cancelled`, `attendance_safe`, `attendance_recover` |
| Notices | `notices_sync_error` |

### 3.4 Dead string resources in both locales

A static reference scan (all `R.string.*` / `R.plurals.*` in Kotlin plus `@string/*` / `@plurals/*` in XML; no `getIdentifier` / reflective lookup exists in the source) finds:

- **144 keys present in both en and hi but never referenced**.
- **28 keys present only in en and never referenced** (the table in §3.3).
- Total: **172 unused English string keys**, **144 unused Hindi string keys**.

Largest dead-key groups (both locales):

| Prefix | Unused count | Example keys |
| --- | --- | --- |
| `hub_` | 20 | `hub_resources_sub`, `hub_assignments_sub`, `hub_exams_sub`, `hub_community_sub`, `hub_moderator_panel` |
| `timetable_` | 13 | `timetable_today`, `timetable_weekly`, `timetable_empty_hint`, `timetable_publish` related keys |
| `home_` | 12 | `home_upcoming_deadlines`, `home_exam_countdown`, `home_at_a_glance`, `home_quick_actions` |
| `attendance_` | 10 | `attendance_overall`, `attendance_history`, `attendance_below_target`, `attendance_cancelled_short` |
| `profile_` / `select_` / `qa_` | 6 / 5 / 5 | `profile_private_note`, `select_role`, `qa_notes_desc` |
| Other | 73 | `tab_events_feed`, `tab_clubs_directory`, `rsvp_going`, `onboarding_cr_teacher_access`, `cmd_community`, `more_campus_community`, `community_posts_count`, `hub_campus_life`, `language_toggle`, etc. |

Notes:

- Many dead keys describe old UI or retired modules (`community_posts_count`, `tab_events_feed`, `cmd_community`, `more_campus_community`, `hub_community_sub`, `hub_campus_life`). Prune or archive them deliberately; do not translate dead keys into Hindi first.
- Confirm with Android lint's `UnusedResources` once Gradle is available; this scan covers static references only.

### 3.5 Hindi translation mismatch with retired roles

`hub_role_sub` is used at `StudyAndCampusScreens.kt:548` as the subtitle of the student "Request a Role" card.

| Locale | Line | Value |
| --- | --- | --- |
| `values/strings.xml` | 345 | `CR and Moderator access — reviewed by the Admin` |
| `values-hi/strings.xml` | 320 | `CR, शिक्षक, मॉडरेशनर या क्लब एडमिन पहुँच — एडमिन द्वारा समीक्षित` |

The Hindi text says "CR, **Teacher**, Moderator or **Club Admin** access — reviewed by the Admin". `PRODUCT.md:68` and `AGENTS.md` retire Teacher and Club Admin roles and say never to advertise or restore them; the English string correctly limits this to CR and Moderator. Update the Hindi string to match the English and the current role model, for example:

```xml
<string name="hub_role_sub">CR और मॉडरेटर एक्सेस — एडमिन द्वारा समीक्षित</string>
```

Related wording check: `empty_notices_hint` (English: "Announcements from your CR, faculty and the university will appear here.") is rendered in Hindi as "आपके CR, शिक्षक और विश्वविद्यालय की सूचनाएं यहां दिखाई देंगी।" "शिक्षक" is the ordinary word for faculty/teacher and is not a role claim here, but review it if copy policy treats any "teacher" mention as a retired-role reference. No other Hindi values mention retired roles or GPA/Community beyond the dead keys listed above.

### 3.6 Cross-app hardcoded string hotspots (active UI files)

`SettingsScreen.kt` is not the only offender. The full Kotlin scan found literal candidates in 81 files (many are logs, keys, SQL, sample directory data or date patterns). The following UI files are the meaningful ones; counts are scanner triage counts unless noted.

| File | Literal candidates | `stringResource` calls | Findings / examples | Priority |
| --- | --- | --- | --- | --- |
| `ui/screens/FlagshipCampusScreens.kt` | 92 | **0** (`pluralStringResource`: 0) | Entire active Campus module is hardcoded English: `Campus & Community` (line 110), `Birla & Chauras campus life and utilities` (112), `Your campus, connected` (123), `Events & Societies` (140), `Open items` (134), `No verified campus activity yet` (143), `Lost & Found` (155/458), `Campus Directory` (167/652), event/lost-found/directory empty states and form labels. Screens are reachable from `StudyAndCampusScreens.kt:313-353` and render English in Hindi locale. | **P1** |
| `ui/screens/AppGateScreens.kt` | 44 | **0** | Private `tr(en, hi)` helper (`lines 48-51`) selects strings via `LocalConfiguration.current.locales[0].language == "hi"` without resources. Hardcoded bilingual copy for Update required/available, Downloading/Install/Continue installation, maintenance, paused feature and download controls (e.g. lines 171-190, 206-254, 296-317). Active through `MainActivity.kt:313`. | **P1** |
| `ui/screens/StudyAndCampusScreens.kt` | 127 | 85 (+6 plural) | Mixed. The `moduleTitle` / `moduleSubtitle` `when` map has hardcoded English titles at lines 633-669 (`Notes & PYQ Vault`, `Assignments`, `Exams & Syllabus`, `Settings`, `Privacy & Security`, `Moderator Access` … `HNBGU Monitor Terminal`; `moduleSubtitle` at 667-669). Notes/Assignments/Exams/Privacy UI has many literals, e.g. lines 979-1069, 1171-1172, 1456-1632, 1919-2089, 2413-2630. `Super Admin` literal at line 510. | **P1** |
| `ui/screens/OnboardingScreen.kt` | 20 | 14 | Partially localized. Hardcoded titles/labels: `Verify your campus identity.` / subtitle (223-224), `Student name` / `Enter your full name` (235-236), `Google account email` / `name@example.com` (244-245), `Enter a valid email address.` (248), campus subtitles (256), `Choose your programme` (276), step-2 title/subtitle (312-313), `Programme not selected` (319), `Section $section` (346), role notes (355, 375, 384). Active at `MainActivity.kt:526`. | P1 |
| `ui/screens/NoticePdfViewer.kt` | 15 | **0** | PDF viewer errors/controls hardcoded: `PDF document is no longer available` (73), `This PDF contains no pages` (75), `Unable to open the selected destination` (125), `Download PDF` (199), `Could not open PDF: …` (207), `This PDF has no readable pages.` (275), `Previous page` / `Next page` (307/310). | P1 |
| `ui/screens/NoticeBoardScreen.kt` | 11 | 65 | Mostly localized, but upload/attachment strings remain hardcoded: `The attachment is not a readable image` (775), `The image could not be decoded` (786), `Attachment upload failed` (863), `Audience: Your assigned academic section` (896), `Uploading...` / `Upload PDF` / `Upload Image` (937), `Attachment uploaded (…)` (955), `Official source: ` (571). | P2 |
| `ui/components/AudienceTargetingSelector.kt` | 20 | **0** | Shared student/staff-facing selector hardcodes `Who should receive this?` (36), `All semesters` (58/161), `Semester $it` (59/162), `All sections` (90/177), `Section A/B/C` (91/178), `Entire HNBGU` (120), `All campuses` (130), `All courses` (145). | P2 |
| `ui/screens/admin/ModeratorPanelScreen.kt` | 71 | **0** | Role-gated staff screen; all labels/empty states/forms hardcoded (`Admin Portal` 143, `Content Management` 187, `No notices yet` 206, `Release notice` 231, etc.). | P2 |
| `ui/screens/admin/AdminTimetableScreen.kt` | 34 | **0** | Staff-only timetable ops hardcoded (`Timetable Management` 134, `Course Scope` 157, `Upload CSV` 181, `Import History` 208, etc.). | P2 |
| `ui/screens/admin/SuperAdminSections.kt`, `SuperAdminMonitorTerminalScreen.kt`, `AdminUsersScreen.kt`, `AdminNoticesScreen.kt`, `AdminExamsScreen.kt`, `AdminEventsScreen.kt`, others | 184, 97, 26, 19, 12, 11, … | 21, 15, 0, 0, 0, 0, … | Large admin backlog; role-gated, lower priority than student screens, but still violates the both-locales rule. | P2 |
| `MainActivity.kt` | 8 (4 UI + 4 log) | 12 | Hardcoded Toasts: profile save failed (191), sign-in failed (211), Google sign-in failed (223), installer open failure (383: `Android could not open the installer. Please retry the update.`). Lines 380/396 and 264/267 are logs (not user-facing). | P2 |
| `ui/viewmodel/CoreViewModel.kt` (+ `AdminViewModel.kt`, `StudyAndCampusViewModel.kt`, `ModeratorViewModel.kt`, `CommunityViewModel.kt`) | 16 / 93 / 34 / 14 / 21 | 0 in ViewModels | Snackbar/event messages are hardcoded strings, e.g. `CoreViewModel.kt` lines 341, 350, 358-360, 474, 482, 499, 505 (`Could not save profile…`, `Role request sent…`), `AdminViewModel.kt` lines 360-488. These bypass resource/localisation even though the composable UI is localized. | P2 |

**Legacy/dormant note:** `FlagshipGpaScreen.kt` (59 literal candidates, 0 resource calls), `CampusLifeScreens.kt` (48, 0 resource calls) and the old `CommunityScreens.kt` are not referenced from the active navigation paths in the current tree (community redirects away at `StudyAndCampusScreens.kt:279-284`; GPA and Community are retired in `PRODUCT.md:68`). Verify reachability before spending localisation effort; if they are truly unreachable, leave them out of active polish and consider removing them in a separate retirement change.

**Active screens that are already resource-driven:** `HomeScreen.kt` (34 `stringResource` calls; the 4 literal candidates are date formats `EEE, d MMM`, `d MMM`), `AttendanceHubScreen.kt` (70 + 5 plural; only 1 date format candidate), `TimetableScreen.kt` (46 + 2 plural; candidates are date/format patterns) and most of `NoticeBoardScreen.kt`. Use these as migration patterns.

---

## 4. Recommended Fixes

### Priorities

| Priority | File(s) | Issue | Fix | Done when |
| --- | --- | --- | --- | --- |
| **P0** | `SettingsScreen.kt:552-574` (line 562) | `SettingsActionRow` fixed `.height(64.dp)`; 9 rows can clip in Hindi / 1.3× font scale | Replace with `heightIn(min = 64.dp)` + vertical padding; import `heightIn` (snippet below). | All 9 action rows wrap cleanly at 1.3× font scale, 360dp and in Hindi; touch target ≥48dp. |
| **P0** | `SettingsScreen.kt:173` | Raw enum role label (`STUDENT`, `MODERATOR`…) | Map `profile.role` to localized role resources (`role_student`, `role_cr`, `role_moderator`, `role_admin`), or add `settings_role_*` if wording differs (snippet below). | Role label is sentence case and Hindi-localized. |
| **P0** | `values-hi/strings.xml` | 13 referenced localizable keys missing; 4 URL keys lack `translatable="false"`; `hub_role_sub` hi mentions retired Teacher/Club Admin roles | Add the 13 missing Hindi translations; mark the 4 `url_*` keys `translatable="false"` in `values/strings.xml`; rewrite hi `hub_role_sub` to match en and current roles. | `MissingTranslation` clean; More hub Account/Administration/Role request/Sign out and splash/attendance labels show Hindi. |
| **P0** | `SettingsScreen.kt` (whole file) | 80 user-facing hardcoded literals vs 15 resource calls | Extract all literals to `settings_*` keys in both locales; reuse existing `action_cancel`, `profile_save`, `profile_name/college/course/semester/section`, `app_name`; use format resources for version, semester and feedback body. | Zero user-facing literals remain in `SettingsScreen.kt`; en + hi both compile and render. |
| **P0** | `C1AppCommands.kt`, `C1CommandPalette.kt` | Missing `tab_more` command; group labels not searchable; dead `cmd_community`; hardcoded `Ctrl+$n` label | Add `tab_more` (`nav_more`, `key(5)`, `onTab(4)`, `MenuBook` icon); include `c.group` in `filterCommands`; remove `cmd_community` from both locales; move shortcut format to a resource or document exception. | Palette lists 15 commands; `Ctrl+5` label appears in rail mode; searches for `study`, `campus`, `account` return all group members; no dead `cmd_community`. |
| **P1** | `FlagshipCampusScreens.kt` | 0 resource lookups; 92 hardcoded literal candidates across all four active student Campus screens | Migrate every visible string to `campus_*` / reuse existing `cmd_*` / `events_clubs` keys in en + hi; keep the existing layouts and data bindings unchanged. | No user-facing literals remain; Campus screens render Hindi at `hi` locale. |
| **P1** | `AppGateScreens.kt:48-51` and copy throughout | Private `tr(en, hi)` helper hardcodes bilingual copy for update/maintenance/paused screens | Delete `tr`; move all 44 strings to en + hi resources (`update_*`, `maintenance_*`, `feature_paused_*`); pass format args through resources. | `AppGateScreens.kt` has zero user-facing literals; Hindi/English strings come from `strings.xml` / `values-hi`. |
| **P1** | `StudyAndCampusScreens.kt:632-670` and Notes/Assignments/Exams/Privacy sections | `moduleTitle`/`moduleSubtitle` and many screen strings hardcoded despite 85 resource calls nearby | Route titles through `stringResource` (reuse `notes_pyq`, `assignments_title`, `cmd_exams`, `hub_settings_title` once added to hi, `privacy_policy`); extract Notes/Assignments/Exams/Privacy copy to resources; include the `Super Admin` literal (510). | All student More sub-screen titles and bodies localize; no English-only titles in Hindi locale. |
| **P1** | `OnboardingScreen.kt` | 20 mixed hardcoded literals (titles, field labels/placeholders, campus subtitles, role notes) | Move the literals listed in §3.6 to `onboarding_*` resources in both locales; reuse existing `onboarding_*` keys where copy matches. | Onboarding fully localized. |
| **P1** | `NoticePdfViewer.kt`, `NoticeBoardScreen.kt:571,775-955`, `AudienceTargetingSelector.kt` | Hardcoded PDF viewer controls/errors, upload/attachment strings, audience selector labels | Extract to `notice_pdf_*`, `notice_upload_*`, `audience_*` keys in both locales; keep format placeholders for page counts and zoom. | No user-facing literals in these components/flows. |
| **P1** | `MainActivity.kt:191,211,223,383` and ViewModels (`CoreViewModel.kt`, `AdminViewModel.kt`, etc.) | Hardcoded user-facing Toast/snackbar/event messages | Replace with string resource IDs resolved in the UI layer (or localized error keys passed to UI); keep raw exception details out of user copy or format them as supporting detail. | No hardcoded user-facing messages in these paths. |
| **P2** | `values/strings.xml`, `values-hi/strings.xml` | 144 keys unused in both locales + 28 unused en-only keys (172 total in en) | After a lint `UnusedResources` run, remove dead keys in one cleanup commit; delete retired-feature keys (`cmd_community`, `more_campus_community`, `community_posts_*`, `tab_events_feed`, old hub/attendance keys) rather than translating them. Keep the 3 identical numeric formats and all used keys. | Resource counts drop; no `UnusedResources`/`MissingTranslation` warnings for edited files. |
| **P2** | `ui/screens/admin/*` (`ModeratorPanelScreen.kt` 0 resources, `AdminTimetableScreen.kt` 0, `SuperAdminSections.kt`, `SuperAdminMonitorTerminalScreen.kt`, …) | Large staff-facing hardcoded English backlog | Localize per screen in small commits, starting with strings visible during routine moderation; reuse `cmd_group_*` / `admin_*` keys where possible. | Staff screens localize without changing permissions or layout. |
| **P2** | Legacy `FlagshipGpaScreen.kt`, `CampusLifeScreens.kt`, `CommunityScreens.kt` | Hardcoded/dormant screens; GPA and Community retired | Verify reachability; if unreachable, do not localize; keep them out of navigation and consider a separate retirement cleanup. Never advertise retired features. | No dead/retired screen is reachable or advertised. |
| **P2** | `SettingsScreen.kt` lines 215-216, 259-260; `openWebLink` lines 542-549; FQCN `PaddingValues` | Duplicate helper copy; silent web-link failure; repeated fully qualified `PaddingValues` | Remove/rewrite duplicate subtitles; show localized error if a browser cannot open; import `PaddingValues`. | Cleaner copy/layout; link failure has feedback if desired. |

### Suggested code shapes

**1) `SettingsActionRow` — grow with content while keeping the 64dp minimum**

```kotlin
Row(
    modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .clickable(onClick = onClick)
        .padding(horizontal = C1Spacing.xs, vertical = C1Spacing.sm),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
) {
    Icon(icon, contentDescription = null, tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary)
    Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
```

Add `import androidx.compose.foundation.layout.heightIn`; keep `height` only for the existing spacers. Do not add `maxLines` caps that would hide long Hindi subtitles.

**2) Settings role label — explicit localized mapping**

```kotlin
val roleLabel = when (profile.role) {
    UserRole.STUDENT -> stringResource(R.string.role_student)
    UserRole.CR -> stringResource(R.string.role_cr)
    UserRole.MODERATOR -> stringResource(R.string.role_moderator)
    UserRole.ADMIN -> stringResource(R.string.role_admin)
}
Text(
    roleLabel,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onPrimaryContainer
)
```

If Settings should say "Moderator" rather than "Department Moderator", add `settings_role_*` labels in both locales rather than reusing onboarding wording. Add `UserRole` import (`domain.model.UserRole`).

**3) Command palette — searchable group + missing `tab_more`**

In `C1CommandPalette.kt`:

```kotlin
val title = c.title.lowercase()
val hay = title + " " + c.group.lowercase() + " " + c.keywords.lowercase()
```

In `C1AppCommands.kt`, after the `tab_notices` command (add `Icons.Filled.MenuBook` import; icon matches `MainActivity.kt:606`):

```kotlin
C1Command(
    "tab_more", stringResource(R.string.nav_more), go, Icons.Filled.MenuBook,
    "hub more campus study account", key(5)
) { onTab(4) },
```

`nav_more` already exists in en + hi ("Hub & Campus" / "अध्ययन व कैम्पस"); if a clearer command label is wanted, add `cmd_more` in both locales instead. `onTab(4)` maps to `BottomNavTab.MORE`; verify the More hub opens in its hub state, not a stale sub-screen.

**4) URL resources — locale-neutral**

```xml
<!-- values/strings.xml -->
<string name="url_official_website" translatable="false">https://campusonehnbgu.pages.dev/</string>
<string name="url_early_access_form" translatable="false">https://campusonehnbgu.pages.dev/early-access</string>
<string name="url_app_review_form" translatable="false">https://campusonehnbgu.pages.dev/app-review</string>
<string name="url_system_status" translatable="false">https://campusonehnbgu.pages.dev/status</string>
```

Then add the 13 missing localizable keys from §3.2 to `values-hi/strings.xml` with natural Hindi (not transliterated English where a standard Hindi term exists). For `hub_role_sub` use:

```xml
<!-- values-hi/strings.xml -->
<string name="hub_role_sub">CR और मॉडरेटर एक्सेस — एडमिन द्वारा समीक्षित</string>
```

**5) Settings resource extraction pattern**

```xml
<!-- values/strings.xml -->
<string name="settings_title">Settings</string>
<string name="settings_subtitle">Make CampusOne work the way you do.</string>
<string name="settings_edit_profile">Edit academic profile</string>
<string name="settings_change">Change</string>
<string name="settings_version_format">Version %1$s (%2$d)</string>
<string name="settings_semester_option">Semester %1$d</string>
<string name="settings_feedback_body">CampusOne %1$s (%2$d)\n\nFeedback:\n</string>
```

Mirror each key in `values-hi/strings.xml`. In Compose use `stringResource(R.string.settings_version_format, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)` etc., and `stringResource(R.string.settings_semester_option, it)` instead of interpolating `"Semester $it"` in Kotlin. Keep `BuildConfig` version values as format arguments, not inside the resource value.

### Verification checklist (after fixes, in an environment with Android SDK/Java)

1. `cd CampusOne && ./gradlew :app:lintDebug` — target zero `MissingTranslation`, zero new `UnusedResources`; also `./gradlew :app:assembleDebug` and existing unit tests.
2. `./gradlew :app:testDebugUnitTest` (no unit-test requirement for pure string moves, but run before merge).
3. Manual matrix per `AGENTS.md` / `DESIGN.md`:
   - Language: English and हिंदी.
   - Theme: light and dark (Settings + More hub + Campus + update gate).
   - Font scale: 1.0× and 1.3× at 360dp phone; tablet 800dp for the rail palette.
   - Settings: scroll all sections, open Edit profile dialog (all four dropdowns), open Sign out dialog, check pop-up notification row and all 9 `SettingsActionRow`s; verify no clipped/overlapping text at 1.3× in Hindi.
   - Command palette: open via header icon, rail search entry, `Ctrl+K` and `Ctrl+/`; run `Ctrl+1..5`; search `study`, `campus`, `account` and a Hindi group term; verify `tab_more` opens Hub & Campus.
   - TalkBack: role label reads localized role; row actions read title+subtitle; palette rows read title, shortcut/group.
4. Since this environment has no Android SDK/device (same limitation as the baseline audit), report these fixes as **unverified until CI/device QA**; do not claim a build passed from this sandbox.

### Process notes

- Per `AGENTS.md`: add every new key to **both** `values/strings.xml` and `values-hi/strings.xml`; keep copy sentence case, practical and student-first; one concern per commit. Do not change `applicationId`, signing identity, permissions, or role gates as part of string work.
- `DESIGN.md` tokens/components/motion are unchanged by these fixes; no `DESIGN.md` update is needed for string extraction or `heightIn`. If a new reusable component or spacing token is introduced, update `DESIGN.md` as required.
- This audit wrote only `unslop-ui/android-audit-findings.md`; no Android, resource or website production files were modified.

---

*Audit prepared in the Evergreen Studio / Unslop review context. Unslop by Damir Sokolovsky ([@heydamir](https://x.com/heydamir)), CC BY 4.0.*
