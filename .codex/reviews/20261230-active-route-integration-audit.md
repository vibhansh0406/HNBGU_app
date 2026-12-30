# CampusOne active route integration audit — 2026-12-30
Confirmed defects repaired:
1. Events & Clubs active Flagship route bypassed old Club/Event UI; Add club missing and event creation blocked on empty approved club list.
2. Admin editor linked hardcoded GDSC ID and used current time, not entered date. Shared editors now use real club ID or standalone, date validation and server-confirmed save. Event edit and destructive confirmation.
3. Follow/RSVP were only cached on device, report marked local flagged without server report. Use private relation/atomic RPC and server report.
4. Roles shown by stale profile or CR without server MANAGE_EVENTS; use server identity and RLS for current actor, plus pending and audience filters.
5. Admin messages unobserved at root; account/section collectors started only once. Wire root and resubscribe.
6. Missing club/syllabus/directory fingerprint keys and global exams/syllabus fallback; add keys and allow global data subject to existing server policies and audience matching.
7. Notification target route was generic for event/club/lost-found; exact target filtering now consumed by active screen.
8. Oldest-first event limit hid future events as history grew; bound feed and order future events first.

Remaining verification: physical handset session (including Hindi/dark/large font), signed-out emulator smoke, production auth/role test with owner on handset, end-to-end push delivery, all other non-campus module permutations. No claim of full-app bug freedom. Formal club membership/Club Admin, FCM follow subscriptions, payment/registration are outside existing scope. 
