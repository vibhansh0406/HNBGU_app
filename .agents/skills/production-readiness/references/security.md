# Security, Backend, and Legal Checks

Apply all secret and header checks to every web project. Skip database, auth, storage, and payment checks on static sites where no matching code exists.

## Secrets and Environment Hygiene

* No hardcoded API keys, tokens, private keys, or database credentials in source files.
* Client exposed env prefixes (`NEXT_PUBLIC_`, `VITE_`, `PUBLIC_`) never hold secret keys or service role keys.
* `.env` and `.env.local` are listed in `.gitignore`.
* Every `process.env.*` or `import.meta.env.*` variable referenced in code is documented in `.env.example` (if `.env.example` exists, flag missing keys; if none exists on an app using env vars, flag it).

## HTTP Security and Abuse Protection

* Security headers (`Content-Security-Policy`, `X-Frame-Options` or `frame-ancestors`, `X-Content-Type-Options`, `Referrer-Policy`) are configured in framework config, hosting config (`vercel.json`, `netlify.toml`, `_headers`), or server middleware.
* CORS does not use `Access-Control-Allow-Origin: *` on routes that accept cookies or `Authorization` headers.
* Auth endpoints, contact forms, and public write APIs have rate limiting.
* Public forms (contact, signup, comments) include spam protection (honeypot, Turnstile, or server side throttling).

## Database, Auth, and Storage (Full Stack Only)

* Row level security (RLS) is enabled on user facing tables in Supabase or Postgres migrations, with explicit policies rather than open access.
* Passwords are hashed with a strong algorithm (`bcrypt`, `argon2`, `scrypt`, or managed auth provider), never stored in plain text or hashed with MD5/SHA1.
* Private user uploads use private storage buckets with signed URLs or access checks rather than public buckets.

## Legal and Compliance (Public Sites Collecting Data)

* Privacy policy page exists and is linked from the footer or signup flow when the site collects emails, accounts, or analytics.
* Terms of service page exists and is linked when the site offers accounts, paid plans, or user generated content.
* Cookie consent notice is present if third party tracking or ad scripts are loaded in the codebase. Skip when no third party tracking scripts exist.
