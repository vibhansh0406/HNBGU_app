# CampusOne 1.4.1 release checkpoint

Hold publication. Base 0f25aab. The website references build 4004007. Reserve 4004008 only if inspection of public APKs and the live update manifest confirms every affected build is lower. Use the existing release input and pinned signing identity. A CI preview cannot serve as the upgrade artifact.

## Verification and delivery order

1. Verify CI on the reviewed SHA, migration bootstrap, full Android unit tests, clean Standard smoke, separate Lite smoke if supported and staging Google login. Test device-local drafts, role restrictions, unsynced marks across India midnight and account switching. Check the matrix on small screens, large text, both languages, dark theme and TalkBack.
2. Snapshot previous RPC definitions, monitor revision, asset checksums, links and update thresholds. Test both migrations on an isolated staging copy, then run the two SQL regression files in supabase/tests. Confirm the binary mirror matches legacy attendance. Verify authorized admin credentials separately from privileged SQL fixtures. Check directory repair and retained sign-in.
3. After approval deploy profile repair and attendance key compatibility before Android rollout. Verify RLS, legacy upserts, restored history, owner protections and monitor publication with private fixtures. Verify publish-to-push recovery, correct recipient and deep link before enabling monitor changes.
4. Merge only after checks. Verify the signed release and certificate before distribution. Test over the previous public 1.4.1 without clearing data. Verify local history, session, retry and unchanged package. Verify public downloads, QR, hash and update manifest on device before raising the minimum version code. Ensure announcement automation and manual actions cannot both send.
5. On delivery failure restore the previous minimum supported code immediately via the existing owner configuration, then verify an older client can enter. Restore known-good links and monitor. Keep owner-key compatibility for already-upgraded clients. Restore previous functions only if no dependent writes exist. Preserve new rows and audit history. Ship a higher-code fix for installed clients.

## Outstanding evidence

No production changes. Verify the programme/subject mapping, complete CRUD matrix, backend enforcement on legacy attendance writes, cross-version restore, end-to-end push retry, latency and Android PDF rendering before promotion.
