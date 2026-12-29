"""Bounded, read-only HTTP transport for the official HNBGU site."""
from __future__ import annotations

from collections import OrderedDict
from dataclasses import dataclass
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
import random
import threading
import time
from urllib.parse import urljoin, urlparse

import requests
from requests.adapters import HTTPAdapter

BASE_DOMAIN = "hnbgu.ac.in"
USER_AGENT = "CampusOneAcademicMonitor/1.0 (+https://github.com/vibhansh0406/HNBGU_app)"
TRANSIENT_HTTP = frozenset({408, 425, 429, 500, 502, 503, 504, 520, 522, 524})
REDIRECTS = frozenset({301, 302, 303, 307, 308})
HTML_LIMIT = 4 * 1024 * 1024
CACHE_LIMIT = 16 * 1024 * 1024
MAX_ATTEMPTS = 3
MAX_REDIRECTS = 4
RETRYABLE = (requests.exceptions.Timeout, requests.exceptions.ConnectionError,
             requests.exceptions.ChunkedEncodingError, requests.exceptions.ContentDecodingError)


def allowed_url(url: str) -> bool:
    try:
        parsed = urlparse(url)
        host = (parsed.hostname or "").lower()
        return (parsed.scheme == "https" and parsed.port in (None, 443)
                and parsed.username is None and parsed.password is None
                and (host == BASE_DOMAIN or host.endswith("." + BASE_DOMAIN)))
    except ValueError:
        return False


@dataclass(frozen=True)
class SourceResponse:
    url: str
    headers: requests.structures.CaseInsensitiveDict
    content: bytes
    encoding: str | None = None

    @property
    def text(self) -> str:
        try:
            return self.content.decode("utf-8-sig")
        except UnicodeDecodeError:
            return self.content.decode(self.encoding or "utf-8", errors="replace")

    def close(self) -> None:
        # The network response has already been fully read and closed.
        pass


class SourceTooLarge(ValueError):
    pass


class MalformedPdfError(ValueError):
    pass


PDF_MIN_BYTES = 128
PDF_MAX_BYTES = 16 * 1024 * 1024


def verify_pdf_integrity(data: bytes) -> tuple[bool, str]:
    """Validate PDF magic header, EOF trailer, and reject HTML error pages."""
    if not data or len(data) < PDF_MIN_BYTES:
        return False, "PDF payload too small or empty"
    if len(data) > PDF_MAX_BYTES:
        return False, "PDF payload exceeds maximum size limit"
    head = data[:1024].lstrip()
    if head.startswith((b"<html", b"<!DOCTYPE", b"<!doctype", b"<HTML")):
        return False, "HTML error page returned instead of PDF"
    if not head.startswith(b"%PDF-"):
        return False, "Missing %PDF- magic header"
    tail = data[-2048:]
    if b"%%EOF" not in tail:
        return False, "Missing %%EOF trailer (truncated PDF)"
    return True, "ok"


class TransientSourceError(requests.exceptions.RequestException):
    def __init__(self, message: str, retry_after: float = 0):
        super().__init__(message)
        self.retry_after = retry_after


def retry_after_seconds(value: str | None) -> float:
    if not value:
        return 0.0
    try:
        return max(0.0, float(value))
    except ValueError:
        try:
            date = parsedate_to_datetime(value)
            if date.tzinfo is None:
                date = date.replace(tzinfo=timezone.utc)
            return max(0.0, (date - datetime.now(timezone.utc)).total_seconds())
        except (TypeError, ValueError, OverflowError):
            return 0.0


class SourceFetcher:
    def __init__(self, *, clock=time.monotonic, sleep=time.sleep, jitter=random.random,
                 session_factory=requests.Session):
        self.clock = clock
        self.sleep = sleep
        self.jitter = jitter
        self.session_factory = session_factory
        self.local = threading.local()
        self.cache: OrderedDict[str, SourceResponse] = OrderedDict()
        self.cache_bytes = 0
        self.cache_lock = threading.Lock()

    def _session(self) -> requests.Session:
        if not hasattr(self.local, "session"):
            session = self.session_factory()
            session.headers.update({"User-Agent": USER_AGENT,
                                    "Accept": "text/html,application/pdf;q=0.9,*/*;q=0.8"})
            # A single explicit retry loop covers headers AND streaming body;
            # adapter retries would multiply attempts and Retry-After waits.
            session.mount("https://", HTTPAdapter(max_retries=0, pool_connections=4, pool_maxsize=2))
            self.local.session = session
        return self.local.session

    def _read_once(self, url: str, *, deadline: float, max_bytes: int,
                   read_timeout: float) -> SourceResponse:
        current = url
        for _ in range(MAX_REDIRECTS + 1):
            if not allowed_url(current):
                raise ValueError("Refusing non-official HNBGU HTTPS destination")
            remaining = deadline - self.clock()
            if remaining <= 0:
                raise TransientSourceError("Official source fetch budget exhausted")
            with self._session().get(
                current, stream=True, allow_redirects=False,
                timeout=(min(6.0, remaining), min(read_timeout, remaining)),
            ) as response:
                if response.status_code in REDIRECTS:
                    location = response.headers.get("Location")
                    if not location:
                        raise ValueError("Official source returned redirect without Location")
                    current = urljoin(current, location)
                    continue
                if response.status_code in TRANSIENT_HTTP:
                    raise TransientSourceError(
                        f"Official source HTTP {response.status_code}",
                        retry_after_seconds(response.headers.get("Retry-After")),
                    )
                response.raise_for_status()
                data = bytearray()
                for chunk in response.iter_content(64 * 1024):
                    if self.clock() >= deadline:
                        raise TransientSourceError("Official source body exceeded fetch budget")
                    if len(data) + len(chunk) > max_bytes:
                        raise SourceTooLarge("Official source exceeds download size limit")
                    data.extend(chunk)
                return SourceResponse(current, response.headers.copy(), bytes(data), response.encoding)
        raise ValueError("Official source exceeded redirect limit")

    def fetch(self, url: str, *, max_bytes: int = HTML_LIMIT, read_timeout: float = 18,
              budget_seconds: float = 65, cache: bool = False) -> SourceResponse:
        if not allowed_url(url):
            raise ValueError("Refusing non-official HNBGU HTTPS destination")
        if cache:
            with self.cache_lock:
                if url in self.cache:
                    self.cache.move_to_end(url)
                    return self.cache[url]
        deadline = self.clock() + budget_seconds
        for attempt in range(MAX_ATTEMPTS):
            try:
                result = self._read_once(url, deadline=deadline, max_bytes=max_bytes,
                                         read_timeout=read_timeout)
                if cache and len(result.content) <= CACHE_LIMIT:
                    with self.cache_lock:
                        old = self.cache.pop(url, None)
                        if old:
                            self.cache_bytes -= len(old.content)
                        self.cache[url] = result
                        self.cache_bytes += len(result.content)
                        while self.cache_bytes > CACHE_LIMIT or len(self.cache) > 64:
                            _, evicted = self.cache.popitem(last=False)
                            self.cache_bytes -= len(evicted.content)
                return result
            except (TransientSourceError, *RETRYABLE) as exc:
                # Certificate verification failures are permanent; never downgrade TLS.
                if isinstance(exc, requests.exceptions.SSLError):
                    raise
                delay = max(2 ** attempt + self.jitter(),
                            getattr(exc, "retry_after", 0))
                if attempt == MAX_ATTEMPTS - 1 or self.clock() + delay >= deadline:
                    raise
                self.sleep(delay)
        raise AssertionError("unreachable")
