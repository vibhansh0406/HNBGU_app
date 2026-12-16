-- Expand scan outcomes used by the monitor's source-version cache and retry cooldown.
-- Existing rows remain valid; this only permits more precise, safe scan states.
alter table public.academic_document_scans
    drop constraint if exists academic_document_scans_status_check;

alter table public.academic_document_scans
    add constraint academic_document_scans_status_check
    check (
        status = any (array[
            'PARSED'::text,
            'NO_MATCH'::text,
            'FAILED'::text,
            'CALENDAR_PARSED'::text,
            'CALENDAR_NO_MATCH'::text,
            'STRUCTURED_ROUTED'::text,
            'STRUCTURED_REVIEW'::text
        ])
    );

comment on constraint academic_document_scans_status_check
    on public.academic_document_scans
    is 'Supports calendar scans, structured academic routing, private review and transient AI failure cooldowns.';
