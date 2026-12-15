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
| `GEMINI_API_KEY` | Google AI Studio | Gemini free-tier API |
| `SAMBANOVA_API_KEY` | SambaNova Cloud | Free-tier quota is limited |

Together AI, Fireworks AI, Cerebras and Mistral are intentionally not included in
this no-card configuration. Free offers, quotas and signup requirements can change;
check each provider's current console before relying on it.

At least two independent provider keys are needed for cross-provider failover.
Without a key, a provider is skipped. Existing Groq key continues to work.

## Model priority

Optional GitHub Actions variables:

- `HNBGU_AI_PROVIDER_ORDER`: e.g. `groq,openrouter,gemini,sambanova`.
- `HNBGU_GROQ_MODELS`, `HNBGU_OPENROUTER_MODELS`,
  `HNBGU_GEMINI_MODELS`, `HNBGU_SAMBANOVA_MODELS`: comma-separated model IDs.

For each provider, the router tries multiple models in order. It checks the
provider's model catalogue where supported, skips configured model IDs that have
disappeared, and discovers replacement text-generation models. OpenRouter is
restricted to its free route and free model variants so catalogue fallback cannot
silently select a paid model.

## Failover

- Model not found, retired/deprecated model, rate limit, timeout and transient
  server errors move to the next model, then next provider.
- Invalid credentials skip remaining models for that provider.
- Unsupported JSON response mode is retried once without that optional API feature.
- If all routes fail, the monitor logs the failure and retries on a later scheduled
  run. Unvalidated AI output is never published.

This is a scheduled backend fallback, not a continuously running agent. GitHub
Actions may delay scheduled runs. Google AI Studio free-tier data-use terms should
be reviewed before sending any non-public or sensitive content.
