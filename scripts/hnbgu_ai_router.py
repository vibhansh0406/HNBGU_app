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
from dataclasses import dataclass
from typing import Any

import requests


@dataclass(frozen=True)
class Provider:
    name: str
    key_env: str
    base_url: str
    default_models: tuple[str, ...]


PROVIDERS: dict[str, Provider] = {
    "groq": Provider("groq", "GROQ_API_KEY", "https://api.groq.com/openai/v1", (
        "openai/gpt-oss-120b", "llama-3.3-70b-versatile", "openai/gpt-oss-20b",
        "llama-3.1-8b-instant",
    )),
    "openrouter": Provider("openrouter", "OPENROUTER_API_KEY", "https://openrouter.ai/api/v1", (
        "openrouter/free",
    )),
    "sambanova": Provider("sambanova", "SAMBANOVA_API_KEY", "https://api.sambanova.ai/v1", (
        "Meta-Llama-3.3-70B-Instruct", "Meta-Llama-3.1-8B-Instruct",
        "DeepSeek-V3.1", "gpt-oss-120b",
    )),
}

# A model returning a not-found/decommissioned response is not retried for every
# subsequent PDF in this monitor process. Rate limits remain uncached.
_RETIRED_MODELS: dict[str, set[str]] = {name: set() for name in PROVIDERS}
_PROVIDER_COOLDOWNS: dict[str, str] = {}

TRANSIENT_STATUS = {408, 409, 425, 429, 500, 502, 503, 504}
MODEL_ERROR_MARKERS = (
    "model_not_found", "model not found", "unknown model", "model is retired",
    "model has been deprecated", "decommissioned", "no such model",
)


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
    configured = _csv(os.getenv("HNBGU_AI_PROVIDER_ORDER") or "groq,openrouter,sambanova")
    return [name.lower() for name in configured if name.lower() in PROVIDERS]


def _models_for(provider: Provider) -> list[str]:
    configured = _csv(os.getenv(f"HNBGU_{provider.name.upper()}_MODELS", ""))
    return configured or list(provider.default_models)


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
            f"{provider.base_url}/models",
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
    configured = _models_for(provider)
    live = _discover_models(provider, api_key, session)
    if live is None:
        # Catalogue endpoints are not always available; keep configured IDs usable,
        # but still skip models already confirmed retired by an earlier 404.
        retired = _RETIRED_MODELS.setdefault(provider.name, set())
        return [model for model in configured if model not in retired][:8]
    if provider.name == "openrouter":
        # Only free IDs and the free router alias may ever be attempted.
        free_ids = {model for model in live if model.endswith(":free")}
        discovered = _rank_live_models(free_ids, provider.name)
        preferred = ["openrouter/free"] + discovered
        candidates = list(dict.fromkeys(
            preferred + [m for m in configured if m == "openrouter/free" or m.endswith(":free")]
        ))
    else:
        # Prefer the live catalogue over static IDs. This automatically picks up newly
        # released provider models on the next scheduled run; configured IDs remain a
        # fallback if the catalogue is incomplete or the new model is incompatible.
        discovered = _rank_live_models(live, provider.name)
        candidates = list(dict.fromkeys(
            discovered + [model for model in configured if model not in live]
        ))
    retired = _RETIRED_MODELS.setdefault(provider.name, set())
    return [model for model in candidates if model not in retired][:8]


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
) -> dict[str, Any]:
    """Try configured models in priority order, then automatically fail over."""
    http = session or requests.Session()
    failures: list[str] = []
    attempt_log: list[dict[str, str | int]] = []
    attempted = 0
    configured_keys = 0

    for provider_name in _provider_order():
        provider = PROVIDERS[provider_name]
        api_key = os.getenv(provider.key_env, "").strip()
        if not api_key:
            attempt_log.append({"provider": provider.name, "model": "", "status": "SKIPPED_NO_KEY"})
            continue
        configured_keys += 1
        cooldown_reason = _PROVIDER_COOLDOWNS.get(provider.name)
        if cooldown_reason:
            attempt_log.append({
                "provider": provider.name, "model": "",
                "status": "SKIPPED_PROVIDER_COOLDOWN",
                "reason": cooldown_reason,
            })
            continue

        models = _candidate_models(provider, api_key, http)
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
                "max_tokens": max_tokens,
            }
            if response_format:
                payload["response_format"] = response_format
            try:
                response = http.post(
                    f"{provider.base_url}/chat/completions",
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
                    result["_campusone_ai_provider"] = provider.name
                    result["_campusone_ai_model"] = model
                    attempt["status"] = "SUCCESS"
                    attempt["http_status"] = 200
                    result["_campusone_ai_attempts"] = attempt_log
                    return result

                body = response.text[:1200]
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
                            f"{provider.base_url}/chat/completions",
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
                # Provider-level auth, payment and rate-limit responses are
                # cached for this monitor process. Repeating them for every PDF
                # only burns free-tier quota and delays the remaining providers.
                if response.status_code in (401, 402, 403, 429):
                    # OpenRouter's free router alias can be rate-limited while
                    # individual :free model IDs remain usable.
                    if (
                        provider.name == "openrouter"
                        and model == "openrouter/free"
                        and response.status_code == 429
                    ):
                        failures.append("openrouter/free router alias rate-limited; trying direct free model IDs")
                        continue
                    # Free-tier throttling can be model-specific. Try one alternate
                    # model on Groq/OpenRouter before cooling down the provider.
                    if response.status_code == 429 and provider.name in ("groq", "openrouter") and model_index == 0:
                        failures.append(f"{provider.name}/{model}: HTTP 429; trying one alternate model")
                        continue
                    _PROVIDER_COOLDOWNS[provider.name] = f"HTTP_{response.status_code}"
                    break
                # Model removed/deprecated: immediately try the next model.
                if _is_model_error(response.status_code, body):
                    _RETIRED_MODELS.setdefault(provider.name, set()).add(model)
                    continue
                if response.status_code in TRANSIENT_STATUS:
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

    if attempted == 0:
        if configured_keys == 0:
            message = (
                "No AI provider key is configured. Add at least one of GROQ_API_KEY, "
                "OPENROUTER_API_KEY or SAMBANOVA_API_KEY."
            )
        else:
            message = "All configured AI providers are unavailable or in cooldown for this monitor run."
        raise AIProviderError(message, attempt_log)
    raise AIProviderError("All configured AI routes failed: " + "; ".join(failures[-12:]), attempt_log)
