# Emulator UI and accessibility CI proposal (#79)

Status: proposal only. No CI workflow or app code has been changed.

## Existing baseline
`.github/workflows/build.yml` uses a KVM-backed API 35 x86_64 emulator on a standard GitHub-hosted Linux runner and installs the signed release APK to check package-manager acceptance. It does not currently execute screen screenshots or accessibility checks. Existing unit tests run separately in the same verify job. Preserve the install smoke test and signing checks.

## Proposed CI extension
Add a debug instrumentation test APK and run `connectedDebugAndroidTest` in that same emulator session. Use test-only dependency injection with fixed synthetic Room data, fixed clock, local fake network/auth and no production accounts, service credentials or real notifications. Test Dashboard, Attendance and Timetable loading, populated, empty, offline and error states as appropriate; only capture screenshots for deterministic agreed fixtures. Never require Google sign-in or Supabase network access. Ensure fixture content never advertises retired features.

For each screen cover **2 themes × 2 locales × 2 widths × font scale 1.3 = 8 configurations**, hence 24 primary screen captures. Set app theme, locale and font scale explicitly, and verify measured window widths are 360dp and 800dp (adjust emulator physical size/density if needed); assert the active locale and configuration before capture. Control clock, animations, fonts, image loading, content and emulator image. Store baselines in the repository; compare same API, density and font configuration, report clear image diffs and preserve failure artifacts only briefly. Baseline updates require visual review, never auto-accept.

Add Compose semantics checks and Android Accessibility Test Framework checks for touch target size, missing labels, heading and traversal where supported. Explicitly assert selected tab state, readable text and icon-only descriptions; exercise contrast where reliable. Automated checks cannot prove TalkBack usability, spoken Hindi quality, overflow in every dynamic state or all contrast cases. A periodic real-device TalkBack review remains necessary, with CI coverage replacing the repeatable manual matrix rather than pretending to replace human checks.

## Budget and rollout
Use the existing Linux KVM runner, Gradle cache and a single emulator boot; run the 8 configurations sequentially within instrumentation rather than provisioning eight runners. Set a timeout and concurrency cancellation; upload diffs only on failure with short retention. Keep all tools free and open source. Public-repository Linux runner eligibility is subject to GitHub's current account and usage terms; inspect the actual Actions usage/budget and measure runtime before making it required. No paid device farm. Keep the existing verification job required after the tests stabilize; do not mark failures as success or silently skip unavailable emulator/tests.

## Implementation and acceptance
1. Create reliable deterministic fakes, baseline update workflow and Compose/ATF test dependencies; pin dependency and emulator versions.
2. Run all 24 baseline captures and accessibility checks on PRs; report exact configuration and failure screenshot/diff, without secrets or real data.
3. Add tests for timeout, test discovery and artifacts; ensure an empty or skipped test suite fails. Track flake rate and runtime; if baseline variance is material, fix determinism before enforcing comparisons.
4. Confirm existing signed APK smoke test and unit tests continue to pass and stay required. Record measured minutes and first green run on the proposed commit. Restrict any external-PR secrets exposure; screenshot instrumentation should not need secrets.
5. Keep separate periodic human reviews on a real Android device for TalkBack, Hindi reading, back navigation and performance.

No emulator, screenshots or accessibility checks were run as part of this proposal.
