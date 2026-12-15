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
| `SAMBANOVA_API_KEY` | SambaNova Cloud | Free-tier quota is limited |
| `CLOUDFLARE_API_TOKEN` + `CLOUDFLARE_ACCOUNT_ID` | Cloudflare Workers AI | Uses the account-scoped OpenAI-compatible REST endpoint; token and account ID must both be set |

Together AI, Fireworks AI, Cerebras and Mistral are intentionally not included in
this no-card configuration. Free offers, quotas and signup requirements can change;
check each provider's current console before relying on it.

At least two independent provider keys are needed for cross-provider failover.
Without a key, a provider is skipped. Existing Groq key continues to work.

## Model priority

Optional GitHub Actions variables:

- `HNBGU_AI_PROVIDER_ORDER`: e.g. `groq,openrouter,sambanova`.
- `HNBGU_GROQ_MODELS`, `HNBGU_OPENROUTER_MODELS`,
  `HNBGU_SAMBANOVA_MODELS`, `HNBGU_CLOUDFLARE_MODELS`: comma-separated model IDs.
- Cloudflare defaults to `@cf/meta/llama-3.1-8b-instruct`, with
  `@cf/openai/gpt-oss-20b` as a secondary candidate. Cloudflare model catalogue
  discovery is disabled; configured IDs are attempted directly.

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
  move to the next model, then next provider. HTTP 429 and account-level HTTP 402
  immediately skip the rest of that provider's model list and fail over to the next
  provider, avoiding repeated quota-consuming attempts.
- Invalid credentials skip remaining models for that provider.
- Unsupported JSON response mode is retried once without that optional API feature.
- If all routes fail, the monitor logs the failure and retries on a later scheduled
  run. Unvalidated AI output is never published.

This is a scheduled backend fallback, not a continuously running agent. GitHub
Actions may delay scheduled runs. The model catalogue is refreshed on each monitor
run, so newly released models are picked up on the next successful scheduled run.
