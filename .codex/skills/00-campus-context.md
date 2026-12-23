# CampusOne — Campus Context

Canonical product scope: `PRODUCT.md`. Visual rules: `DESIGN.md`.

CampusOne is an independent, student-built, offline-first Android campus companion for HNBGU Birla and Chauras campuses, by VEDA LAB.
Roles: STUDENT, CR, MODERATOR, ADMIN, SUPER_ADMIN. Teacher and Club Admin roles are retired.
Modules: attendance, timetable, notices, study resources, exams and syllabus, academic calendar, events and clubs, lost and found, campus directory. Fees, Hostel and a general LMS are not confirmed active modules.
Stack: native Kotlin, Jetpack Compose, Hilt, Room, WorkManager, DataStore; Supabase Auth, Postgres and Storage; GitHub Actions for Android CI. Cloudflare Pages hosts the separate static website (`website/`, plain HTML/CSS/JS plus Pages Functions; see `website/DEPLOY.md`). Next.js and Tailwind rules do not apply to this repository.
Preserve application ID and signing identity, free-tier operation, offline-first behavior, server-side authorization, and retired-feature exclusions in PRODUCT.md.
