import unittest

from hnbgu_monitor import allowed_url, build_notice_payload, canonical_url, classify, parse_date, SESSION


class HnbguMonitorTests(unittest.TestCase):
    def test_http_session_retries_transient_failures(self):
        retry = SESSION.get_adapter("https://").max_retries
        self.assertGreaterEqual(retry.total, 4)
        self.assertIn(429, retry.status_forcelist)
        self.assertIn(503, retry.status_forcelist)
        self.assertIn("GET", retry.allowed_methods)
        self.assertIn("POST", retry.allowed_methods)

    def test_only_official_https_hosts_are_allowed(self):
        self.assertTrue(allowed_url("https://hnbgu.ac.in/allwhatsnew"))
        self.assertTrue(allowed_url("https://www.hnbgu.ac.in/notification-circulars"))
        self.assertFalse(allowed_url("http://hnbgu.ac.in/file.pdf"))
        self.assertFalse(allowed_url("https://example.com/file.pdf"))

    def test_canonical_url_normalizes_www(self):
        self.assertEqual(
            canonical_url("https://www.hnbgu.ac.in/sites/default/files/a.pdf"),
            "https://hnbgu.ac.in/sites/default/files/a.pdf",
        )

    def test_exam_deadline_is_notified(self):
        self.assertEqual(classify("Revised Date Sheet for Professional Courses"), ("EXAM", True))

    def test_general_admin_order_does_not_notify(self):
        self.assertEqual(classify("Office Order for Affiliation Processing Fees"), ("GENERAL", False))

    def test_date_parser_uses_milliseconds(self):
        value, millis = parse_date("14/12/2026")
        self.assertEqual(value, "14/12/2026")
        self.assertGreater(millis, 1_700_000_000_000)

    def test_notice_payload_uses_database_generated_uuid(self):
        item = {
            "title": "Revised date sheet",
            "source_link": "https://hnbgu.ac.in/file.pdf",
            "source_page_url": "https://hnbgu.ac.in/notification-circulars?page=0",
            "source_last_updated": "14/12/2026",
        }
        payload = build_notice_payload(
            item, "a" * 64, "https://project.supabase.co/storage/v1/object/authenticated/study-resources/official/a.pdf",
            "b" * 64, 1_797_264_000_000, "EXAM", True
        )
        self.assertNotIn("id", payload)
        self.assertEqual(payload["category"], "EXAM")
        self.assertTrue(payload["notify_students"])
        self.assertEqual(payload["source_origin"], "HNBGU_AUTO")
        self.assertEqual(payload["source_key"], "a" * 64)
        self.assertEqual(payload["priority"], "HIGH")

    def test_notice_without_pdf_keeps_source_page_and_no_attachment(self):
        item = {
            "title": "General university update",
            "source_link": "",
            "source_page_url": "https://hnbgu.ac.in/notification-circulars?page=0",
            "source_last_updated": "14/12/2026",
        }
        payload = build_notice_payload(item, "c" * 64, "", "", 1_797_264_000_000, "GENERAL", False)
        self.assertEqual(payload["source_url"], item["source_page_url"])
        self.assertEqual(payload["attachment_type"], "NONE")
        self.assertEqual(payload["attachment_url"], "")
        self.assertFalse(payload["notify_students"])


if __name__ == "__main__":
    unittest.main()
