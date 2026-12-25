# Security history purge

Status: **executed on 2026-12-25.** All branch and tag history was rewritten
with `git filter-repo` and force-pushed (new `main` tip at purge time:
`d0b308a3`). Branch protection on `main` was lifted only for the force-push
and restored immediately afterwards (no force pushes, no deletions, enforced
for admins).

Paths removed from all reachable history:

- `build-output/` (contained the historical debug APK with an embedded
  Google OAuth web client secret)
- `CampusOne/app/google-services.json`
- `.andcode-attachments/`, `.and-code/`, `.calendar-upload.zip`,
  `.calendar-upload-trigger`
- `CampusOne/ci/debug.keystore`
- `.agent/`, `.agents/`, `.opencode/`, `.jury/`, `.github/skills/`
- `node_modules/`, `unslop-ui/`

Verified after rewriting: no `GOCSPX-…`, Google API key, or Supabase
secret-key patterns remain in any reachable blob, and
`git log --all --full-history -- build-output` returns nothing.

## Still required: rotate the old secret

Purging GitHub history does **not** revoke a leaked credential. Anyone who
cloned or downloaded this repository before 2026-12-25 may still hold a copy
of the old debug APK, and GitHub may retain unreferenced objects server-side
for a period of time.

Therefore, still complete this step in Google Cloud Console:

1. APIs & Services → Credentials → open the OAuth 2.0 Web client used by
   CampusOne and **create a new client secret** (or delete the old secret).
2. The Android app only uses the client ID (ID-token flow); it does not use
   the web client secret, so rotating it has no app-side impact.
3. Do not commit the new secret anywhere. The GitHub Actions secret
   `GOOGLE_OAUTH_WEB_CLIENT_SECRET` was unused and has been deleted.

## Collaborators

All collaborators must delete their local clones and re-clone. Do not pull or
merge into old clones — their history still contains the purged objects.
