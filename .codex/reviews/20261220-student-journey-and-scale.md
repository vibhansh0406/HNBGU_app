# CampusOne student journey and capacity review
Date: 20 December 2026. Evidence: active Android routes and repository queries,
the official ingestion scripts, existing database indexes and read-only
production telemetry. This is a code-based review, not an on-device usability
test or a 4,000-student benchmark.

## Student flow and data ownership

| View / field | Verified source | Required experience / missing work |
|---|---|---|
| Sign in and profile (campus, course, semester, section) | Google/Supabase profile, verified course catalogue and student selection | Explicitly confirm cohort on first login and after semester changes; don't silently show model defaults. Preserve offline data but isolate per account/scope. |
| Home / next class | Room timetable rows from `timetable_slots` | Real next class, or a useful “not published”/offline state; no invented class time. Fix incomplete snapshots in this PR. |
| Attendance | Student check-in, user-specific Room/optional cloud attendance logs | Check-in in one tap; show queued/offline edits; never mark a cancelled holiday as missed. Verify months and subject filters, TalkBack and restoration. |
| Timetable / room / subject / day / start/end | Staff-approved timetable (CSV/section scope), currently stored in `timetable_slots` | Separate class schedule from academic examination dates. For automatic weekly PDF tables, add a separate reviewed proposal parser with explicit course, semester, section, day and time; never replace an approved timetable on ambiguous extraction. |
| Notices and results | HNBGU official listing pages and permitted staff posts; source-linked notice records | Label official URL, audience, revised date and read state. Results are links to official announcements, not private student marks or inferred scores. PDF viewer and source link must work in-app or show a retry. |
| Assignments / deadlines | Staff posts and validated AI structured extraction from official documents | Date and course must be supported by source; missing date should be unknown/review, not "today". Deep links open the exact assignment, not a generic host screen. |
| Exams / syllabus | Official PDFs/verified structured extraction and staff-managed entries | Show course, semester, paper, date and source; syllabus hierarchy and exam dates separate. Check fallback date coercion in mapping. |
| Calendar / holidays | `academic_calendar_events`, official PDFs and approved routing | Distinguish holiday, examination, deadline and class schedule. No fabricated event or holiday; future window / on-demand history can be designed around fingerprint changes. |
| Notes / PYQ | Permitted staff uploads to the study-resource store | Show upload/availability, file type, subject, academic year, offline-cached PDF and empty state. Don't scrape copyrighted notes or invent records. |
| Events & Clubs / campus directory / lost and found | Authorized posts and verified directory seed | Only show available active modules, actionable contact or event details, clear empty state. Community is retired. |
| Terminus and human review (staff only) | Private owner monitor telemetry and assigned moderator queue | Separate scheduler status from fetch/AI status. Current owner queue fetch is capped at 24, moderator at 40; implement stable cursor pagination and aggregate counts, preserve role checks and source evidence. |
| Fees, hostel, LMS | Not a confirmed source/integration or active product module | Do not expose empty/fake integrations; founder must approve supported official source and authorization before implementation. |

## Priorities and acceptance criteria

### Must
- Scheduler: approved independent dispatcher migration remains disabled until
  credential provisioning and diagnostic verification. Show actual last dispatch,
  last start, completed run, overdue status; do not equate 2xx with completed AI work.
- Source reliability: transport retries whole response, enforces TLS/host and byte
  budgets, no retry storm on permanent failures. Verify 28 discovered official
  pages live; failure of an upstream website remains possible.
- Scope and performance: share foreground/background sync keys and last check
  timestamp; RLS-filtered data and original roles remain authoritative. Add
  indexes matching assignment/exam/syllabus query shapes. Confirm with staging
  queries and Android tests.
- Owner review pagination: 129 pending at review time, but only 24 fetched.
  Build stable cursor plus explicit total/status counts, load more, retry on
  failure, refresh after assignment/resolve. Test 129 synthetic entries and
  role isolation.
- Student trust: no guessed timetable/academic dates, no misleading “empty”
  on network errors, no notices from unrelated cohorts, no duplicate push.

### Should
- Build a reviewed weekly timetable PDF parser. Evidence for cells and headers,
  exact validated scope, version/hash, dry-run conflict diff, moderator approval,
  transaction-based replacement of only the intended cohort. No automatic
  timetable claim until this path exists.
- Paginate academic feed/history and calendar time ranges without replacing
  Room with partial snapshots; on-demand past months. Consider compact change
  manifests like the already implemented notice manifest.
- Surface last successful sync, offline/queued state, clear filters and real
  deep links. Review each module in Hindi, 1.3x font, 360dp phone and 800dp tablet
  before moving the redesign from draft PR #87 to a candidate build.
- Reduce repeated monitor telemetry payload only after measuring its effect on
  Terminus detail and the existing retention policy; never delete audit records.

### Could
- Notification digest/user preferences and quiet-hour options after measuring
  actual delivery and usage. No new always-on student polling solely for AI.

## Staging capacity checklist

Observed DB size ~49 MB; monitor items ~18 MB and monitor events ~12 MB.
Six actual runs in the preceding 24-hour check vs 72 eligible 20-minute cycles.
Run 558 recorded 268 item traces; at 72 similar runs/day that's about 19,296
item traces/day before existing retention. This is a projection, not a measured
future throughput or storage guarantee. The target is to measure storage, CPU,
database query latency, egress, queue age, AI throttles and notification success
at higher cadence. Preserve trace evidence and existing audit retention.

Ingestion runs once server-side independent of student count. Student load is a
separate problem: 4,000 active devices at one check per 20 minutes could generate
up to 288,000 check opportunities/day per sync path if continuously active.
Foreground/background now share scope bookkeeping, and unchanged fingerprints
avoid bulk notice requests; actual OS scheduling and usage differ.

Before production cutover, use an isolated test project/database and synthetic
users/data, never real student records. Exercise cold login, 100/400/1,000
concurrent read/sync requests in controlled steps, sectional permissions,
notice burst + push dedup, offline reconnect, session switch, cache misses,
and failure/recovery. Track p50/p95 latencies, failed requests, queue backlog,
connection pool saturation, database and egress usage. Stop at staging resource
or error thresholds; do not stress the live project. Observe real scheduler
cadence for at least 24 hours after an authorized diagnostic and cutover.

## Verification status
- Core draft UI #87 previously passed signed Android build, unit tests and
  Android 15 install smoke test; on-device visual review remains pending.
- Backend/scale draft PR includes local Python tests, CI SQL and JVM tests.
  Live scheduler is not enabled; no paid services, production load testing,
  merge, APK release or rollout performed.
