# Live Class Board Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let a CR mark one class instance (section + date + slot) as cancelled, room-changed or delayed, and have every student in that section see it within seconds and still see the last known state offline.

**Architecture:** Append-only `class_status_events` in Supabase, a `class_status_current` view for reads, and a Room mirror (`class_status`) that the UI reads through a Flow. A pure `ClassStatusEngine` resolves which event wins for a given date. Writes go through the same repository, queueing locally when offline.

**Tech Stack:** Kotlin, Compose, Hilt, Room (v10 → v11), Supabase REST via the existing `HttpSupabaseClient`, FCM via the existing `send-notification` edge function.

**Spec:** `docs/superpowers/specs/2026-12-24-live-class-board-design.md`

## Deviation from spec — read this first

The spec says "subscribe to `postgres_changes`". This app has **no WebSocket stack**: Supabase is reached through a hand-rolled `HttpURLConnection` client (`HttpSupabaseClient.kt`), and there is no `okhttp`/`ktor` dependency declared.

Implementing Supabase Realtime means adding a WebSocket client and speaking the Phoenix channel protocol by hand (~200 lines, no local device to test it on, and a silent-failure mode where the socket dies and the board looks frozen).

**Plan instead:** a `ClassStatusTransport` seam with a **foreground poll** implementation (every 15s while a class surface is visible) plus FCM for background. User-visible behaviour is the same class of latency — a cancellation reaches a closed app through FCM in seconds, and an open app within 15s. A real WebSocket transport can replace the seam later without touching the UI.

If realtime is non-negotiable, stop here and say so; Task 8 is the only task that changes.

## Global Constraints

- Offline-first: every read works from Room; network failure is a normal state, never an exception.
- Free tier only: Supabase + FCM. No new vendor, no paid service.
- Roles: only `CR`, `MODERATOR`, `ADMIN` (and owner) may publish; students read.
- Section scoping: `section_key` is `college_course_semN_secX`; RLS derives it from `profiles`.
- Dates are **Asia/Kolkata** (`ZoneId.of("Asia/Kolkata")`), never the device default and never UTC.
- Room version 10 → 11 with a real migration. Do not use destructive fallback.
- Strings go in `values/` **and** `values-hi/`. No hard-coded user-facing text.
- Ships as v1.4.0 (versionCode 4004000). Never ride 1.3.0.

## Review Focus

1. **Two CRs publish for the same class within seconds** — the later `created_at` must win, and neither row may be lost.
2. **Device timezone is not IST** (e.g. a student travelling) — the class must still resolve to the campus date, not the device date.
3. **A status event arrives for a slot that no longer exists locally** — must be ignored silently, not crash or render an orphan badge.
4. **CR edits while offline, then reconnects hours later** — the queued change must flush once, not duplicate, and must not overwrite a newer remote change.
5. **The timetable slot's weekday no longer matches the event's date** (timetable republished) — the stale status must not appear on a different day's class.

---

### Task 1: Schema — events table, current view, RLS, permission

**Files:**
- Create: `supabase/migrations/20261224180000_class_status_events.sql`

**Interfaces:**
- Produces: table `public.class_status_events`, view `public.class_status_current`, permission code `MANAGE_CLASS_STATUS`.

- [ ] **Step 1: Write the migration**

Table columns exactly: `id uuid pk default gen_random_uuid()`, `section_key text not null`, `slot_id text not null`, `class_date date not null`, `status text not null check in ('CANCELLED','ROOM_CHANGED','DELAYED')`, `new_room text`, `new_start_time text`, `note text`, `created_by uuid not null references auth.users(id)`, `created_at timestamptz not null default now()`.
Index `class_status_lookup_idx on (section_key, class_date, slot_id, created_at desc)`.
View `class_status_current` = `distinct on (section_key, class_date, slot_id)` ordered `created_at desc`.
Enable RLS. Select policy `using (true)`. Insert policy `to authenticated` with `created_by = auth.uid()` and `campusone_has_permission('MANAGE_CLASS_STATUS')` and (admin/owner OR `section_key` equals the caller's profile-derived key). No update or delete policy.
Seed the permission into `admin_permissions` and grant it to `CR`, `MODERATOR`, `ADMIN` in `role_permissions`.

- [ ] **Step 2: Apply locally and verify**

Run the SQL against the project; then confirm the table exists with `relrowsecurity = true`, the view returns rows, and `role_permissions` has three rows for the new code.

- [ ] **Step 3: Retention**

Add `public.campusone_prune_class_status()` that deletes `class_status_events` older than 90 days and returns the row count. Wire it to the existing scheduled workflow (`.github/workflows/hnbgu-monitor.yml` already runs on a cron and has `SUPABASE_DB_URL`) as a `psql -c "select public.campusone_prune_class_status();"` step, guarded by `if: always()`. Do not add pg_cron: the workflow already exists and needs no new extension.

- [ ] **Step 4: Commit**

```bash
git add supabase/migrations/20261224180000_class_status_events.sql
git commit -m "feat(db): class status events, current view and RLS"
```

---

### Task 2: `ClassStatusEngine` — the resolution rule

**Files:**
- Create: `CampusOne/app/src/main/java/in/campusone/app/domain/model/ClassStatus.kt`
- Create: `CampusOne/app/src/main/java/in/campusone/app/domain/usecase/ClassStatusEngine.kt`
- Test: `CampusOne/app/src/test/java/in/campusone/app/domain/usecase/ClassStatusEngineTest.kt`

**Interfaces:**
- Produces: `enum ClassStatusKind { CANCELLED, ROOM_CHANGED, DELAYED }`, `data class ClassStatus(...)`, and
  `ClassStatusEngine.effective(slots: List<TimetableSlotEntity>, statuses: List<ClassStatus>, date: LocalDate): Map<String, ClassStatus>` keyed by `slotId`.

- [ ] **Step 1: Write the failing tests**

Four tests, each asserting an exact map:
`latestEventWins` (two statuses, same slot/date, different `createdAtMillis` → newer kind returned),
`otherDateIgnored` (status on 2026-12-25, asked for 2026-12-24 → empty),
`weekdayMismatchIgnored` (slot `dayOfWeek = 2`, date is a Monday → empty),
`unknownSlotIgnored` (status whose `slotId` is absent from slots → empty, no exception).

- [ ] **Step 2: Run to verify failure**

`cd CampusOne && ./gradlew :app:testDebugUnitTest --tests "*ClassStatusEngineTest*"` → fails, unresolved reference.

- [ ] **Step 3: Implement**

`effective` filters slots by `dayOfWeek == date.dayOfWeek.value`, filters statuses by `dateIso == date.toString()`, keeps only statuses whose `slotId` is in the filtered slots, then reduces by `maxBy { createdAtMillis }` per slot.

- [ ] **Step 4: Run to verify pass**, then commit `feat: class status resolution engine`.

---

### Task 3: Room mirror + DAO + migration 10 → 11

**Files:**
- Create: `.../data/local/entity/ClassStatusEntity.kt`
- Modify: `.../data/local/dao/CoreDaos.kt` (add `ClassStatusDao`)
- Modify: `.../data/local/CampusOneDatabase.kt` (entity list, `version = 11`, `abstract fun classStatusDao()`)
- Modify: `.../di/AppModule.kt` (add `MIGRATION_10_11`, register it)

**Interfaces:**
- Produces: `ClassStatusDao` with
  `observe(sectionKey: String, dateIso: String): Flow<List<ClassStatusEntity>>`,
  `upsertAll(items: List<ClassStatusEntity>)`,
  `deleteSynced(sectionKey: String, dateIso: String)`,
  `pending(): List<ClassStatusEntity>`.

- [ ] **Step 1: Entity** — primary key `(slotId, dateIso)`, columns matching the view plus `pendingSync: Boolean = false`.
- [ ] **Step 2: DAO** — the four methods above.
- [ ] **Step 3: Migration** — `MIGRATION_10_11` runs `CREATE TABLE IF NOT EXISTS class_status (...)` and the index; register in `addMigrations(...)`.
- [ ] **Step 4: Verify** — unit test that a Room in-memory DB at v11 accepts an upsert and returns it through `observe`; `deleteSynced` must not remove rows with `pendingSync = 1`.
- [ ] **Step 5: Commit** `feat: room mirror for class status`.

---

### Task 4: Repository read path

**Files:**
- Create: `.../data/repository/ClassStatusRepository.kt`
- Modify: `.../data/remote/SupabaseSyncRepository.kt` (add `fetchClassStatusCurrent(sectionKey, dateIso): List<ClassStatusRow>`)
- Test: `CampusOne/app/src/test/java/in/campusone/app/data/repository/ClassStatusRepositoryTest.kt`

**Interfaces:**
- Consumes: `ClassStatusDao`, `SupabaseSyncRepository.fetchClassStatusCurrent`.
- Produces: `fun observe(sectionKey: String, date: LocalDate): Flow<List<ClassStatus>>` and `suspend fun refresh(sectionKey: String, date: LocalDate): Result<Unit>`.

- [ ] **Step 1: Failing test** — with a fake remote returning one row and an empty DAO, `refresh` then `observe(...).first()` yields that row mapped to `ClassStatus`.
- [ ] **Step 2: Implement** — `refresh` fetches `class_status_current?section_key=eq.X&class_date=eq.YYYY-MM-DD`, calls `deleteSynced` then `upsertAll` (keeping pending rows), returns `Result`.
- [ ] **Step 3: Test offline path** — fake remote throws; `refresh` returns `Result.failure` and the previously cached rows are still observed (no clear).
- [ ] **Step 4: Commit** `feat: class status repository read path`.

---

### Task 5: Write path + offline queue

**Files:**
- Modify: `ClassStatusRepository.kt`
- Test: `ClassStatusRepositoryTest.kt`

**Interfaces:**
- Produces: `suspend fun publish(sectionKey, slotId, date, kind, newRoom, newStartTime, note): Result<Unit>` and `suspend fun flushPending(): Int`.

- [ ] **Step 1: Failing test** — remote throws → `publish` writes a `pendingSync = true` row, returns `Result.failure`, and the row is visible in `observe`.
- [ ] **Step 2: Failing test** — remote succeeds → row stored with `pendingSync = false`, and no duplicate remains.
- [ ] **Step 3: Failing test** — `flushPending` after a reconnect posts each pending row once and clears the flag; a second call posts nothing.
- [ ] **Step 4: Implement** — POST to `class_status_events`; on success upsert with `pendingSync = false`; on failure upsert `pendingSync = true`.
- [ ] **Step 5: Commit** `feat: class status publish and offline queue`.

---

### Task 6: UI — timetable badge, home card, CR action sheet

**Files:**
- Modify: `.../ui/screens/TimetableScreen.kt`
- Modify: `.../ui/screens/HomeScreen.kt` (next-class card)
- Modify: `.../ui/viewmodel/CoreViewModel.kt` (expose statuses for today)
- Create: `.../ui/components/ClassStatusSheet.kt`
- Modify: `values/strings.xml`, `values-hi/strings.xml`

**Interfaces:**
- Consumes: `ClassStatusRepository.observe`, `ClassStatusEngine.effective`.
- Produces: `@Composable fun ClassStatusSheet(status, onSelect, onDismiss)`.

- [ ] **Step 1: Strings first** — `class_status_cancelled`, `class_status_room_changed` (`Room changed to %1$s`), `class_status_delayed` (`Delayed to %1$s`), `class_status_pick_title`, `class_status_note_label`, `class_status_pending_sync`, `class_status_changed_by` (`Changed by %1$s`). Both locales.
- [ ] **Step 2: Timetable row** — cancelled dims the time and strikes it through with a `C1StatusChip(tone = DANGER)`; room change shows `SUCCESS` chip with the new room; delayed shows `WARNING`. Status resolves through `ClassStatusEngine`, never by reading the entity directly in the composable.
- [ ] **Step 3: Home card** — if the next class is cancelled, show the next non-cancelled class instead and note the cancellation in one line.
- [ ] **Step 4: CR sheet** — only rendered when `profile.role` is CR/MODERATOR/ADMIN and the slot is today. Three options, optional room/time field, 200-char note, confirm.
- [ ] **Step 5: Verify** — previews for each status in light and dark; TalkBack reads "Cancelled" plus the subject name.
- [ ] **Step 6: Commit** `feat: class status in timetable and home`.

---

### Task 7: Push on publish

**Files:**
- Modify: `ClassStatusRepository.kt` (call the existing notification sender after a successful publish)

**Interfaces:**
- Consumes: the existing `sendNotification(...)` in `SupabaseSyncRepository`.

- [ ] **Step 1: Implement** — after a successful insert, send `section_key`, `target_type = "class_status"`, title `"<subject> <start> cancelled"` (or room/time variant) and the note as body. Failure to push must not fail the publish.
- [ ] **Step 2: Dedupe** — skip the push if an identical `(slotId, date, kind)` was published in the last 5 minutes.
- [ ] **Step 3: Commit** `feat: notify section on class status change`.

---

### Task 8: Foreground refresh loop + feature flag

**Files:**
- Create: `.../domain/usecase/ClassStatusTransport.kt` (the seam)
- Create: `.../data/remote/PollingClassStatusTransport.kt`
- Modify: `.../ui/viewmodel/CoreViewModel.kt` (start/stop on screen lifecycle)
- Modify: `.../data/config/AppConfig.kt` (parse `feature_class_status`)

**Interfaces:**
- Produces: `interface ClassStatusTransport { suspend fun refresh(sectionKey: String, date: LocalDate): Result<Unit> }` and a polling implementation with a 15s interval that only runs while a class surface is resumed.

- [ ] **Step 1: Flag** — read `feature_class_status` from remote config, default `true`; when false, the sheet and badges are hidden and no polling runs.
- [ ] **Step 2: Polling** — `while (isActive) { transport.refresh(...); delay(15_000) }`, cancelled on `ON_STOP`; no polling when the app is backgrounded.
- [ ] **Step 3: Flush** — call `flushPending()` before each refresh so a reconnected CR's change lands first.
- [ ] **Step 4: Commit** `feat: foreground class status refresh behind a flag`.

---

## Self-review

- Spec coverage: data model → T1/T3; realtime → T8 (polling, documented deviation); offline → T5/T8; UI → T6; push → T7; retention → T1 Step 3.
- Review Focus items 1–5 map to T2 (`latestEventWins`, `otherDateIgnored`, `weekdayMismatchIgnored`, `unknownSlotIgnored`) and T5 (`flushPending` once-only).
- Timezone: `ClassStatusEngine` takes an explicit `LocalDate`; callers compute it with `LocalDate.now(ZoneId.of("Asia/Kolkata"))`. No task uses `LocalDate.now()` bare.
- Types consistent: `ClassStatusKind` (T2) → `status` string in SQL (T1) and entity (T3).
