import unittest

from hnbgu_content_router import validate_academic_content


class AcademicContentValidationTests(unittest.TestCase):
    def setUp(self):
        self.source = (
            "B.Sc. Life Science Semester II assignment. "
            "Cell Biology practical record submission deadline 20 December 2026. "
            "Subject Cell Biology. Unit 1 Cell Structure and Function. "
            "Unit 2 Biomolecules and Enzymes."
        )

    def test_valid_assignment_requires_source_date_and_verified_scope(self):
        raw = {"assignments": [{
            "title": "Cell Biology practical record",
            "description": "Submit the practical record.",
            "due_date": "2026-12-20",
            "course": "B.Sc. Life Science",
            "semester": 2,
            "subject": "Cell Biology",
            "confidence": 0.96,
        }]}
        result = validate_academic_content(
            raw, self.source, "B.Sc. Life Science Semester II Assignment",
            "source-doc-1", "https://www.hnbgu.ac.in/notice.pdf", "hash-1",
        )
        self.assertEqual(len(result["assignments"]), 1)
        row = result["assignments"][0]
        self.assertEqual(row["due_date_formatted"], "20 Dec 2026")
        self.assertEqual(row["audience"]["semesters"], [2])
        self.assertEqual(row["section_key"] if "section_key" in row else "global", "global")

    def test_invented_date_is_sent_to_review_not_published(self):
        raw = {"assignments": [{
            "title": "Cell Biology practical record",
            "description": "Submit the practical record.",
            "due_date": "2026-12-25",
            "course": "B.Sc. Life Science",
            "semester": 2,
            "subject": "Cell Biology",
            "confidence": 0.99,
        }]}
        result = validate_academic_content(
            raw, self.source, "B.Sc. Life Science Semester II Assignment",
            "source-doc-2", "https://www.hnbgu.ac.in/notice.pdf", "hash-2",
        )
        self.assertEqual(result["assignments"], [])
        self.assertEqual(len(result["review"]), 1)

    def test_ambiguous_programme_scope_is_not_published(self):
        raw = {"assignments": [{
            "title": "Cell Biology practical record",
            "description": "Submit the practical record.",
            "due_date": "2026-12-20",
            "course": "Ph.D. Botany",
            "semester": 2,
            "subject": "Cell Biology",
            "confidence": 0.99,
        }]}
        result = validate_academic_content(
            raw, self.source, "University Assignment",
            "source-doc-3", "https://www.hnbgu.ac.in/notice.pdf", "hash-3",
        )
        self.assertEqual(result["assignments"], [])
        self.assertEqual(len(result["review"]), 1)

    def test_generic_bsc_scope_is_not_broadcast(self):
        raw = {"assignments": [{
            "title": "Cell Biology practical record",
            "description": "Submit the practical record.",
            "due_date": "2026-12-20",
            "course": "B.Sc.",
            "semester": 2,
            "subject": "Cell Biology",
            "confidence": 0.99,
        }]}
        result = validate_academic_content(
            raw, self.source, "B.Sc. Semester II Assignment",
            "source-doc-broad", "https://www.hnbgu.ac.in/notice.pdf", "hash-broad",
        )
        self.assertEqual(result["assignments"], [])
        self.assertEqual(len(result["review"]), 1)

    def test_multi_semester_document_requires_row_specific_semester(self):
        source = self.source + " B.Sc. Life Science Semester IV Botany practical."
        raw = {"assignments": [{
            "title": "Cell Biology practical record",
            "description": "Submit the practical record.",
            "due_date": "2026-12-20",
            "course": "B.Sc. Life Science",
            "subject": "Cell Biology",
            "confidence": 0.99,
        }]}
        result = validate_academic_content(
            raw, source, "B.Sc. Life Science Assignment",
            "source-doc-multi-sem", "https://www.hnbgu.ac.in/notice.pdf", "hash-multi-sem",
        )
        self.assertEqual(result["assignments"], [])
        self.assertEqual(len(result["review"]), 1)

    def test_syllabus_topics_require_unit_and_source_evidence(self):
        raw = {"syllabus_topics": [{
            "subject": "Cell Biology",
            "unit_number": 1,
            "topic_title": "Cell Structure and Function",
            "course": "B.Sc. Life Science",
            "semester": 2,
            "confidence": 0.97,
        }]}
        result = validate_academic_content(
            raw, self.source, "B.Sc. Life Science Semester II Syllabus",
            "source-doc-4", "https://www.hnbgu.ac.in/syllabus.pdf", "hash-4",
        )
        self.assertEqual(len(result["syllabus_topics"]), 1)
        self.assertEqual(result["syllabus_topics"][0]["unit_number"], 1)


    def test_another_programme_cannot_supply_the_semester(self):
        from hnbgu_content_router import _validated_scope
        row = {"course": "BBA", "semester": 7}
        self.assertIsNone(_validated_scope(row, "BBA Semester VII", "BBA III Accounting. BCA VII Computing."))
        self.assertIsNone(_validated_scope(row, "Date sheet", "BBA 7-12-2026 Accounting"))
        self.assertIsNone(_validated_scope(dict(row, subject_code="12345"), "Date sheet",
            "BBA VII 12345 Accounting. BBA III 12345 Accounting."))

    def test_numeric_semester_from_ai_is_accepted_when_course_and_semester_match_source(self):
        source = (
            "Official examination date sheet. BBA Third Semester. "
            "09-01-2027 Financial Accounting. BBA Seventh Semester. "
            "11-01-2027 Business Policy and Strategies subject code 937145."
        )
        raw = {"exams": [{
            "title": "Business Policy & Strategies",
            "date": "2027-01-11",
            "time": "02:00PM-05:00PM",
            "course": "BBA",
            "semester": 7,
            "subject": "Business Policy & Strategies",
            "subject_code": "937145",
            "confidence": 0.99,
        }]}
        result = validate_academic_content(
            raw, source, "BBA Professional Courses Date Sheet",
            "source-doc-bba-7", "https://www.hnbgu.ac.in/date-sheet.pdf", "hash-bba-7",
        )
        self.assertEqual(len(result["exams"]), 1)
        self.assertEqual(result["exams"][0]["audience"]["courseIds"], ["bba"])
        self.assertEqual(result["exams"][0]["audience"]["semesters"], [7])
        self.assertEqual(result["exams"][0]["room_or_center"], "")
        self.assertEqual(result["review"], [])

    def test_numeric_semester_not_present_for_course_stays_in_review(self):
        source = (
            "Official examination date sheet. BBA Third Semester. "
            "09-01-2027 Financial Accounting. Business Policy and Strategies."
        )
        raw = {"exams": [{
            "title": "Business Policy & Strategies",
            "date": "2027-01-09",
            "course": "BBA",
            "semester": 7,
            "subject": "Business Policy & Strategies",
            "confidence": 0.99,
        }]}
        result = validate_academic_content(
            raw, source, "BBA Professional Courses Date Sheet",
            "source-doc-bba-7-mismatch", "https://www.hnbgu.ac.in/date-sheet.pdf", "hash-bba-7-mismatch",
        )
        self.assertEqual(result["exams"], [])
        self.assertEqual(len(result["review"]), 1)


    def test_source_subject_code_recovers_explicit_bba_semester_heading(self):
        source = (
            "Revised Date Sheet. Old Date & Time. "
            "BBA VII 937145 Business Policy & Strategies "
            "16/12/2026 02.00PM to 05.00PM. "
            "B.Sc (IT) II Sem 613111 Data Structure 16/12/2026."
        )
        raw = {"exams": [{
            "exam_title": "Business Policy & Strategies",
            "date": "2026-12-16",
            "time": "02.00PM to 05.00PM",
            "subject_code": "937145",
            "venue": "09-01-2027",
            "confidence": 0.96,
        }]}
        result = validate_academic_content(
            raw, source, "Revised Date Sheet for Professional Courses",
            "source-doc-bba-vii", "https://www.hnbgu.ac.in/revised.pdf", "hash-bba-vii",
        )
        self.assertEqual(len(result["exams"]), 1)
        self.assertEqual(result["exams"][0]["audience"]["courseIds"], ["bba"])
        self.assertEqual(result["exams"][0]["audience"]["semesters"], [7])
        self.assertEqual(result["review"], [])

    def test_unmapped_bsc_it_row_is_not_inferred_as_previous_bba_heading(self):
        source = (
            "BBA VII 937145 Business Policy & Strategies 16/12/2026. "
            "B.Sc (IT) II Sem 613111 Data Structure 16/12/2026."
        )
        raw = {"exams": [{
            "exam_title": "Data Structure",
            "date": "2026-12-16",
            "subject_code": "613111",
            "confidence": 0.97,
        }]}
        result = validate_academic_content(
            raw, source, "Revised Date Sheet for Professional Courses",
            "source-doc-bsc-it", "https://www.hnbgu.ac.in/revised.pdf", "hash-bsc-it",
        )
        self.assertEqual(result["exams"], [])
        self.assertEqual(len(result["review"]), 1)

    def test_unmapped_mba_row_does_not_inherit_previous_bba_scope(self):
        source = (
            "BBA VII 937145 Business Policy & Strategies 16/12/2026. "
            "MBA (IB) III Semester 933176 Financial Derivative and Risk Management 19/12/2026."
        )
        raw = {"exams": [{
            "exam_title": "Financial Derivative and Risk Management",
            "date": "2026-12-19",
            "subject_code": "933176",
            "confidence": 0.97,
        }]}
        result = validate_academic_content(
            raw, source, "Professional Courses Date Sheet",
            "source-doc-mba", "https://www.hnbgu.ac.in/revised.pdf", "hash-mba",
        )
        self.assertEqual(result["exams"], [])
        self.assertEqual(len(result["review"]), 1)


if __name__ == "__main__":
    unittest.main()
