import unittest

from hnbgu_academic_documents import (
    course_scope, dates_in_text, extract_pdf_text_with_ocr,
    parse_tables_to_events, semester_from_text,
)


class AcademicDocumentTests(unittest.TestCase):
    def test_dates_are_normalized_and_validated(self):
        self.assertEqual(dates_in_text("15/12/2026 Tuesday"), ["2026-12-15"])
        self.assertEqual(dates_in_text("31/02/2026"), [])
        self.assertEqual(dates_in_text("15 December 2026"), ["2026-12-15"])

    def test_image_only_pdf_uses_bounded_ocr_fallback(self):
        from unittest.mock import patch

        class FakePage:
            def extract_text(self, layout=True):
                return ""

        class FakePdf:
            pages = [FakePage(), FakePage()]
            def __enter__(self):
                return self
            def __exit__(self, *args):
                return False

        fake_pdfplumber = type("PdfModule", (), {
            "open": staticmethod(lambda _: FakePdf())
        })()
        with patch.dict("sys.modules", {"pdfplumber": fake_pdfplumber}):
            with patch("hnbgu_academic_documents._ocr_pdf_pages", return_value={
                0: "B.Sc. Botany Semester III Date Sheet 15/12/2026"
            }) as ocr:
                text = extract_pdf_text_with_ocr(b"%PDF-test", max_pages=8, max_ocr_pages=2)
        self.assertIn("15/12/2026", text)
        ocr.assert_called_once_with(
            b"%PDF-test", max_pages=2, page_indices=[0, 1]
        )

    def test_native_pdf_text_skips_ocr(self):
        from unittest.mock import patch

        class FakePage:
            def extract_text(self, layout=True):
                return "B.Sc. Botany Semester III Date Sheet 15/12/2026 " * 3

        class FakePdf:
            pages = [FakePage()]
            def __enter__(self):
                return self
            def __exit__(self, *args):
                return False

        fake_pdfplumber = type("PdfModule", (), {
            "open": staticmethod(lambda _: FakePdf())
        })()
        with patch.dict("sys.modules", {"pdfplumber": fake_pdfplumber}):
            with patch("hnbgu_academic_documents._ocr_pdf_pages") as ocr:
                text = extract_pdf_text_with_ocr(b"%PDF-test")
        self.assertIn("15/12/2026", text)
        ocr.assert_not_called()

    def test_text_cover_does_not_hide_a_scanned_date_sheet_page(self):
        from unittest.mock import patch

        class FakePage:
            def __init__(self, text):
                self.text = text
            def extract_text(self, layout=True):
                return self.text

        class FakePdf:
            pages = [
                FakePage("Official HNBGU academic document cover " * 5),
                FakePage(""),
            ]
            def __enter__(self):
                return self
            def __exit__(self, *args):
                return False

        fake_pdfplumber = type("PdfModule", (), {
            "open": staticmethod(lambda _: FakePdf())
        })()
        with patch.dict("sys.modules", {"pdfplumber": fake_pdfplumber}):
            with patch(
                "hnbgu_academic_documents._ocr_pdf_pages",
                return_value={1: "B.Sc. Life Science Semester III Date Sheet 15/12/2026"},
            ) as ocr:
                text = extract_pdf_text_with_ocr(b"%PDF-test")
        self.assertIn("Official HNBGU", text)
        self.assertIn("15/12/2026", text)
        ocr.assert_called_once_with(b"%PDF-test", max_pages=6, page_indices=[1])

    def test_roman_semesters(self):
        self.assertEqual(semester_from_text("B.A. Semester III"), 3)
        self.assertEqual(semester_from_text("Odd Sem. 5"), 5)
        self.assertEqual(semester_from_text("BA-III Sem & ITEP III Sem"), 3)
        self.assertEqual(semester_from_text("B.Sc Fifth Semester"), 5)
        self.assertEqual(semester_from_text("B.Com - V Sem"), 5)

    def test_professional_courses_are_mapped_without_bsc_misclassification(self):
        expected = {
            "B.Tech Computer Science and Engineering": "btech_cse",
            "B.Tech ECE": "btech_ece",
            "B.Tech Information Technology": "btech_it",
            "B.Tech Mechanical Engineering": "btech_me",
            "B.Tech Instrumentation Engineering": "btech_ie",
            "B.Pharm": "bpharm",
            "Bachelor of Hotel Management": "bhm",
            "B.P.Ed": "bped",
            "B.Lib": "blib",
            "B.Sc Computer Science": "bsc_cs",
        }
        for label, course_id in expected.items():
            with self.subTest(label=label):
                scope = course_scope(label)
                self.assertIsNotNone(scope)
                self.assertEqual(scope[0], [course_id])

    def test_generic_btech_scope_targets_only_verified_btech_branches(self):
        scope = course_scope("Commencement of classes for B.Tech. 1st Semester")
        self.assertIsNotNone(scope)
        self.assertEqual(
            scope,
            (["btech_cse", "btech_ece", "btech_it", "btech_me", "btech_ie"],
             "All B.Tech. programmes"),
        )
        # Branch-specific labels must continue to resolve to a single branch.
        self.assertEqual(course_scope("B.Tech Computer Science")[0], ["btech_cse"])
        self.assertIsNone(course_scope("Commencement of B.Tech and B.Ed classes"))

    def test_ba_bsc_bcom_columns_are_separated(self):
        events = parse_tables_to_events(
            [[["Date", "B.A.", "B.Sc. Life Science", "B.Com."],
              ["15/12/2026", "History Major", "Botany Plant Physiology", "Accounting"]]],
            "Final Date Sheet Odd Semester 2026-27", "document-key",
            "https://www.hnbgu.ac.in/file.pdf", "https://www.hnbgu.ac.in/main-examination", "a" * 64,
        )
        self.assertEqual(len(events), 3)
        by_name = {event["course_name"]: event for event in events}
        self.assertEqual(by_name["B.A."]["audience"]["courseIds"], ["ba_hons"])
        self.assertEqual(by_name["B.Sc. Life Sciences"]["audience"]["courseIds"], ["bsc_life"])
        self.assertEqual(by_name["B.Com."]["audience"]["courseIds"], ["bcom"])
        self.assertTrue(all(event["event_type"] == "EXAM" for event in events))

    def test_bsc_subject_label_narrows_generic_bsc_column(self):
        events = parse_tables_to_events(
            [[["Date", "B.Sc-III Sem"],
              ["15/12/2026", "Botany Plant Physiology"]]],
            "Final Date Sheet Odd Semester 2026",
            "bsc-subject-document",
            "https://www.hnbgu.ac.in/file.pdf",
            "https://www.hnbgu.ac.in/main-examination",
            "e" * 64,
        )
        self.assertEqual(len(events), 1)
        self.assertEqual(events[0]["audience"]["courseIds"], ["bsc_bot"])

    def test_bds_mds_programmes_are_not_mapped_to_overlapping_ug_subjects(self):
        self.assertIsNone(course_scope("BDS Microbiology"))
        self.assertIsNone(course_scope("M.D.S. Microbiology"))
        self.assertIsNone(course_scope("B.D.S. Oral Surgery"))

    def test_postgraduate_botany_is_not_routed_to_bsc_botany(self):
        events = parse_tables_to_events(
            [[["Date", "Paper"], ["15/12/2026", "M.Sc. Botany Paper I"]]],
            "M.Sc. Botany Semester II Examination Date Sheet",
            "msc-document",
            "https://www.hnbgu.ac.in/file.pdf",
            "https://www.hnbgu.ac.in/main-examination",
            "f" * 64,
        )
        self.assertEqual(events, [])

    def test_holiday_is_university_wide(self):
        events = parse_tables_to_events(
            [[["Date", "Occasion"], ["25/12/2026", "Christmas Day"]]],
            "List of Holidays 2026", "holiday-document",
            "https://www.hnbgu.ac.in/holiday.pdf", "https://www.hnbgu.ac.in/notification-circulars", "b" * 64,
        )
        self.assertEqual(len(events), 1)
        self.assertEqual(events[0]["event_type"], "HOLIDAY")
        self.assertTrue(events[0]["audience"]["isEntireUniversity"])

    def test_department_holiday_list_stays_department_scoped(self):
        events = parse_tables_to_events(
            [[["Date", "Holiday"], ["25/12/2026", "Department closure"]]],
            "B.Sc. Botany Department Holiday List 2026",
            "botany-holidays",
            "https://www.hnbgu.ac.in/botany-holidays.pdf",
            "https://www.hnbgu.ac.in/botany",
            "d" * 64,
        )
        self.assertEqual(len(events), 1)
        self.assertEqual(events[0]["event_type"], "HOLIDAY")
        self.assertEqual(events[0]["audience"]["courseIds"], ["bsc_bot"])
        self.assertFalse(events[0]["audience"]["isEntireUniversity"])

    def test_unknown_exam_does_not_broadcast(self):
        events = parse_tables_to_events(
            [[["Date", "Paper"], ["15/12/2026", "History Paper I"]]],
            "Final Date Sheet Odd Semester 2026", "unknown-document",
            "https://www.hnbgu.ac.in/file.pdf", "https://www.hnbgu.ac.in/main-examination", "c" * 64,
        )
        self.assertEqual(events, [])

    def test_ids_are_stable(self):
        table = [[["Date", "B.A."], ["15/12/2026", "History Major"]]]
        args = (table, "Date Sheet", "stable", "https://hnbgu.ac.in/f.pdf",
                "https://hnbgu.ac.in/main-examination", "d" * 64)
        self.assertEqual(parse_tables_to_events(*args)[0]["source_key"],
                         parse_tables_to_events(*args)[0]["source_key"])


if __name__ == "__main__":
    unittest.main()
