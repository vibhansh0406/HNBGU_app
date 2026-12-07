# PR recovery Phase A: re-verification on current main

Date: 2026-12-06. Read-only. No production database, no push, no merge, no tracked-file edits.

- `origin/main` / detached HEAD: `78b89d403058f8f9a083923572e088076f3c57ba`
- PR #16 head (`pr-16`): `3f5972ccb4e5f986c60f8442fe2dfa94effe99cc`
- Merge base: `c6b78f08849169df3f8dc0a489c154b25e2c71c7`
- PR #16 commits: 47 (`recovery-patches/pr16/commits.txt`)
- Conflict radar: 35 files (`recovery-patches/pr16/conflict-radar.txt`)

## Phase A checklist

### 1. Four migrations are one-line stubs — CONFIRMED

```text
1 supabase/migrations/20261129040533_campusone_global_delete_tombstones_and_write_policies.sql
1 supabase/migrations/20261129041041_keep_study_resources_bucket_private.sql
1 supabase/migrations/20261129042149_timetable_and_community_delete_tombstones.sql
1 supabase/migrations/20261129043825_provision_community_and_timetable_backend.sql
```

Each file contains only:

```sql
-- No-op stub: history alignment only. Original SQL not recoverable.
```

### 2. Bucket flag — CONFIRMED (repo SQL is public; no non-stub migration makes it private)

```text
supabase/schema.sql:1276:insert into storage.buckets (id, name, public)
supabase/schema.sql-1277-values ('study-resources', 'study-resources', true)
supabase/migrations/20261123130000_create_study_resources_storage_bucket.sql:4:values ('study-resources', 'study-resources', true)
```

`20261129120000_study_resources_storage_owner_policies.sql:1` says `public read stays`.
Search for `public = false` / `set public` across `supabase/` returned only the
`on conflict ... public = excluded.public` line in `20261123130000` (still true).
The only intended `set public = false` is in PR #16:
`pr-16:supabase/migrations/20261129125000_keep_study_resources_bucket_private.sql`.

### 3. No tombstone client — CONFIRMED (zero references)

```text
rg -n "campusone_list_deleted_content|createSignedUrl|resolveNoticeAttachmentUrl" CampusOne/app/src/main
(no output)
```

### 4. Direct REST deletes — CONFIRMED

`CampusOne/app/src/main/java/in/campusone/app/data/remote/SupabaseSyncRepository.kt`

```text
753: suspend fun deleteAssignmentRemote(id: String): Boolean
760: suspend fun deleteExamRemote(id: String): Boolean
767: suspend fun deleteSyllabusTopicRemote(id: String): Boolean
774: suspend fun deleteStudyResourceRemote(id: String): Boolean
781: suspend fun deleteClubRemote(id: String): Boolean
788: suspend fun deleteEventRemote(id: String): Boolean
795: suspend fun deleteDirectoryContactRemote(id: String): Boolean
802: suspend fun deleteSubjectRemote(id: String): Boolean
809: suspend fun deleteTimetableImportRemote(id: String): Boolean
```

Each body calls `supabaseClient.from("<table>").eq("id", id).delete()` directly.
`deleteLostFound` (line 744) already uses `admin_moderate_content`; the nine above do not.

### 5. Later migrations redefining functions restored by the stubs — PARTIALLY CONFIRMED

Search on main for `function public.<name>` in `supabase/migrations/*.sql`:

```text
== admin_moderate_content
supabase/migrations/20261129040000_admin_moderate_notice_delete.sql
== campusone_can_manage_section
(no output)
== campusone_can_manage_college
(no output)
== campusone_clear_content_tombstone
(no output)
== campusone_list_deleted_content
(no output)
== campusone_publish_timetable
supabase/migrations/202612010002_timetable_audience_targeting.sql
== campusone_delete_timetable
(no output)
== admin_moderate_community
(no output)
```

- `admin_moderate_content` is redefined by `20261129040000` (timestamp earlier than the
  `040533` stub, so the stub should add the tombstone-aware body after it on a fresh DB).
- `campusone_publish_timetable` is redefined by `202612010002`, but as a **new 8-argument
  overload** (`p_audience jsonb` added) at lines 54-63. PR #16's `143000` SQL defines the
  older 7-argument version.
- The other six functions have no definition in main's migrations. `supabase/schema.sql`
  defines `admin_moderate_content` (line 968), `campusone_publish_timetable` (line 2500),
  `campusone_delete_timetable` (line 2677) and `admin_moderate_community` (line 2020), but
  it has no `campusone_list_deleted_content` or tombstone helpers.
- App call signature: `SupabaseSyncRepository.kt:568-579` calls
  `campusone_publish_timetable` with `p_audience`, i.e. the 8-argument version.
- `ci/verify-migrations.yml:42` asserts only the **7-argument** signature. It would pass
  after R1 while not proving the app's 8-argument call exists.

### 6. `is_published` / `DashboardPrefs` absence — CONFIRMED (zero references)

```text
rg -n "is_published|DashboardPrefs" supabase CampusOne/app/src/main
(no output)
```

### 7. Upload prefixes — CONFIRMED (two prefixes)

```text
CampusOne/app/src/main/java/in/campusone/app/data/repository/CoreCampusRepository.kt:544:
  val path = "notices/$uid/notice_${System.currentTimeMillis()}_${java.util.UUID.randomUUID()}.$extension"
CampusOne/app/src/main/java/in/campusone/app/data/repository/StudyAndCampusRepository.kt:456:
  path = "resources/$hash.$ext"
```

Both use `StorageBuckets.STUDY_RESOURCES`.

Additional finding: main's scoped insert policy only allows `resources/%`
(`20261129120000_study_resources_storage_owner_policies.sql:4-7`). It does **not** allow
`notices/<uid>/...`, so a fresh database built from main would reject notice uploads
unless R2/R6 restores a policy covering both prefixes.

### 8. Build health — NOT RUNNABLE HERE

```text
cd CampusOne && ./gradlew testDebugUnitTest assembleDebug
ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.
EXIT=1
```

No JVM/Gradle in this sandbox, so the only build check remains CI. No CI run was triggered
by this read-only phase.

## Additional Phase A evidence

PR #16's four SQL files exist and are substantive:

```text
20261129123000_global_delete_tombstones_and_write_policies.sql  364 lines
20261129125000_keep_study_resources_bucket_private.sql           17 lines
20261129133000_timetable_and_community_delete_tombstones.sql    447 lines
20261129143000_provision_community_and_timetable_backend.sql    730 lines
```

The unsafe `campusone_manage_*` block is present in both:

- `pr-16:...123000...sql:302-359` (comment, two grants, policy creates)
- `pr-16:...133000...sql:329-386` (same block)

PR #16's `125000` contains both the private-bucket update and the broad
`campusone_storage_insert_authenticated` policy (with check only on `bucket_id`), which
would cancel main's path-scoped insert policy.

The conflict radar lists 35 files. Key overlaps that prevent a blind patch apply:
`MainActivity.kt`, `Theme.kt`, `C1DesignSystem.kt`, `FileStore.kt`,
`SupabaseSyncRepository.kt`, `CoreCampusRepository.kt`,
`StudyAndCampusRepository.kt`, `NoticeBoardScreen.kt`, `CoreViewModel.kt`,
and `supabase/schema.sql`.

## Read-only production checklist (owner runs in Supabase SQL editor)

```sql
select to_regclass('public.campusone_content_tombstones') is not null as tombstones,
       to_regprocedure('public.campusone_list_deleted_content(text,text)') is not null as list_fn,
       to_regclass('public.community_posts') is not null as community,
       to_regclass('public.timetable_imports') is not null as tt_imports;
select id, public from storage.buckets where id = 'study-resources';
select policyname, cmd, with_check from pg_policies
  where schemaname='storage' and tablename='objects' and policyname like 'campusone_storage_%';
select tablename, policyname, cmd from pg_policies where policyname like 'campusone_manage_%' order by 1,2;
select pg_get_functiondef('public.admin_moderate_content(text,text,text)'::regprocedure);
select pg_get_functiondef('public.campusone_publish_timetable(text,text,integer,text,text,text,jsonb)'::regprocedure);
```

Also needed for the signature question:

```sql
select oid::regprocedure
from pg_proc
where proname = 'campusone_publish_timetable';
```

## Approval request (Phase A hard stop)

| ID | Item | Phase A result | Recommendation |
|---|---|---|---|
| R1 | Restore the four real SQL files in place | Confirmed stubs; source exists on #16; 7-arg publish conflicts with main's 8-arg | Approve with signature reconciliation |
| R2 | Bucket private in repo SQL | Confirmed repo is public; only #16 makes it private | Approve after production query |
| R3 | Signed URL + authenticated notice attachments | Confirmed missing (0 refs) | Approve |
| R4 | Server-first deletes + tombstone pull | Confirmed 9 direct REST deletes; 0 tombstone client | Approve |
| R5 | Moderator write policies | #16 and #19 conflict; production policies unverified | Blocked on owner answer |
| R6 | Least-privilege storage insert | Main only allows `resources/%`; app also uploads `notices/<uid>/%` | Approve, covers both prefixes |
| R7 | Migration CI + Room 5→6 test | CI checks 7-arg publish, app uses 8-arg | Approve with assertion fix |
| R8 | Dashboard prefs + Home config gating | Not present; optional separate PR | Owner choice |

R5 question: may a moderator write assignments/exams/events for another college or the
whole university? PR #19 says yes; PR #16's `campusone_manage_*` policies say only own
college.

## Owner decision log

- R5 (2026-12-06): **YES** — moderators may write like an owner, with only a few
  capabilities below owner. This matches PR #19. Do **not** restore PR #16's
  `campusone_manage_*` own-college write policies; keep production policies.
  R5 itself requires no code change.

## Phase B status (branch `recovery/pr16-sql-and-sync-20261206`)

All R1-R7 items were approved. Commits:

| Commit | Item | Scope |
|---|---|---|
| `c3799f7` | R1 | Four real SQL files restored; `campusone_manage_*` block moved to `supabase/pending/`; broad storage insert removed |
| `f2e1a33` | R2 | Bucket creation SQL and `schema.sql` snapshot now private |
| `e77579f` | R3 | Signed-URL policy, `FileStore.createSignedUrl`, notice attachment resolve/download, notice image preview, en/hi strings |
| `6175670`, `97a38d7` | R4 | Server-first shared deletes, community/timetable/subject/directory tombstone pull, new fingerprint migration |
| `ba2d58b`, `8c87736` | R6 | Storage insert policy covers `resources/%` and `notices/<uid>/%` |
| `5ce285e` | R7 | Migration bootstrap workflow, 8-arg publish assertion, Room 5->6 test, schema-5 snapshot |
| `32cfff7` | R1 cleanup | Trim trailing blank line in pending policy file |

R5: no code change (owner decision above). R8: not included; remains an optional separate PR.

Unverified in this environment: Gradle/JVM and Docker daemon are unavailable, so Kotlin compilation,
Room test execution and `supabase db reset` could not be run locally. Production functions/policies
were not queried, so R1/R2 reconciliation against production remains unverified.

## Phase B CI results (2026-12-07)

- `Verify CampusOne Android Release Build` run `47742155492`: **success** (4m31s), including unit
  tests, signed release assembly, signing-identity checks and forbidden-permission audit.
- `Secret scan` run `47742155542`: **success**.
- `Verify Supabase migrations bootstrap` run `47742155499`: **success** (1m23s). The workflow loads
  `supabase/schema.sql` as the historical baseline, replays the recovered SQL plus its post-baseline
  dependencies, and passes every object/bucket assertion. It is now blocking, not informational.
- The full historical migration chain still cannot be replayed from an empty database: early
  migrations assume the baseline already exists. The workflow documents that assumption instead of
  pretending `supabase db reset` is a clean bootstrap.
- `supabase/schema.sql` had three malformed `$` dollar-quote pairs that prevented the baseline from
  loading at all; fixed in `94b2ddd` and `aeaf3b4`.
- The Room 5->6 test is not compiled by the release build workflow; run
  `./gradlew connectedDebugAndroidTest` (or add `assembleDebugAndroidTest` to CI) to execute it.
