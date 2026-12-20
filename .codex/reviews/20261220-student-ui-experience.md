# Student experience — notices and alerts
Based on the student journey/capacity review and active Compose routes; not a device visual audit.

## Flow and wireframe
- Open Notices: preserve brand header, then audience context, search and always-visible state filters with category filter. Group pinned items first, then the remaining feed. A notice has category/priority, title, short preview, author/date, and a document or website affordance. Unread has an explicit label and subtle brand surface; read stays quiet.
- Tap notice: read title and content first, then source/document action; keep the verified PDF viewer, retry and original HTTPS link. Do not infer audience from a shared feed key or label ingestion time as an official revision date.
- Open bell from any primary screen: consistent unread badge with accessible count; inbox shows compact date-grouped rows, with important title and type, clear read state, time and selective filters. Refresh errors retain the cached list; empty filter has a reset action.
- Tap system notification: native Android heads-up/expanded alert with app icon, brand accent, localized category, explicit Open action, private lock-screen visibility; reminder clicks use existing routes. Android owns rendering and alerting settings. No custom overlays or animation loops.
- Offline: preserve local notification read state across stale snapshots; never clear another user's inbox. Current inbox is a bounded recent history, not a complete archive.
- Motion: native shared press spring (approximately 120–160ms); only existing screen fade/shared transform, respect reduced motion. No decorative entry cascade, GSAP, blur, or web layout patterns in native Compose.

## Acceptance
Must: existing role gates and IDs preserved; notice read, pinned, category, PDF and source all actionable; notification read-state survives refresh; no blank false-empty after network failure; bell count across tabs.
Should: validate Hindi, TalkBack, 360dp / 800dp, font 1.3x, notification heads-up on device and offline reconnect. 
Later: exact routing for all remaining non-notice destinations, backend history pagination, review queue paging and verified academic source fields. Do not fabricate fields not represented by the current model.
