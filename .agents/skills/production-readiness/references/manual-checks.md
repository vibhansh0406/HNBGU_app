# External and Hosting Checks (Not Verifiable in Local Code)

Include only the items below that apply to the detected stack. Never mark these pass or fail from local files.

## All Websites and Web Apps

* [ ] HTTPS is enforced on the live domain with automatic HTTP to HTTPS redirect.
* [ ] Live HTTP response headers (`HSTS`, `CSP`, `X-Frame-Options`, `X-Content-Type-Options`) appear on the deployed URL.
* [ ] Deployed URL passes a live speed check in Lighthouse or PageSpeed Insights.
* [ ] Site is submitted to Google Search Console and indexing is requested.
* [ ] Live URL renders the expected social preview card in Open Graph, X, and LinkedIn debuggers.
* [ ] Layout, tap targets, and forms are tested on a physical mobile phone.
* [ ] Analytics (GA, Plausible, PostHog, or Vercel Analytics) records live page views and events.

## Full Stack Apps (Auth, Database, Payments)

* [ ] Signup, login, and password reset emails deliver end to end on the live domain.
* [ ] Automated database backups are enabled and tested in the hosting dashboard.
* [ ] Error monitoring (Sentry, LogRocket, or server logs) receives a triggered test error.
* [ ] Checkout, webhook delivery, and duplicate payment protection work in live or test mode (when payments exist).
