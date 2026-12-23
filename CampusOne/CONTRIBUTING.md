# Contributing to CampusOne

Thank you for helping build **CampusOne** for Indian university students!

## Development Setup

1. Clone the repository and open `CampusOne/` in **Android Studio Ladybug (2024.2.1)+** with **JDK 17**.
2. Create `CampusOne/local.properties` (git-ignored) with your own values, following the configuration section in the [root README](../README.md#build-from-source).
3. Copy `CampusOne/app/google-services.json.example` to `CampusOne/app/google-services.json` and fill in your Firebase Android app values. The file is git-ignored; never commit it.
4. **Offline Seed Mode**: CampusOne ships with `HnbguSeedData` Room initialization, so core screens work from local seed data without cloud content.
5. **Supabase Setup (Cloud Sync)**:
   - Create a free Supabase project.
   - Apply `supabase/schema.sql` and the ordered migrations in `supabase/migrations/` (see `supabase/MIGRATION_LEDGER.md`).
   - Configure Google Sign-In in Supabase Authentication and register your Android OAuth client for package `in.campusone.app` with your signing certificate SHA-1.
   - Keep only client-safe keys (`supabase.url`, `supabase.anon.key`) in `CampusOne/local.properties` or CI secrets. Never put a service-role key in the app or in this repository.

## Code Quality & Testing Rules

- **Offline-First Guarantee**: Every UI screen must observe Room `Flow`s via `StateFlow` in a `@HiltViewModel`. Never make blocking network calls from UI composables.
- **Unit Tests**: Run `./gradlew testDebugUnitTest` (for example `AttendanceCalculatorTest`, `TimetableEngineTest`, `SecurityUtilsTest`) before opening a Pull Request. CI also runs the release build and an emulator install smoke test; Gradle cannot run in some local sandboxes.
- **Bilingual Support**: Add every new user-facing string to both `app/src/main/res/values/strings.xml` (English) and `app/src/main/res/values-hi/strings.xml` (Hindi).
