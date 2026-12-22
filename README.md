# CampusOne

CampusOne is a campus management application built independently by students for HNB Garhwal University (HNBGU), Birla and Chauras campuses. It is not an official university product. It provides a unified platform for academic resources, attendance tracking, timetables, notices, assignments, exams, syllabus tracking, campus events, clubs, lost & found, and campus directory services.

**Free Android app for HNBGU students** — attendance tracker, class timetable, official notices, notes & PYQ (previous year papers), exam dates, assignments and campus updates in one place. Works offline, in English and Hindi.

[![Download latest release](https://img.shields.io/github/v/release/vibhansh0406/HNBGU_app?label=Download%20latest%20APK&color=1E634B)](https://github.com/vibhansh0406/HNBGU_app/releases/latest)
[![Website](https://img.shields.io/badge/Website-campusonehnbgu.pages.dev-476C78)](https://campusonehnbgu.pages.dev/)
[![Platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/vibhansh0406/HNBGU_app/releases/latest)

- **Website:** https://campusonehnbgu.pages.dev/
- **Download CampusOne (free APK):** https://github.com/vibhansh0406/HNBGU_app/releases/latest
- **Join early access:** https://campusonehnbgu.pages.dev/early-access
- **Write a review:** https://campusonehnbgu.pages.dev/app-review
- **System status:** https://campusonehnbgu.pages.dev/status

CampusOne is an independent student project and is not affiliated with HNB Garhwal University.

## Core Features

`PRODUCT.md` defines the current product scope. Main-branch capabilities may be newer than the latest published APK. GPA/SGPA/CGPA tools and the Community feed are retired and must not be marketed or reintroduced; legacy code and archived records do not constitute active features.

### Student Features
- **Dashboard**: Personalized greeting, year/semester info, next class preview, attendance summary, today's schedule, announcements, upcoming deadlines
- **Attendance**: Overall and subject-level attendance with percentages, 4-week rhythm heatmap, attendance simulator, subject-level marking
- **Academic Calendar**: Monthly academic dates, holidays and exam schedules, scoped to the relevant programme when verified.
- **Timetable**: Today's view and weekly view with current/upcoming/completed class states, subject, timing, room details
- **Notices**: Institution-wide announcements with categories, priorities, pinned/official flags, search and filter
- **Notes & PYQ Vault**: Academic resource library with category/subject/semester filtering, search, offline download, upvoting, bookmarking
- **Assignments & Submissions**: Deadline tracking with pending/overdue/completed states, priority indicators, completion tracking
- **Exams & Syllabus**: Exam schedule with dates/venues/rooms, syllabus topic tracking with completion progress
- **Events & Clubs**: Verified campus events with RSVP, approved societies with follow/unfollow
- **Lost & Found**: Item reporting with category/location, claim requests with private contact protocol
- **Campus Directory**: University offices, faculty, and support contacts with search, category filtering, emergency contacts
- **Notifications**: Dedicated notifications page with unread/read states, time-based grouping
- **Profile & Settings**: Academic profile editing, language preference (English/Hindi), notification controls, light theme

### Academic intelligence
- Scheduled official HNBGU notice discovery, source-linked documents, duplicate suppression and audience-aware routing.
- Conditional multi-provider AI extraction with deterministic parsing and private Moderator review for uncertain results.
- Super Admin monitor telemetry and review assignments. Availability depends on source and provider health; delivery is not guaranteed in real time.

### Super Admin Features (Owner-only)
- **Overview Dashboard**: Live metrics from backend data (users, notices, resources, events, reports)
- **User Management**: View all users, search, filter by role/status, suspend/reactivate, role changes, audit trail
- **Role & Permission Management**: Capability matrix, pending role requests, approve/reject, backend-enforced RBAC
- **Academic Structure**: Subject and timetable management
- **Content Management**: Notice create/edit/publish, study resource management, moderation queue
- **Reports & Moderation**: Flagged content review, content reports, hide/restore/delete actions
- **Platform Settings**: Feature flags, registration settings, maintenance mode, announcement banner
- **Audit Logs**: Append-only record of all administrative actions
- **Analytics & Reporting**: 7-day trend charts from real backend data

## Technology Stack

- **Language**: Kotlin 2.0.20
- **UI**: Jetpack Compose, Material 3
- **Architecture**: MVVM with Hilt dependency injection
- **Local Database**: Room 2.6.1
- **Backend**: Supabase (REST + Auth, Row Level Security)
- **WorkManager**: Background sync
- **DataStore**: Preferences
- **Min SDK**: 26
- **Target/Compile SDK**: 35

## Build Instructions

### Prerequisites
- Android Studio or command-line Android SDK
- JDK 17
- Supabase project (for backend)
- Google OAuth credentials (for sign-in)

### Configuration
1. Copy `CampusOne/local.properties` template and fill in your values:
   ```
   supabase.url=YOUR_SUPABASE_URL
   supabase.anon.key=YOUR_SUPABASE_ANON_KEY
    google.oauth.client_id=YOUR_GOOGLE_CLIENT_ID
    google.oauth.web_client_id=YOUR_GOOGLE_WEB_CLIENT_ID
    google.oauth.callback_url=YOUR_SUPABASE_AUTH_CALLBACK_URL
    sdk.dir=/path/to/your/android/sdk
    ```

2. Add your Firebase config: copy `CampusOne/app/google-services.json.example` to `CampusOne/app/google-services.json` and fill in values from the Firebase console. This file is git-ignored; never commit it. For CI, store it as the GitHub Actions secret `GOOGLE_SERVICES_JSON_BASE64` (`base64 -w0 google-services.json`).

3. Apply Supabase schema migrations from `supabase/migrations/` to your Supabase project.

4. Build the debug APK:
   ```
   cd CampusOne
   ./gradlew assembleDebug
   ```

### Release Builds
Release builds use the permanent release keystore configured in GitHub Actions secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`). The release signing identity is fixed and must not be changed.

## Architecture

- **UI Layer**: Jetpack Compose screens with state hoisting, Navigation Compose
- **ViewModel Layer**: Hilt ViewModels with StateFlow UI state
- **Data Layer**: Repository pattern with Room (local) and Supabase Sync (remote)
- **Security**: Server-side role authorization via Supabase SECURITY DEFINER functions, RLS policies, append-only audit logs

## Public website and releases

- Website: https://campusonehnbgu.pages.dev/
- APK: https://github.com/vibhansh0406/HNBGU_app/releases/latest
- Studio: VEDA LAB. Android 8.0+ (API 26).
- Verify published release assets before announcing a version. Preview APKs are not public releases.

## License

MIT License. See LICENSE file for details.