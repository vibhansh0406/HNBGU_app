# ADR — Enforce role-managed profile metadata
Status: Accepted for implementation; production verification required.

## Decision
Preserve public profile self-service while enforcing existing server-side
authorization for privileged metadata on INSERT and UPDATE. Apply a row
trigger before role enforcement. Reuse the active staff, admin and capability
checks; do not introduce a service-role exception or a new role model.
Role-verification changes require MANAGE_ROLES; scope changes require
MANAGE_USERS, matching existing administrative RPCs. This is more restrictive
than the original draft's staff-only check and does not expand RLS rights.
The default values used by current Android profile upserts stay valid.

## Verification and operation
The migration bootstrap CI will apply the forward migration and test
ordinary student editing, default upserts, protected changes and service
requests on an isolated database. Run the separately maintained real Auth
regression after production migration, with encrypted reporting and cleanup.
Do not alter existing profile data as part of this migration. Rollback
requires a reviewed forward migration; removing the guard weakens protection.

No APK release is authorized by this decision.
