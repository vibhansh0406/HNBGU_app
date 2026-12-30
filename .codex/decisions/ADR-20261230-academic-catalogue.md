# Version academic catalogue data separately from student profiles

The research bundle provides physical campus context, administrative departments,
cohorts, admission groups, disciplines and verified paper offerings. Physical
campus selection is limited to Birla and Chauras. Shared and unresolved teaching
locations remain in the catalogue under their existing IDs.

The Android assets contain the original catalogue and academic terms JSON.
The Supabase projection normalizes relationships using canonical IDs and scope
by catalogue version. Imports are transactional, keep null paper codes and
refuse to replace a version with changed source bytes. Authenticated accounts
have read access only. The import runs separately from schema migration so a
migration does not require local research files.

Prospectus dates are stored as source dates. They do not certify progression.
Student-confirmed enrollments must coexist with legacy profile and attendance
records. Do not change existing section keys or infer paper mappings from
display names. Student profile writes, term progression, and timetable and
attendance mapping require separate end-to-end verification before rollout.

The source bundle includes the Drive research report, handoff, coverage gaps
and source ledger. The earlier research fixtures about attendance promotion
apply to official university records. CampusOne marks cannot determine
eligibility or prevent a student from confirming their current term.
