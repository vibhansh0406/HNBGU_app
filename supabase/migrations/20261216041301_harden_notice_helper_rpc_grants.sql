-- Keep the internal notice deletion trigger non-callable through the Data API.
-- PostgreSQL checks EXECUTE privilege when the trigger is created; existing
-- triggers still execute through their trigger event.
revoke execute on function public.campusone_delete_notice_notifications()
  from public, anon, authenticated, service_role;

-- This SECURITY DEFINER helper is used by the notices RLS policy.
-- Keep it available to signed-in app users and the server, not anonymous clients.
revoke execute on function public.campusone_notice_author_college(text, uuid)
  from public, anon;
grant execute on function public.campusone_notice_author_college(text, uuid)
  to authenticated, service_role;
