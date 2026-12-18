# CampusOne daily experience / intentional interaction pass

Branch: feat/campusone-daily-experience (PR #72). Previous revision passed signed APK, unit tests, parser tests, secret scan and Android 15 emulator installation.

This pass: consistent primary headers and fixed utility action positions, global inbox and profile preserving the active tab, separate notice and inbox badges, localized inbox categories and unread filter, Home prioritisation with no repeated next class, Hub feature groups without duplicate search/profile strips, reduced-motion-aware peer/child transitions, saved timetable modes/calendar, today-only calendar fill and warning holiday titles, and font-scale-aware bottom navigation. Existing server-side roles and package/signing identities are unchanged.

Verification: CI must compile the current revision, run tests and install the signed APK. Logged-in visual, Hindi/font-scale, accessibility and device interaction QA remain required. Do not publish automatically from the preview branch.

Retired GPA/Community and roles remain retired per PRODUCT.md.
