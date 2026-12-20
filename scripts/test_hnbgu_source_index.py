from unittest import TestCase
from unittest.mock import Mock

from hnbgu_source_index import read_source_key_pages


def result(rows=None, status=200):
    response = Mock(status_code=status)
    response.json.return_value = rows
    return response


class SourceIndexTests(TestCase):
    def setUp(self):
        self.session = Mock()

    def read(self, optional=False):
        return read_source_key_pages(
            self.session, "https://example.invalid", {}, "notices",
            {"select": "source_key", "source_origin": "eq.HNBGU_AUTO"},
            optional=optional,
        )

    def test_small_server_page_cap_does_not_truncate_identity_index(self):
        self.session.get.side_effect = [
            result([{"source_key": "a"}]),
            result([{"source_key": "b"}]),
            result([]),
        ]
        self.assertEqual([row["source_key"] for row in self.read()], ["a", "b"])
        calls = [call.kwargs["params"] for call in self.session.get.call_args_list]
        self.assertEqual([call["source_key"] for call in calls], ["not.is.null", "gt.a", "gt.b"])
        self.assertTrue(all(call["source_origin"] == "eq.HNBGU_AUTO" for call in calls))

    def test_non_advancing_page_fails_closed(self):
        self.session.get.side_effect = [result([{"source_key": "a"}])] * 2
        with self.assertRaisesRegex(RuntimeError, "Non-advancing"):
            self.read()

    def test_missing_optional_migration_distinguished_from_transient_error(self):
        self.session.get.return_value = result(status=404)
        self.assertIsNone(self.read(optional=True))
        unavailable = result(status=503)
        unavailable.raise_for_status.side_effect = RuntimeError("backend unavailable")
        self.session.get.return_value = unavailable
        with self.assertRaisesRegex(RuntimeError, "backend unavailable"):
            self.read(optional=True)

    def test_incomplete_index_fails_when_later_page_is_unavailable(self):
        later = result(status=503)
        later.raise_for_status.side_effect = RuntimeError("later page unavailable")
        self.session.get.side_effect = [result([{"source_key": "a"}]), later]
        with self.assertRaisesRegex(RuntimeError, "later page unavailable"):
            self.read()


if __name__ == "__main__":
    import unittest
    unittest.main()
