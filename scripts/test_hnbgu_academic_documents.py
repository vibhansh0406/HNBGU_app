import unittest

from hnbgu_academic_documents import (
    course_scope, dates_in_text, extract_academic_events, extract_pdf_text_with_ocr,
    parse_tables_to_events, semester_from_text,
)


class AcademicDocumentTests(unittest.TestCase):
    def test_extract_academic_events_uses_monitor_ocr_text_when_pdf_has_no_native_text(self):
        from unittest.mock import patch

        class FakePage:
            def extract_text(self, layout=True):
                return ""
            def find_tables(self):
                return []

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
            events = extract_academic_events(
                b"%PDF-test",
                "Office Order Gazette and Restricted Holiday List Year 2027",
                "holiday-list-2027",
                "https://hnbgu.ac.in/holiday-list-2027.pdf",
                "https://hnbgu.ac.in/notifications",
                page_text="01 Republic Day 26-01-2027 Tuesday",
            )
        self.assertEqual(len(events), 1)
        self.assertEqual(events[0]["title"], "Republic Day")
        self.assertEqual(events[0]["event_date"], "2027-01-26")

    def test_official_holiday_text_rows_parse_without_pdf_table_grid(self):
        events = parse_tables_to_events(
            [],
            "Office Order No. 721 (Gazette and Restricted Holiday List Year 2027)",
            "holiday-list-2027",
            "https://hnbgu.ac.in/holiday-list-2027.pdf",
            "https://hnbgu.ac.in/notifications",
            "c" * 64,
            page_text=(
                "S.N Holiday Date Day\n"
                "01 Republic Day 26-01-2027 Tuesday\n"
                "02 Holi 23-03-2027 Tuesday\n"
                "03 Good Friday 26-03-2027 Friday\n"
                "04 Mahavir Jayanti 19-04-2027 Monday\n"
                "05 Buddha Purnima 20-05-2027 Thursday\n"
                "06 Independence Day 15-08-2027 Sunday\n"
                "07 Diwali 29-10-2027 Friday\n"
                "08 Christmas Day 25-12-2027 Saturday\n"
                "09 Bad OCR row 1-O-O3-2021 Wednesday\n"
                "10 Republic Day 26-01-2027 Tuesday 11 Holi 23-03-2027 Tuesday 12 New Year Day 01-01-2027 Monday"
            ),
        )
        by_title = {event["title"]: event for event in events}
        self.assertEqual(len(events), 9, [event["title"] for event in events])
        self.assertEqual(by_title["Republic Day"]["event_date"], "2027-01-26")
        self.assertEqual(by_title["Holi"]["event_date"], "2027-03-23")
        self.assertEqual(by_title["Christmas Day"]["event_date"], "2027-12-25")
        self.assertEqual(by_title["New Year Day"]["event_date"], "2027-01-01")
        self.assertTrue(all(event["event_type"] == "HOLIDAY" for event in events))
        self.assertTrue(all(event["audience"]["isEntireUniversity"] for event in events))

    def test_restricted_holiday_rows_are_not_described_as_university_closures(self):
        events = parse_tables_to_events(
            [],
            "Office Order No. 721 Gazette and Restricted Holiday List Year 2027",
            "holiday-list-2027",
            "https://hnbgu.ac.in/holiday-list-2027.pdf",
            "https://hnbgu.ac.in/notifications",
            "c" * 64,
            page_text=(
                "Gazetted Holidays\n"
                "01 Republic Day 26-01-2027 Tuesday\n"
                "Restricted Hotidays\n"
                "01 New Year's Day 01-01-2027 Friday"
            ),
        )
        by_title = {event["title"]: event for event in events}
        self.assertIn("Official HNBGU gazetted", by_title["Republic Day"]["description"])
        self.assertIn("optional observance", by_title["New Year's Day"]["description"])
        self.assertIn("not confirmation of university closure", by_title["New Year's Day"]["description"])

    def test_holiday_text_fallback_deduplicates_existing_table_rows(self):
        table_events = parse_tables_to_events(
            [[["Date", "Holiday"], ["26-01-2027", "Republic Day"]]],
            "Official Gazette and Restricted Holiday List 2027",
            "holiday-list-2027",
            "https://hnbgu.ac.in/holiday-list-2027.pdf",
            "https://hnbgu.ac.in/notifications",
            "c" * 64,
            page_text="01 Republic Day 26-01-2027 Tuesday",
        )
        self.assertEqual(len(table_events), 1)

    def test_scoped_holidays_do_not_become_university_wide_from_text(self):
        for title in ("BBA Semester III Holiday List", "Hostel Holiday List", "Birla Campus Holiday List"):
            self.assertEqual(parse_tables_to_events([], title, "doc", "url", "page", "hash",
                page_text="01 Local Day 21-01-2027 Thursday"), [])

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
            "BCA": "bca",
            "M.A. English": "ma",
            "M.Sc. Botany": "msc",
            "M.Com.": "mcom",
            "MBA": "mba",
            "MCA": "mca",
            "M.Tech.": "mtech",
            "M.Ed.": "med",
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

    def test_all_programme_columns_are_kept_in_separate_cohorts(self):
        events = parse_tables_to_events(
            [[["Date", "B.A. III Sem", "B.Sc. III Sem", "B.Tech. III Sem", "M.A. III Sem", "M.Sc. III Sem"],
              ["15/12/2026", "History Paper", "Botany Paper", "Engineering Paper", "English Paper", "Chemistry Paper"]]],
            "Final Date Sheet Odd Semester 2026-27",
            "all-programmes-date-sheet",
            "https://www.hnbgu.ac.in/file.pdf",
            "https://www.hnbgu.ac.in/main-examination",
            "d" * 64,
        )
        self.assertEqual(len(events), 5)
        by_name = {event["course_name"]: event for event in events}
        self.assertEqual(by_name["B.A."]["audience"]["courseIds"], ["ba_hons"])
        self.assertGreater(len(by_name["All B.Sc. programmes"]["audience"]["courseIds"]), 5)
        self.assertEqual(set(by_name["All B.Tech. programmes"]["audience"]["courseIds"]), {
            "btech_cse", "btech_ece", "btech_it", "btech_me", "btech_ie"
        })
        self.assertEqual(by_name["All M.A. programmes"]["audience"]["courseIds"], ["ma"])
        self.assertEqual(by_name["All M.Sc. programmes"]["audience"]["courseIds"], ["msc"])

    def test_bsc_subject_label_keeps_the_full_official_bsc_column_scope(self):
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
        self.assertEqual(events[0]["audience"]["courseIds"], [
            "bsc_cs", "bsc_life", "bsc_phy", "bsc_chem", "bsc_math", "bsc_bot",
            "bsc_zoo", "bsc_micro", "bsc_biochem", "bsc_biotech", "bsc_geology",
            "bsc_stats", "bsc_geog", "bsc_anthro", "bsc_econ", "bsc_defence",
            "bsc_yogic", "bsc_forestry", "bsc_horti",
        ])
        self.assertEqual(events[0]["course_name"], "All B.Sc. programmes")


    def test_revised_date_sheet_uses_new_date_and_separates_ba_bsc_columns(self):
        events = parse_tables_to_events(
            [[
                ["Date & Day", "Previous Date & Day", "B.A. III Sem", "B.Sc. III Sem", "B.Com. III Sem"],
                ["11/01/2027 Monday", "16/12/2026 Wednesday", "Economics", "Microbiology", "Accounting"],
                ["12/01/2027 Tuesday", "17/12/2026 Thursday", "Home Science", "Zoology", "Business Law"],
            ]],
            "Revised Date Sheet Odd Semester 2026-27",
            "revised-date-sheet",
            "https://www.hnbgu.ac.in/revised-date-sheet.pdf",
            "https://www.hnbgu.ac.in/allwhatsnew",
            "f" * 64,
        )
        self.assertEqual(len(events), 6)
        ba = next(e for e in events if e["title"] == "Exam · Economics")
        bsc = next(e for e in events if e["title"] == "Exam · Microbiology")
        bcom = next(e for e in events if e["title"] == "Exam · Accounting")
        self.assertEqual(ba["event_date"], "2027-01-11")
        self.assertEqual(ba["supersedes_date"], "2026-12-16")
        self.assertEqual(ba["audience"]["courseIds"], ["ba_hons"])
        self.assertEqual(ba["semester"], 3)
        self.assertEqual(bsc["event_date"], "2027-01-11")
        self.assertEqual(bsc["supersedes_date"], "2026-12-16")
        self.assertEqual(bsc["audience"]["courseIds"][0], "bsc_cs")
        self.assertEqual(len(bsc["audience"]["courseIds"]), 19)
        self.assertEqual(bsc["semester"], 3)
        self.assertEqual(bcom["audience"]["courseIds"], ["bcom"])
        self.assertEqual(bcom["semester"], 3)

    def test_university_prospectus_calendar_is_shared_and_breaks_are_labelled(self):
        events = parse_tables_to_events(
            [[
                ["Activity", "Schedule"],
                ["Commencement of academic session", "13/07/2026"],
                ["Winter Break", "01/01/2027 to 16/01/2027"],
            ]],
            "HNBGU Admission Prospectus 2026-27",
            "prospectus-calendar",
            "https://www.hnbgu.ac.in/prospectus-2026-27.pdf",
            "https://www.hnbgu.ac.in/admission-prospectus",
            "a" * 64,
        )
        self.assertEqual(len(events), 3)
        self.assertTrue(all(e["audience"]["isEntireUniversity"] for e in events))
        winter = [e for e in events if e["title"].startswith("Winter Break")]
        self.assertEqual({e["event_date"] for e in winter}, {"2027-01-01", "2027-01-16"})
        self.assertEqual({e["event_type"] for e in winter}, {"HOLIDAY"})
        self.assertEqual({e["title"] for e in winter}, {"Winter Break · starts", "Winter Break · ends"})

    def test_bds_mds_programmes_are_not_mapped_to_overlapping_ug_subjects(self):
        self.assertIsNone(course_scope("BDS Microbiology"))
        self.assertIsNone(course_scope("M.D.S. Microbiology"))
        self.assertIsNone(course_scope("B.D.S. Oral Surgery"))

    def test_postgraduate_botany_uses_the_msc_cohort_not_bsc_botany(self):
        events = parse_tables_to_events(
            [[["Date", "Paper"], ["15/12/2026", "M.Sc. Botany Paper I"]]],
            "M.Sc. Botany Semester II Examination Date Sheet",
            "msc-document",
            "https://www.hnbgu.ac.in/file.pdf",
            "https://www.hnbgu.ac.in/main-examination",
            "f" * 64,
        )
        self.assertEqual(len(events), 1)
        self.assertEqual(events[0]["course_code"], "msc")
        self.assertEqual(events[0]["course_name"], "All M.Sc. programmes")
        self.assertEqual(events[0]["audience"]["courseIds"], ["msc"])

    def test_incidental_holiday_mention_does_not_turn_exam_date_sheet_into_holidays(self):
        events = parse_tables_to_events(
            [[["Date", "Day", "Paper"], ["19-12-2026", "Saturday", "Financial Management"]]],
            "Final Date Sheet Professional Courses",
            "date-sheet-holiday-footnote",
            "https://hnbgu.ac.in/files/final-date-sheet.pdf",
            "https://hnbgu.ac.in/examination",
            "c" * 64,
            page_text="Students should check the university holiday notice before travel.",
            table_contexts=["BBA Third Semester"],
        )
        self.assertEqual(len(events), 1)
        self.assertEqual(events[0]["event_type"], "EXAM")
        self.assertEqual(events[0]["course_code"], "bba")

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

    def test_sectioned_professional_date_sheet_maps_only_verified_course_scopes(self):
        tables = [
            [["Date", "Day", "Paper"], ["19-12-2026", "Saturday", "Financial Management"]],
            [["Date", "Day", "Paper"], ["21-12-2026", "Monday", "Food and Beverage Service Management"]],
            [["Date", "Day", "Paper"], ["19-12-2026", "Saturday", "Advertising in Digital Era"]],
            [["Date", "Day", "Paper"], ["22-12-2026", "Tuesday", "Diet and Nutrition - III"]],
            [["Date", "Day", "Paper"],
             ["19-12-2026", "Saturday", "Electronic Circuits (ECE/IE)"],
             ["", "", "Solid Mechanics (ME)"],
             ["", "", "Computer Based Numerical Techniques (CSE/IT)"],
             ["30-12-2026", "Wednesday", "Mathematics III (All Branch)"]],
            [["Date", "Day", "Paper"], ["21-12-2026", "Monday", "Indian Knowledge System (All Courses)"]],
        ]
        contexts = [
            "BBA/Integrated MBA Third Semester",
            "BHM Fifth Semester",
            "B.A.(Honours) Journalism and mass Comm. Third Semester",
            "B.Sc in Yogic Science Third Semester",
            "B.Tech Third Semester",
            "Third Semester",
        ]
        events = parse_tables_to_events(
            tables,
            "Final Date Sheet Odd Semester Professional Courses 2026-27",
            "professional-date-sheet",
            "https://hnbgu.ac.in/professional-date-sheet.pdf",
            "https://hnbgu.ac.in/examination",
            "a" * 64,
            page_text="This mixed PDF also contains MBA, MCA and M.Sc. sections.",
            table_contexts=contexts,
        )
        by_title = {event["title"]: event for event in events}
        bba = next(event for event in events if event["course_code"] == "bba")
        self.assertEqual(bba["semester"], 3)
        self.assertEqual(bba["audience"]["courseIds"], ["bba"])
        self.assertTrue(any(event["course_code"] == "bhm" for event in events))
        self.assertTrue(any(event["course_code"] == "ba_jmc" for event in events))
        self.assertTrue(any(event["course_code"] == "bsc_yogic" for event in events))
        ece_ie = next(event for event in events if event["course_name"] == "B.Tech. ECE/IE")
        self.assertEqual(ece_ie["audience"]["courseIds"], ["btech_ece", "btech_ie"])
        mechanical = next(event for event in events if event["course_code"] == "btech_me")
        self.assertEqual(mechanical["event_date"], "2026-12-19")
        cse_it = next(event for event in events if event["course_name"] == "B.Tech. CSE/IT")
        self.assertEqual(cse_it["audience"]["courseIds"], ["btech_cse", "btech_it"])
        all_branches = next(event for event in events if event["course_name"] == "All B.Tech. programmes")
        self.assertEqual(len(all_branches["audience"]["courseIds"]), 5)
        common = next(event for event in events if event["course_name"] == "All Courses")
        self.assertTrue(common["audience"]["allCourses"])
        self.assertFalse(common["audience"]["isEntireUniversity"])
        self.assertEqual(common["audience"]["semesters"], [3])
        self.assertFalse(any("Saturday" in event["title"] or "Monday" in event["title"] for event in events))

    def test_bare_cse_it_labels_do_not_leak_bca_or_bsc_it_rows_to_btech(self):
        self.assertIsNone(course_scope("B.Sc. (CS)/B.Sc. (IT) Seventh Semester"))
        events = parse_tables_to_events(
            [[["Date", "Day", "Paper"], ["19-12-2026", "Saturday", "Computer Networks (CSE/IT)"]]],
            "Final Date Sheet Odd Semester Professional Courses",
            "bca-date-sheet",
            "https://hnbgu.ac.in/professional-date-sheet.pdf",
            "https://hnbgu.ac.in/examination",
            "b" * 64,
            table_contexts=["BCA Third Semester"],
        )
        self.assertEqual(len(events), 1)
        self.assertEqual(events[0]["course_code"], "bca")
        self.assertEqual(events[0]["audience"]["courseIds"], ["bca"])
        self.assertNotIn("btech_cse", events[0]["audience"]["courseIds"])

    def test_bba_integrated_mba_shared_heading_maps_only_supported_bba_cohort(self):
        self.assertEqual(
            course_scope("BBA/Integrated MBA Third Semester"),
            (["bba"], "BBA (shared BBA / Integrated MBA paper)"),
        )
        self.assertEqual(course_scope("MBA (IB) Third Semester"), (["mba"], "MBA"))

    def test_extract_academic_events_uses_nearest_table_section_heading(self):
        from unittest.mock import patch

        class FakeTable:
            bbox = (0, 100, 500, 300)
            def extract(self):
                return [["Date", "Day", "Paper"], ["21-12-2026", "Monday", "Financial Management"]]

        class FakePage:
            def extract_text(self, layout=True):
                return "BBA Fifth Semester"
            def extract_text_lines(self, layout=True):
                return [{"text": "BBA Fifth Semester", "top": 60, "bottom": 80}]
            def find_tables(self):
                return [FakeTable()]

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
            events = extract_academic_events(
                b"%PDF-test",
                "Final Date Sheet Odd Semester",
                "sectioned-pdf",
                "https://hnbgu.ac.in/date-sheet.pdf",
                "https://hnbgu.ac.in/examination",
            )
        self.assertEqual(len(events), 1)
        self.assertEqual(events[0]["course_code"], "bba")
        self.assertEqual(events[0]["semester"], 5)


if __name__ == "__main__":
    unittest.main()
