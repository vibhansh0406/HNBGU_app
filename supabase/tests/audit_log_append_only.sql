-- CI fixture only; do not execute on production.
BEGIN;

INSERT INTO public.audit_logs (id, action)
VALUES ('c1000000-0000-4000-8000-000000000075', 'ci_audit_guard');

DO $$
BEGIN
  BEGIN
    UPDATE public.audit_logs SET action = 'changed' WHERE false;
    RAISE EXCEPTION 'Owner UPDATE was accepted';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
  BEGIN
    DELETE FROM public.audit_logs WHERE false;
    RAISE EXCEPTION 'Owner DELETE was accepted';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
  BEGIN
    TRUNCATE public.audit_logs;
    RAISE EXCEPTION 'Owner TRUNCATE was accepted';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
END $$;

SET LOCAL ROLE service_role;
INSERT INTO public.audit_logs (id, action)
VALUES ('c1000000-0000-4000-8000-000000000076', 'ci_service_append');

DO $$
BEGIN
  BEGIN
    UPDATE public.audit_logs SET action = 'changed'
    WHERE id = 'c1000000-0000-4000-8000-000000000075';
    RAISE EXCEPTION 'Service UPDATE was accepted';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
  BEGIN
    DELETE FROM public.audit_logs
    WHERE id = 'c1000000-0000-4000-8000-000000000075';
    RAISE EXCEPTION 'Service DELETE was accepted';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
  BEGIN
    TRUNCATE public.audit_logs;
    RAISE EXCEPTION 'Service TRUNCATE was accepted';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
END $$;
RESET ROLE;

DO $$
BEGIN
  IF (SELECT count(*) FROM public.audit_logs WHERE
    (id = 'c1000000-0000-4000-8000-000000000075' AND action = 'ci_audit_guard')
    OR (id = 'c1000000-0000-4000-8000-000000000076' AND action = 'ci_service_append')) <> 2 THEN
    RAISE EXCEPTION 'Append-only readback failed';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_trigger
    WHERE tgrelid = 'public.audit_logs'::regclass
      AND tgname = 'campusone_audit_append_only' AND tgenabled = 'A') THEN
    RAISE EXCEPTION 'Audit guard must remain enabled always';
  END IF;
END $$;

ROLLBACK;
