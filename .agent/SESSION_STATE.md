# CampusOne daily experience / header and theme correction

Branch: feat/campusone-daily-experience (PR #72). Revision 8696564 passed signed APK, tests, secret scan and Android 15 emulator installation.

This pass restores the pre-renovation primary header layout, original titleSmall style and collapsed headers while keeping global notifications/profile, badge and navigation behaviour. The bundled fonts and responsive scale match published v1.1.5 and remain untouched. Settings now offers a persistent dark theme toggle (light default), with matched Material3, semantic, component and glass palettes and system-bar contrast. The C mark and primary button identity remain fixed.

CI must compile, test and install this exact signed preview revision. Device visual and theme-toggle/restart QA remain required; do not publish automatically.
