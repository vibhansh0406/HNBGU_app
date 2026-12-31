#!/usr/bin/env python3
"""Check identifiers and joins in the bundled HNBGU catalogue."""
import json
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "CampusOne/app/src/main/assets/academic"
FIXTURES = ROOT / "CampusOne/app/src/test/resources/academic"
KEYS = {
    "campuses": "campus_id",
    "schools": "school_id",
    "departments": "department_id",
    "cohorts": "cohort_id",
    "admission_groups": "admission_group_id",
    "subject_groups": "group_id",
    "disciplines": "discipline_id",
    "programmes": "programme_id",
    "course_offerings": "offering_id",
    "selection_rules": "rule_id",
}
REFERENCES = (
    ("departments", "school_id", "schools"),
    ("departments", "teaching_campus_id", "campuses"),
    ("disciplines", "department_id", "departments"),
    ("disciplines", "teaching_campus_id", "campuses"),
    ("disciplines", "subject_group_ids", "subject_groups"),
    ("programmes", "anchor_department_id", "departments"),
    ("programmes", "school_id", "schools"),
    ("programmes", "teaching_campus_id", "campuses"),
    ("programmes", "applicable_cohort_ids", "cohorts"),
    ("admission_groups", "target_programme_ids", "programmes"),
    ("admission_groups", "permitted_major_group_ids", "subject_groups"),
    ("admission_groups", "permitted_minor_group_ids", "subject_groups"),
    ("course_offerings", "applicable_programme_ids", "programmes"),
    ("course_offerings", "offering_department_id", "departments"),
    ("course_offerings", "teaching_campus_id", "campuses"),
    ("course_offerings", "cohort_id", "cohorts"),
)


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def validate(catalogue, schema):
    errors = []
    indexes = {}
    missing = set(schema["required"]) - catalogue.keys()
    if missing:
        return [f"Missing catalogue collections: {sorted(missing)}"]
    for table, key in KEYS.items():
        identifiers = [row[key] for row in catalogue[table]]
        indexes[table] = set(identifiers)
        errors.extend(f"{table}.{key}: duplicate {value}" for value, count in Counter(identifiers).items() if count > 1)
    for source, field, target in REFERENCES:
        for row in catalogue[source]:
            value = row[field]
            for reference in value if isinstance(value, list) else [value]:
                if reference is not None and reference not in indexes[target]:
                    errors.append(f"{row[KEYS[source]]}.{field}: unknown {target} identifier {reference}")
    physical = {row["campus_id"] for row in catalogue["campuses"] if row["is_physical_campus"]}
    if physical != {"CAMPUS_BIRLA", "CAMPUS_CHAURAS"}:
        errors.append(f"Unexpected physical campuses: {sorted(physical)}")
    return errors


def main():
    catalogue = read_json(ASSETS / "HNBGU_CATALOGUE.json")
    schema = read_json(FIXTURES / "CATALOGUE_SCHEMA.json")
    errors = validate(catalogue, schema)
    if errors:
        raise SystemExit("\n".join(errors))
    print(f"Validated identifiers and relationships for {len(catalogue['programmes'])} programmes "
          f"and {len(catalogue['course_offerings'])} paper offerings")
    for campus, count in sorted(Counter(row["teaching_campus_id"] for row in catalogue["programmes"]).items()):
        print(f"{campus}: {count}")


if __name__ == "__main__":
    main()
