"""Dispatch a bounded number of leased HNBGU digests."""
import time


def dispatch(session, api_url, headers, *, max_items=50, budget_seconds=240):
    deadline = time.monotonic() + budget_seconds
    accepted = deferred = 0

    def rpc(name, args):
        response = session.post(f"{api_url}/rest/v1/rpc/{name}", headers=headers, json=args, timeout=30)
        response.raise_for_status()
        return response.json()

    for _ in range(max_items):
        if time.monotonic() >= deadline:
            break
        row = rpc("monitor_claim_push", {})
        if not row:
            break
        outcome, error = "RETRY", ""
        try:
            response = session.post(f"{api_url}/functions/v1/send-notification",
                                    headers=headers, json=row["payload"], timeout=90)
            response.raise_for_status()
            result = response.json()
            if result.get("ok") is not True or int(result.get("failed") or 0) > 0:
                error = "Push provider reported incomplete delivery."
            elif int(result.get("sent") or 0) > 0:
                outcome = "FCM_ACCEPTED"
            elif row["payload"].get("persist_inbox") is True and int(result.get("inbox_count") or 0) > 0:
                outcome = "INBOX_ONLY"
            else:
                error = "No eligible recipients confirmed."
        except Exception as exc:
            error = f"Push request failed ({type(exc).__name__})."
        finished = rpc("monitor_finish_push", {
            "p_id": row["id"], "p_lease": row["lease_id"],
            "p_outcome": outcome, "p_error": error,
        })
        if finished is not True or outcome == "RETRY":
            deferred += 1
        elif outcome == "FCM_ACCEPTED":
            accepted += 1
    return accepted, deferred
