# CampusOne Android

Native, independent student-built Android companion by VEDA LAB for HNBGU Birla and Chauras campuses. See [PRODUCT.md](../PRODUCT.md) for canonical scope and [AGENTS.md](../AGENTS.md) for agent constraints. CampusOne is not an official HNBGU product.

## Current product scope

| Module | Scope |
|---|---|
| Attendance | Personal subject-level tracking, attendance insights and class simulations |
| Timetable | Daily and weekly schedules, reminders and next-class widget |
| Academic calendar | Programme-scoped official dates, exams, holidays and academic activities when source-validated |
| Notices | Audience-aware notices, official source links, attachments and read state |
| Study resources | Notes and PYQs, subject filtering and offline copies |
| Assignments | Deadlines and personal completion tracking |
| Exams & syllabus | Exam schedules and topic tracking |
| Campus life | Events & Clubs, Lost & Found, Campus Directory |
| Notifications | Dedicated inbox and FCM delivery for eligible recipients |
| Settings | Google sign-in, academic profile, English/Hindi, light-primary UI |
| Staff operations | Authorized Admin, Moderator and CR content actions; owner-only Super Admin controls |
| Academic intelligence | Scheduled official source monitoring, deterministic/conditional AI extraction, audit telemetry and private human review |

These describe intended current scope in the repository, not a guarantee that every feature is present or fully verified in the latest public APK. Check the release and its manifest.

## Retired / not supported

GPA/SGPA/CGPA calculators and grade planners, Community/social feed, Teacher and Club Admin roles are retired. Legacy files, tables and tests do not imply active features. Do not reintroduce or advertise them. Events & Clubs remains supported. Students have no shared academic publishing controls; role checks are enforced by the backend.

## Architecture

Kotlin, Jetpack Compose, Hilt, Room, WorkManager, DataStore, Glance, Supabase Auth/Postgres/RLS and Firebase Cloud Messaging. Cached content works offline where available; sign-in, network sync and downloads need connectivity. Android API 26 minimum, target/compile API 35. Verify versions in Gradle rather than relying on historical feature matrices.

## Published APKs

Download the signed APK from https://github.com/vibhansh0406/HNBGU_app/releases/latest. Website: https://campusone-hnbgu.vercel.app/.

- Only published release assets are public releases. CI preview artifacts are for testing.
- Preserve package ID `in.campusone.app`, permanent release signing key and increasing versionCode. Verify signature schemes v2/v3, package, checksum, manifest and real-device installation/update behavior.
- Keep Play Protect enabled. Sideload only from the trusted release source; Android requires user approval for installation. Do not claim Play Protect approval without evidence.
- The app includes an update flow; verify it against the published build before making claims about it.

## Development

See root README for configuration and CI. Run the relevant Android unit tests and ingestion tests; verify migrations and role authorization separately. Never expose service-role credentials or signing secrets. Distinguish build success from device-level validation.
