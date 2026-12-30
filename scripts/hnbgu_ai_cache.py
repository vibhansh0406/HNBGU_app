"""Content-addressed AI result cache for CampusOne HNBGU automation.

Keys every cached classification/extraction by:
  SHA-256(doc_sha256 | task | extraction_ver | prompt_ver | schema_ver | taxonomy_ver | model_tier)

Never stores private student data or raw credentials. Automatically invalidates
whenever a notice changes, rules/taxonomy/prompts bump, a model tier changes,
or a moderator invalidates a document key.
"""
from __future__ import annotations

import hashlib
import json
import os
import time
from pathlib import Path
from typing import Any

EXTRACTION_VERSION = "ext-v2"
PROMPT_VERSION = "prompt-v2"
SCHEMA_VERSION = "schema-v2"
TAXONOMY_VERSION = "hnbgu-tax-v2"


class ContentAddressedAICache:
    """Bounded content-addressed cache backed by memory + optional JSON file."""

    def __init__(self, path: str | Path | None = None, max_entries: int = 2000, ttl_sec: int = 30 * 86400):
        self.path = Path(path) if path else None
        self.max_entries = max(10, int(max_entries))
        self.ttl_sec = max(60, int(ttl_sec))
        self._store: dict[str, dict[str, Any]] = {}
        self.hits = 0
        self.misses = 0
        self.evictions = 0
        if self.path and self.path.exists():
            self._load()

    @staticmethod
    def make_key(
        doc_sha256: str,
        *,
        task: str = "classify",
        model_tier: str = "fast",
        extraction_ver: str = EXTRACTION_VERSION,
        prompt_ver: str = PROMPT_VERSION,
        schema_ver: str = SCHEMA_VERSION,
        taxonomy_ver: str = TAXONOMY_VERSION,
    ) -> str:
        raw = "|".join((
            doc_sha256.strip().lower(),
            task.strip().lower(),
            extraction_ver,
            prompt_ver,
            schema_ver,
            taxonomy_ver,
            model_tier.strip().lower(),
        ))
        return hashlib.sha256(raw.encode("utf-8")).hexdigest()

    def get(self, key: str) -> dict[str, Any] | None:
        entry = self._store.get(key)
        if not entry:
            self.misses += 1
            return None
        if time.time() - float(entry.get("ts", 0)) > self.ttl_sec:
            self._store.pop(key, None)
            self.misses += 1
            return None
        entry["last_hit"] = time.time()
        self.hits += 1
        return entry.get("value")

    def put(self, key: str, value: dict[str, Any], *, doc_sha256: str = "") -> None:
        now = time.time()
        if len(self._store) >= self.max_entries and key not in self._store:
            # Evict oldest least-recently-used entry
            oldest_key = min(self._store, key=lambda k: self._store[k].get("last_hit", 0))
            self._store.pop(oldest_key, None)
            self.evictions += 1
        self._store[key] = {
            "ts": now,
            "last_hit": now,
            "doc_sha256": doc_sha256,
            "value": value,
        }

    def invalidate_document(self, doc_sha256: str) -> int:
        """Invalidate all cached entries for a corrected/overridden notice."""
        target = doc_sha256.strip().lower()
        to_remove = [k for k, v in self._store.items() if str(v.get("doc_sha256", "")).lower() == target]
        for k in to_remove:
            self._store.pop(k, None)
        return len(to_remove)

    def save(self) -> None:
        if not self.path:
            return
        self.path.parent.mkdir(parents=True, exist_ok=True)
        tmp = self.path.with_suffix(self.path.suffix + ".tmp")
        with open(tmp, "w", encoding="utf-8") as f:
            json.dump(self._store, f, ensure_ascii=False)
        os.replace(tmp, self.path)

    def _load(self) -> None:
        try:
            with open(self.path, "r", encoding="utf-8") as f:
                data = json.load(f)
            if isinstance(data, dict):
                self._store = data
        except (OSError, ValueError):
            self._store = {}

    def stats(self) -> dict[str, Any]:
        total = self.hits + self.misses
        return {
            "entries": len(self._store),
            "hits": self.hits,
            "misses": self.misses,
            "hit_rate": round(self.hits / total, 4) if total else 0.0,
            "evictions": self.evictions,
            "approx_bytes": len(json.dumps(self._store, ensure_ascii=False).encode("utf-8")),
        }
