# CampusOne 1.4.1 release checkpoint

## Current checkpoint

- [x] Preserve the exact [PR #181 draft head](https://github.com/vibhansh0406/HNBGU_app/pull/181/commits/6d99c0906fbd4bf24f0984adc9acd088f43dba62) on local branch `feature/campusone-141-renovation`, with current main `3d364df8ab0a0396153aee65cbadfb2edc75e8ff` integrated. The PR is open, unmerged and has no recorded reviews. The [prior Android CI run](https://github.com/vibhansh0406/HNBGU_app/actions/runs/52760609432) passed signed Standard, separate Lite and a signed-out upgrade for that PR's tree. It predates the local attendance changes.
- [x] Verified the [public 1.4.1 Standard APK](https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.4.1) against its manifest and APK checksum. Package `in.campusone.app`, versionCode `4004007`, permanent certificate. The preceding 1.4.0 manifest reports `4004000`. The live update endpoint is inaccessible from Cloud. Assign the final build code only after that endpoint and all affected stable builds have been checked.
- [x] Preserve the original attendance record key when changing a mark backed by a legacy manual entry. On source `67954a281a125b20c4c7c74b83dece36ce895898`, all 196 Android unit tests passed and the Android instrumentation tests compiled. The monitor suite passed 233 tests and Sentinel passed 18.
- [x] Preserve attendance, personal subjects and pending clears across sign-out and account switching. SQLite verified migration 11 to 12 against Room's generated schema and confirmed that both accounts can mark the same slot without overwrites.
- [x] Replay the baseline and PR #181 migrations against an isolated local database. The profile removal fixture and an attendance account isolation and legacy key check passed. The full attendance fixture requires the optional binary mirror function, which is absent from the local baseline.
- [x] Smoke test eight website pages and verify the APK link and QR asset in the local checkout. The live update threshold still needs verification.
- [ ] Obtain the required research package. The Drive folder is inaccessible from Cloud and there is no local copy. Validate the schema, sources, fixtures and unresolved campus assignments before importing verified Birla and Chauras records.
- [ ] Implement catalogue-backed registration, term confirmation and timetable matching. Verify cross-device attendance edits and clears with restored history, including reinstall with cloud backup and recovery from interrupted sync.
- [ ] Verify the final source with CI and an emulator, including account switching, signed-in installation and data retention. Verify role workflows, registration readback, notice delivery and bounded load against an isolated Supabase staging environment with synthetic accounts. No production deployment, version change or force update has been made.

## Verification and delivery order

1. Verify CI on the reviewed SHA, migration bootstrap, full Android unit tests, clean Standard smoke, separate Lite smoke if supported and staging Google login. Test device-local drafts, role restrictions, unsynced marks across India midnight and account switching. Check the matrix on small screens, large text, both languages, dark theme and TalkBack.
2. Snapshot previous RPC definitions, monitor revision, asset checksums, links and update thresholds. Test both migrations on an isolated staging copy, then run the two SQL regression files in supabase/tests. Confirm the binary mirror matches legacy attendance. Verify authorized admin credentials separately from privileged SQL fixtures. Check directory repair and retained sign-in.
3. After approval deploy profile repair and attendance key compatibility before Android rollout. Verify RLS, legacy upserts, restored history, owner protections and monitor publication with private fixtures. Verify publish-to-push recovery, correct recipient and deep link before enabling monitor changes.
4. Merge only after checks. Verify the signed release and certificate before distribution. Test over the previous public 1.4.1 without clearing data. Verify local history, session, retry and unchanged package. Verify public downloads, QR, hash and update manifest on device before raising the minimum version code. Ensure announcement automation and manual actions cannot both send.
5. On delivery failure restore the previous minimum supported code immediately via the existing owner configuration, then verify an older client can enter. Restore known-good links and monitor. Keep owner-key compatibility for already-upgraded clients. Restore previous functions only if no dependent writes exist. Preserve new rows and audit history. Ship a higher-code fix for installed clients.

## Outstanding evidence

No production changes. Verify the programme/subject mapping, complete CRUD matrix, backend enforcement on legacy attendance writes, cross-version restore, end-to-end push retry, latency and Android PDF rendering before promotion.
