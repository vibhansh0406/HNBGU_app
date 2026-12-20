# Separate website experiences
- Desktop: index.html + fieldbook.css + fieldbook.js + local GSAP.
- Mobile: mobile.html + mobile.css + mobile.js (independent document, navigation and interaction).
- device-route.js selects mobile on initial load using viewport/pointer media queries; query view=desktop overrides. Direct /mobile.html works on any viewport. No resize redirects.
- Mobile has local-only sample feature previews; no student data or live notices. Current date uses browser local calendar.
- Canonical production URLs are unchanged. Forms are in sibling website-forms/. Preview may map links to same-origin copies and must block real form submission.
