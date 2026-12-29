-- Narrow service-role RPCs so the owner's Telegram bot can read and toggle the
-- HNBGU monitor pause flag. monitor_controls is locked down (RLS, no grants to
-- service_role), so the bot cannot (and must not) touch the table directly.
-- Only service_role may execute these; the webhook enforces the owner chat id
-- and Telegram secret-token header before calling them.

create or replace function public.service_monitor_state()
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select jsonb_build_object(
    'paused', coalesce((select paused from public.monitor_controls where singleton), false),
    'drafts_paused', coalesce((select drafts_paused from public.monitor_controls where singleton), false)
  );
$$;

create or replace function public.service_set_monitor_paused(p_paused boolean)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_changed boolean := false;
begin
  if p_paused is null then
    raise exception 'p_paused is required' using errcode = '22023';
  end if;
  update public.monitor_controls
     set paused = p_paused
   where singleton
     and paused is distinct from p_paused;
  v_changed := found;
  if v_changed then
    insert into public.monitor_control_log(actor, action, target)
    values (
      '00000000-0000-0000-0000-000000000000'::uuid,
      case when p_paused then 'PAUSE' else 'RESUME' end,
      'telegram-bot'
    );
  end if;
  return jsonb_build_object('paused', p_paused, 'changed', v_changed);
end $$;

revoke all on function public.service_monitor_state() from public, anon, authenticated;
revoke all on function public.service_set_monitor_paused(boolean) from public, anon, authenticated;
grant execute on function public.service_monitor_state() to service_role;
grant execute on function public.service_set_monitor_paused(boolean) to service_role;

notify pgrst, 'reload schema';
