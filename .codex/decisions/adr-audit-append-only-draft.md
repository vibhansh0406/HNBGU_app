# ADR draft: Protect audit history from mutation (#75)

Status: PROPOSED, founder review required. No migration has been applied.

## Context
The repository schema has RLS and revokes update/delete for ordinary API roles on public.audit_logs, but privileged service_role can bypass RLS. Audit history is used for administrative accountability. Every audit event must be appended; no actor should silently rewrite or erase it by ordinary SQL.

## Proposal
Add a BEFORE statement trigger for UPDATE, DELETE and TRUNCATE that always raises, enabled ALWAYS, with no role or session-variable exception. A separate draft SQL candidate is under .codex/proposals, outside supabase/migrations, and is not executable by the migration workflow. INSERT and existing RLS/permissions remain unchanged. This includes service_role and SECURITY DEFINER execution under normal trigger enforcement.

## Limits and risks
PostgreSQL table owners/superusers or roles able to alter the table/function can disable/drop triggers or change ownership: a trigger alone cannot make data immutable against database administrators. Separate DDL privileges, audit administrative actions, backups and external immutable retention are needed for a stronger threat model. Logical replication, restore, bulk maintenance and cascades that mutate audit rows may be blocked. Audit existing dependencies and operations on a disposable clone first.

## Retention and correction
The candidate intentionally has no emergency bypass, including for service_role. Correct erroneous entries with a new event referring to the old one; do not rewrite history. Define a legally justified retention period, data minimisation, privacy erasure handling, export integrity, recovery and free-tier capacity before activation. Physical pruning conflicts with unconditional UPDATE/DELETE/TRUNCATE prohibition; no pruning implementation is approved. Consider immutable, access-controlled export plus partition archival/retirement only after a separately reviewed design, explicit founder approval and testing. DDL-based removal can bypass a DML trigger, so it must be restricted and logged. Never silently disable triggers.

## Pre-activation checklist
- Inventory policies, privileges, SECURITY DEFINER functions, foreign keys, ETL, backup/restore and replication against the current deployed schema; assess whether any depends on mutating audit_logs.
- On a disposable database in one transaction, test INSERT for an authorized writer; UPDATE, DELETE and TRUNCATE for each applicable normal and service role; SECURITY DEFINER paths and session_replication_role behaviour; verify original contents unchanged. Unprivileged permission denial is distinct from trigger denial.
- Confirm safe retention decision, capacity projection, observability, tested backup and recovery, DDL controls and owner/superuser limitations.
- Obtain explicit founder approval, then place a reviewed timestamped migration in the normal migration path and use the authorised workflow. This branch is proposal only.
- A rollback requires its own reviewed migration, change record and approval; it weakens the guarantee. Do not disable the trigger casually.
