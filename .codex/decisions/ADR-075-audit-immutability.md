# ADR — Append-only audit history
Status: Accepted for implementation; isolated CI and founder-approved migration required.

## Context
Audit rows are evidence of privileged operations. RLS is necessary but cannot
alone enforce immutability for callers that bypass RLS. An ordinary API
service credential must not be able to rewrite or erase audit history.

## Decision
Add a BEFORE UPDATE OR DELETE OR TRUNCATE statement trigger to audit_logs.
Raise SQLSTATE 42501 for every caller, with no service-role exception.
ENABLE ALWAYS ensures the trigger operates in normal and replication
trigger modes. Revoke mutation and trigger-creation grants from API roles
as defense in depth. Leave INSERT, SELECT and existing RLS policies in
place. No existing audit data is rewritten or pruned.

Database administrators with schema/DDL control can still disable or
remove triggers; immutable backups or an external append-only store are
needed for protection against a compromised database owner. This migration
does not pretend to provide that assurance.

## Retention
Do not implement a timed pruning job, bypass flag or DELETE exception.
Agree a retention period and privacy requirements with the founder first.
For future archival, prefer integrity-verified export and partition
retirement under a separately approved, auditable maintenance procedure;
document access, retention, backup and restore checks. Until policy is
approved, retain all existing rows. Monitor growth and free-tier capacity.

## Verification
Run rollback-only isolated CI checks for ordinary INSERT and service-role
INSERT, statement-level UPDATE/DELETE/TRUNCATE rejection even as the database
owner, service-role mutation denial, and readback. Verify deployed trigger
and grants after the reviewed migration. Never run the regression against
live data. Rollback requires a separately approved forward migration.
