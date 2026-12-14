# HNBGU Hybrid Academic Intelligence

## What this adds

- A GitHub Actions monitor runs every 20 minutes and can also be started manually.
- It checks the official HNBGU What's New, Notification/Circulars, latest archive page, and Appointment pages.
- It preserves the original title, source page, source link, and university-provided last-updated date.
- Direct PDFs are copied unchanged into a dedicated private `hnbgu-official-documents` bucket using a content-addressed object path. The existing `study-resources` bucket remains reserved for the current moderator/student upload flow.
- Notices are upserted idempotently by a stable source key. The monitor never deletes a university notice when it disappears from a listing.
- High-impact exam/admission deadlines can create the existing in-app notification inbox item. General administrative updates do not notify every student.
- Existing moderator/admin uploads continue to use the Android app's current upload pipeline.

## Required GitHub Actions secrets

Add these repository Actions secrets (Settings → Secrets and variables → Actions):

- `SUPABASE_URL`: the existing Supabase project URL.
- `SUPABASE_SERVICE_ROLE_KEY`: the project service-role key.

The service-role key is used only by this GitHub-hosted backend job. Never add it to Android `local.properties`, BuildConfig, app resources, or committed files.

## Database rollout

Apply `supabase/migrations/202612140001_hnbgu_source_ingestion.sql` to the existing Supabase project before enabling the workflow. Do not rerun `supabase/schema.sql`: it is a historical baseline and contains legacy destructive statements.

## First-run verification

1. Apply the migration.
2. Add the two GitHub Actions secrets.
3. Release and roll out the compatible CampusOne APK first. Older APKs do not recognize the new private official-document bucket.\n4. Add repository Actions variable `CAMPUSONE_HNBGU_INGESTION_ENABLED=true` only after the new APK is available to users. The schedule and manual dispatch will not publish while this variable is absent/false.\n5. Run **HNBGU Official Notice Monitor** manually.
6. Inspect the Actions log for discovered, upserted, skipped, and failed items.
7. Confirm the notice rows have `source_origin = 'HNBGU_AUTO'`, `is_official = true`, and a source URL.
6. Confirm PDFs are stored in the private `hnbgu-official-documents` bucket and are readable only by authenticated CampusOne users through the in-app attachment flow.
9. Check that only high-impact exam/admission notices create inbox notifications.

## Storage separation\n\n- Official HNBGU documents use the private `hnbgu-official-documents` bucket. Authenticated CampusOne users have read access; the scheduled service-role job uploads files.\n- The existing `study-resources` bucket is not reused for scraped official files, so the official ingestion pipeline does not widen that bucket's current access rules.\n\n## Safety and operating limits

- Requests are restricted to HTTPS on `hnbgu.ac.in` and `www.hnbgu.ac.in`.
- The monitor pauses between writes and caps each PDF at 24 MiB, below the dedicated bucket's 25 MiB limit; larger files are skipped until resumable uploads are added.
- It does not bypass logins, CAPTCHAs, or access controls.
- It does not infer course/semester targeting from ambiguous titles. Automatic notices currently enter the shared HNBGU feed; audience-specific targeting requires explicit evidence or moderator review.
- It stores PDFs unchanged. OCR, AI summaries, and fine-grained academic mapping are separate later stages.
- HNBGU is not a CampusOne partner; the app must continue to identify these as publicly sourced university documents, not an official university integration.
