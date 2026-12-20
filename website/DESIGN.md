# CampusOne Fieldbook · Web Design System 1.0

Fieldbook replaces the landing-page concept, not the Android app. The Android product and root DESIGN.md remain authoritative for app UI. An editorial, campus-life narrative introduces a student-built utility, then lets visitors try small, local, clearly labelled examples. The page is not a simulated OS, dashboard, or account portal.

## Foundations
- Canvas #F6F7F2, paper #FFFDF7, ink #17231F, muted #53665A, brand #1E634B, deep brand #163D2E, sage #E4F0E7, line #CED7CE, amber #F5E8D4, teal #476C78. The source of truth for web tokens is fieldbook.css.
- Manrope for compact editorial headings, Inter for reading and controls, Noto Sans Devanagari for Hindi. Self-host fonts and use system fallback. Retain official CampusOne mark.
- 4px base spacing, 8/12/16/24/32px radii. Controls generally 48px; calendar dates are compact composite controls. Visible focus, genuine form/action semantics, contrast, text wrapping.
- Desktop: asymmetrical split hero, ordered chapters and two-column story cards. Tablet: vertically arranged hero with horizontal feature navigation. Phone: independent mobile.html, mobile.css and mobile.js with hash-based screens and safe-area-aware bottom navigation. device-route.js chooses mobile on small viewports or short touch devices; ?view=desktop overrides it. Max content width 1560px; 320–360px phones accommodated; large TVs keep readable line lengths rather than scaling everything.
- No invented campus imagery. The desktop app illustration is explicitly labelled sample content; mobile uses only the actual CampusOne mark and interface controls. Sample academic events, attendance and notices are sandboxed in the browser.

## Components
Header with language and install actions; hero with one compelling product illustration; navigation chapter strip; accessible ARIA tabset with local demos (timetable, attendance, notices, calendar); native disclosure panels; editorial story stack; dark-green download section; FAQ and footer. No retired social/community or GPA claims. APK, checksum, manifest, review and early access link to official existing locations.

## Motion
Local GSAP + ScrollTrigger (Context7 verified matchMedia and responsive lifecycle). Entrance duration 550ms, tab transition 300ms, attendance feedback 250ms, layered cards on desktop. Motion is supplemental, non-blocking, and disabled by prefers-reduced-motion. No fake progress, autoplay carousel, cursor hijacking or animated text marquees. CSS sticky story layout stops on tablets/phones and reduced motion. Static content and download remain readable if JS is off.

## Review checklist
Check 320/360/390px, tablets, desktop and large-screen layout; Hindi toggle, keyboard tabs/focus, attendance math, calendar date labels and month navigation, notice disclosure, download URLs, reduced motion, and QR against published APK. No changes to Android or backend. Production rollout requires founder approval.
