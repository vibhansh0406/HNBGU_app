# Contributing to CampusOne

Thanks for helping improve **CampusOne** — a free, offline-first Android campus companion for HNBGU students. Bug reports, documentation fixes, accessibility checks and focused code changes are welcome.

## Ground rules

- Read [`PRODUCT.md`](PRODUCT.md) (product scope) and [`DESIGN.md`](DESIGN.md) (visual and motion rules) before changing user-facing behavior or UI.
- CampusOne is independent and student-built. Never claim HNBGU affiliation or endorsement.
- Retired features stay retired: GPA/SGPA/CGPA calculators and grade planners, the Community/social feed, and Teacher/Club Admin roles. Events & Clubs remains supported.
- Free tiers only: no paid services, and no secrets in the client or repository.
- Preserve the offline-first contract: core screens read from Room and sync when connectivity is available.
- Keep authorization server-side with RLS and `SECURITY DEFINER` functions. Hiding UI is never authorization.
- Never change the `in.campusone.app` application ID or the release signing identity.

## Development setup

See [`CampusOne/CONTRIBUTING.md`](CampusOne/CONTRIBUTING.md) for Android Studio/JDK 17 setup, local configuration (`local.properties`, `google-services.json`) and test commands. At a glance:

1. Create `CampusOne/local.properties` and `CampusOne/app/google-services.json` from the committed examples. Both are git-ignored.
2. Run checks from `CampusOne/`: `./gradlew testDebugUnitTest :app:lintDebug`.
3. GitHub Actions also runs the release build, APK verification, emulator install smoke test, secret scan, migration bootstrap checks and monitor parser tests.

## Database and migrations

- Schema baseline: `supabase/schema.sql`. Migration rules: [`supabase/MIGRATION_LEDGER.md`](supabase/MIGRATION_LEDGER.md).
- Every table needs RLS enabled. New migrations must contain real SQL (no no-op stubs) and use a unique timestamp greater than the latest applied migration.
- Do not edit an already-applied migration file. Never apply unreviewed SQL to production from a fork.

## Pull requests

- One concern per commit; write imperative commit messages (for example `fix(notices): keep official notice visible to students`).
- Fill in the pull request template: what changed, why, how it was verified, and screenshots for UI changes.
- Add user-facing strings in both English (`app/src/main/res/values/strings.xml`) and Hindi (`app/src/main/res/values-hi/strings.xml`).
- For UI work, verify light and dark themes and follow `DESIGN.md`.
- Agents and automated tools must follow [`AGENTS.md`](AGENTS.md).

## Security and privacy

- Do not post exploit details, credentials, personal data or other students' information in issues, pull requests or commits.
- Report vulnerabilities privately as described in [`SECURITY.md`](SECURITY.md).
- Do not test against real student accounts; use isolated synthetic fixtures and clean up afterwards.

## License

By contributing, you agree that your contributions are licensed under the MIT License in [`LICENSE`](LICENSE).
