#!/usr/bin/env python3
"""Fail if a new migration is a no-op stub.

The repository has 27 legacy migrations that only say "No-op stub: history
alignment only. Original SQL not recoverable." They are documented debt and
must be reconciled against a live pg_dump, but new migrations must never be
added in that shape.
"""
from __future__ import annotations

import sys
from pathlib import Path

# Exact legacy stubs present when this guard was introduced. Do not add to this
# list; new migrations must contain their real SQL.
LEGACY_STUBS = {
    "20261122182456_secure_owner_superadmin_identity.sql",
    "20261122182512_restrict_owner_helper_rpc.sql",
    "20261122182847_campusone_security_and_storage_control_plane.sql",
    "20261122182934_restrict_anonymous_campus_data_access.sql",
    "20261122184037_align_study_resources_with_storage_worker.sql",
    "20261122184250_convert_readonly_security_helpers_to_invoker.sql",
    "20261122184328_remove_unused_admin_helper_rpc_access.sql",
    "20261122184709_hide_flagged_study_resources_from_students.sql",
    "20261122184939_restore_secure_policies_for_student_submissions.sql",
    "20261122185111_remove_api_truncate_and_anon_table_privileges.sql",
    "20261123072259_notifications_and_notice_delivery.sql",
    "20261123072331_lock_down_notification_trigger_functions.sql",
    "20261123074228_create_study_resources_storage_bucket.sql",
    "20261123112241_four_role_access_model.sql",
    "20261123112245_remove_teacher_timetable_fields.sql",
    "20261123112248_student_only_notification_inbox.sql",
    "20261123112252_notice_write_scope_by_role.sql",
    "20261123112708_hnbgu_profile_college_defaults.sql",
    "20261123200453_add_academic_session_notice_targeting.sql",
    "20261123200714_preserve_subject_and_session_notice_filters.sql",
    "20261124104224_secure_study_resources_storage.sql",
    "20261124104316_index_student_notification_audience.sql",
    "20261128142533_create_early_access_feedback_backend.sql",
    "20261129033850_admin_moderate_notice_delete.sql",
    "20261129033902_admin_moderate_notice_delete_restore_safety.sql",
    "20261129033948_notices_delete_moderators.sql",
    "20261129034008_scope_notices_delete_by_moderator_college.sql",
}


def main() -> int:
    root = Path(__file__).resolve().parents[1] / "supabase" / "migrations"
    if not root.is_dir():
        print(f"::error::Migrations directory not found: {root}")
        return 1

    unexpected: list[str] = []
    seen_legacy = 0
    for path in sorted(root.glob("*.sql")):
        text = path.read_text(encoding="utf-8", errors="ignore")
        if "No-op stub" not in text and "not recoverable" not in text:
            continue
        if path.name in LEGACY_STUBS:
            seen_legacy += 1
        else:
            unexpected.append(path.name)

    if unexpected:
        print("::error::New no-op migration stubs are not allowed:")
        for name in unexpected:
            print(f"  - {name}")
        print("Write the real SQL instead of a history-alignment stub.")
        return 1

    print(
        f"OK: {seen_legacy} documented legacy stub(s); "
        "no undocumented no-op migrations."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
