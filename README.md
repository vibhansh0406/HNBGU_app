# CampusOne

**CampusOne is a free, offline-first Android campus companion for students of Hemwati Nandan Bahuguna Garhwal University (HNBGU)**, currently focused on the Birla and Chauras campuses. It brings attendance tracking, timetable, notices, notes & PYQ (previous year papers), exams, assignments, campus events, clubs, Lost & Found and a campus directory into one app — in English and Hindi.

CampusOne is an independent student project by **VEDA LAB**. It is **not affiliated with, endorsed by, or an official product of HNB Garhwal University**.

[![Download latest APK](https://img.shields.io/github/v/release/vibhansh0406/HNBGU_app?label=Download%20latest%20APK&color=1E634B)](https://github.com/vibhansh0406/HNBGU_app/releases/latest)
[![Website](https://img.shields.io/badge/Website-campusonehnbgu.pages.dev-476C78)](https://campusonehnbgu.pages.dev/)
[![Instagram](https://img.shields.io/badge/Instagram-%40campus.0ne-E4405F?logo=instagram&logoColor=white)](https://www.instagram.com/campus.0ne/)
[![License: MIT](https://img.shields.io/badge/License-MIT-1E634B)](LICENSE)

- **Website:** https://campusonehnbgu.pages.dev/
- **Download APK:** https://github.com/vibhansh0406/HNBGU_app/releases/latest
- **Instagram:** https://www.instagram.com/campus.0ne/ (`@campus.0ne`)
- **Support & content reports:** campusone.service@gmail.com
- **Write a review:** https://campusonehnbgu.pages.dev/app-review
- **Early access:** https://campusonehnbgu.pages.dev/early-access
- **System status:** https://campusonehnbgu.pages.dev/status

## Features

CampusOne is built for patchy campus connectivity: core screens read from an on-device Room cache, and network sync happens when a connection is available. `PRODUCT.md` defines the current product scope; main-branch code may be newer than the latest published APK.

### For students

- **Home dashboard** — next class, attendance summary, today's schedule, notices and upcoming deadlines.
- **Attendance tracker** — subject-wise check-in, a target attendance percentage with "can miss / attend next to recover" guidance, subject history, a last-4-weeks rhythm grid and a what-if planner.
- **Timetable** — daily and weekly schedule with current, upcoming and completed class states, next-class widget support and reminders.
- **Academic calendar** — month and agenda views for academic dates, holidays and exams, scoped to your programme when official data is available.
- **Notices** — section-scoped and university-wide notices with categories, search, attachments, official source links, read state and on-device Hindi translation.
- **Notes & PYQ vault** — study resources filtered by subject, semester and category, with in-app PDF viewing, offline bookmarks/downloads, upvotes and PDF uploads for authorized CRs, moderators and admins.
- **Assignments** — personal deadlines and tasks with notes, due dates, reminders and completion tracking, plus shared section assignments. Assignments are for planning only; there is **no submission or file-upload feature**.
- **Exams & syllabus** — exam schedule and syllabus topic tracking with completion progress.
- **Events & Clubs** — campus events with RSVP, and approved clubs and societies you can follow.
- **Lost & Found** — report lost or found items and send claim requests.
- **Campus Directory** — searchable university offices, faculty and support contacts with category filters and emergency contacts.
- **Notifications** — an in-app inbox with read/unread state, filters and date grouping; push delivery through Firebase Cloud Messaging for eligible recipients.
- **Profile & Settings** — academic profile editing, English/Hindi language preference, notification controls, app links, support email and privacy information.

### For CRs, moderators and admins

- **Roles** — `STUDENT`, `CR`, `MODERATOR`, `ADMIN` and `SUPER_ADMIN`. CRs publish permitted content within their assigned section; moderators and admins manage wider audiences and review reports; Super Admin controls are owner-only. Teacher and Club Admin roles are not supported.
- **Server-side authorization** — permissions are enforced in Supabase with Row Level Security and `SECURITY DEFINER` database functions. Hiding a screen in the client is never treated as authorization.
- **Official notice discovery** — scheduled discovery from HNBGU sources with source-linked documents, duplicate suppression, deterministic parsing and conditional AI extraction. Uncertain results go to private moderator review. Availability depends on the source and provider health; this is **not a guaranteed real-time service**.

### Not included

GPA/SGPA/CGPA calculators and grade planners, the Community/social feed, and Teacher and Club Admin roles are retired and are not supported. Legacy code, tables or tests that still exist for compatibility do not represent active features. Only the Birla and Chauras campuses are currently in scope; affiliated colleges and the BGR/SRT campuses are not supported.

## Install

1. Download the latest signed APK from [GitHub Releases](https://github.com/vibhansh0406/HNBGU_app/releases/latest).
2. Check the published SHA-256 checksum and manifest attached to that release before installing.
3. Install on Android 8.0+ (API 26 or newer). The package name is `in.campusone.app`.

Only assets published on the [Releases](https://github.com/vibhansh0406/HNBGU_app/releases) page are public releases. CI preview builds are for testing and are not public releases. Sideload only from the official release page and keep Google Play Protect enabled.

## Tech stack

| Layer | Choice |
|---|---|
| Language | Kotlin 2.0.20 |
| UI | Jetpack Compose (BOM 2024.11.00), Material 3 |
| Architecture | MVVM, Hilt 2.52 dependency injection, Navigation Compose |
| Local data | Room 2.6.1, DataStore Preferences 1.1.1, WorkManager 2.10.0 |
| Widget | Glance 1.1.1 |
| Backend | Supabase (Auth, REST, Postgres with RLS, Storage) |
| Sign-in | Google Sign-In 21.2.0 via Supabase Auth |
| Notifications | Firebase Cloud Messaging (Firebase BOM 33.8.0) |
| On-device translation | ML Kit Translate |
| SDK | minSdk 26, target/compile SDK 35, JDK 17 |

## Build from source

### Prerequisites

- Android Studio or the Android SDK with platform 35
- JDK 17
- A Supabase project of your own (free tier is enough)
- Google OAuth credentials for sign-in
- A Firebase project with an Android app for FCM

### Configuration

1. Clone the repository and open `CampusOne/` (or `cd CampusOne` for the CLI).
2. Create `CampusOne/local.properties` with your own project values. This file is git-ignored; never commit it.

   ```properties
   supabase.url=YOUR_SUPABASE_URL
   supabase.anon.key=YOUR_SUPABASE_ANON_KEY
   google.oauth.client_id=YOUR_GOOGLE_OAUTH_CLIENT_ID
   google.oauth.web_client_id=YOUR_GOOGLE_OAUTH_WEB_CLIENT_ID
   google.oauth.callback_url=YOUR_SUPABASE_AUTH_CALLBACK_URL
   ```

   Optional keys: `supabase.edge.function.url` and `storage.api.url`. Each key can also be supplied as an environment variable in uppercase with dots replaced by underscores (for example `SUPABASE_URL`).

3. Copy `CampusOne/app/google-services.json.example` to `CampusOne/app/google-services.json` and fill in your Firebase Android app values. This file is git-ignored; never commit it. CI uses the `GOOGLE_SERVICES_JSON_BASE64` secret instead.

4. Apply `supabase/schema.sql` and the ordered migrations in `supabase/migrations/` to your own Supabase project.

5. Build a debug APK:

   ```bash
   ./gradlew assembleDebug
   ```

   On Windows, use `gradlew.bat assembleDebug`.

### Checks

```bash
./gradlew testDebugUnitTest
./gradlew :app:lintDebug
```

GitHub Actions runs the Android verification workflow (`.github/workflows/build.yml`), including unit tests, the release build and package/signing/permission checks, an emulator install smoke test, and Python tests for the HNBGU ingestion parsers. See [CampusOne/CONTRIBUTING.md](CampusOne/CONTRIBUTING.md) for contribution notes.

### Release builds

Release builds require the permanent release signing environment variables: `KEYSTORE_FILE` (path to the keystore), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. The `in.campusone.app` application ID and signing identity are permanent and must not be changed. Never commit keystores, `local.properties`, `google-services.json` or service-role keys.

## Privacy, security and reporting

- **No ads or data selling.** The app does not include an ad network or a third-party analytics SDK.
- **Accounts and sync.** Sign-in uses Google via Supabase Auth. Your academic profile is stored in Supabase and restored on a new device. Attendance logs, timetable and notices are cached locally with Room for offline use; sign-in, sync and downloads need connectivity.
- **Study resources and notifications.** Uploaded notes and papers are stored in Supabase Storage and served through access rules; push notifications use Firebase Cloud Messaging for eligible recipients. On-device notice translation uses ML Kit.
- **Server-side permissions.** Role checks and content access are enforced in the database with RLS and `SECURITY DEFINER` functions — no service-role key is shipped in the Android client.
- **Security issues.** Report vulnerabilities privately to **campusone.service@gmail.com** (see [SECURITY.md](SECURITY.md)). Please do not include personal data, passwords or exploit details in public issues.
- **Feedback, bugs and content reports.** Use **campusone.service@gmail.com** for general problems and content reports. In the app, study resources, events and Lost & Found items can each be reported from their own actions; reviews are collected through the [review page](https://campusonehnbgu.pages.dev/app-review). The in-app Privacy & Open Source screen explains data handling on your device.

## License

MIT License — see [LICENSE](LICENSE). Copyright (c) 2026 CampusOne Contributors. You are free to use, modify and distribute the code under the license terms. Third-party libraries, fonts and assets remain under their own licenses. HNBGU and other names and marks belong to their respective owners; this project claims no affiliation or endorsement.
