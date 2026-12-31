-- Run after both academic catalogue migrations and two imports of the same
-- bundle in an isolated database.
begin;
set local role authenticated;
select set_config('request.jwt.claim.sub', '11111111-1111-4111-8111-111111111111', true);
do $$
begin
    if (select count(*) from public.academic_catalogue_programmes where catalogue_version = '1.0.0') <> 121
       or (select count(*) from public.academic_catalogue_offerings where catalogue_version = '1.0.0') <> 68
       or (select count(*) from public.academic_catalogue_terms where catalogue_version = '1.0.0') <> 4 then
        raise exception 'Incomplete or duplicate catalogue import';
    end if;
    if (select count(*) from public.academic_catalogue_programmes
        where catalogue_version = '1.0.0' and teaching_campus_id = 'CAMPUS_SRINAGAR_UNSPECIFIED') <> 54 then
        raise exception 'Unverified campus assignments changed';
    end if;
    if (select count(*) from public.academic_catalogue_campuses
        where catalogue_version = '1.0.0' and is_physical_campus) <> 2 then
        raise exception 'Unexpected physical campuses';
    end if;
    begin
        delete from public.academic_catalogue_programmes;
        raise exception 'Authenticated student can delete catalogue data';
    exception when insufficient_privilege then null;
    end;
end
$$;

reset role;
set local role anon;
do $$
begin
    begin
        perform count(*) from public.academic_catalogue_terms;
        raise exception 'Anonymous client can read the catalogue terms';
    exception when insufficient_privilege then null;
    end;
end
$$;
rollback;
