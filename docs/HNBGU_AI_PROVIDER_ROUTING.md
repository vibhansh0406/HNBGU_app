# CampusOne HNBGU AI provider routing

The academic-calendar AI fallback uses `scripts/hnbgu_ai_router.py`.
Deterministic PDF/table extraction always runs first. AI runs only when that parser
finds no calendar events, and its output must pass source-date, course, semester and
confidence validation before storage.

## Supported no-card provider routes

Add any combination of these GitHub Actions secrets. Never commit API keys.

| Secret | Provider | Notes |
| --- | --- | --- |
| `GROQ_API_KEY` | Groq | Multiple configured/live models tried in order |
| `OPENROUTER_API_KEY` | OpenRouter | Uses `openrouter/free` and only free model variants |
| `CLOUDFLARE_API_TOKEN` + `CLOUDFLARE_ACCOUNT_ID` | Cloudflare Workers AI | Account-scoped OpenAI-compatible endpoint; automatically skipped if either credential is missing |

Together AI, Fireworks AI, Cerebras and Mistral are intentionally not included in
this no-card configuration. Free offers, quotas and signup requirements can change;
check each provider's current console before relying on it.

At least two independent provider keys are needed for cross-provider failover.
Without a key (or Cloudflare account ID), a provider is skipped. SambaNova is intentionally not injected into the CampusOne free-tier workflow after its API returned HTTP 402 payment-required.

## Model priority

Optional GitHub Actions variables:

- `HNBGU_AI_PROVIDER_ORDER`: e.g. `groq,openrouter`. Cloudflare is appended as a final fallback when its credentials are configured.
- `HNBGU_GROQ_MODELS`, `HNBGU_OPENROUTER_MODELS`,
  `HNBGU_CLOUDFLARE_MODELS`: comma-separated model IDs.
- Cloudflare defaults to `@cf/meta/llama-3.1-8b-instruct-fast` first,
  followed by `@cf/google/gemma-4-26b-a4b-it` and `@cf/openai/gpt-oss-20b`.
  Live diagnostic traffic confirmed the fast route responds where Gemma 4 can
  time out on a large date sheet. The deprecated non-fast Llama 3.1 ID is not
  used. Cloudflare model catalogue discovery is disabled; configured IDs are
  attempted directly.

For every scheduled monitor run, the router queries each provider's live model
catalogue where supported. Newly listed general-purpose chat/instruct models are
ranked ahead of the static fallback list, so newly released models can be tried
automatically without editing GitHub variables. Audio, embedding, moderation,
reranking and other non-chat model IDs are filtered out. If catalogue discovery is
unavailable, the known configured model list remains the fallback. OpenRouter is
restricted to the `openrouter/free` alias and IDs ending in `:free`; paid catalogue
entries are never attempted.

## Failover

- Model not found, retired/deprecated model, timeout and transient server errors
  move to the next model, then next provider. A 429 tries one alternate model on
  Groq/OpenRouter before cooling down that provider; Cloudflare and other account-level
  401/402/403/429 responses fail over immediately.
- Invalid credentials skip remaining models for that provider.
- Unsupported JSON response mode is retried once without that optional API feature.
- If all routes fail, the monitor logs the failure and retries on a later scheduled
  run. Unvalidated AI output is never published.

This is a scheduled backend fallback, not a continuously running agent. GitHub
Actions may delay scheduled runs. The model catalogue is refreshed on each monitor
run, so newly released models are picked up on the next successful scheduled run.
