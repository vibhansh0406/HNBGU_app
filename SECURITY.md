# Security Policy

CampusOne is an independent, volunteer-built student project. We take security and student privacy seriously and welcome responsible disclosure of vulnerabilities in the app, backend configuration, website and workflows in this repository.

## Supported versions

Security fixes target the **latest published release** on the [Releases](https://github.com/vibhansh0406/HNBGU_app/releases) page and the current `main` branch. Older releases and CI preview builds do not receive security updates.

## Reporting a vulnerability

Please report security issues **privately** using either:

1. **GitHub private vulnerability reporting** — open the repository's **Security** tab and choose **Report a vulnerability**, or
2. **Email** — [campusone.service@gmail.com](mailto:campusone.service@gmail.com) with the subject `Security report`.

**Do not open a public GitHub issue, pull request or social media post containing exploit details, credentials, personal data or other sensitive information.**

Helpful details to include:

- Affected component (Android app, Supabase schema/migrations/functions, website/Pages Functions, or a GitHub workflow)
- Affected version/build or commit, if known
- Device and Android version, or browser/URL for website issues
- Steps to reproduce and the expected impact
- A proof of concept or logs if you can share them safely

Since this is a volunteer student project, response times may vary. We will review the report, ask for clarification if needed, and coordinate a fix and disclosure timeline with you. There is no bug bounty program.

## Scope

In scope:

- The Android app under `CampusOne/` (package `in.campusone.app`)
- Supabase database schema, migrations, RLS policies and Edge Functions under `supabase/`
- The public website and Cloudflare Pages Functions under `website/`
- CI/CD and automation workflows under `.github/`

Out of scope:

- Third-party services and platforms (for example Google, Supabase, Firebase, Cloudflare and GitHub infrastructure) — report those to the provider
- Denial-of-service, spam, volumetric or resource-exhaustion testing
- Physical attacks, social engineering or phishing against contributors or students
- Automated scanner output submitted without a clear, reproducible impact

## Testing rules

If you test, act in good faith and avoid harm:

- Do **not** access, modify, download or expose other students' data or accounts.
- Do **not** use real student accounts, personal data or production secrets in your tests.
- Stop immediately if you encounter personal data or another person's account, and report what happened.
- Do **not** disrupt the service, degrade availability or run destructive tests.
- Give us reasonable time to fix the issue before publishing details.

## Non-security issues

For ordinary bugs, content reports, feature feedback or review requests, use the public channels instead:

- **Email:** [campusone.service@gmail.com](mailto:campusone.service@gmail.com)
- **GitHub Issues:** https://github.com/vibhansh0406/HNBGU_app/issues (no personal data or secrets)
- **App review:** https://campusonehnbgu.pages.dev/app-review
- **In-app reporting:** study resources, events and Lost & Found items can be reported from their own actions in the app

Please keep names, email addresses, phone numbers, roll numbers, passwords and screenshots of other people's data out of public issues.
