# CampusOne baseline — 2026-12-23_09-50

## Website

Captured from the local `website/` tree using the installed upstream script at
`.agents/skills/unslop-ui/skills/unslop/scripts/snapshot.mjs`.

- Routes: `/early-access`, `/app-review`, `/submitted`, `/404`
- Viewports: desktop `1440×900`, mobile `390×844`
- Color scheme: light
- Output folder: `website/`
- File convention: `<route>-<viewport>-2026-12-23_09-50.{html,live.png,full.png}`
  - `.html` + `.live.png`: produced by `snapshot.mjs` (offline HTML plus viewport screenshot)
  - `.full.png`: additional full-page Playwright capture for the same route/viewport
- Machine-readable details: `manifest.json`

### Observed route behaviour

- `/404` is not a missing page in this deployment. Both production and the local
  static simulation return HTTP 200 with the homepage (`index.html`). The two
  `404-*` captures are therefore homepage captures.
- `/submitted` is session-state driven. A direct visit has no receipt in
  `sessionStorage`, so the captured baseline shows the generic “CampusOne forms”
  card with links to Early Access and App review. It does not show a submission
  confirmation.
- The form pages are shown after JavaScript initialisation, at Step 1 of 3.

### Full-page dimensions

| Route | Desktop | Mobile |
| --- | --- | --- |
| `/early-access` | 1440×1172 | 390×1364 |
| `/app-review` | 1440×1172 | 390×1474 |
| `/submitted` | 1440×1172 | 390×1220 |
| `/404` | 1440×5472 | 390×5906 |

## Android

No Android screenshots were captured. See `android/layouts.md` for the capture
blocker, source-grounded layout descriptions for Home and Settings, and how the
Early Access and App review forms are reached from the app.
