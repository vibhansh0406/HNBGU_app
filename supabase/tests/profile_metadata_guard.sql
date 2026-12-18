-- Isolated bootstrap database only. No changes survive the transaction.
BEGIN;
INSERT INTO auth.users (id, email)
VALUES ('c1000000-0000-4000-8000-000000000082', 'profile-guard-ci@example.invalid');
INSERT INTO public.profiles (id, email)
VALUES ('c1000000-0000-4000-8000-000000000082', 'profile-guard-ci@example.invalid')
ON CONFLICT (id) DO NOTHING;

SET LOCAL ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', 'c1000000-0000-4000-8000-000000000082', true);
SELECT set_config('request.jwt.claims', '{"sub":"c1000000-0000-4000-8000-000000000082","role":"authenticated"}', true);

DO $$
BEGIN
  UPDATE public.profiles SET full_name = 'CI test'
  WHERE id = auth.uid();
  IF NOT FOUND THEN RAISE EXCEPTION 'Ordinary profile edit failed'; END IF;

  -- Existing production RLS does not permit authenticated INSERT, even on
  -- upsert. Preserve that policy and verify harmless echoes on PATCH.
  UPDATE public.profiles SET full_name = 'CI default echo',
    moderator_scope = '', is_moderator_approved = false
  WHERE id = auth.uid();
  IF NOT FOUND THEN RAISE EXCEPTION 'Ordinary profile metadata echo failed'; END IF;
  BEGIN
    INSERT INTO public.profiles (id, full_name, moderator_scope, is_moderator_approved)
    VALUES (auth.uid(), 'CI upsert', '', false)
    ON CONFLICT (id) DO UPDATE SET full_name = excluded.full_name;
    RAISE EXCEPTION 'Existing INSERT restriction was bypassed';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;

  BEGIN
    UPDATE public.profiles SET is_moderator_approved = true WHERE id = auth.uid();
    RAISE EXCEPTION 'Protected update was not rejected';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
  BEGIN
    UPDATE public.profiles SET verified_role = true WHERE id = auth.uid();
    RAISE EXCEPTION 'Protected update was not rejected';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
  BEGIN
    UPDATE public.profiles SET moderator_scope = 'CI fixture' WHERE id = auth.uid();
    RAISE EXCEPTION 'Protected update was not rejected';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
  BEGIN
    INSERT INTO public.profiles (id, is_moderator_approved)
    VALUES (auth.uid(), true)
    ON CONFLICT (id) DO UPDATE SET is_moderator_approved = excluded.is_moderator_approved;
    RAISE EXCEPTION 'Protected upsert was not rejected';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
END $$;
RESET ROLE;

DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM public.profiles
      WHERE id = 'c1000000-0000-4000-8000-000000000082'
        AND full_name = 'CI default echo' AND role = 'STUDENT'
        AND NOT is_moderator_approved AND NOT verified_role AND moderator_scope = '') THEN
    RAISE EXCEPTION 'Profile guard readback failed';
  END IF;
END $$;

-- Build a privileged fixture only in this rollback-only test database.
ALTER TABLE public.profiles DISABLE TRIGGER campusone_enforce_role;
UPDATE public.profiles SET role = 'ADMIN'
WHERE id = 'c1000000-0000-4000-8000-000000000082';
ALTER TABLE public.profiles ENABLE TRIGGER campusone_enforce_role;
INSERT INTO public.role_permissions (role, permission)
VALUES ('ADMIN', 'MANAGE_USERS') ON CONFLICT DO NOTHING;
DELETE FROM public.role_permissions WHERE role = 'ADMIN' AND permission = 'MANAGE_ROLES';
SET LOCAL ROLE authenticated;
DO $$
BEGIN
  UPDATE public.profiles SET moderator_scope = 'CI authorized fixture'
  WHERE id = auth.uid();
  IF NOT FOUND THEN RAISE EXCEPTION 'Authorized staff write failed'; END IF;
  BEGIN
    UPDATE public.profiles SET verified_role = true WHERE id = auth.uid();
    RAISE EXCEPTION 'Missing role-management capability was not rejected';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
END $$;
RESET ROLE;
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM public.profiles
      WHERE id = 'c1000000-0000-4000-8000-000000000082'
      AND moderator_scope = 'CI authorized fixture' AND NOT verified_role) THEN
    RAISE EXCEPTION 'Authorized write readback failed';
  END IF;
END $$;

-- A service request without an authorized human identity cannot change fields.
SELECT set_config('request.jwt.claim.sub', '', true);
SELECT set_config('request.jwt.claims', '{"role":"service_role"}', true);
SET LOCAL ROLE service_role;
DO $$
BEGIN
  BEGIN
    UPDATE public.profiles SET verified_role = true
    WHERE id = 'c1000000-0000-4000-8000-000000000082';
    RAISE EXCEPTION 'Non-human write was not rejected';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
END $$;
RESET ROLE;
ROLLBACK;
