# Offline sync verification plan (#77)

Status: proposal; no product changes in this branch. The repository requires GitHub Actions for Gradle build verification. Do not point tests at real student data or production. Use a fake Supabase server / disposable local backend, synthetic accounts and deterministic clocks, with a new isolated Room database for each test.

## Existing coverage and gaps
The current build workflow runs `gradle testDebugUnitTest`; SyncPolicyTest covers throttle, fingerprint decisions, fallback and age checks. That is decision-logic coverage, not proof of end-to-end reconciliation, queue durability or UI recovery. An existing Android instrumentation test covers Room migrations; the emulator workflow currently installs the APK but does not run these sync scenarios.

## Scenarios and acceptance criteria
1. **Concurrent edits**: two isolated clients begin from the same version, edit different then identical fields and reconnect in both orders. Assert deterministic documented conflict resolution, correct version checks and explicit handling of rejected/stale writes. Simulate equal timestamps, clock skew and network response lost after the server commits. No duplicate records, silent loss or false synced indicator. Product needs to decide the winner/merge policy before asserting one; report current observed behaviour separately.
2. **Offline attendance**: record and edit attendance with network disabled; restart repository and reconnect. Pending data remains visible, uploads with correct owner and idempotency identity, and only acknowledged writes leave the queue. Retry interruption, 5xx, timeout-after-commit, 401/403 and repeated reconnect; no duplicate or dropped entries, no other user's data. Confirm actual attendance model and whether an upload queue exists; do not assume unsupported architecture.
3. **Deleted content**: seed cached notice/study item and local references, remove the remote item and issue its tombstone. Sync after missed realtime and after a failed/interrupted fetch. Tombstone is scoped by audience/identity; item disappears only after confirmed deletion, stays deleted across restart and cannot resurrect from stale cache, and unauthorized or failed downloads do not wipe valid cache. Confirm the actual table's tombstone support before claiming coverage.
4. **Process death**: terminate after local write, while request is in flight, after server commit but before local acknowledgement, and during Room refresh. Relaunch with both network states; local data and pending work survive, no partial transaction appears, retries remain bounded and the state eventually converges. Verify account switch and sign-out never carry queues or fingerprints to a different user.

## Execution layers
- JVM/CI: add fake API and repository tests for conflict policy, transient/permanent error classification, duplicate acknowledgements and fingerprint/tombstone decision logic, using coroutine test clocks. The current source does not demonstrate those cases are already covered. Run `gradle testDebugUnitTest` in Actions.
- Emulator instrumentation: Room transactional durability, WorkManager TestDriver and app process recreation with fake dependencies. Run `connectedDebugAndroidTest` against the existing API 35 Linux/KVM emulator; use a test build with synthetic credentials and no production endpoints.
- Real device/manual pending: Android process kill/background restrictions, network switching and airplane mode, reboot, Doze/battery restrictions and accessibility of offline/retry states. Record device, API version, steps and evidence with no personal data.

## Status
Planning only. No new tests were added or executed as part of this document. Green existing CI does not certify these scenarios. Track each case's implemented test, run URL, result and unresolved expected policy before closing #77.
