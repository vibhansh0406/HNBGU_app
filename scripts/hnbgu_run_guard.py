"""Gate automatic monitor jobs after runner queueing; manual runs remain explicit."""
from __future__ import annotations

CADENCE_MS = 20 * 60 * 1000
ACTIVE_HEARTBEAT_MS = 90 * 60 * 1000


def should_start_automatic(latest: dict | None, now_ms: int, reason: str = "auto") -> bool:
    if latest is None:
        return True
    started = int(latest["started_at"])
    heartbeat = int(latest["heartbeat_at"])
    if latest["status"] == "RUNNING" and heartbeat > now_ms - ACTIVE_HEARTBEAT_MS:
        return False
    if reason == "change":
        # A Worker-detected change bypasses the 20-minute cadence: scan as soon
        # as the runner is free. Active runs still block.
        return True
    return started <= now_ms - CADENCE_MS


def latest_production_run(session, api_url: str, headers: dict) -> dict | None:
    response = session.get(
        f"{api_url}/rest/v1/hnbgu_monitor_runs",
        params={"select": "status,started_at,heartbeat_at",
                "trigger_type": "in.(schedule,workflow_dispatch)",
                "order": "started_at.desc", "limit": "1"},
        headers=headers, timeout=20,
    )
    response.raise_for_status()
    rows = response.json()
    if not isinstance(rows, list) or len(rows) > 1:
        raise RuntimeError("Unexpected monitor freshness response")
    return rows[0] if rows else None


def monitor_paused(session, api_url: str, headers: dict) -> bool:
    """Fail closed unless the database explicitly reports the monitor as running."""
    response = session.post(
        f"{api_url}/rest/v1/rpc/service_monitor_state",
        json={}, headers=headers, timeout=20,
    )
    response.raise_for_status()
    data = response.json()
    if not isinstance(data, dict) or not isinstance(data.get("paused"), bool):
        raise RuntimeError("Unexpected monitor pause response")
    return data["paused"]
