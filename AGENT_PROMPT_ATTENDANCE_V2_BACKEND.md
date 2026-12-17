# AGENT TASK: Attendance v2 backend (Supabase) verification and fix

Repo: `vibhansh0406/HNBGU_app`. Supabase SQL lives in `supabase/`.
The app side is already done on branch `feat/attendance-v2` (commit `13a8ae31`). Your job is backend only.

Read `AGENTS.md` first. Its rules win over this file.

## What the client does now

- Writes attendance in batches with `upsert` on `public.attendance_logs`. Payload keys: `id`, `user_id`, `subject_id`, `date_iso`, `status`, `note`, `updated_at`.
- `id` contract: `${subjectId}_${dateIso}_${slotKey}`. `slotKey` is `tHHmm` (`t0900`, duplicates `t1400_2`) or `x<millis>` for extra classes. There is deliberately **no** `slot_id` column.
- Clearing a class calls `delete().inArray("id", ids)` scoped by the `own_attendance` RLS policy.
- Cloud restore runs `select("*").eq("user_id", uid)` and parses `slotId` from the id. It ignores `is_synced`.
- The client marks local rows synced only after a 2xx response.

Reference (read-only, do not edit):
- `CampusOne/app/src/main/java/in/campusone/app/data/repository/CoreCampusRepository.kt` — `markAttendanceBatch`, `deleteAttendanceLogs`, `flushPendingAttendanceDeletes`, `pushAttendanceLogs`, `restoreAttendanceFromCloud`.
- `CampusOne/app/src/main/java/in/campusone/app/data/remote/SupabaseSyncRepository.kt` — `downloadAttendanceLogs`.

## Goal

Prove the production database already supports this, and fix only what is missing. Do not change the app.

## Checks (read-only, run in this order)

1. Table shape:

```sql
select column_name, data_type, is_nullable, column_default
from information_schema.columns
where table_schema = 'public' and table_name = 'attendance_logs'
order by ordinal_position;
```

Expected exactly: `id text not null`; `user_id text not null default ''`; `subject_id text not null default ''`; `date_iso text not null default ''`; `status text not null default 'PRESENT'`; `note text not null default ''`; `is_synced boolean not null default true`; `updated_at bigint not null default 0`.

Missing `is_synced` or `updated_at` breaks the upsert with a PostgREST 400. Missing anything else: report and stop.

2. RLS enabled:

```sql
select relrowsecurity, relforcerowsecurity
from pg_class where oid = 'public.attendance_logs'::regclass;
```

`relrowsecurity` must be true.

3. Policies. List every policy, not just one:

```sql
select policyname, cmd, roles, qual, with_check
from pg_policies
where schemaname = 'public' and tablename = 'attendance_logs'
order by policyname;
```

Required: an `own_attendance`-style policy with `cmd = ALL`, roles include `authenticated`, and both `qual` and `with_check` restrict `user_id` to `auth.uid()::text`.

Danger: any policy with `qual = true`, `with_check = true`, a missing `user_id` scope, or `roles` including `anon` / `public`. Drop leftover permissive policies in the migration. Do not just add a new policy on top of a permissive one, because PostgreSQL ORs policies.

4. Privileges:

```sql
select grantee, privilege_type
from information_schema.role_table_grants
where table_schema = 'public' and table_name = 'attendance_logs'
order by grantee, privilege_type;
```

Required: `authenticated` has SELECT, INSERT, UPDATE, DELETE. `anon` has none. `service_role` may have all.

The new client path needs DELETE. If only that is missing, that is the one fix.

5. Index (performance, not correctness):

```sql
select indexname, indexdef
from pg_indexes
where schemaname = 'public' and tablename = 'attendance_logs';
```

Expect the primary key on `id` plus `attendance_logs_user_idx (user_id, date_iso desc)`. Add the index in the migration if missing.

## Fix only if a check fails

- Create `supabase/migrations/202612110001_attendance_logs_backend.sql`. The timestamp must sort after `202612070002_sync_fingerprint_tombstones.sql`.
- Keep it idempotent. Use `drop policy if exists` before `create policy`, `add column if not exists` for columns, and plain `grant` (naturally idempotent). `create index if not exists` for the index.
- Do not edit `supabase/schema.sql`. The migration is the source of truth for production.
- Keep the policy name `own_attendance` and the `for all to authenticated using (auth.uid()::text = user_id) with check (auth.uid()::text = user_id)` shape so future `schema.sql` runs stay compatible.
- No data backfills. No id rewrites. Leave legacy `subject_date_manual` rows untouched; the client matches them to the earliest class.
- No `slot_id` column. No trigger. No realtime publication change. No edge function change.
- If several fixes are needed, keep them in one migration and one commit.
- After DDL, run `notify pgrst, 'reload schema';` so PostgREST picks up the change.

## Verify after applying

Re-run checks 1-5 and paste the outputs. Then confirm the delete path needs no extra backend work:

- State which policy and which grant allow `authenticated` to delete `attendance_logs` rows, and that both are scoped to `user_id = auth.uid()::text`.
- Do not create fake production users. Do not delete real rows. The actual DELETE round-trip is a device test and belongs to the app QA, not to you.

## Report

1. Check outputs before and after.
2. Migration file added (path and full SQL), or "no migration needed".
3. Any leftover permissive policy removed, with the exact policy name.
4. Anything you could not verify and why.
5. One line: app branch `feat/attendance-v2` @ `13a8ae31`; no app changes made here.

## Hard rules

- Use the existing Supabase project the app points to. Do not create a new project, rotate keys, or print connection strings.
- Read-only until a fix is justified by a failing check. Then only the migration file changes.
- Never weaken RLS, never grant `anon`, never `using (true)`, never `grant all ... to public`.
- No secrets, tokens, emails, or user IDs in the output.
- Do not touch other tables, app Kotlin, Gradle, workflows, or signing.
- Free tier only; no new services.
- Do not merge anything.
