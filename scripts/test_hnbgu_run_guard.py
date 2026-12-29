import unittest
from unittest.mock import Mock
from hnbgu_run_guard import should_start_automatic, latest_production_run, monitor_paused

NOW = 1800000000000
MIN = 60000

def run(status, minutes_since_start, minutes_since_heartbeat):
    return {"status":status, "started_at":NOW-minutes_since_start*MIN,
            "heartbeat_at":NOW-minutes_since_heartbeat*MIN}

class RunGuardTests(unittest.TestCase):
    def test_first_run_and_due_run(self):
        self.assertTrue(should_start_automatic(None, NOW))
        self.assertTrue(should_start_automatic(run("SUCCESS",20,18),NOW))
        self.assertFalse(should_start_automatic(run("SUCCESS",19,18),NOW))

    def test_change_reason_bypasses_cadence(self):
        # A Worker-detected change bypasses the 20-minute cadence but still
        # blocks on an active RUNNING runner.
        self.assertTrue(should_start_automatic(run("SUCCESS",19,18),NOW, reason="change"))
        self.assertTrue(should_start_automatic(run("FAILED",5,4),NOW, reason="change"))
        self.assertFalse(should_start_automatic(run("RUNNING",75,1),NOW, reason="change"))
        self.assertTrue(should_start_automatic(run("RUNNING",100,91),NOW, reason="change"))

    def test_active_or_stale_runner(self):
        self.assertFalse(should_start_automatic(run("RUNNING",75,1),NOW))
        self.assertTrue(should_start_automatic(run("RUNNING",100,91),NOW))

    def test_invalid_telemetry_fails_closed(self):
        with self.assertRaises(KeyError):
            should_start_automatic({"status":"RUNNING"}, NOW)

    def test_latest_query_only_reads_production_triggers(self):
        session = Mock()
        session.get.return_value.json.return_value = [run("SUCCESS",30,28)]
        self.assertEqual(latest_production_run(session,"https://example.invalid",{}),
                         run("SUCCESS",30,28))
        self.assertEqual(session.get.call_args.kwargs["params"]["trigger_type"],
                         "in.(schedule,workflow_dispatch)")

    def test_db_unavailable_does_not_assume_no_active_runner(self):
        session = Mock()
        session.get.return_value.raise_for_status.side_effect = RuntimeError("unavailable")
        with self.assertRaises(RuntimeError):
            latest_production_run(session,"https://example.invalid",{})

    def test_monitor_pause_flag_is_read_from_narrow_rpc(self):
        session = Mock()
        headers = {"apikey": "service-key", "Authorization": "Bearer service-key"}
        session.post.return_value.json.return_value = {"paused": True, "drafts_paused": False}
        self.assertTrue(monitor_paused(session, "https://example.invalid", headers))
        session.post.assert_called_once_with(
            "https://example.invalid/rest/v1/rpc/service_monitor_state",
            json={}, headers=headers, timeout=20,
        )
        session.post.return_value.json.return_value = {"paused": False, "drafts_paused": True}
        self.assertFalse(monitor_paused(session, "https://example.invalid", headers))

    def test_monitor_pause_check_fails_closed_on_error_or_bad_payload(self):
        session = Mock()
        session.post.return_value.raise_for_status.side_effect = RuntimeError("unavailable")
        with self.assertRaises(RuntimeError):
            monitor_paused(session, "https://example.invalid", {})
        for payload in ({"drafts_paused": False}, {"paused": "false"}, [], None):
            session = Mock()
            session.post.return_value.json.return_value = payload
            with self.assertRaises(RuntimeError):
                monitor_paused(session, "https://example.invalid", {})

if __name__ == "__main__":
    unittest.main()
