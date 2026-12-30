<p align="center">
  <img src="docs/assets/readme-banner.svg" alt="CampusOne — Your campus, in one place. The free, offline-first Android companion for HNBGU students." width="100%" />
</p>

<p align="center">
  <a href="https://github.com/vibhansh0406/HNBGU_app/releases/latest"><img src="https://img.shields.io/github/v/release/vibhansh0406/HNBGU_app?style=flat-square&label=latest%20release&color=1E634B&logo=github&logoColor=white" alt="Latest release" /></a>
  <a href="https://github.com/vibhansh0406/HNBGU_app/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/vibhansh0406/HNBGU_app/build.yml?branch=main&style=flat-square&label=Android%20CI&color=1E634B" alt="Android CI status" /></a>
  <a href="https://github.com/vibhansh0406/HNBGU_app/actions/workflows/secret-scan.yml"><img src="https://img.shields.io/github/actions/workflow/status/vibhansh0406/HNBGU_app/secret-scan.yml?branch=main&style=flat-square&label=secret%20scan&color=1E634B" alt="Secret scan status" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/vibhansh0406/HNBGU_app?style=flat-square&color=1E634B" alt="MIT license" /></a>
  <a href="https://campusonehnbgu.pages.dev/"><img src="https://img.shields.io/badge/website-campusonehnbgu.pages.dev-476C78?style=flat-square&logo=cloudflare&logoColor=white" alt="Website" /></a>
  <a href="https://www.instagram.com/campus.0ne/"><img src="https://img.shields.io/badge/Instagram-@campus.0ne-E4405F?style=flat-square&logo=instagram&logoColor=white" alt="Instagram @campus.0ne" /></a>
</p>

<p align="center">
  <a href="https://campusonehnbgu.pages.dev/"><b>Website</b></a> &nbsp;·&nbsp;
  <a href="https://github.com/vibhansh0406/HNBGU_app/releases/latest"><b>Download APK</b></a> &nbsp;·&nbsp;
  <a href="https://campusonehnbgu.pages.dev/app-review"><b>Reviews</b></a> &nbsp;·&nbsp;
  <a href="https://campusonehnbgu.pages.dev/early-access"><b>Early access</b></a> &nbsp;·&nbsp;
  <a href="https://campusonehnbgu.pages.dev/privacy"><b>Privacy</b></a> &nbsp;·&nbsp;
  <a href="https://campusonehnbgu.pages.dev/terms"><b>Terms</b></a> &nbsp;·&nbsp;
  <a href="https://campusonehnbgu.pages.dev/grievance"><b>Grievance</b></a> &nbsp;·&nbsp;
  <a href="SECURITY.md"><b>Security</b></a>
</p>

**CampusOne** is a free, offline-first Android campus companion for students of Hemwati Nandan Bahuguna Garhwal University (HNBGU), currently focused on the **Birla** and **Chauras** campuses. Attendance tracking, timetable, notices, notes & PYQ (previous year papers), exams, assignments, academic calendar, campus events, clubs, Lost & Found and a campus directory in one app — in **English and Hindi**.

CampusOne is an independent student project by **VEDA LAB**. It is **not affiliated with, endorsed by, or an official product of HNB Garhwal University**.

## Why CampusOne

- **Offline first.** Core screens read from an on-device Room cache and keep working when campus connectivity drops; background sync and retries run through WorkManager.
- **Section-aware.** Notices, class status, timetable and study resources follow your course, semester and section, with server-side roles for CRs, moderators and admins.
- **Student privacy.** No ads, no third-party analytics SDK and no service-role keys in the client. Authorization is enforced in PostgreSQL with RLS and `SECURITY DEFINER` functions.
- **Open source.** MIT licensed Kotlin/Jetpack Compose app with CI builds, security scanning and test coverage for the backend workflows.

## Features

### For students

| Feature | What it does |
|---|---|
| **Home dashboard** | Next class, attendance summary, today's schedule, notices and upcoming deadlines. |
| **Attendance tracker** | Subject-wise check-in, a target attendance percentage with "can miss / attend next to recover" guidance, subject history, a last-4-weeks rhythm grid and a what-if planner. |
| **Timetable** | Daily and weekly schedule with current, upcoming and completed class states, next-class widget support and reminders. |
| **Live Class Board** | CRs can mark a class cancelled, delayed or moved to another room for their section; changes appear for that section and queue offline until synced. |
| **Academic calendar** | Month and agenda views for academic dates, holidays and exams, scoped to your programme when official data is available. |
| **Notices** | Section-scoped and university-wide notices with categories, search, attachments, official source links, read state and on-device Hindi translation. |
| **Notes & PYQ vault** | Study resources filtered by subject, semester and category, with in-app PDF viewing, offline bookmarks/downloads, upvotes and PDF uploads for authorized CRs, moderators and admins. |
| **Assignments** | Personal deadlines and tasks with notes, due dates, reminders and completion tracking, plus shared section assignments. Planning only — no submission or file-upload feature. |
| **Exams & syllabus** | Exam schedule and syllabus topic tracking with completion progress. |
| **Events & Clubs** | Campus events with RSVP, and approved clubs and societies you can follow. |
| **Lost & Found** | Report lost or found items and send claim requests. |
| **Campus Directory** | Searchable university offices, faculty and support contacts with category filters and emergency contacts. |
| **Notifications** | In-app inbox with read/unread state, filters and date grouping; push delivery through Firebase Cloud Messaging for eligible recipients. |
| **Profile & Settings** | Academic profile editing, English/Hindi language preference, notification controls, app links, support email and privacy information. |

### For CRs, moderators and admins

- **Roles** — `STUDENT`, `CR`, `MODERATOR`, `ADMIN` and `SUPER_ADMIN`. CRs publish permitted content within their assigned section; moderators and admins manage wider audiences and review reports; Super Admin controls are owner-only. Teacher and Club Admin roles are not supported.
- **Server-side authorization** — permissions are enforced in Supabase with Row Level Security and `SECURITY DEFINER` database functions. Hiding a screen in the client is never treated as authorization.
- **Official notice discovery** — scheduled discovery from HNBGU sources with source-linked documents, duplicate suppression, deterministic parsing and conditional AI extraction. Uncertain results go to a private moderator review queue instead of being published automatically. Availability depends on the source and provider health; this is **not a guaranteed real-time service**.
- **Moderator review** — assigned reviewers can inspect queued academic content, submit notes or corrections and resolve items through permission-checked RPCs.

### Not included

GPA/SGPA/CGPA calculators and grade planners, the Community/social feed, and Teacher and Club Admin roles are retired and are not supported. Legacy code, tables or tests that still exist for compatibility do not represent active features. Only the Birla and Chauras campuses are currently in scope; affiliated colleges and the BGR/SRT campuses are not supported.

## Architecture

```mermaid
flowchart LR
    subgraph Android["Android app — Kotlin · Compose · Hilt"]
        UI["Compose UI (English / Hindi)"] --> VM["ViewModels (StateFlow)"]
        VM --> Repo["Repositories"]
        Repo --> Room[("Room offline cache")]
        Repo --> Sync["WorkManager sync"]
    end

    subgraph Backend["Supabase (free tier)"]
        Auth["Auth (Google sign-in)"]
        Postgres[("PostgreSQL + RLS")]
        Storage[("Storage (private buckets)")]
        Edge["Edge Functions"]
    end

    subgraph Cloud["Automation and web"]
        Monitor["GitHub Actions: HNBGU notice monitor"]
        Website["Cloudflare Pages: website + Functions"]
    end

    Repo --> Auth
    Repo --> Postgres
    Repo --> Storage
    Sync --> Postgres
    Repo -.-> Edge
    Monitor --> Postgres
    Monitor --> Storage
    Monitor --> Edge
    Website --> Postgres
```

Core screens render from Room, while `SupabaseSyncRepository` pulls section-scoped data when a connection is available and queues writes such as class status changes for retry. Profiles, content and permissions live in PostgreSQL; the Android client ships only the public Supabase URL and anon key. The website is a separate static site with Cloudflare Pages Functions for forms, reviews and the version endpoint.

## Tech stack

| Layer | Choice |
|---|---|
| Language | Kotlin 2.0.20 |
| UI | Jetpack Compose (BOM 2024.11.00), Material 3 |
| Architecture | MVVM, Hilt 2.52 dependency injection, Navigation Compose |
| Local data | Room 2.6.1, DataStore Preferences 1.1.1, WorkManager 2.10.0 |
| Widget | Glance 1.1.1 |
| Backend | Supabase (Auth, REST, PostgreSQL with RLS, Storage, Edge Functions) |
| Sign-in | Google Sign-In 21.2.0 via Supabase Auth |
| Notifications | Firebase Cloud Messaging (Firebase BOM 33.8.0) |
| On-device translation | ML Kit Translate |
| Website & automation | Cloudflare Pages + Pages Functions; GitHub Actions + Python monitor scripts |
| SDK | minSdk 26 (Android 8.0), target/compile SDK 35, JDK 17 |

## Project map

```text
CampusOne/                 Android application (Kotlin, Compose, Hilt, Room)
  app/src/main/java/in/campusone/app/
    data/                  Room, DataStore, Supabase sync, Firebase
    domain/                models, repositories, calculators
    ui/                    screens, components, theme, motion, navigation
    widget/ worker/        Glance widget and WorkManager workers
  app/src/test/            JVM unit tests
supabase/
  schema.sql               baseline schema
  migrations/              ordered SQL migrations
  functions/               Edge Functions
  tests/                   SQL regression tests
website/                   Cloudflare Pages site + Pages Functions
scripts/                   HNBGU monitor, verification scripts and their tests
docs/                      design specs, plans and architecture notes
.github/workflows/         CI, release, website deploy, monitor and migration checks
```

## Install

1. Download the latest signed APK from [GitHub Releases](https://github.com/vibhansh0406/HNBGU_app/releases/latest).
2. Check the published SHA-256 checksum and manifest attached to that release before installing.
3. Install on Android 8.0+ (API 26 or newer). The package name is `in.campusone.app`.

Only assets published on the [Releases](https://github.com/vibhansh0406/HNBGU_app/releases) page are public releases. CI preview builds are for testing and are not public releases. Sideload only from the official release page and keep Google Play Protect enabled.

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

GitHub Actions runs the Android verification workflow (`.github/workflows/build.yml`), including unit tests, the release build and package/signing/permission checks, an emulator install smoke test, and Python tests for the HNBGU ingestion parsers. See [CampusOne/CONTRIBUTING.md](CampusOne/CONTRIBUTING.md) and the root [CONTRIBUTING.md](CONTRIBUTING.md) for contribution notes.

### Release builds

Release builds require the permanent release signing environment variables: `KEYSTORE_FILE` (path to the keystore), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. The `in.campusone.app` application ID and signing identity are permanent and must not be changed. Never commit keystores, `local.properties`, `google-services.json` or service-role keys.

## Quality, security and privacy

- **No ads or data selling.** The app does not include an ad network or a third-party analytics SDK.
- **Accounts and sync.** Sign-in uses Google via Supabase Auth. Your academic profile is stored in Supabase and restored on a new device. Attendance logs, timetable, class statuses and notices are cached locally with Room for offline use; sign-in, sync and downloads need connectivity.
- **Study resources and notifications.** Uploaded notes and papers are stored in Supabase Storage and served through access rules; push notifications use Firebase Cloud Messaging for eligible recipients. On-device notice translation uses ML Kit.
- **Server-side permissions.** Role checks and content access are enforced in the database with RLS and `SECURITY DEFINER` functions — no service-role key is shipped in the Android client.
- **Automated checks.** Every push runs Android build and unit-test verification plus Gitleaks secret scanning; migration changes are checked with Supabase's local migration bootstrap and SQL regression tests. Release APKs are built and signed only in GitHub Actions with repository secrets.
- **Security issues.** Report vulnerabilities privately to **campusone.service@gmail.com** (see [SECURITY.md](SECURITY.md)). Please do not include personal data, passwords or exploit details in public issues.
- **Feedback, bugs and content reports.** Use **campusone.service@gmail.com** for general problems and content reports. In the app, study resources, events and Lost & Found items can each be reported from their own actions; reviews are collected through the [review page](https://campusonehnbgu.pages.dev/app-review). The in-app Privacy & Open Source screen explains data handling on your device.
- **Policies and grievances.** The public [Privacy Policy](https://campusonehnbgu.pages.dev/privacy), [Terms of Service](https://campusonehnbgu.pages.dev/terms), [Cookie & Analytics Policy](https://campusonehnbgu.pages.dev/cookies), [Disclaimer](https://campusonehnbgu.pages.dev/disclaimer) and [Grievance & data requests](https://campusonehnbgu.pages.dev/grievance) pages are linked from every website footer and the forms.

## Documentation

| Document | Contents |
|---|---|
| [CHANGELOG.md](CHANGELOG.md) | Release history, highlights and links to release notes |
| [PRODUCT.md](PRODUCT.md) | Users, product scope, principles and retired features |
| [DESIGN.md](DESIGN.md) | Visual identity, tokens, depth, motion and component rules |
| [SECURITY.md](SECURITY.md) | Vulnerability reporting, scope and testing rules |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Contribution workflow, scope rules and checks |
| [CampusOne/CONTRIBUTING.md](CampusOne/CONTRIBUTING.md) | Android setup details and code quality rules |
| [HNBGU_AUTOMATION_SETUP.md](HNBGU_AUTOMATION_SETUP.md) | Notice monitor, hourly schedule and GitHub Actions setup |
| [STORAGE_WORKER_SETUP.md](STORAGE_WORKER_SETUP.md) | Optional storage worker configuration |
| [supabase/MIGRATION_LEDGER.md](supabase/MIGRATION_LEDGER.md) | Migration conventions and production ledger |
| [docs/](docs/) | Design specs, plans and architecture notes |

## Contributing

Issues and pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) and [PRODUCT.md](PRODUCT.md) first, then use the issue forms or open a focused pull request. Security reports go through [SECURITY.md](SECURITY.md), never public issues.

## License

MIT License — see [LICENSE](LICENSE). Copyright (c) 2026 CampusOne Contributors. You are free to use, modify and distribute the code under the license terms. Third-party libraries, fonts and assets remain under their own licenses. HNBGU and other names and marks belong to their respective owners; this project claims no affiliation or endorsement.
