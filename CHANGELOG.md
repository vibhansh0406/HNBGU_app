# Changelog

All notable changes to **CampusOne** are recorded here. Each release links to its GitHub Release page with the signed APK, checksum and manifest. Versions follow the public release tags; Android `versionCode` values are recorded in each release manifest.

## [Unreleased]

Backend, website and repository updates on `main` after v1.4.0 (no new APK release yet):

### Changed

- Consolidated duplicate permissive Row Level Security policies while keeping restrictive and scoped policies intact; restored migration files and added a forward consolidation migration.
- `campusone_sync_fingerprint` now runs as a `SECURITY DEFINER` function (execute granted to `authenticated` only) for faster sync checks, and added an index on `class_status_events.created_by`.
- HNBGU notice monitor runs hourly and prunes monitor telemetry after 45 days.
- The website `/api/version` endpoint falls back to `platform_settings` and then to a built-in version when the GitHub Releases API is unavailable; website version badges updated to v1.4.0.
- Migration CI assertions updated to match the consolidated policy names.

### Docs and repository

- Added root `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, issue forms and a pull request template.
- Redesigned `README.md` with a brand banner, live status badges, architecture diagram and project map; added a GitHub social preview image asset.
- Removed local agent tooling, audit screenshots and stale session state from git tracking; removed obsolete one-off release and signing workflows.

## [1.4.1] - 2026-12-30

### Fixed

- Synchronize notice read receipts with the inbox per account across devices.
- Queue offline receipt changes for retry and suppress alerts for previously opened notices.
- Preserve existing app layouts and notice-triggered calendar refresh.

## [1.4.0] - 2026-12-24

### Added

- **Live Class Board** — Class Representatives can mark a class cancelled, delayed or moved to another room for their section. Changes appear in Timetable and on the Home next-class card, queue offline until synced, and can notify the section. Adds `class_status_events` with Row Level Security and a room mirror for current status.

### Fixed

- Newer pending class status edits are no longer overwritten by older sync responses.

Release: [v1.4.0](https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.4.0) · APK, `.sha256` and manifest attached.

## [1.3.0] - 2026-12-22

### Changed

- Moved the website, forms and status pages to **Cloudflare Pages** at [campusonehnbgu.pages.dev](https://campusonehnbgu.pages.dev/).
- Editorial redesign of the landing page and unified subpages across desktop and mobile.
- UI/UX polish across the app: command palette, notice board, Today strip, Hindi localisation, accessibility fixes and bottom navigation refinements.

### Security

- Encrypted session tokens on device; enabled Dependabot updates; removed the public submissions API.

Release: [v1.3.0](https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.3.0).

## [1.2.0] - 2026-12-22

### Added

- Website links in app Settings and updated website/README discoverability.

### Changed

- Database maintenance: aggregate sync fingerprint, consolidated hot policies and scheduled retention.

Release: [v1.2.0](https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.2.0).

## [1.1.9] - 2026-12-22

### Fixed

- Tapping outside the update dialog no longer cancels an in-progress download; the browser release page is offered if the in-app download fails.

Release: [v1.1.9](https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.1.9).

## [1.1.8] - 2026-12-22

### Changed

- Refined light theme surfaces, cards, buttons and headers.

Release: [v1.1.8](https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.1.8).

## [1.1.7] - 2026-12-22

### Added

- Attendance loading skeleton and reorganized navigation destinations.

### Fixed

- Release `versionCode` offset above the legacy v1.1.5 code so in-app update prompts reach existing installs.

Release: [v1.1.7](https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.1.7).

## [1.1.6] - 2026-12-22

### Added

- On-device Hindi translation of official notices using ML Kit.
- HNBGU academic calendar agenda, redesigned calendar UX and private moderator review queue.
- Emulator install smoke test for release APKs and manual synthetic-account authorization checks in CI.

### Fixed

- Hardened Supabase authorization: append-only audit history, profile metadata authorization, scoped attendance logs and sync RLS performance.
- Recovered official HNBGU date sheets and sectioned academic calendar entries through the notice monitor.
- Improved AI extraction compatibility, AI quota protection on pull requests and truthful FCM delivery status.
- Retried private PDF uploads and retried connected sync without blocking offline reminders.

Release: [v1.1.6](https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.1.6).

## [1.1.5] - 2026-12-15

### Added

- Hybrid HNBGU official notice ingestion with audience routing, inline moderation and conditional AI extraction.
- In-app PDF notice viewer with pinch zoom and panning.
- In-app APK updater backed by GitHub Releases.

Release: [v1.1.5](https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.1.5).

## Earlier releases

- **v1.1.4** — per-class attendance check-in, unified headers, timetable parsing and crash fixes.
- **v1.1.3** — private attachment recovery and server-first deletes.
- **v1.1.2** — light-only theme and keyboard/refresh fixes.
- **v1.1.1** — Room 4→5 migration and fallback fixes.
- **v1.0.1 – v1.1.0** — initial public releases.

See the [GitHub Releases](https://github.com/vibhansh0406/HNBGU_app/releases) page for tags, assets and full generated notes.

[Unreleased]: https://github.com/vibhansh0406/HNBGU_app/compare/v1.4.0...HEAD
[1.4.0]: https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.4.0
[1.3.0]: https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.3.0
[1.2.0]: https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.2.0
[1.1.9]: https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.1.9
[1.1.8]: https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.1.8
[1.1.7]: https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.1.7
[1.1.6]: https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.1.6
[1.1.5]: https://github.com/vibhansh0406/HNBGU_app/releases/tag/v1.1.5
