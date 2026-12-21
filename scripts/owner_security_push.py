"""Deliver owner security alerts via the existing Supabase push function."""
import json
import os
import urllib.request
from urllib.error import HTTPError, URLError


def request(base, key, path, payload):
    req = urllib.request.Request(
        base + path, data=json.dumps(payload).encode(), method="POST",
        headers={"apikey": key, "Authorization": "Bearer " + key, "Content-Type": "application/json"},
    )
    with urllib.request.urlopen(req, timeout=45) as response:
        raw = response.read()
        return json.loads(raw) if raw else None


def deliver(base, key, call=request):
    rows = call(base, key, "/rest/v1/rpc/owner_security_claim", {"p_limit": 20})
    sent = failed = 0
    for row in rows:
        ok = False
        try:
            result = call(base, key, "/functions/v1/send-notification", {
                "user_ids": [row["owner_id"]], "title": "CampusOne security alert",
                "body": row["title"], "category": "admin_alert",
                "target_type": "OWNER_SECURITY", "target_id": row["alert_id"],
                "dedupe_key": "owner_security:" + row["alert_id"],
            })
            ok = bool(result and result.get("ok") is True and result.get("sent", 0) > 0
                      and result.get("failed", 0) == 0)
        except (HTTPError, URLError, TimeoutError, ValueError, KeyError):
            pass
        # A failed acknowledgement leaves the lease to expire before retry.
        call(base, key, "/rest/v1/rpc/owner_security_finish", {
            "p_id": row["alert_id"], "p_lease": row["lease"], "p_sent": ok,
        })
        sent += int(ok)
        failed += int(not ok)
    return sent, failed


if __name__ == "__main__":
    url = os.environ["SUPABASE_URL"].rstrip("/")
    if not url.startswith("https://"):
        raise SystemExit("HTTPS Supabase URL required")
    sent, failed = deliver(url, os.environ["SUPABASE_SERVICE_ROLE_KEY"])
    print(f"Owner security push accepted={sent}, deferred={failed}")
