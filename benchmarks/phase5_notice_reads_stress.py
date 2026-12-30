#!/usr/bin/env python3
"""
CampusOne Phase 5 — Notice Read-State Scalability Stress Test
Compares 4 storage architectures at 100, 1,000, 5,000, 10,000, and 50,000
read notices per user on local PostgreSQL 15:
  A. single_text_array  : (user_id uuid PK, read_ids text[])
  B. chunked_text_array : (user_id uuid, bucket_id smallint, read_ids text[], PK(user_id, bucket_id))
                          with 64 hash buckets (abs(hashtext(notice_id)) % 64)
  C. compact_relational : (user_id uuid, notice_seq integer, PK(user_id, notice_seq))
  D. bitmap_blocks      : (user_id uuid, block_id integer, bits bytea, PK(user_id, block_id))
                          1024 bits (128 bytes) per block using stable integer notice_seq
"""
import json
import subprocess
import time
from concurrent.futures import ThreadPoolExecutor

PSQL = ["psql", "-h", "/tmp/pgsock", "-p", "54322", "-U", "postgres", "-d", "postgres", "-v", "ON_ERROR_STOP=1", "-qAt"]

def run_sql(sql: str) -> str:
    res = subprocess.run(PSQL + ["-c", sql], capture_output=True, text=True)
    if res.returncode != 0:
        raise RuntimeError(f"SQL failed:\n{res.stderr}\nQuery:\n{sql[:400]}")
    return res.stdout.strip()

def setup_schema():
    run_sql("""
    DROP SCHEMA IF EXISTS nr_bench CASCADE;
    CREATE SCHEMA nr_bench;

    -- A: Single text[] per user
    CREATE TABLE nr_bench.a_single_array (
      user_id uuid PRIMARY KEY,
      read_ids text[] NOT NULL DEFAULT '{}'::text[],
      updated_at bigint NOT NULL DEFAULT 0
    );

    -- B: Chunked text[] (64 hash buckets per user -> ~16 items/bucket at 1k, ~781 at 50k)
    CREATE TABLE nr_bench.b_chunked_array (
      user_id uuid NOT NULL,
      bucket_id smallint NOT NULL,
      read_ids text[] NOT NULL DEFAULT '{}'::text[],
      updated_at bigint NOT NULL DEFAULT 0,
      PRIMARY KEY (user_id, bucket_id)
    );

    -- C: Compact relational with surrogate integer notice_seq (no secondary index)
    CREATE TABLE nr_bench.c_compact_rel (
      user_id uuid NOT NULL,
      notice_seq integer NOT NULL,
      PRIMARY KEY (user_id, notice_seq)
    );

    -- D: 1-bit-per-notice bitmap blocks (128 bytes = 1,024 notices per block)
    CREATE TABLE nr_bench.d_bitmap_blocks (
      user_id uuid NOT NULL,
      block_id integer NOT NULL,
      bits bytea NOT NULL DEFAULT decode(repeat('00', 128), 'hex'),
      updated_at bigint NOT NULL DEFAULT 0,
      PRIMARY KEY (user_id, block_id)
    );

    -- Mark/unmark helper functions for each architecture
    CREATE FUNCTION nr_bench.mark_a(p_uid uuid, p_id text) RETURNS void LANGUAGE plpgsql AS $$
    BEGIN
      INSERT INTO nr_bench.a_single_array (user_id, read_ids, updated_at)
      VALUES (p_uid, ARRAY[p_id], 1)
      ON CONFLICT (user_id) DO UPDATE SET
        read_ids = CASE WHEN p_id = ANY(nr_bench.a_single_array.read_ids)
                        THEN nr_bench.a_single_array.read_ids
                        ELSE array_append(nr_bench.a_single_array.read_ids, p_id) END,
        updated_at = 1;
    END $$;

    CREATE FUNCTION nr_bench.unmark_a(p_uid uuid, p_id text) RETURNS void LANGUAGE sql AS $$
      UPDATE nr_bench.a_single_array SET read_ids = array_remove(read_ids, p_id) WHERE user_id = p_uid;
    $$;

    CREATE FUNCTION nr_bench.mark_b(p_uid uuid, p_id text) RETURNS void LANGUAGE plpgsql AS $$
    DECLARE v_b smallint := (abs(hashtext(p_id)) % 64)::smallint;
    BEGIN
      INSERT INTO nr_bench.b_chunked_array (user_id, bucket_id, read_ids, updated_at)
      VALUES (p_uid, v_b, ARRAY[p_id], 1)
      ON CONFLICT (user_id, bucket_id) DO UPDATE SET
        read_ids = CASE WHEN p_id = ANY(nr_bench.b_chunked_array.read_ids)
                        THEN nr_bench.b_chunked_array.read_ids
                        ELSE array_append(nr_bench.b_chunked_array.read_ids, p_id) END,
        updated_at = 1;
    END $$;

    CREATE FUNCTION nr_bench.unmark_b(p_uid uuid, p_id text) RETURNS void LANGUAGE sql AS $$
      UPDATE nr_bench.b_chunked_array
      SET read_ids = array_remove(read_ids, p_id)
      WHERE user_id = p_uid AND bucket_id = (abs(hashtext(p_id)) % 64)::smallint;
    $$;

    CREATE FUNCTION nr_bench.mark_c(p_uid uuid, p_seq int) RETURNS void LANGUAGE sql AS $$
      INSERT INTO nr_bench.c_compact_rel (user_id, notice_seq) VALUES (p_uid, p_seq) ON CONFLICT DO NOTHING;
    $$;

    CREATE FUNCTION nr_bench.unmark_c(p_uid uuid, p_seq int) RETURNS void LANGUAGE sql AS $$
      DELETE FROM nr_bench.c_compact_rel WHERE user_id = p_uid AND notice_seq = p_seq;
    $$;

    CREATE FUNCTION nr_bench.mark_d(p_uid uuid, p_seq int) RETURNS void LANGUAGE plpgsql AS $$
    DECLARE
      v_blk int := p_seq / 1024;
      v_bit int := p_seq % 1024;
      v_byte int := v_bit / 8;
      v_mask int := 1 << (v_bit % 8);
      v_bits bytea;
    BEGIN
      SELECT bits INTO v_bits FROM nr_bench.d_bitmap_blocks
      WHERE user_id = p_uid AND block_id = v_blk FOR UPDATE;
      IF NOT FOUND THEN
        v_bits := decode(repeat('00', 128), 'hex');
      END IF;
      v_bits := set_byte(v_bits, v_byte, get_byte(v_bits, v_byte) | v_mask);
      INSERT INTO nr_bench.d_bitmap_blocks (user_id, block_id, bits, updated_at)
      VALUES (p_uid, v_blk, v_bits, 1)
      ON CONFLICT (user_id, block_id) DO UPDATE SET bits = EXCLUDED.bits, updated_at = 1;
    END $$;

    CREATE FUNCTION nr_bench.unmark_d(p_uid uuid, p_seq int) RETURNS void LANGUAGE plpgsql AS $$
    DECLARE
      v_blk int := p_seq / 1024;
      v_bit int := p_seq % 1024;
      v_byte int := v_bit / 8;
      v_mask int := (~(1 << (v_bit % 8))) & 255;
      v_bits bytea;
    BEGIN
      SELECT bits INTO v_bits FROM nr_bench.d_bitmap_blocks
      WHERE user_id = p_uid AND block_id = v_blk FOR UPDATE;
      IF FOUND THEN
        v_bits := set_byte(v_bits, v_byte, get_byte(v_bits, v_byte) & v_mask);
        UPDATE nr_bench.d_bitmap_blocks SET bits = v_bits, updated_at = 1
        WHERE user_id = p_uid AND block_id = v_blk;
      END IF;
    END $$;
    """)

def bench_scale(n: int):
    uid = "11111111-1111-1111-1111-111111111111"
    run_sql("""
      TRUNCATE nr_bench.a_single_array, nr_bench.b_chunked_array, nr_bench.c_compact_rel, nr_bench.d_bitmap_blocks;
    """)

    # Seed N read notices for 1 user (realistic 24-char notice IDs like "notice-2026-000001234567")
    run_sql(f"""
      WITH ids AS (
        SELECT g AS seq, 'notice-2026-' || lpad(g::text, 12, '0') AS nid
        FROM generate_series(1, {n}) g
      )
      INSERT INTO nr_bench.a_single_array (user_id, read_ids, updated_at)
      SELECT '{uid}'::uuid, array_agg(nid ORDER BY seq), 1 FROM ids;

      WITH ids AS (
        SELECT g AS seq, 'notice-2026-' || lpad(g::text, 12, '0') AS nid,
               (abs(hashtext('notice-2026-' || lpad(g::text, 12, '0'))) % 64)::smallint AS b
        FROM generate_series(1, {n}) g
      )
      INSERT INTO nr_bench.b_chunked_array (user_id, bucket_id, read_ids, updated_at)
      SELECT '{uid}'::uuid, b, array_agg(nid ORDER BY seq), 1 FROM ids GROUP BY b;

      INSERT INTO nr_bench.c_compact_rel (user_id, notice_seq)
      SELECT '{uid}'::uuid, g FROM generate_series(1, {n}) g;

      WITH blocks AS (
        SELECT DISTINCT (g / 1024)::int AS blk FROM generate_series(1, {n}) g
      )
      INSERT INTO nr_bench.d_bitmap_blocks (user_id, block_id, bits, updated_at)
      SELECT '{uid}'::uuid, blk, decode(repeat('ff', 128), 'hex'), 1 FROM blocks;

    """)
    for t in ("a_single_array", "b_chunked_array", "c_compact_rel", "d_bitmap_blocks"):
        run_sql(f"VACUUM ANALYZE nr_bench.{t};")

    results = {}
    archs = [
        ("a_single_array", "mark_a", "unmark_a", "text",
         f"SELECT json_build_object('read_ids', read_ids)::text FROM nr_bench.a_single_array WHERE user_id = '{uid}'"),
        ("b_chunked_array", "mark_b", "unmark_b", "text",
         f"SELECT json_agg(json_build_object('b', bucket_id, 'ids', read_ids))::text FROM nr_bench.b_chunked_array WHERE user_id = '{uid}'"),
        ("c_compact_rel", "mark_c", "unmark_c", "int",
         f"SELECT json_agg(notice_seq)::text FROM nr_bench.c_compact_rel WHERE user_id = '{uid}'"),
        ("d_bitmap_blocks", "mark_d", "unmark_d", "int",
         f"SELECT json_agg(json_build_object('b', block_id, 'bits', encode(bits, 'base64')))::text FROM nr_bench.d_bitmap_blocks WHERE user_id = '{uid}'"),
    ]

    for tbl, mark_fn, unmark_fn, kind, read_sql in archs:
        # 1. Storage & TOAST bytes
        sizes = run_sql(f"""
          SELECT
            pg_total_relation_size('nr_bench.{tbl}'),
            pg_relation_size('nr_bench.{tbl}'),
            pg_indexes_size('nr_bench.{tbl}'),
            coalesce(pg_total_relation_size(c.reltoastrelid), 0)
          FROM pg_class c
          JOIN pg_namespace ns ON ns.oid = c.relnamespace
          WHERE ns.nspname = 'nr_bench' AND c.relname = '{tbl}';
        """).split("|")
        total_b, heap_b, idx_b, toast_b = map(int, sizes)

        # 2. Full fetch latency & payload bytes
        t0 = time.perf_counter()
        payload = run_sql(read_sql)
        read_ms = (time.perf_counter() - t0) * 1000.0
        payload_bytes = len(payload.encode("utf-8"))

        # 3. 25 sequential mark-read + 5 mark-unread ops -> measure latency, WAL bytes, dead tuples
        lsn_start = run_sql("SELECT pg_current_wal_lsn();")
        t0 = time.perf_counter()
        if kind == "text":
            ops_sql = "\n".join(
                [f"SELECT nr_bench.{mark_fn}('{uid}', 'notice-2026-new-{i:06d}');" for i in range(25)] +
                [f"SELECT nr_bench.{unmark_fn}('{uid}', 'notice-2026-new-{i:06d}');" for i in range(5)]
            )
        else:
            ops_sql = "\n".join(
                [f"SELECT nr_bench.{mark_fn}('{uid}', {n + 100 + i});" for i in range(25)] +
                [f"SELECT nr_bench.{unmark_fn}('{uid}', {n + 100 + i});" for i in range(5)]
            )
        run_sql(ops_sql)
        write_ms_per_op = ((time.perf_counter() - t0) * 1000.0) / 30.0
        wal_bytes = int(run_sql(f"SELECT pg_wal_lsn_diff(pg_current_wal_lsn(), '{lsn_start}'::pg_lsn)::bigint;"))
        dead_tup = int(run_sql(f"""
          SELECT pg_stat_force_next_flush();
          SELECT n_dead_tup FROM pg_stat_user_tables WHERE schemaname='nr_bench' AND relname='{tbl}';
        """).splitlines()[-1] or 0)

        # 4. Concurrent 8-worker mark-read + unmark contention test on SAME user
        def worker(idx):
            if kind == "text":
                q = f"SELECT nr_bench.{mark_fn}('{uid}', 'notice-conc-{idx}'); SELECT nr_bench.{unmark_fn}('{uid}', 'notice-conc-{idx}');"
            else:
                q = f"SELECT nr_bench.{mark_fn}('{uid}', {n + 5000 + idx}); SELECT nr_bench.{unmark_fn}('{uid}', {n + 5000 + idx});"
            t_w = time.perf_counter()
            run_sql(q)
            return (time.perf_counter() - t_w) * 1000.0

        t_c0 = time.perf_counter()
        with ThreadPoolExecutor(max_workers=8) as ex:
            latencies = list(ex.map(worker, range(8)))
        conc_wall_ms = (time.perf_counter() - t_c0) * 1000.0

        results[tbl] = {
            "total_bytes": total_b,
            "heap_bytes": heap_b,
            "index_bytes": idx_b,
            "toast_bytes": toast_b,
            "read_ms": round(read_ms, 2),
            "payload_bytes": payload_bytes,
            "write_ms_per_op": round(write_ms_per_op, 2),
            "wal_bytes_per_op": round(wal_bytes / 30.0, 1),
            "dead_tuples_after_30_ops": dead_tup,
            "conc_8w_wall_ms": round(conc_wall_ms, 2),
            "conc_8w_max_ms": round(max(latencies), 2),
        }
    return results

if __name__ == "__main__":
    setup_schema()
    all_results = {}
    for n in [100, 1000, 5000, 10000, 50000]:
        all_results[str(n)] = bench_scale(n)
        print(f"=== Scale N={n} read notices / user ===", flush=True)
        for k, v in all_results[str(n)].items():
            print(f"  {k:16s} | size={v['total_bytes']:9d}B (toast={v['toast_bytes']:8d}B) | "
                  f"write={v['write_ms_per_op']:6.2f}ms/op | WAL={v['wal_bytes_per_op']:9.1f}B/op | "
                  f"conc8={v['conc_8w_wall_ms']:6.1f}ms | payload={v['payload_bytes']:9d}B", flush=True)
    with open("benchmarks/phase5_notice_reads_stress.json", "w") as f:
        json.dump(all_results, f, indent=2)
    run_sql("DROP SCHEMA nr_bench CASCADE;")
