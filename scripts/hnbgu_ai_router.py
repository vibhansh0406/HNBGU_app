"""Multi-provider OpenAI-compatible router for optional HNBGU AI extraction.

Provider/model names are configuration, not code contracts. The router probes each
provider's /models catalogue, skips retired configured IDs when the catalogue is
available, and fails over across models/providers for auth-independent transient
and model lifecycle errors. Provider credentials are optional.
"""
from __future__ import annotations

import json
import os
import re
import time
from dataclasses import dataclass
from typing import Any

import requests


@dataclass(frozen=True)
class Provider:
    name: str
    key_env: str
    base_url: str
    default_models: tuple[str, ...]
    account_env: str | None = None
    catalogue_supported: bool = True


PROVIDERS: dict[str, Provider] = {
    # Verified Groq Free Tier text models as of Dec 14, 2026 (10 RPM / 100 RPD / 8K TPM / 200K TPD each).
    # llama-3.1-8b-instant and llama-3.3-70b-versatile moved to Enterprise-only on Groq.
    "groq": Provider("groq", "GROQ_API_KEY", "https://api.groq.com/openai/v1", (
        "openai/gpt-oss-20b", "openai/gpt-oss-120b", "qwen/qwen3.8-27b",
    )),
    "openrouter": Provider("openrouter", "OPENROUTER_API_KEY", "https://openrouter.ai/api/v1", (
        "openrouter/free",
    )),
    "sambanova": Provider("sambanova", "SAMBANOVA_API_KEY", "https://api.sambanova.ai/v1", (
        "Meta-Llama-3.3-70B-Instruct", "Meta-Llama-3.1-8B-Instruct",
        "DeepSeek-V3.1", "gpt-oss-120b",
    )),
    "cloudflare": Provider("cloudflare", "CLOUDFLARE_API_TOKEN", "https://api.cloudflare.com/client/v4/accounts", (
        # Live diagnostic confirmed the fast 8B route responds while Gemma 4
        # can exceed the request timeout for multi-page date sheets.
        "@cf/meta/llama-3.1-8b-instruct-fast",
        "@cf/google/gemma-4-26b-a4b-it",
        "@cf/openai/gpt-oss-20b",
    ), account_env="CLOUDFLARE_ACCOUNT_ID", catalogue_supported=False),
}

TRANSIENT_STATUS = {408, 409, 425, 429, 500, 502, 503, 504}
MODEL_ERROR_MARKERS = (
    "model_not_found", "model not found", "unknown model", "model is retired",
    "model has been deprecated", "decommissioned", "no such model",
)

# Process-scoped caches: each GitHub Actions monitor run starts fresh. A quota/auth
# failure cools down the whole provider for the rest of that run; removed model IDs
# and provider catalogues are also remembered so every PDF does not repeat them.
_MODEL_CANDIDATE_CACHE: dict[str, list[str]] = {}
_RETIRED_MODELS: dict[str, set[str]] = {}
_PROVIDER_COOLDOWNS: dict[str, str] = {}
_CIRCUIT_FAILURES: dict[str, int] = {}
_CIRCUIT_OPEN_UNTIL: dict[str, float] = {}
_RATE_LIMIT_STATE: dict[tuple[str, str], dict[str, str]] = {}
_ROUTER_METRICS: dict[str, Any] = {
    "requests_total": 0,
    "success_total": 0,
    "fallback_total": 0,
    "failed_total": 0,
    "tokens_in_total": 0,
    "tokens_out_total": 0,
    "by_provider": {},
}
CIRCUIT_FAILURE_THRESHOLD = 3
CIRCUIT_COOLDOWN_SEC = 60.0


def reset_router_state() -> None:
    """Clear in-memory router caches, cooldowns, circuit breakers, and metrics."""
    _MODEL_CANDIDATE_CACHE.clear()
    _RETIRED_MODELS.clear()
    _PROVIDER_COOLDOWNS.clear()
    _CIRCUIT_FAILURES.clear()
    _CIRCUIT_OPEN_UNTIL.clear()
    _RATE_LIMIT_STATE.clear()
    _ROUTER_METRICS.update({
        "requests_total": 0,
        "success_total": 0,
        "fallback_total": 0,
        "failed_total": 0,
        "tokens_in_total": 0,
        "tokens_out_total": 0,
        "by_provider": {},
    })


def get_router_metrics() -> dict[str, Any]:
    """Return lightweight aggregated AI router telemetry (no secrets or prompts)."""
    now = time.monotonic()
    return {
        "requests_total": _ROUTER_METRICS["requests_total"],
        "success_total": _ROUTER_METRICS["success_total"],
        "fallback_total": _ROUTER_METRICS["fallback_total"],
        "failed_total": _ROUTER_METRICS["failed_total"],
        "tokens_in_total": _ROUTER_METRICS["tokens_in_total"],
        "tokens_out_total": _ROUTER_METRICS["tokens_out_total"],
        "by_provider": dict(_ROUTER_METRICS["by_provider"]),
        "active_cooldowns": dict(_PROVIDER_COOLDOWNS),
        "open_circuits": [p for p, until in _CIRCUIT_OPEN_UNTIL.items() if until > now],
        "rate_limits": {f"{p}/{m}": dict(v) for (p, m), v in _RATE_LIMIT_STATE.items()},
    }


def _prioritize_for_task(provider_name: str, models: list[str], task: str) -> list[str]:
    """Task-specific model ordering: small/fast for classification, larger for deep extraction."""
    if task == "default" or len(models) <= 1:
        return models
    if task in ("fast_classify", "excerpt"):
        fast_hints = ("20b", "8b", "fast", "mini", "free")
        return sorted(models, key=lambda m: (0 if any(h in m.lower() for h in fast_hints) else 1))
    if task == "deep_extract":
        deep_hints = ("120b", "70b", "27b", "26b")
        return sorted(models, key=lambda m: (0 if any(h in m.lower() for h in deep_hints) else 1))
    return models


def _record_rate_limit_headers(provider_name: str, model: str, response: Any) -> None:
    headers = getattr(response, "headers", None) or {}
    if not isinstance(headers, dict) and not hasattr(headers, "get"):
        return
    tracked = {}
    for hdr in (
        "x-ratelimit-remaining-requests",
        "x-ratelimit-remaining-tokens",
        "x-ratelimit-reset-requests",
        "retry-after",
    ):
        val = headers.get(hdr)
        if val is not None:
            tracked[hdr] = str(val)[:64]
    if tracked:
        _RATE_LIMIT_STATE[(provider_name, model)] = tracked


class AIProviderError(RuntimeError):
    def __init__(self, message: str, attempts: list[dict] | None = None):
        super().__init__(message)
        self.attempts = attempts or []


def has_configured_provider_key() -> bool:
    """Return true when any currently supported provider has credentials."""
    return any(os.getenv(provider.key_env, "").strip() for provider in PROVIDERS.values())


def _csv(value: str) -> list[str]:
    return [part.strip() for part in value.split(",") if part.strip()]


def _provider_order() -> list[str]:
    configured = _csv(os.getenv("HNBGU_AI_PROVIDER_ORDER") or "groq,openrouter")
    ordered = [name.lower() for name in configured if name.lower() in PROVIDERS]
    # Keep Cloudflare as the final independent fallback even when an older
    # repository variable predates its addition.
    if "cloudflare" not in ordered:
        ordered.append("cloudflare")
    return ordered


def _models_for(provider: Provider) -> list[str]:
    configured = _csv(os.getenv(f"HNBGU_{provider.name.upper()}_MODELS", ""))
    return configured or list(provider.default_models)


def _base_url(provider: Provider) -> str:
    if provider.account_env:
        account_id = os.getenv(provider.account_env, "").strip()
        if not account_id:
            raise ValueError(f"Missing required environment variable {provider.account_env}")
        return f"{provider.base_url}/{account_id}/ai/v1"
    return provider.base_url


def _headers(provider: Provider, api_key: str) -> dict[str, str]:
    headers = {"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"}
    if provider.name == "openrouter":
        headers["HTTP-Referer"] = "https://github.com/vibhansh0406/HNBGU_app"
        headers["X-Title"] = "CampusOne HNBGU Academic Extractor"
    return headers


def _discover_models(provider: Provider, api_key: str, session: requests.Session) -> set[str] | None:
    """Return live model IDs; None means catalogue discovery is unavailable."""
    try:
        response = session.get(
            f"{_base_url(provider)}/models",
            headers=_headers(provider, api_key),
            timeout=(5, 12),
        )
        if response.status_code != 200:
            return None
        payload = response.json()
        rows = payload.get("data", []) if isinstance(payload, dict) else []
        if not rows and isinstance(payload, dict):
            rows = payload.get("models", [])
        ids = set()
        for row in rows:
            if not isinstance(row, dict):
                continue
            model_id = str(row.get("id") or row.get("name") or "").strip()
            if model_id.startswith("models/"):
                model_id = model_id[len("models/"):]
            if model_id:
                ids.add(model_id)
        return ids or None
    except (requests.RequestException, ValueError, TypeError):
        return None


def _rank_live_models(models: set[str], provider_name: str) -> list[str]:
    """Rank currently available chat-capable models, preferring recent capable IDs.

    Catalogue discovery runs on every monitor invocation, so newly published model
    IDs enter the candidate pool automatically without a code or secret change.
    """
    excluded = (
        "embed", "whisper", "moderation", "guard", "rerank", "tts", "speech",
        "audio", "transcri", "realtime", "vision", "image", "video",
    )
    text_markers = (
        "instruct", "chat", "gpt", "llama", "qwen", "deepseek", "kimi",
        "gemma", "mistral", "mixtral", "phi", "command", "nova",
    )

    def rank(model: str) -> tuple[int, tuple[int, ...], str]:
        lowered = model.lower()
        numbers = tuple(int(part) for part in re.findall(r"\d+", lowered))
        # Instruct/chat and general-purpose model families outrank utility models.
        capability = 0 if any(marker in lowered for marker in text_markers) else 1
        return capability, tuple(-n for n in numbers), lowered

    eligible = [
        model for model in models
        if model and not any(term in model.lower() for term in excluded)
    ]
    # Avoid catalogue entries that are clearly not general text/chat models.
    likely_chat = [model for model in eligible if any(m in model.lower() for m in text_markers)]
    pool = likely_chat or eligible
    return sorted(pool, key=rank)


def _candidate_models(provider: Provider, api_key: str, session: requests.Session) -> list[str]:
    if provider.name not in _MODEL_CANDIDATE_CACHE:
        configured = _models_for(provider)
        if not provider.catalogue_supported:
            candidates = configured
        else:
            live = _discover_models(provider, api_key, session)
            if live is None:
                # Catalogue endpoints are not always available; keep known-good IDs usable.
                candidates = configured
            elif provider.name == "openrouter":
                # Only free IDs and the free router alias may ever be attempted.
                free_ids = {model for model in live if model.endswith(":free")}
                discovered = _rank_live_models(free_ids, provider.name)
                preferred = ["openrouter/free"] + discovered
                candidates = list(dict.fromkeys(
                    preferred + [m for m in configured if m == "openrouter/free" or m.endswith(":free")]
                ))[:8]
            else:
                # Prefer the live catalogue; configured IDs remain a fallback.
                discovered = _rank_live_models(live, provider.name)
                candidates = list(dict.fromkeys(
                    discovered + [model for model in configured if model not in live]
                ))[:8]
        _MODEL_CANDIDATE_CACHE[provider.name] = list(candidates)

    retired = _RETIRED_MODELS.get(provider.name, set())
    return [model for model in _MODEL_CANDIDATE_CACHE[provider.name] if model not in retired]


def _is_model_error(status: int, body: str) -> bool:
    lowered = body.lower()
    return status == 404 or any(marker in lowered for marker in MODEL_ERROR_MARKERS)


def chat_completion(
    messages: list[dict[str, str]],
    *,
    temperature: float = 0.1,
    max_tokens: int = 3500,
    response_format: dict[str, str] | None = None,
    timeout: int = 60,
    session: requests.Session | None = None,
    task: str = "default",
) -> dict[str, Any]:
    """Try configured models in priority order, then automatically fail over."""
    http = session or requests.Session()
    failures: list[str] = []
    attempt_log: list[dict[str, str | int]] = []
    attempted = 0

    for provider_name in _provider_order():
        provider = PROVIDERS[provider_name]
        cooldown_reason = _PROVIDER_COOLDOWNS.get(provider.name)
        if cooldown_reason:
            attempt_log.append({
                "provider": provider.name, "model": "",
                "status": "SKIPPED_PROVIDER_COOLDOWN", "reason": cooldown_reason,
            })
            continue
        if _CIRCUIT_OPEN_UNTIL.get(provider.name, 0.0) > time.monotonic():
            attempt_log.append({
                "provider": provider.name, "model": "",
                "status": "SKIPPED_CIRCUIT_OPEN",
            })
            continue
        api_key = os.getenv(provider.key_env, "").strip()
        if not api_key:
            attempt_log.append({"provider": provider.name, "model": "", "status": "SKIPPED_NO_KEY"})
            continue

        if provider.account_env and not os.getenv(provider.account_env, "").strip():
            attempt_log.append({"provider": provider.name, "model": "", "status": "SKIPPED_MISSING_ACCOUNT_ID"})
            continue

        models = _prioritize_for_task(provider.name, _candidate_models(provider, api_key, http), task)
        if not models:
            failures.append(f"{provider.name}: no usable models in provider catalogue")
            attempt_log.append({"provider": provider.name, "model": "", "status": "NO_MODELS"})
            continue

        for model_index, model in enumerate(models):
            attempted += 1
            attempt = {"provider": provider.name, "model": model, "status": "ATTEMPTING"}
            attempt_log.append(attempt)
            payload: dict[str, Any] = {
                "model": model,
                "messages": messages,
                "temperature": temperature,
            }
            # Groq's current API prefers max_completion_tokens. Keep the
            # OpenAI-compatible max_tokens field for the other providers.
            if provider.name == "groq":
                payload["max_completion_tokens"] = max_tokens
                # GPT-OSS includes reasoning by default; suppress the separate
                # reasoning field so callers only need to parse final content.
                # include_reasoning and reasoning_format are mutually exclusive.
                if model.startswith("openai/gpt-oss-"):
                    payload["include_reasoning"] = False
            else:
                payload["max_tokens"] = max_tokens
            if response_format:
                payload["response_format"] = response_format
            try:
                response = http.post(
                    f"{_base_url(provider)}/chat/completions",
                    headers=_headers(provider, api_key),
                    json=payload,
                    timeout=timeout,
                )
                if response.status_code == 200:
                    try:
                        result = response.json()
                    except ValueError:
                        attempt["status"] = "INVALID_JSON_RESPONSE"
                        attempt["http_status"] = 200
                        failures.append(f"{provider.name}/{model}: invalid response JSON")
                        continue
                    choices = result.get("choices") if isinstance(result, dict) else None
                    message = choices[0].get("message") if isinstance(choices, list) and choices and isinstance(choices[0], dict) else None
                    content = message.get("content") if isinstance(message, dict) else None
                    if not isinstance(content, str) or not content.strip():
                        attempt["status"] = "EMPTY_CONTENT"
                        attempt["http_status"] = 200
                        finish_reason = choices[0].get("finish_reason") if choices and isinstance(choices[0], dict) else None
                        if finish_reason:
                            attempt["finish_reason"] = str(finish_reason)[:80]
                        failures.append(f"{provider.name}/{model}: empty chat content")
                        continue
                    if response_format and response_format.get("type") == "json_object":
                        try:
                            decoded = json.loads(content)
                            if not isinstance(decoded, dict):
                                raise ValueError("JSON root is not an object")
                        except (TypeError, ValueError):
                            attempt["status"] = "INVALID_JSON_CONTENT"
                            attempt["http_status"] = 200
                            failures.append(f"{provider.name}/{model}: invalid JSON content")
                            continue
                    _record_rate_limit_headers(provider.name, model, response)
                    _CIRCUIT_FAILURES[provider.name] = 0
                    _CIRCUIT_OPEN_UNTIL.pop(provider.name, None)
                    usage = result.get("usage") if isinstance(result.get("usage"), dict) else {}
                    _ROUTER_METRICS["requests_total"] += 1
                    _ROUTER_METRICS["success_total"] += 1
                    if attempted > 1:
                        _ROUTER_METRICS["fallback_total"] += 1
                    _ROUTER_METRICS["tokens_in_total"] += int(usage.get("prompt_tokens") or 0)
                    _ROUTER_METRICS["tokens_out_total"] += int(usage.get("completion_tokens") or 0)
                    _ROUTER_METRICS["by_provider"][provider.name] = _ROUTER_METRICS["by_provider"].get(provider.name, 0) + 1
                    result["_campusone_ai_provider"] = provider.name
                    result["_campusone_ai_model"] = model
                    attempt["status"] = "SUCCESS"
                    attempt["http_status"] = 200
                    result["_campusone_ai_attempts"] = attempt_log
                    return result

                body = response.text[:1200]
                # Preserve a bounded, credential-safe provider error summary in
                # telemetry. This lets us distinguish schema errors from quota
                # and retired-model failures without logging prompts or secrets.
                try:
                    error_payload = response.json()
                except (ValueError, TypeError):
                    error_payload = {}
                provider_error = error_payload.get("error", {}) if isinstance(error_payload, dict) else {}
                if isinstance(provider_error, dict):
                    error_code = provider_error.get("code")
                    error_message = str(provider_error.get("message") or "")
                    error_message = re.sub(r"(?i)bearer\s+[^\s,;]+", "Bearer [redacted]", error_message)
                    error_message = re.sub(r"gsk_[A-Za-z0-9_-]+", "[redacted]", error_message)
                    if error_code:
                        attempt["error_code"] = str(error_code)[:100]
                    if error_message:
                        attempt["error_message"] = error_message[:300]
                # Some OpenAI-compatible endpoints/models do not implement JSON
                # response_format. Retry that same model once; the extraction
                # prompt still requires strict JSON and the caller validates it.
                if (
                    response.status_code == 400
                    and response_format
                    and any(token in body.lower() for token in ("response_format", "json_object", "json mode"))
                ):
                    retry_payload = dict(payload)
                    retry_payload.pop("response_format", None)
                    try:
                        retry = http.post(
                            f"{_base_url(provider)}/chat/completions",
                            headers=_headers(provider, api_key),
                            json=retry_payload,
                            timeout=timeout,
                        )
                        if retry.status_code == 200:
                            try:
                                result = retry.json()
                            except ValueError:
                                result = {}
                            choices = result.get("choices") if isinstance(result, dict) else None
                            message = choices[0].get("message") if isinstance(choices, list) and choices and isinstance(choices[0], dict) else None
                            content = message.get("content") if isinstance(message, dict) else None
                            try:
                                decoded = json.loads(content) if isinstance(content, str) else None
                                valid_json = isinstance(decoded, dict)
                            except (TypeError, ValueError):
                                valid_json = False
                            if not valid_json:
                                attempt["status"] = "INVALID_JSON_CONTENT_JSON_MODE_RETRY"
                                attempt["http_status"] = 200
                                failures.append(f"{provider.name}/{model}: invalid JSON content after JSON-mode retry")
                                continue
                            result["_campusone_ai_provider"] = provider.name
                            result["_campusone_ai_model"] = model
                            attempt["status"] = "SUCCESS_JSON_MODE_RETRY"
                            attempt["http_status"] = 200
                            result["_campusone_ai_attempts"] = attempt_log
                            return result
                        body = retry.text[:1200]
                        response = retry
                    except requests.RequestException:
                        pass
                attempt["status"] = f"HTTP_{response.status_code}"
                attempt["http_status"] = response.status_code
                failures.append(f"{provider.name}/{model}: HTTP {response.status_code}")
                # Quota and account errors are provider-scoped, not model-scoped.
                # Stop immediately and use the next independent provider. Retrying
                # sibling models here would waste calls against the same exhausted key.
                if response.status_code in (401, 402, 403, 429):
                    _PROVIDER_COOLDOWNS[provider.name] = f"HTTP_{response.status_code}"
                    break
                # Remember dead model IDs for the rest of this monitor execution.
                if _is_model_error(response.status_code, body):
                    _RETIRED_MODELS.setdefault(provider.name, set()).add(model)
                    continue
                _record_rate_limit_headers(provider.name, model, response)
                if response.status_code in TRANSIENT_STATUS:
                    _CIRCUIT_FAILURES[provider.name] = _CIRCUIT_FAILURES.get(provider.name, 0) + 1
                    if _CIRCUIT_FAILURES[provider.name] >= CIRCUIT_FAILURE_THRESHOLD:
                        _CIRCUIT_OPEN_UNTIL[provider.name] = time.monotonic() + CIRCUIT_COOLDOWN_SEC
                        break
                    continue
                # Other request/schema errors are provider-level for this attempt.
                break
            except requests.Timeout:
                attempt["status"] = "TIMEOUT"
                failures.append(f"{provider.name}/{model}: timeout")
                continue
            except requests.RequestException as exc:
                attempt["status"] = f"NETWORK_ERROR_{type(exc).__name__}"
                failures.append(f"{provider.name}/{model}: network error ({type(exc).__name__})")
                continue
            except ValueError:
                attempt["status"] = "INVALID_JSON"
                failures.append(f"{provider.name}/{model}: invalid JSON response")
                continue

    if attempted == 0 and any(row.get("status") == "SKIPPED_MISSING_ACCOUNT_ID" for row in attempt_log):
        raise AIProviderError("Cloudflare token is configured but CLOUDFLARE_ACCOUNT_ID is missing.", attempt_log)
    if attempted == 0 and any(row.get("status") == "SKIPPED_PROVIDER_COOLDOWN" for row in attempt_log):
        raise AIProviderError("All configured AI providers are in cooldown for this monitor run.", attempt_log)
    if attempted == 0:
        raise AIProviderError(
            "No AI provider key is configured. Add at least one supported provider key "
            "(GROQ_API_KEY, OPENROUTER_API_KEY, SAMBANOVA_API_KEY or CLOUDFLARE_API_TOKEN).", attempt_log
        )
    _ROUTER_METRICS["requests_total"] += 1
    _ROUTER_METRICS["failed_total"] += 1
    raise AIProviderError("All configured AI routes failed: " + "; ".join(failures[-12:]), attempt_log)
