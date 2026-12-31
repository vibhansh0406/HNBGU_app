# Retain attendance across account changes

Room stores personal attendance separately from cached timetable and section content. Attendance records, personal subjects and pending clears use account-scoped keys. Two students on the same device can record the same class without replacing each other's marks.

Migration 11 to 12 copies every attendance row, retains existing row IDs and snapshots known subject names. The app uses the previously saved profile to bind old records that have no owner. Rows with no known owner stay in Room and are excluded from signed-in views. Personal subjects remain associated with the section in which they were added.

Changing accounts clears the previous session's content cache while retaining the attendance tables. The connected account and saved profile must match before the repository exposes or edits attendance. A mark and its pending cloud clear change in one local transaction. These changes use the existing Supabase API and require no new server migration.

Reinstall still depends on cloud backup. Staging must verify cross-device edits and clears, legacy client compatibility and a signed upgrade with existing account data.
