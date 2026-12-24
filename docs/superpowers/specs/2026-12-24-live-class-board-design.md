# Live Class Board — design

Date: 2026-12-24
Status: proposed (awaiting approval)
Target release: v1.4.0 (versionCode 4004000)

## Intent

CampusOne today shows what was *published*: a timetable, notices, assignments. It has no
notion of what is happening **right now**. When a class is cancelled or moved, a student
finds out by walking to the room, or by a notice posted hours later.

Live Class Board makes one class-instance stateful: a CR marks today's 10:00 DBMS class
cancelled or moved to Lab 2, and every phone in that section reflects it within seconds,
with a push notification if the app is closed. The timetable stops being a static
document and becomes a live object.

## Goals

- A CR can change the status of one class **instance** (section + date + slot) in ≤ 3 taps.
- Every student in that section sees the change live, and still sees the last known status
  when offline.
- Students get a push notification for a cancellation or room change.
- Nothing about the existing offline-first behaviour regresses.

## Non-goals

- No attendance verification or proxy prevention. Attendance stays a personal tracker.
- No chat, comments or reactions. This is a status board, not a feed.
- No student-authored status. CR and above only.
- No realtime for notices, assignments or events in this release.
- No new vendor, no paid tier.

## Anti-goals (would make this a failure)

- A cancelled class that still shows as scheduled after sync.
- A CR on a flaky network whose change silently disappears.
- Battery drain from a permanently open socket.
- A student in another section receiving another section's status.

## Constraints

- Offline-first: every screen works from Room. Network failure is a normal state.
- Free tier only: Supabase Realtime (200 concurrent, 2M msg/month) and the existing FCM
  edge function. No new service.
- Roles: `STUDENT`, `CR`, `MODERATOR`, `ADMIN`, `SUPER_ADMIN` (owner).
- Section key is the scoping unit: `college_course_semN_secX`.
- Campus timezone is **Asia/Kolkata**. A "class date" is the local date, never UTC.

## Data model

Append-only event log. Current state is derived, never mutated.

```sql
create table public.class_status_events (
  id            uuid primary key default gen_random_uuid(),
  section_key   text not null,
  slot_id       text not null,              -- timetable_slots.id
  class_date    date not null,              -- Asia/Kolkata date
  status        text not null check (status in ('CANCELLED','ROOM_CHANGED','DELAYED')),
  new_room      text,
  new_start_time text,                      -- 'HH:mm', required for DELAYED
  note          text,                       -- <= 200 chars
  created_by    uuid not null references auth.users(id),
  created_at    timestamptz not null default now()
);

create index class_status_lookup_idx
  on public.class_status_events (section_key, class_date, slot_id, created_at desc);
```

`class_status_current` view: `distinct on (section_key, class_date, slot_id)` ordered by
`created_at desc`. The client reads the view; the server keeps history.

**Why append-only:** two CRs editing the same class never conflict — both rows land, the
later timestamp wins, and the audit trail is free. Offline replay is idempotent per event
id.

**Retention:** delete events older than 90 days. A 90-day window is ~1–3k rows per section.

### RLS

```sql
alter table public.class_status_events enable row level security;

create policy "class_status_read" on public.class_status_events
  for select using (true);                       -- matches notices/timetable

create policy "class_status_insert" on public.class_status_events
  for insert to authenticated
  with check (
    created_by = auth.uid()
    and (
      public.campusone_has_permission('MANAGE_CLASS_STATUS')
      and (
        public.campusone_is_admin()
        or section_key = (
          select p.college_id || '_' || p.course_id || '_sem' || p.semester || '_sec' || p.section
          from public.profiles p where p.id = auth.uid()
        )
      )
    )
  );
```

New permission code `MANAGE_CLASS_STATUS`, granted to `CR`, `MODERATOR`, `ADMIN`. Owner is
implicit through `campusone_has_permission`.

No update/delete policy: the log is immutable from the client.

## Realtime

- Foreground only: the app subscribes to `postgres_changes` on `class_status_events`
  filtered by `section_key` while a screen that shows classes is resumed, and unsubscribes
  on `ON_STOP`. No background socket.
- Background: after a successful insert the app calls the existing `send-notification`
  edge function with `section_key` + `target_type = 'class_status'`, so closed apps still
  get FCM. If the push fails, the row is already saved — realtime or the next sync picks
  it up.
- Safety net: a normal pull sync on app resume, so a missed realtime frame is never fatal.

## Offline behaviour

| Situation | Behaviour |
|---|---|
| Student offline | Shows last synced status with an "as of HH:mm" line |
| CR offline, marks cancelled | Written to `pending_class_status`, flushed on reconnect, UI shows "pending sync" |
| Realtime frame missed | Next pull sync reconciles from the view |
| Two CRs disagree | Later `created_at` wins; both rows remain in the log |

## UI surfaces

1. **Timetable row** — status chip (`Cancelled`, `Room changed → Lab 2`, `Delayed 10:30`).
   Cancelled rows dim the time and strike it through; the row stays visible for context.
2. **Home next-class card** — status is the first thing read; a cancelled next class shows
   the next real class instead.
3. **CR action** — overflow on today's slot only (not past or future days) → bottom sheet:
   status, optional new room / new time, optional 200-char note, confirm. Two taps after
   the sheet opens.
4. **Push** — "DBMS 10:00 cancelled — Lab session moved to Friday" style, section-scoped.
5. **History** — a class row can reveal "changed 4 min ago by <CR name>". Accountability
   without a feed.

## Failure modes and handling

| Risk | Mitigation |
|---|---|
| Wrong section sees a status | RLS check on profile-derived section key; verified by a test |
| CR spams status changes | Append-only + UI shows last editor; rate limit 20/section/hour server-side |
| Battery drain | Foreground-only subscription |
| Push storms | Only CANCELLED / ROOM_CHANGED / DELAYED trigger push, deduped by slot+date within 5 min |
| Stale status next day | Status is date-scoped; tomorrow's class is a different row and defaults to scheduled |
| Timezone drift | `class_date` computed in Asia/Kolkata on both client and server |

## Rollout

- Migration `20261224xxxxxx_class_status_events.sql` (table, view, RLS, permission seed).
- `AppConfig` remote flag `feature_class_status` so the surface can be disabled without a
  release.
- Ships as **v1.4.0** (4004000). 1.3.0 is released and force-gated; a new feature cannot
  ride it.
- ADR: `.codex/decisions/ADR-20261224-live-class-board.md`.

## Work breakdown

1. Migration + RLS + permission seed (no app change, safe to ship alone).
2. Room entity/dao + repository read path from the view + sync.
3. CR write path + pending queue.
4. Realtime subscription + lifecycle.
5. UI: timetable chip, CR sheet, home card.
6. Push wiring through the existing edge function.
7. Tests: latest-wins, date scoping, section isolation, offline flush.

## Open questions

1. **Attribution** — show "changed by <CR name>" to students, or keep it anonymous? Proposal:
   show it; it is the cheapest anti-abuse measure.
2. **Attendance tie-in** — when a class is cancelled, should the app offer to mark that
   attendance entry as cancelled? Proposal: offer a one-tap prompt, never auto-apply.
3. **Scope of push** — notify on all three statuses, or only CANCELLED? Proposal: all three,
   deduped.
