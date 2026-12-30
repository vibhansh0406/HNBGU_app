# Conversational registration — review and validation

## Audit findings
- Current welcome sends students to Google first. The following two-page setup combines fields and preselects academic defaults. The former callback also bootstraps every login; the server conflict handler can replace a saved name with Google metadata.
- Identity is the Supabase Auth UUID and email, not a typed email or local identifier. Profiles use the UUID primary key; bootstrap is an existing authenticated SECURITY DEFINER RPC with server-selected role. Self-update RLS and role-protection triggers remain unchanged.
- Only the two supported catalog campuses are offered. Course ID, semester and section make the section key; campus also scopes audience targeting. Year is selected during onboarding and derived from the canonical semester when restoring existing profiles; it is not an independent database field. Role requests already exist in More.
- Bootstrap-only rows have database defaults for semester and section; when no course is saved, those defaults are not treated as selections. For genuine partially saved academic profiles with course IDs, valid semester/section are retained. Completed legacy institution-wide campus labels and non-catalog course names are kept.

## UX and data flow
Welcome → name → campus → searchable programme → academic year → matching semester → section → editable review → Google picker → account-confirmed review → Home. Sign in with Google directly is available for existing accounts. The second review is deliberate: new answers must be confirmed for the selected account before writing; existing complete profiles skip it, and incomplete profiles only ask for missing details. A bootstrap-only Google display name may be replaced by an explicitly reviewed name.

Drafts use device-local DataStore, independent of authentication, and are cleared on success/sign-out. Once associated with an Auth UID, they cannot transfer to another account. No new permission prompt appears at Home; Settings contains the existing notification enable action, which now requests Android permission on demand. Role requests remain in More.

Read failures do not bootstrap or overwrite existing rows. A completed same-account local profile remains available offline. A successful empty remote query can use the existing bootstrap RPC. Save re-reads the profile, merges missing details, uses an optimistic academic-field match, requires exactly one returned row, and reads back a valid completed profile before setting local onboarding complete. No schema migration, admin permission change, signing change, or backend deployment.

## Verification
- Unit tests exercise real catalog validation, year/semester consistency, legacy draft compatibility, section key, explicit bootstrap defaults, role retention, partial and completed profiles, draft serialization and account binding.
- Existing CI signed-out emulator checks cover theme switch and both entry actions, phone/tablet and Hindi at 1.3×. Added offline local draft/restart/back checks with a synthetic name, on the disposable emulator only.
- Manual staging/device checks still required: Google picker cancellation, Google and Supabase connectivity failure, profile update failure/retry, multiple account choices, installed-app upgrade and existing-account sign-in, new/incomplete profile server readback, TalkBack traversal, keyboard and 360dp/large-text/dark-Hindi review. Use synthetic staging accounts; do not change production data.
- No release or production deployment from this branch. CI can build test artifacts; users require a later signed APK with an appropriate version.
