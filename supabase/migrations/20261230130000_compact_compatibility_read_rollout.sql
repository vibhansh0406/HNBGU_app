-- Mixed APK rollout: legacy tables remain authoritative for all client writes.
-- Compact projections are used only if the caller's full projection is lossless.
-- No reverse mirrors, no legacy table retirement, no new client mutation grants.
SET LOCAL lock_timeout = '2s';

-- A notice read can itself be inserted by the inbox read trigger. The previous
-- depth predicate skipped those nested inserts. This mirror writes buckets only,
-- so there is no reverse trigger path and no recursion.
DROP TRIGGER IF EXISTS trg_notice_reads_mirror_to_buckets ON public.notice_reads;
CREATE TRIGGER trg_notice_reads_mirror_to_buckets
  AFTER INSERT OR DELETE ON public.notice_reads
  FOR EACH ROW EXECUTE FUNCTION public.campusone_trg_mirror_notice_read();

CREATE OR REPLACE FUNCTION public.campusone_get_compatible_attendance_snapshot()
RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path = ''
AS $$
DECLARE
  v_uid uuid := public.campusone_assert_active_user();
  v_equal boolean;
BEGIN
  WITH latest_notes AS (
    SELECT DISTINCT ON (subject_idx, sem_key, slot_idx)
      subject_idx, sem_key, slot_idx, note
    FROM public.attendance_journal WHERE user_id = v_uid
    ORDER BY subject_idx, sem_key, slot_idx, id DESC
  ), decoded AS (
    SELECT
      CASE WHEN left(b.slot_keys[s.idx + 1], 4) = 'att-'
           THEN b.slot_keys[s.idx + 1]
           ELSE m.subject_id || '_' || to_char(date '1970-01-01' + (b.base_epoch_day + b.slot_day_offsets[s.idx + 1]), 'YYYY-MM-DD') || '_' || b.slot_keys[s.idx + 1]
      END AS id,
      m.subject_id,
      to_char(date '1970-01-01' + (b.base_epoch_day + b.slot_day_offsets[s.idx + 1]), 'YYYY-MM-DD') AS date_iso,
      CASE ((get_byte(b.slots,s.idx/4) >> ((s.idx%4)*2)) & 3)
        WHEN 1 THEN 'ABSENT' WHEN 2 THEN 'PRESENT' WHEN 3 THEN 'CANCELLED' END AS status,
      coalesce(n.note,'') AS note
    FROM public.attendance_bitmaps b
    JOIN public.attendance_subject_map m ON m.user_id=b.user_id AND m.subject_idx=b.subject_idx
    CROSS JOIN LATERAL generate_series(0,coalesce(array_length(b.slot_day_offsets,1),0)-1) s(idx)
    LEFT JOIN latest_notes n ON n.subject_idx=b.subject_idx AND n.sem_key=b.sem_key AND n.slot_idx=s.idx
    WHERE b.user_id=v_uid AND ((get_byte(b.slots,s.idx/4) >> ((s.idx%4)*2)) & 3)<>0
  ), legacy AS (
    SELECT id,subject_id,date_iso,status,coalesce(note,'') AS note
    FROM public.attendance_logs WHERE user_id=v_uid::text
  ), diff AS (
    (SELECT * FROM legacy EXCEPT ALL SELECT * FROM decoded)
    UNION ALL
    (SELECT * FROM decoded EXCEPT ALL SELECT * FROM legacy)
  )
  SELECT NOT EXISTS (SELECT 1 FROM diff) INTO v_equal;
  -- Noncanonical identity, note truncation, duplicates and any drift all fall back.
  IF NOT v_equal THEN RETURN NULL; END IF;
  RETURN public.campusone_get_attendance_snapshot();
END $$;

CREATE OR REPLACE FUNCTION public.campusone_get_compatible_notice_reads()
RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path = ''
AS $$
DECLARE v_uid uuid := public.campusone_assert_active_user();
BEGIN
  RETURN (
    WITH compact AS (
      SELECT x.id FROM public.notice_reads_buckets b
      CROSS JOIN LATERAL unnest(b.read_ids) x(id) WHERE b.user_id=v_uid
    ), legacy AS (
      SELECT notice_id::text AS id FROM public.notice_reads WHERE user_id=v_uid
    ), diff AS (
      (SELECT * FROM legacy EXCEPT ALL SELECT * FROM compact)
      UNION ALL
      (SELECT * FROM compact EXCEPT ALL SELECT * FROM legacy)
    )
    SELECT CASE WHEN EXISTS (SELECT 1 FROM diff)
      THEN jsonb_build_object('ready',false)
      ELSE jsonb_build_object('ready',true,'ids',coalesce((SELECT jsonb_agg(id ORDER BY id) FROM compact),'[]'::jsonb))
    END
  );
END $$;

REVOKE ALL ON FUNCTION public.campusone_get_compatible_attendance_snapshot(), public.campusone_get_compatible_notice_reads() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.campusone_get_compatible_attendance_snapshot(), public.campusone_get_compatible_notice_reads() TO authenticated;
