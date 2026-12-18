# CampusOne daily experience renovation

Branch: feat/campusone-daily-experience (PR #72). The branch includes the previous ui/system-v2 work and the latest main documentation and website updates.

Implemented: live academic minute updates, calendar shortcut, adaptive Home, timetable per-tab scroll, date/time-backed exam scheduling, notification routing, read-state preservation, staff route checks, offline list refresh, notice filters, role-gated publishers, task removal confirmation and compact navigation.

Verification: GitHub Actions is authoritative for build and tests. The previous revision compiled a signed APK and passed JVM tests; the emulator booted but the APK install path was relative to the wrong directory. Fixed by using GITHUB_WORKSPACE. Latest revision still requires build, installation and visual verification. Do not publish automatically from this preview branch.

Retired GPA/Community and roles remain retired per PRODUCT.md.
