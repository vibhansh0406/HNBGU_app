"""Read bounded, complete source identity indexes from PostgREST."""

def read_source_key_pages(session, api_url: str, headers: dict, table: str,
                          filters: dict, *, optional: bool = False) -> list[dict] | None:
    """Read all dedup identities with bounded keyset pagination, never a truncated index."""
    rows = []
    last_key = None
    for _ in range(100):
        params = {**filters, "order": "source_key.asc", "limit": "200",
                  "source_key": f"gt.{last_key}" if last_key else "not.is.null"}
        response = session.get(
            f"{api_url}/rest/v1/{table}",
            headers=headers, params=params, timeout=30,
        )
        if optional and last_key is None and response.status_code == 404:
            return None
        response.raise_for_status()
        batch = response.json()
        if not isinstance(batch, list):
            raise RuntimeError(f"Unexpected {table} index response")
        if not batch:
            return rows
        keys = [row.get("source_key") for row in batch]
        if not all(isinstance(key, str) and key for key in keys):
            raise RuntimeError(f"Missing {table} source identity")
        if keys != sorted(set(keys)) or (last_key is not None and keys[0] <= last_key):
            raise RuntimeError(f"Non-advancing {table} source identity page")
        rows.extend(batch)
        last_key = keys[-1]
    raise RuntimeError(f"{table} identity index exceeds safe pagination limit")
