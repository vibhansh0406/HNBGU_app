import unittest

from hnbgu_monitor import allowed_url, canonical_url, classify, parse_date


class HnbguMonitorTests(unittest.TestCase):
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


if __name__ == "__main__":
    unittest.main()
