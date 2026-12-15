# CampusOne HNBGU AI provider routing

The academic-calendar AI fallback is routed through `scripts/hnbgu_ai_router.py`.
Deterministic PDF/table extraction always runs first; AI is called only when that
parser finds no calendar events. AI output still passes the existing source-date,
course, semester and confidence validation before it can be stored.

## Add provider credentials

In GitHub → Settings → Secrets and variables → Actions → Secrets, add any
combination of these keys. Keep them as secrets; never commit keys to the repo.

| Secret name | Provider |
| --- | --- |
| `GROQ_API_KEY` | Groq |
| `OPENROUTER_API_KEY` | OpenRouter |
| `CEREBRAS_API_KEY` | Cerebras |
| `TOGETHER_API_KEY` | Together AI |
| `FIREWORKS_API_KEY` | Fireworks AI |
| `MISTRAL_API_KEY` | Mistral |

At least two independent providers are recommended for real failover. A provider
without a configured key is skipped automatically. Existing Groq setup continues
to work without any changes.

## Optional Actions variables

Add these under Actions → Variables only when you want to override defaults:

- `HNBGU_AI_PROVIDER_ORDER`: comma-separated priority, e.g.
  `groq,openrouter,cerebras,together,fireworks,mistral`.
- `HNBGU_GROQ_MODELS`, `HNBGU_OPENROUTER_MODELS`,
  `HNBGU_CEREBRAS_MODELS`, `HNBGU_TOGETHER_MODELS`,
  `HNBGU_FIREWORKS_MODELS`, `HNBGU_MISTRAL_MODELS`: comma-separated model IDs
  to prefer for that provider.

If variables are absent or empty, built-in preferred model IDs are used. The router
queries each configured provider's `/models` catalogue before generation. If a
preferred model ID has been removed from that catalogue, it is skipped; if all
preferred IDs have disappeared, the router selects a small set of currently listed
text-generation models. If catalogue discovery is unavailable, it tries the
configured IDs and falls back on API errors.

## Failover behaviour

- Model not found, retired/deprecated model, rate limit, timeout and transient
  server errors move to the next model/provider.
- Invalid credentials skip the rest of that provider and move to the next one.
- Unsupported JSON response mode is retried once without that optional API feature;
  the extraction prompt and strict source validation remain in place.
- If every configured route fails, the monitor logs the failure and retries on a
  later scheduled run. It does not publish unvalidated AI output.

This is a scheduled backend fallback, not a continuously running agent. The GitHub
Actions monitor still runs on its configured schedule and may be delayed by GitHub.
