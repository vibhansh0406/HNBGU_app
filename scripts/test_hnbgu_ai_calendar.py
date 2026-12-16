import unittest

from hnbgu_ai_calendar import validate_ai_events


class AiCalendarValidationTests(unittest.TestCase):
    def setUp(self):
        self.source_text = (
            "B.Sc. Botany Semester III Examination Date Sheet. "
            "Botany Plant Physiology examination on 15/12/2026."
        )
        self.args = (
            self.source_text,
            "B.Sc. Botany Semester III Date Sheet",
            "doc-key",
            "https://www.hnbgu.ac.in/date-sheet.pdf",
            "https://www.hnbgu.ac.in/examination",
            "a" * 64,
        )

    def test_valid_ai_exam_is_routed_to_department_and_semester(self):
        events = validate_ai_events(
            [{
                "date": "2026-12-15",
                "title": "Plant Physiology",
                "description": "B.Sc. Botany Semester III",
                "event_type": "EXAM",
                "course": "Botany",
                "semester": 3,
                "confidence": 0.93,
            }],
            *self.args,
        )
        self.assertEqual(len(events), 1)
        self.assertEqual(events[0]["audience"]["courseIds"], ["bsc_bot"])
        self.assertEqual(events[0]["semester"], 3)

    def test_ai_cannot_route_a_bsc_event_from_an_ma_row(self):
        source = (
            "B.Sc. Economics and Master of Arts examination schedule. "
            "Master of Arts I semester Macro Economics I on 15/12/2026."
        )
        events = validate_ai_events(
            [{
                "date": "2026-12-15",
                "title": "Macro Economics I",
                "description": "Exam for Master of Arts I semester",
                "event_type": "EXAM",
                "course": "B.Sc. Economics",
                "semester": 1,
                "confidence": 0.95,
            }],
            source,
            "Combined UG and PG Date Sheet",
            "mixed-degree-doc",
            "https://www.hnbgu.ac.in/date-sheet.pdf",
            "https://www.hnbgu.ac.in/examination",
            "d" * 64,
        )
        self.assertEqual(events, [])

    def test_exam_without_a_verified_semester_is_not_routed_to_all_semesters(self):
        source = (
            "Odd Semester examination date sheet. B.Sc. Botany Plant Physiology "
            "examination on 15/12/2026."
        )
        events = validate_ai_events(
            [{
                "date": "2026-12-15",
                "title": "Plant Physiology",
                "description": "B.Sc. Botany examination",
                "event_type": "EXAM",
                "course": "Botany",
                "confidence": 0.95,
            }],
            source,
            "Odd Semester Date Sheet",
            "odd-semester-doc",
            "https://www.hnbgu.ac.in/date-sheet.pdf",
            "https://www.hnbgu.ac.in/examination",
            "e" * 64,
        )
        self.assertEqual(events, [])

    def test_ai_cannot_invent_subject_title(self):
        source = "B.Sc. Botany Semester III examination on 15/12/2026."
        events = validate_ai_events(
            [{
                "date": "2026-12-15",
                "title": "Quantum Entanglement",
                "description": "B.Sc. Botany Semester III",
                "event_type": "EXAM",
                "course": "Botany",
                "semester": 3,
                "confidence": 0.95,
            }],
            source,
            "B.Sc. Botany Semester III Date Sheet",
            "invented-subject-doc",
            "https://www.hnbgu.ac.in/date-sheet.pdf",
            "https://www.hnbgu.ac.in/examination",
            "f" * 64,
        )
        self.assertEqual(events, [])

    def test_ai_cannot_invent_a_date(self):
        events = validate_ai_events(
            [{
                "date": "2026-12-16",
                "title": "Plant Physiology",
                "event_type": "EXAM",
                "course": "Botany",
                "confidence": 0.99,
            }],
            *self.args,
        )
        self.assertEqual(events, [])

    def test_ambiguous_exam_is_not_broadcast(self):
        events = validate_ai_events(
            [{
                "date": "2026-12-15",
                "title": "Paper I",
                "event_type": "EXAM",
                "course": "",
                "confidence": 0.99,
            }],
            "Paper I examination on 15/12/2026",
            "Date Sheet",
            "doc-key",
            "https://www.hnbgu.ac.in/date-sheet.pdf",
            "https://www.hnbgu.ac.in/examination",
            "a" * 64,
        )
        self.assertEqual(events, [])

    def test_multi_semester_pdf_keeps_each_event_in_its_own_semester(self):
        source = (
            "B.Sc. Botany date sheet. Semester I Plant Cell on 15/12/2026. "
            "Semester III Plant Physiology on 20/12/2026."
        )
        events = validate_ai_events(
            [{
                "date": "2026-12-20",
                "title": "Plant Physiology",
                "description": "B.Sc. Botany Semester III",
                "event_type": "EXAM",
                "course": "Botany",
                "semester": 3,
                "confidence": 0.94,
            }],
            source,
            "B.Sc. Botany Date Sheet",
            "multi-semester-doc",
            "https://www.hnbgu.ac.in/date-sheet.pdf",
            "https://www.hnbgu.ac.in/examination",
            "b" * 64,
        )
        self.assertEqual(len(events), 1)
        self.assertEqual(events[0]["semester"], 3)
        self.assertEqual(events[0]["audience"]["semesters"], [3])

    def test_multi_semester_exam_without_event_semester_is_not_auto_routed(self):
        source = (
            "Semester I exam on 15/12/2026. Semester III exam on 20/12/2026."
        )
        events = validate_ai_events(
            [{
                "date": "2026-12-20",
                "title": "Botany Paper I",
                "event_type": "EXAM",
                "course": "Botany",
                "confidence": 0.93,
            }],
            source,
            "B.Sc. Botany Date Sheet",
            "multi-semester-ambiguous",
            "https://www.hnbgu.ac.in/date-sheet.pdf",
            "https://www.hnbgu.ac.in/examination",
            "c" * 64,
        )
        self.assertEqual(events, [])

    def test_low_confidence_is_not_auto_published(self):
        events = validate_ai_events(
            [{
                "date": "2026-12-15",
                "title": "Plant Physiology",
                "event_type": "EXAM",
                "course": "Botany",
                "confidence": 0.6,
            }],
            *self.args,
        )
        self.assertEqual(events, [])


    def test_mixed_bsc_and_btech_document_routes_each_row_to_its_own_programme(self):
        source = (
            "Combined B.Sc. and B.Tech. date sheet. "
            "B.Sc. Botany Semester III Plant Physiology on 15/12/2026. "
            "B.Tech CSE Semester V Data Structures on 18/12/2026."
        )
        events = validate_ai_events(
            [
                {
                    "date": "2026-12-15", "title": "Plant Physiology",
                    "description": "B.Sc. Botany Semester III examination",
                    "event_type": "EXAM", "course": "Botany",
                    "semester": 3, "confidence": 0.96,
                },
                {
                    "date": "2026-12-18", "title": "Data Structures",
                    "description": "B.Tech CSE Semester V examination",
                    "event_type": "EXAM", "course": "B.Tech CSE",
                    "semester": 5, "confidence": 0.97,
                },
            ],
            source,
            "Combined B.Sc. and B.Tech Date Sheet",
            "mixed-ug-doc",
            "https://www.hnbgu.ac.in/date-sheet.pdf",
            "https://www.hnbgu.ac.in/examination",
            "9" * 64,
        )
        self.assertEqual(len(events), 2)
        by_title = {event["title"]: event for event in events}
        self.assertEqual(by_title["Plant Physiology"]["audience"]["courseIds"], ["bsc_bot"])
        self.assertEqual(by_title["Plant Physiology"]["semester"], 3)
        self.assertEqual(by_title["Data Structures"]["audience"]["courseIds"], ["btech_cse"])
        self.assertEqual(by_title["Data Structures"]["semester"], 5)



    def test_bare_computer_science_row_in_mixed_bsc_btech_document_is_not_guessed(self):
        source = (
            "Combined B.Sc. and B.Tech. examination schedule. "
            "Computer Science Semester III Algorithms examination on 15/12/2026."
        )
        events = validate_ai_events(
            [{
                "date": "2026-12-15",
                "title": "Algorithms",
                "description": "Computer Science Semester III examination",
                "event_type": "EXAM",
                "course": "Computer Science",
                "semester": 3,
                "confidence": 0.96,
            }],
            source,
            "Combined B.Sc. and B.Tech Date Sheet",
            "ambiguous-cs-doc",
            "https://www.hnbgu.ac.in/date-sheet.pdf",
            "https://www.hnbgu.ac.in/examination",
            "8" * 64,
        )
        self.assertEqual(events, [])

    def test_bare_computer_science_row_uses_explicit_btech_document_heading(self):
        source = (
            "B.Tech Computer Science Date Sheet. "
            "Computer Science Semester V Algorithms examination on 15/12/2026."
        )
        events = validate_ai_events(
            [{
                "date": "2026-12-15",
                "title": "Algorithms",
                "description": "Computer Science Semester V examination",
                "event_type": "EXAM",
                "course": "Computer Science",
                "semester": 5,
                "confidence": 0.96,
            }],
            source,
            "B.Tech Computer Science Date Sheet",
            "btech-cs-doc",
            "https://www.hnbgu.ac.in/date-sheet.pdf",
            "https://www.hnbgu.ac.in/examination",
            "7" * 64,
        )
        self.assertEqual(len(events), 1)
        self.assertEqual(events[0]["audience"]["courseIds"], ["btech_cse"])
        self.assertEqual(events[0]["semester"], 5)

if __name__ == "__main__":
    unittest.main()
