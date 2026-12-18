# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

HNB Garhwal University students on the Birla Campus and Chauras Campus (Srinagar Garhwal, Uttarakhand) as the primary audience. They use a phone on campus, often with patchy connectivity, and need their class schedule, attendance status, section notices, and study material in one place.

Secondary audiences: Class Representatives (CR), approved Moderators, and administrators including the owner-only Super Admin. CRs operate within their assigned scope; staff permissions are enforced server-side. Teacher and Club Admin are not supported roles.

## Product Purpose

CampusOne is a single offline-first companion for HNBGU campus life. It replaces scattered WhatsApp forwards, notice boards, and spreadsheet attendance with one app for attendance tracking, timetable, section notices, study resources, exams, clubs, events, lost and found, and a campus directory.

Success means a student opens it every day to check what is next, whether they are attendance-safe, and what their section or the university has announced — and it still works when the network does not.

## Positioning

CampusOne combines personal attendance insights, audience-scoped academic updates, a monthly academic calendar, and an offline-first campus experience. The backend discovers official HNBGU notices on a schedule, validates source evidence, routes supported academic content and uses conditional AI extraction with a private human-review fallback. The monitor is not a guaranteed real-time service.

It is an independent, student-built project. It is not an official HNBGU product and must never claim or imply university endorsement.

## Operating Context

- Students identify by course, semester (1-8), and section (A/B/C); that combination is the section key that scopes timetable, notices, and study resources.
- CRs publish permitted content within their assigned section; approved Moderators and administrators manage authorized wider audiences.
- The admin broadcasts notices and study resources to all sections; those are synced under a global scope and downloaded by every student.
- Sign-in is Google, backed by Supabase auth; profiles are stored server-side and restored on a new device.
- Study resources are PDFs uploaded to Supabase Storage with content-hash deduplication, real upload progress, and an in-app viewer.
- Attendance logs, timetable, and notices are cached in Room so the app opens and works offline; background sync runs via WorkManager.
- The app supports an English/Hindi language toggle and a Forest & Ivory visual identity, with light as the default and an optional persistent dark theme in Settings.
- Only Birla and Chauras campuses are in scope for now; affiliated colleges and the BGR/SRT campuses are intentionally out of scope.
- The project runs on free tiers only: no paid APIs, no paid infrastructure, no secret keys embedded in the client.

## Capabilities and Constraints

Confirmed capabilities:

- Attendance marking with per-subject safety insights against a target percentage.
- Section timetable with next-class and reminder support.
- Notice board with section-scoped posts plus admin global broadcasts; attachments supported.
- Study hub: notes, papers, and syllabus by subject, with upload, dedupe, and in-app PDF viewing.
- Exams and syllabus, academic calendar, clubs, campus events, lost and found, and campus directory.
- Scheduled official notice discovery, source-linked content, conditional AI routing, and Super Admin monitor telemetry. Uncertain extracted content requires private human review.
- Roles: STUDENT, CR, MODERATOR, ADMIN, SUPER_ADMIN. Super Admin is the protected owner identity; client visibility is not authorization.
- Server-side role enforcement: the owner account is always admin; no other account can self-assign admin.

Technical constraints:

- Native Android: Kotlin, Jetpack Compose, Hilt, Room, WorkManager, DataStore; min SDK 26, target/compile SDK 35.
- Application ID `in.campusone.app` and the pinned debug/release signing identity are permanent; changing either breaks Google Sign-In registration and existing installs.
- Backend is Supabase (REST, auth, storage) with schema baseline and ordered migrations; deployed schema and migration ledger must be verified independently.
- The build is verified in GitHub Actions; the local environment cannot run Gradle or the JVM.

Explicitly undecided or pending:

- Whether to expand beyond Birla and Chauras campuses later.
- Migration of study-resource storage from Supabase Storage to a Cloudflare R2 proxy (credentials not yet provided).
- Cross-device sync for moderator appointments, clubs, events, lost-and-found, and directory content.
- Production hardening of release builds (R8/minification is currently disabled).

## Retired features and release truth

GPA/SGPA/CGPA tools (including grade planners) and the Community/social feed are retired. Do not advertise, restore, or include them in demos or navigation. Teacher and Club Admin roles are retired. Events & Clubs is not the Community feed and remains in scope. Legacy code, tables, tests, archived docs and branches may exist for compatibility; none prove active product capabilities.

Public marketing must reflect the published APK, not unmerged branches or main-only work. Verify GitHub Releases and label sample UI/data explicitly. The website is https://campusone-hnbgu.vercel.app/ and the release channel is https://github.com/vibhansh0406/HNBGU_app/releases/latest. Do not claim guaranteed real-time ingestion, universal notification delivery, official endorsement, or unverified counts.

## Brand Commitments

- Name: CampusOne. Studio: VEDA LAB.
- Independent student-built project; no official HNBGU endorsement claims, logos, or implied affiliation.
- Fixed public identity: package `in.campusone.app` and the permanent signing certificate.
- Practical, student-first voice; the UI is bilingual (English with a Hindi toggle).

## Evidence on Hand

- Working Android app at `CampusOne/` with the feature set above.
- Authoritative database schema and RLS policies at `supabase/schema.sql`.
- Real seed content for HNBGU sections, subjects, and timetable at `CampusOne/app/src/main/java/in/campusone/app/data/local/HnbguSeedData.kt`.
- CI build and APK verification at `.github/workflows/build.yml`.

Absent, and must not be fabricated: official partnerships or endorsements, unverified testimonials, user counts, press coverage, or benchmarks. Official public website documents are source material, not a university-provided integration.

## Product Principles

1. The section is the unit of trust: section-scoped content stays local and precise, and only the admin broadcasts globally.
2. Offline first, sync when possible: every core screen must open and work without a network.
3. Attendance clarity over gamification: tell students plainly how many classes they can still miss.
4. Honest independence: never imply official university endorsement.
5. Free-tier discipline: no paid APIs or infrastructure, and no secrets in the client.

## Accessibility & Inclusion

- Bilingual interface with an English/Hindi toggle.
- No formal accessibility standard has been confirmed yet; this is an open decision.
