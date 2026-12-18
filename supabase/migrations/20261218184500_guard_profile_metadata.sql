-- Keep profile authorization metadata server-controlled. The existing role
-- trigger and RLS remain in force; this guard does not grant any new access.
CREATE OR REPLACE FUNCTION public.campusone_guard_profile_metadata()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  can_manage_roles boolean := false;
  can_manage_users boolean := false;
BEGIN
  IF auth.uid() IS NOT NULL
     AND coalesce(public.campusone_is_admin(), false)
     AND coalesce(public.campusone_is_staff(), false) THEN
    can_manage_roles := coalesce(public.campusone_has_permission('MANAGE_ROLES'), false);
    can_manage_users := coalesce(public.campusone_has_permission('MANAGE_USERS'), false);
  END IF;

  IF TG_OP = 'INSERT' THEN
    IF (NOT can_manage_roles AND (
          NEW.is_moderator_approved IS DISTINCT FROM false
          OR NEW.verified_role IS DISTINCT FROM false))
       OR (NOT can_manage_users AND NEW.moderator_scope IS DISTINCT FROM ''::text) THEN
      RAISE EXCEPTION 'Protected profile metadata' USING ERRCODE = '42501';
    END IF;
  ELSE
    IF (NOT can_manage_roles AND (
          NEW.is_moderator_approved IS DISTINCT FROM OLD.is_moderator_approved
          OR NEW.verified_role IS DISTINCT FROM OLD.verified_role))
       OR (NOT can_manage_users AND NEW.moderator_scope IS DISTINCT FROM OLD.moderator_scope) THEN
      RAISE EXCEPTION 'Protected profile metadata' USING ERRCODE = '42501';
    END IF;
  END IF;
  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.campusone_guard_profile_metadata()
  FROM PUBLIC, anon, authenticated, service_role;

-- Alphabetically before campusone_enforce_role, including owner recovery.
CREATE TRIGGER a_campusone_guard_profile_metadata
BEFORE INSERT OR UPDATE ON public.profiles
FOR EACH ROW EXECUTE FUNCTION public.campusone_guard_profile_metadata();
