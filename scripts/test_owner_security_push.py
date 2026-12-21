import unittest
from owner_security_push import deliver


class OwnerPushTests(unittest.TestCase):
    def test_only_accepts_confirmed_delivery(self):
        calls = []
        def call(base, key, path, payload):
            calls.append((path, payload))
            if path.endswith("claim"):
                return [{"alert_id": "a", "lease": "lease", "owner_id": "owner", "title": "New role request"}]
            if path.endswith("send-notification"):
                return {"ok": True, "sent": 0}
            return None
        self.assertEqual(deliver("https://example.invalid", "key", call), (0, 1))
        self.assertEqual(calls[1][1]["user_ids"], ["owner"])
        self.assertFalse(calls[2][1]["p_sent"])

    def test_success_acknowledges_lease(self):
        calls = []
        def call(base, key, path, payload):
            calls.append((path, payload))
            if path.endswith("claim"):
                return [{"alert_id": "a", "lease": "lease", "owner_id": "owner", "title": "New user"}]
            return {"ok": True, "sent": 1}
        self.assertEqual(deliver("https://example.invalid", "key", call), (1, 0))
        self.assertTrue(calls[-1][1]["p_sent"])
