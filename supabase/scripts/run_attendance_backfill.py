#!/usr/bin/env python3
"""Run bounded backfill batches against explicitly identified hosted staging only."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import time
from urllib.parse import urlsplit, unquote

PRODUCTION_REF = "eorgwoncslexxzauziwi"
SCRIPT = Path(__file__).with_name("attendance_backfill.sql")
PARITY = Path(__file__).with_name("attendance_parity_check.sql")


def staging_env(ref):
    if not re.fullmatch(r"[a-z0-9]{20}", ref) or ref == PRODUCTION_REF:
        raise SystemExit("Invalid staging project reference or production target")
    url = urlsplit(os.environ.get("STAGING_SUPABASE_DB_URL", ""))
    user = unquote(url.username or "")
    host = url.hostname or ""
    direct = host == f"db.{ref}.supabase.co"
    pooler = host.endswith(".pooler.supabase.com") and user.endswith("." + ref)
    if url.scheme not in ("postgres", "postgresql") or not (direct or pooler):
        raise SystemExit("STAGING_SUPABASE_DB_URL does not match the staging project")
    if not url.password or not user or (url.path or "/postgres") != "/postgres":
        raise SystemExit("Expected staging PostgreSQL credentials/database")
    env = {k: v for k, v in os.environ.items() if not k.startswith("PG")}
    env.pop("STAGING_SUPABASE_DB_URL", None)
    env.update(PGHOST=host, PGPORT=str(url.port or 5432), PGUSER=user,
               PGPASSWORD=unquote(url.password), PGDATABASE="postgres",
               PGSSLMODE="require", PGCONNECT_TIMEOUT="10")
    return env


def checkpoint(path, value):
    tmp = path.with_suffix(path.suffix + ".tmp")
    fd = os.open(tmp, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    with os.fdopen(fd, "w") as f:
        json.dump(value, f)
        f.flush()
        os.fsync(f.fileno())
    os.replace(tmp, path)


def psql(env, script, variables=()):
    return subprocess.run(
        ["psql", "-X", "-qAt", "-v", "ON_ERROR_STOP=1", "-v", "VERBOSITY=verbose",
         *variables, "-f", str(script)], env=env, capture_output=True, text=True,
        timeout=60, check=False)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--staging-ref", required=True)
    parser.add_argument("--checkpoint", type=Path, required=True)
    parser.add_argument("--legacy-authoritative", action="store_true", required=True,
                        help="Confirm no compact clients can write and legacy is authoritative")
    args = parser.parse_args()
    env = staging_env(args.staging_ref)
    state = {"project": args.staging_ref, "cursor": "", "done": False}
    if args.checkpoint.exists():
        state = json.loads(args.checkpoint.read_text())
        if state.get("project") != args.staging_ref:
            raise SystemExit("Checkpoint belongs to another project")
    size = 10
    failures = 0
    while not state["done"]:
        start = time.monotonic()
        try:
            result = psql(env, SCRIPT, ["-v", "legacy_authoritative=1",
                "-v", "after_user=" + state["cursor"], "-v", f"batch_users={size}"])
        except subprocess.TimeoutExpired:
            raise SystemExit("Client timed out; rerun with the same checkpoint")
        if result.returncode:
            # Never print stderr (it can contain connection or data details).
            retryable = any(code in result.stderr for code in ("55P03", "57014", "40P01"))
            failures += 1
            if not retryable or failures > 5:
                raise SystemExit("Batch failed; checkpoint unchanged. Inspect staging SQL logs.")
            size = max(1, size // 2)
            time.sleep(min(2 ** failures, 20))
            continue
        lines = [line for line in result.stdout.splitlines() if line.startswith("{")]
        if len(lines) != 1:
            raise SystemExit("Missing committed batch result; checkpoint unchanged")
        batch = json.loads(lines[0])
        state = {"project": args.staging_ref, "cursor": batch["next_cursor"],
                 "done": bool(batch["done"])}
        checkpoint(args.checkpoint, state)
        elapsed = time.monotonic() - start
        print(f"committed users={batch['users']} sessions={batch['sessions']} "
              f"changes={batch['changes']} elapsed={elapsed:.2f}s", flush=True)
        failures = 0
        if elapsed > 5:
            size = max(1, size // 2)
        elif elapsed < 2:
            size = min(25, size + 5)
        time.sleep(1)
    result = psql(env, PARITY)
    if result.returncode:
        raise SystemExit("Full parity query failed; staging cutover blocked")
    counts = result.stdout.strip().split("|")
    if len(counts) < 9 or counts[0] != counts[1] or counts[2:4] != ["0", "0"]:
        raise SystemExit("Full parity mismatch; staging cutover blocked; start a new checkpoint after investigation")
    print("Full parity passed (canonical session counts equal, missing=0, extra=0); inspect diagnostics separately.")


if __name__ == "__main__":
    main()
