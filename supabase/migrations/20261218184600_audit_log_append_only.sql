-- Audit history is append-only for every DML caller, including service_role.
-- The statement-level trigger also rejects zero-row UPDATE/DELETE and TRUNCATE.
CREATE OR REPLACE FUNCTION public.campusone_reject_audit_mutation()
RETURNS trigger
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
  RAISE EXCEPTION 'Audit history is append-only' USING ERRCODE = '42501';
END;
$$;

REVOKE ALL ON FUNCTION public.campusone_reject_audit_mutation()
  FROM PUBLIC, anon, authenticated, service_role;

CREATE TRIGGER campusone_audit_append_only
BEFORE UPDATE OR DELETE OR TRUNCATE ON public.audit_logs
FOR EACH STATEMENT EXECUTE FUNCTION public.campusone_reject_audit_mutation();

ALTER TABLE public.audit_logs ENABLE ALWAYS TRIGGER campusone_audit_append_only;

-- Defense in depth; preserve existing SELECT/INSERT rights and RLS policies.
REVOKE UPDATE, DELETE, TRUNCATE, TRIGGER ON TABLE public.audit_logs
  FROM PUBLIC, anon, authenticated, service_role;
