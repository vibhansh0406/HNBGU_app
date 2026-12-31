#!/usr/bin/env python3
"""Emit a transactional catalogue import for a previously migrated database."""
import hashlib
import json

from check_academic_catalogue import ASSETS, FIXTURES, read_json, validate

TABLES = (
    ("campuses", "campuses"),
    ("schools", "schools"),
    ("departments", "departments"),
    ("cohorts", "cohorts"),
    ("programmes", "programmes"),
    ("discipline_groups", "subject_groups"),
    ("disciplines", "disciplines"),
    ("admission_groups", "admission_groups"),
    ("offerings", "course_offerings"),
)


def literal(value):
    return "'" + value.replace("'", "''") + "'"


def insert(table, rows, version):
    payload = json.dumps([dict(row, catalogue_version=version) for row in rows], ensure_ascii=False)
    relation = "public.academic_catalogue_" + table
    return (
        f"insert into {relation} select * from jsonb_populate_recordset("
        f"null::{relation}, {literal(payload)}::jsonb) on conflict do nothing;"
    )


def references(data):
    yield "programme_cohorts", [
        {"programme_id": row["programme_id"], "cohort_id": cohort}
        for row in data["programmes"] for cohort in row["applicable_cohort_ids"]
    ]
    yield "discipline_memberships", [
        {"discipline_id": row["discipline_id"], "group_id": group}
        for row in data["disciplines"] for group in row["subject_group_ids"]
    ]
    yield "admission_programmes", [
        {"admission_group_id": row["admission_group_id"], "programme_id": programme}
        for row in data["admission_groups"] for programme in row["target_programme_ids"]
    ]
    yield "admission_disciplines", [
        {"admission_group_id": row["admission_group_id"], "choice": choice, "group_id": group}
        for row in data["admission_groups"]
        for choice, key in (("MAJOR", "permitted_major_group_ids"), ("MINOR", "permitted_minor_group_ids"))
        for group in row[key]
    ]
    yield "offering_programmes", [
        {"offering_id": row["offering_id"], "programme_id": programme, "semester": semester}
        for row in data["course_offerings"] for programme in row["applicable_programme_ids"]
        for semester in row["semesters"]
    ]


def main():
    raw = (ASSETS / "HNBGU_CATALOGUE.json").read_bytes()
    terms = (ASSETS / "ACADEMIC_TERMS.json").read_bytes()
    data = json.loads(raw)
    problems = validate(data, read_json(FIXTURES / "CATALOGUE_SCHEMA.json"))
    if problems:
        raise SystemExit("\n".join(problems))
    metadata = data["metadata"]
    version = metadata["schema_version"]
    calendar = json.loads(terms)
    if calendar["schema_version"] != version:
        raise SystemExit("Catalogue and term metadata versions differ")
    catalogue_digest = hashlib.sha256(raw).hexdigest()
    terms_digest = hashlib.sha256(terms).hexdigest()
    print("begin;")
    print("set local standard_conforming_strings = on;")
    print("lock table public.academic_catalogue_releases in share row exclusive mode;")
    print(insert("releases", [{
        "academic_session": metadata["academic_session"],
        "generated_on": metadata["generated_date"],
        "catalogue_sha256": catalogue_digest,
        "terms_sha256": terms_digest,
    }], version))
    # A version identifies a frozen input. Deliberately fail the transaction if
    # a different bundle ever attempts to reuse that version.
    print(
        "select 1 / (exists (select 1 from public.academic_catalogue_releases "
        f"where catalogue_version = {literal(version)} and catalogue_sha256 = '{catalogue_digest}' "
        f"and terms_sha256 = '{terms_digest}'))::integer;"
    )
    for table, collection in TABLES:
        print(insert(table, data[collection], version))
    for table, rows in references(data):
        print(insert(table, rows, version))
    print(insert("sessions", calendar["sessions"], version))
    print(insert("terms", [
        dict(term, session_id=session["session_id"])
        for session in calendar["sessions"] for term in session["terms"]
    ], version))
    print("commit;")


if __name__ == "__main__":
    main()
