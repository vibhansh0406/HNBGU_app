# ADR — Campus life workflow and role ownership

Status: founder approved 2026-12-30. CampusOne remains offline-first; no new role and no revival of Community.

## Context
The active Flagship route bypassed the legacy events/club UI. Events could not be submitted without an approved club, while the feed had no club creation control. The admin event editor used a hard-coded club ID and current epoch rather than the entered date. Follow and RSVP were local-only, so reported membership and attendance counts were not authoritative. Clubs, syllabus and directory were absent from the study fingerprint. Admin feedback was not collected in the root UI. Event/club/lost-found notifications opened generic lists.

## Decision
- The Flagship route and staff screens share ClubEditorDialog and CampusEventEditorDialog and AdminViewModel mutation paths. Managers are existing Admin/Super Admin and approved Moderator accounts with MANAGE_EVENTS. Students and CRs can read eligible content and interact; no Club Admin role.
- Events use a real approved club ID or an explicit standalone event (empty club ID). The server derives the club name and forbids orphan links; a club with linked events cannot be deleted.
- Event time is strict YYYY-MM-DD HH:mm interpreted in Asia/Kolkata, stored in epoch millis. New events must be future-dated. Audience is chosen explicitly, defaulting to Entire HNBGU for staff.
- Follow and RSVP are per profile, unique by (content,user). RPCs lock parent row and atomically calculate counters, with self-only read policy and no direct writes. A follow is not a formal society membership; labels say followers. RSVP is not event registration.
- The feed RPC returns bounded 501-row snapshots per entity type plus private flags for this caller; the client replaces only complete snapshots. Feed refresh is separately throttled in-process and does not fetch academic data on each interaction. Cached data remains on failure. Interaction counters are refreshed on feed open/manual refresh rather than bumping global academic fingerprints on each tap.
- Existing fingerprint function is extended in place (preserving staging defaults and academic-calendar key). Role/college/audience filtering is enforced by RLS and the RPC. Active staff can manage eligible shared content. Old pending rows are not available to students.
- Root collects admin messages, scoped Room collectors restart on changed account/section, and notification target IDs are consumed by the actual Flagship screens.

## Verification
Staging SQL rolled back fixtures for two authenticated synthetic users, owner insert/edit/delete, duplicate follow, RSVP transitions, private flags, orphan rejection, student writes denied, hidden/pending and audience denial, linked-club deletion rejection. Signed release CI and manual handset smoke test are distinct gates. No new load test is initiated; no production data fixtures. Tests do not imply delivery of club FCM subscriptions or a formal club enrollment system. 

Ordered replay: previous shared migration sorts before the academic wrapper; the forward migration restores the verified non-recursive legacy fallback and unified wrapper after both historical migrations, without rewriting their history.
