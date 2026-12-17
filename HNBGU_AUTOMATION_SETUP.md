# HNBGU Hybrid Academic Intelligence

## What this adds

- GitHub Actions checks the official HNBGU What's New page, the first three pages of Notification/Circulars, and the first three pages of Appointment listings every 20 minutes.
- It preserves the original title, listing page, official file URL, and university-provided last-updated date.
- Stable source identities and a unique database index make repeated scans idempotent. The monitor never deletes a university notice just because it disappears from a listing.
- PDFs are copied unchanged into the dedicated private `hnbgu-official-documents` bucket using content-addressed object names.
- Automatic notices enter the shared HNBGU notice feed. Only high-impact examination/admission notices create inbox notification rows.
- Existing Moderator/Admin uploads remain on their current `study-resources` flow.
- Notice PDFs open in the new in-app viewer, and the new app can download/save them.

## Required GitHub Actions secrets

Add these repository Actions secrets under Settings → Secrets and variables → Actions:

- `SUPABASE_URL`: the existing Supabase project URL.
- `SUPABASE_SERVICE_ROLE_KEY`: the project service-role key.

The service-role key is used only by the GitHub-hosted monitor. Never put it in Android `local.properties`, BuildConfig, app resources, or committed files. I cannot read or create GitHub repository secrets through the connected GitHub access.

## Database rollout

The migrations are `supabase/migrations/202612140001_hnbgu_source_ingestion.sql` and `supabase/migrations/202612150001_fix_content_tombstone_uuid_cast.sql`. They add source/provenance fields, idempotency, notification gating, a private official-PDF bucket with authenticated read access, a trusted service-role path through the existing audience guard, and the UUID-to-text cast required by the pre-existing tombstone cleanup trigger.

Both migrations have already been applied to the active CampusOne Supabase project. The new bucket is private, PDF-only, and capped at 25 MiB. A service-role notice insert/delete smoke test passed against the live database. Do not rerun the historical `supabase/schema.sql`; it is a baseline and contains legacy destructive statements.

## First-run and activation

1. Confirm the two GitHub Actions secrets above are present.
2. Release and roll out the compatible CampusOne APK first. Older APKs do not recognize the new private official-document bucket.
3. After the compatible APK is available to users, add the repository Actions variable `CAMPUSONE_HNBGU_INGESTION_ENABLED=true`.
4. Run **HNBGU Official Notice Monitor** manually and inspect the discovered, uploaded, upserted, skipped, and failed counts.
5. Confirm notice rows have `source_origin = 'HNBGU_AUTO'`, `is_official = true`, and the correct source URL.
6. Confirm PDFs are readable only through authenticated CampusOne attachment requests.
7. Confirm only high-impact exam/admission notices create inbox notifications.

The scheduled workflow and manual publish step are deliberately gated by `CAMPUSONE_HNBGU_INGESTION_ENABLED`. Before it is set to `true`, PRs still run parser tests, but the workflow does not publish notices. This prevents older installed APKs from receiving attachments they cannot open.

## APK version-code ranges

- CI preview APKs use version codes `200000 + GitHub Actions run number`.
- Official tagged APK releases use `300000 + GitHub Actions release run number`; the release announcement workflow writes that same value to Supabase.
- This keeps preview APKs upgradeable by a later official tagged release and prevents a CI test build from being mistaken for a published version.

## Storage separation

- Official HNBGU PDFs use the private `hnbgu-official-documents` bucket. Authenticated CampusOne users have read access; the scheduled service-role job uploads files.
- The existing `study-resources` bucket is not reused for scraped official files. Its existing public setting and access policies are unchanged by this migration; they should be reviewed separately because that bucket also serves the current student/moderator upload flow.

## Safety and operating limits

- Requests are restricted to HTTPS on `hnbgu.ac.in` and `www.hnbgu.ac.in`.
- The monitor pauses between writes and caps each PDF at 24 MiB, below the dedicated bucket's 25 MiB limit. Larger PDFs are skipped until resumable uploads are added.
- It does not bypass logins, CAPTCHAs, or access controls.
- It does not infer course/semester targeting from ambiguous titles. Automatic notices currently enter the shared HNBGU feed; audience-specific targeting requires explicit evidence or moderator review.
- It stores PDFs unchanged. OCR, AI summaries, and fine-grained academic mapping are separate later stages.
- HNBGU is not a CampusOne partner; the app must identify these as publicly sourced university documents, not as a university-endorsed CampusOne integration.
