# CampusOne next phase (founder-approved phased roadmap)
20 December 2026. Start from combined preview PR #91, not from the currently published APK.

## P0: daily utility and operational correctness
1. Academic review queue: existing owner/moderator access stays authoritative. Read only a bounded page ordered by immutable creation time and ID, with exact RLS-visible pending counts and a cursor. Show loaded/total, explicit refresh and load more; do not re-download full review payload on every 30-second telemetry refresh. Retry without losing existing rows; clear on identity changes. Synthetic CI verifies 129 records and role isolation. No live migration.
2. Smart agenda: merge already-authorized Room inputs (class occurrence, assignment due time and exam date) into a chronological view, not additional polling. No guessed dates; omit unknown dates, show actual next actionable items; reuse existing navigations. Build in increments, with daily agenda first, exact deep links later where supported.
3. Timetable change notifications: approved source+scope/version/hash, transaction and conflict preview. Dedupe by slot/version; show old/new day/time/room and only notify affected cohort. Do not infer a class cancellation from missing rows or exam calendars. Keep human approval on ambiguous weekly PDF extraction.
4. Document intelligence: display existing official source links and supported extracted academic fields; show source evidence, update history, and review state for staff. Never publish uncertain AI text or date as confirmed.

## P1: after P0 verification
- Semester handoff: explicit student confirmation of new course/semester/section, archived personal attendance, no old-cohort exposure. Requires membership/scope verification and RLS regression.
- Saved items: scoped local bookmark first; cloud sync only with per-account RLS, content deletion handling and quota-aware file cache.
- Exam preparation: exam countdown with actual dates, syllabus topic completion, authorized PYQ downloads.
- Notification preferences: persisted per category; quiet hours/digest opt-in, urgent policy explicit; device delivery metrics and idempotent outbox retries.

## P2
- Verified contact/support directory and official links; no real-time or official partnership claim.
- No GPA, Community, teacher or club admin roles. Fees/hostel/LMS remain excluded until a source/permission is confirmed.

## Backend operating model
- One shared monitor per university; source fingerprinting, bounded retries, private review, transactional publication and idempotent notification outbox.
- Scoped cursor reads and indexes, conditional sync and Room cache; no per-student AI calls for same document.
- Log source age, queue age, AI failures, push results, DB storage/egress and p95 query latency; test in staging before 4,000-student claim.
- Existing independent scheduler remains disabled until token provisioning/diagnostic/explicit cutover. No paid provider or new architecture without ADR and review.
