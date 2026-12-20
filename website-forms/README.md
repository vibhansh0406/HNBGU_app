# CampusOne website forms — Fieldbook
Desktop: join.html / app-review.html / submitted.html; index.html mirrors join.
Mobile: join-mobile.html / review-mobile.html / submitted-mobile.html, standalone forms-mobile.css.
form-device.js chooses a mobile document on narrow or short touch viewports. ?view=desktop forces desktop.
forms.js is shared and unchanged; forms have identical field names and API contracts across devices.
vercel.json preserves original submit and review backend rewrites. This directory is the form frontend, not a full copy of the existing form deployment. Preserve its pre-existing QA routes/assets when building a production candidate. Do not promote or overwrite production without founder approval; review deployments MUST disable real submission.
