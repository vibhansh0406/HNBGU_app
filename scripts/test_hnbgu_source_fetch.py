import hnbgu_source_fetch
import unittest
from unittest.mock import Mock

import requests

from hnbgu_source_fetch import SourceFetcher, SourceTooLarge, TransientSourceError

URL = "https://www.hnbgu.ac.in/notification-circulars"


def response(status=200, body=b"official", headers=None, stream_error=None):
    item = Mock()
    item.status_code = status
    item.headers = requests.structures.CaseInsensitiveDict(headers or {})
    item.encoding = "utf-8"
    item.__enter__ = Mock(return_value=item)
    item.__exit__ = Mock(return_value=False)
    if stream_error:
        item.iter_content.side_effect = stream_error
    else:
        item.iter_content.return_value = iter([body])
    if status >= 400:
        item.raise_for_status.side_effect = requests.HTTPError(str(status))
    return item


class SourceFetchTests(unittest.TestCase):
    def setUp(self):
        self.session = Mock()
        self.slept = []
        self.now = 0.0

        def sleep(delay):
            self.slept.append(delay)
            self.now += delay

        self.fetcher = SourceFetcher(clock=lambda: self.now, sleep=sleep,
                                    jitter=lambda: 0, session_factory=lambda: self.session)

    def test_retries_failed_body_not_only_response_headers(self):
        broken = response(stream_error=requests.exceptions.ChunkedEncodingError("incomplete"))
        self.session.get.side_effect = [broken, response(body=b"complete")]
        self.assertEqual(self.fetcher.fetch(URL).content, b"complete")
        self.assertEqual(self.slept, [1])
        broken.__exit__.assert_called_once()
        self.assertEqual(self.session.get.call_count, 2)

    def test_retries_transient_header_timeout_in_bounded_attempts(self):
        self.session.get.side_effect = requests.Timeout("read timeout")
        with self.assertRaises(requests.Timeout):
            self.fetcher.fetch(URL)
        self.assertEqual(self.session.get.call_count, 3)
        self.assertEqual(self.slept, [1, 2])

    def test_long_retry_after_does_not_hammer_upstream(self):
        self.session.get.return_value = response(429, headers={"Retry-After": "600"})
        with self.assertRaises(TransientSourceError):
            self.fetcher.fetch(URL)
        self.assertEqual(self.session.get.call_count, 1)
        self.assertEqual(self.slept, [])

    def test_short_retry_after_is_observed(self):
        self.session.get.side_effect = [
            response(503, headers={"Retry-After": "4"}), response()
        ]
        self.fetcher.fetch(URL)
        self.assertEqual(self.slept, [4])

    def test_permanent_http_and_tls_errors_not_retried(self):
        self.session.get.return_value = response(404)
        with self.assertRaises(requests.HTTPError):
            self.fetcher.fetch(URL)
        self.assertEqual(self.session.get.call_count, 1)
        self.session.get.reset_mock()
        self.session.get.side_effect = requests.exceptions.SSLError("certificate failed")
        with self.assertRaises(requests.exceptions.SSLError):
            self.fetcher.fetch(URL)
        self.assertEqual(self.session.get.call_count, 1)

    def test_external_redirect_is_rejected_before_request(self):
        self.session.get.return_value = response(302, headers={"Location": "https://example.org/"})
        with self.assertRaises(ValueError):
            self.fetcher.fetch(URL)
        self.assertEqual(self.session.get.call_count, 1)
        self.assertFalse(self.session.get.call_args.kwargs["allow_redirects"])

    def test_official_relative_redirect_preserves_destination(self):
        self.session.get.side_effect = [
            response(302, headers={"Location": "/index.php/notification-circulars"}),
            response(body=b"notice"),
        ]
        result = self.fetcher.fetch(URL)
        self.assertEqual(result.url, "https://www.hnbgu.ac.in/index.php/notification-circulars")
        self.assertEqual(result.content, b"notice")

    def test_download_size_limit_even_without_content_length(self):
        self.session.get.return_value = response(body=b"123456")
        with self.assertRaises(SourceTooLarge):
            self.fetcher.fetch(URL, max_bytes=5)
        self.assertEqual(self.session.get.call_count, 1)

    def test_successful_discovery_page_reused_within_run(self):
        self.session.get.return_value = response()
        self.fetcher.fetch(URL, cache=True)
        self.fetcher.fetch(URL, cache=True)
        self.assertEqual(self.session.get.call_count, 1)

    def test_failed_page_not_cached(self):
        self.session.get.side_effect = [
            requests.Timeout(), requests.Timeout(), requests.Timeout(), response()
        ]
        with self.assertRaises(requests.Timeout):
            self.fetcher.fetch(URL, cache=True)
        self.assertEqual(self.fetcher.fetch(URL, cache=True).content, b"official")
        self.assertEqual(self.session.get.call_count, 4)

    def test_disallowed_url_forms(self):
        for url in ("https://hnbgu.ac.in:81", "https://user@hnbgu.ac.in", "http://hnbgu.ac.in"):
            with self.assertRaises(ValueError):
                self.fetcher.fetch(url)
        self.session.get.assert_not_called()


if __name__ == "__main__":
    unittest.main()


class PdfIntegrityTests(unittest.TestCase):
    def test_verify_pdf_integrity_accepts_valid_pdf(self):
        sample = b"%PDF-1.4\n" + (b"0" * 200) + b"\n%%EOF\n"
        ok, reason = hnbgu_source_fetch.verify_pdf_integrity(sample)
        self.assertTrue(ok)
        self.assertEqual(reason, "ok")

    def test_verify_pdf_integrity_rejects_html_and_truncated_pdf(self):
        ok_html, reason_html = hnbgu_source_fetch.verify_pdf_integrity(b"<!DOCTYPE html><html>" + b"x" * 200 + b"</html>")
        self.assertFalse(ok_html)
        self.assertIn("HTML", reason_html)

        ok_trunc, reason_trunc = hnbgu_source_fetch.verify_pdf_integrity(b"%PDF-1.7\n" + b"x" * 200)
        self.assertFalse(ok_trunc)
        self.assertIn("EOF", reason_trunc)
