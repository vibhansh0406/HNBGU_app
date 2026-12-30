import hashlib
import unittest
from test_owner_security_push import OwnerPushTests

import requests
from unittest.mock import patch

from bs4 import BeautifulSoup
from hnbgu_content_router import validate_academic_content
from hnbgu_notice_excerpt import describe_notice
from hnbgu_monitor import extract_pdf_text, normalize_monitor_item_row, save_monitor_items

from hnbgu_monitor import (
    allowed_url, build_notice_payload, canonical_url, classify, classify_content, DISCOVERY_SEEDS, SOURCES,
    contains_devanagari, hide_legacy_auto_notices, is_hindi_locale_url, is_video_url, extract_sitemap_locations, find_pdf_link, is_academic_document_candidate, is_academic_event_text_candidate,
    is_academic_scan_reusable, hide_existing_notice, is_navigation_only_label, is_calendar_event_candidate, is_exam_center_document, is_deterministic_calendar_document, apply_official_reference_routing, is_listing_source_page, is_relevant_source, is_recent_source_item, source_item_key, should_hold_document_for_review, should_suppress_notice_feed, build_live_progress_payload, build_structured_failure_review, build_calendar_failure_review, sanitize_postgres_value, is_student_academic_document_candidate,
    parse_date, parse_source_page, dispatch_pending_notifications, publish_notice, build_notification_digest_payload, dedupe_digest_items, publish_structured_academic_content, source_version_fingerprint, SESSION, run, upload_pdf, should_retry_private_pdf_attachment,
)


class HnbguMonitorTests(unittest.TestCase):
    def test_generic_notice_uses_bsc_pdf_context_for_notice_audience(self):
        result = classify_content(
            "Notice",
            "B.Sc. Botany Semester III examination date sheet. "
            "Plant Physiology examination on 15/12/2026."
        )
        self.assertEqual(result["audience"]["courseIds"], ["bsc_bot"])
        self.assertEqual(result["audience"]["semesters"], [3])

    def test_generic_notice_uses_btech_pdf_context_for_notice_audience(self):
        result = classify_content(
            "Notice",
            "B.Tech CSE Semester V examination date sheet. "
            "Data Structures examination on 15/12/2026."
        )
        self.assertEqual(result["audience"]["courseIds"], ["btech_cse"])
        self.assertEqual(result["audience"]["semesters"], [5])

    def test_generic_notice_title_with_dated_academic_pdf_text_is_calendar_candidate(self):
        self.assertTrue(is_academic_event_text_candidate(
            "Notice",
            "B.Sc. Botany Semester III examination on 15/12/2026."
        ))

    def test_dates_without_academic_context_do_not_trigger_calendar_ai(self):
        self.assertFalse(is_academic_event_text_candidate(
            "Notice", "Office meeting scheduled on 15/12/2026."
        ))

    def test_academic_context_without_a_source_date_does_not_trigger_calendar_ai(self):
        self.assertFalse(is_academic_event_text_candidate(
            "Examination Notice",
            "B.Sc. Botany Semester III examination timetable will be announced separately."
        ))

    def test_source_discovery_does_not_probe_the_known_missing_sitemap_endpoint(self):
        self.assertNotIn("https://www.hnbgu.ac.in/sitemap.xml", DISCOVERY_SEEDS)
        self.assertIn("https://www.hnbgu.ac.in/index.php/sitemap", DISCOVERY_SEEDS)
        self.assertIn("https://www.hnbgu.ac.in/", DISCOVERY_SEEDS)

    def test_admission_prospectus_is_a_fixed_deterministic_calendar_source(self):
        title = "Admission Prospectus 2026-27"
        url = "https://www.hnbgu.ac.in/sites/default/files/2026-06/HNB%20pros%2026-27.pdf"
        self.assertTrue(is_calendar_event_candidate(title, url))
        self.assertTrue(is_deterministic_calendar_document(title, url))
        self.assertIn("https://hnbgu.ac.in/admission-prospectus", SOURCES)
        self.assertGreater(
            SOURCES.index("https://hnbgu.ac.in/admission-prospectus"),
            SOURCES.index("https://www.hnbgu.ac.in/index.php/academic-calendar"),
        )
        self.assertGreater(
            SOURCES.index("https://www.hnbgu.ac.in/allwhatsnew"),
            SOURCES.index("https://hnbgu.ac.in/admission-prospectus"),
        )

    def test_notification_worker_checks_lease_and_provider_result(self):
        from unittest.mock import Mock
        for result, finish, outcome, counts in [
            ({"ok": True, "sent": 1}, True, "FCM_ACCEPTED", (1, 0)),
            ({"ok": True, "sent": 0, "inbox_count": 2}, True, "INBOX_ONLY", (0, 0)),
            ({"ok": True, "sent": 0}, True, "RETRY", (0, 1)),
            ({"ok": False, "sent": 2, "failed": 1}, True, "RETRY", (0, 1)),
            ({"ok": True, "sent": 1}, False, "FCM_ACCEPTED", (0, 1)),
        ]:
            with self.subTest(result=result, finish=finish), patch("hnbgu_monitor.requests.Session") as client:
                row = {"id": "digest", "lease_id": "lease", "payload": {"persist_inbox": True}}
                post = client.return_value.__enter__.return_value.post
                post.side_effect = [Mock(**{"json.return_value": data}) for data in (row,result,finish,None)]
                self.assertEqual(dispatch_pending_notifications("https://example.invalid","test-key"), counts)
                headers = post.call_args_list[1].kwargs["headers"]
                self.assertEqual(headers["apikey"], "test-key")
                self.assertEqual(headers["Authorization"], "Bearer test-key")
                payload = post.call_args_list[2].kwargs["json"]
                self.assertEqual(payload["p_lease"], "lease")
                self.assertEqual(payload["p_outcome"], outcome)

    def test_private_pdf_source_and_topic_must_match(self):
        from unittest.mock import Mock
        from monitor_study_drafts import verify_pdf_topic
        url = "https://hnbgu.ac.in/sites/default/files/geology.pdf"
        # The Android parser job intentionally omits the monitor PDF stack.
        # Supply a fake parser boundary so the same source checks run in both jobs.
        from unittest.mock import MagicMock
        parser = MagicMock()
        with patch("hnbgu_source_fetch.SourceFetcher.fetch") as fetch, patch.dict("sys.modules", {"pdfplumber": parser}):
            pdf = parser.open
            for bad in ("https://example.invalid/test.pdf", url + "?redirect=1", url.replace("geology", "%2e%2e/geology")):
                with self.assertRaises(ValueError):
                    verify_pdf_topic(bad, "Igneous rocks")
            fetch.assert_not_called()
            fetch.return_value = Mock(url=url, content=b"%PDF-fixture")
            page = Mock(page_number=3)
            pdf.return_value.__enter__.return_value.pages = [page]
            page.extract_text.return_value = "Syllabus · Igneous    rocks"
            digest, number = verify_pdf_topic(url,"Igneous rocks")
            self.assertEqual(number,3)
            self.assertEqual(len(digest),64)
            with self.assertRaises(ValueError):
                verify_pdf_topic(url,"Mineralogy")
            page.extract_text.return_value = "Student names · Igneous rocks"
            with self.assertRaises(ValueError):
                verify_pdf_topic(url,"Igneous rocks")

    def test_study_drafts_filter_sources_and_duplicates(self):
        from unittest.mock import Mock
        from monitor_study_drafts import enqueue
        session = Mock()
        row = {"source_url":"https://hnbgu.ac.in/syllabus.pdf","source_document_key":"key",
               "source_hash":"hash","subject_name":"Geology","unit_number":1,"topic_title":"Rocks",
               "audience":{"courseIds":["geo"],"semesters":[1]}}
        enqueue(session,"https://example.invalid",{},[dict(row,source_url="https://hnbgu.ac.in.fake.org/file"),
                dict(row,audience={})])
        session.post.assert_not_called()
        enqueue(session,"https://example.invalid",{},[row,row])
        data = session.post.call_args.kwargs["json"]
        self.assertEqual(len(data),1)
        self.assertEqual(len(data[0]["topics"]),1)

    def test_study_draft_rejects_missing_explanations(self):
        from monitor_study_drafts import format_draft
        with self.assertRaises(ValueError):
            format_draft({"sections":[{"title":"Rocks","explanation":""}],"questions":["Why?"]})
        self.assertIn("Why?",format_draft({"sections":[{"title":"Rocks","explanation":"Example"}],
                                          "questions":["Why?"]}))

    def test_publish_notice_returns_real_database_id_for_notification_deep_link(self):
        class FakeResponse:
            def raise_for_status(self):
                return None

            def json(self):
                return [{"id": "notice-uuid-123"}]

        item = {
            "title": "Official HNBGU notice",
            "source_link": "https://hnbgu.ac.in/notice.pdf",
            "source_page_url": "https://hnbgu.ac.in/allwhatsnew",
            "source_last_updated": "16-12-2026",
        }
        classification = {
            "category": "EXAM", "notify": True, "audience": {"isEntireUniversity": True},
            "important": True, "scope": "global",
        }
        with patch("hnbgu_monitor.SESSION.post", return_value=FakeResponse()) as post:
            notice_id = publish_notice(
                "https://project.supabase.co", "service-role", item, "source-key",
                "https://project.supabase.co/storage/v1/object/sign/doc.pdf", "hash",
                1797400000000, classification,
            )
        self.assertEqual(notice_id, "notice-uuid-123")
        self.assertEqual(
            post.call_args.kwargs["headers"]["Prefer"],
            "resolution=merge-duplicates,return=representation",
        )
        self.assertEqual(post.call_args.kwargs["params"]["select"], "id")

    def test_notice_without_private_pdf_preserves_link_without_invented_copy(self):
        item = {
            "title": "Revised examination dates",
            "description": "",
            "source_link": "https://www.hnbgu.ac.in/notice/revised-examination-dates",
            "source_page_url": "https://www.hnbgu.ac.in/allwhatsnew",
            "source_last_updated": "16-12-2026",
        }
        payload = build_notice_payload(
            item, "source-key", "", "hash", 1797400000000,
            "exam", False, audience={"isEntireUniversity": True},
            important=False, scope="Entire HNBGU",
        )
        self.assertEqual(payload["attachment_type"], "LINK")
        self.assertEqual(payload["attachment_url"], item["source_link"])
        self.assertEqual(payload["body"], "")
        self.assertEqual(payload["source_url"], item["source_link"])

    @patch("hnbgu_monitor.extract_pdf_text_with_ocr")
    def test_pdf_contact_header_does_not_hide_first_wrapped_instruction(self, extract):
        extract.return_value = (
            "University office | help@example.invalid\n    \n"
            "The B.Sc. Geology practical examination will take\n   place on 7 January 2027."
        )
        result = describe_notice({"title": "Practical notice"}, extract_pdf_text(b"pdf"))
        self.assertEqual(result.text,
                         "The B.Sc. Geology practical examination will take place on 7 January 2027.")
        self.assertEqual(result.method, "EXCERPT")

    def test_notice_prefers_source_listing_excerpt_over_generic_fallback(self):
        excerpt = "Students must submit the revised examination form before the stated deadline."
        item = {
            "title": "Revised examination form",
            "description": excerpt,
            "source_link": "https://www.hnbgu.ac.in/notice/form",
            "source_page_url": "https://www.hnbgu.ac.in/allwhatsnew",
            "source_last_updated": "16-12-2026",
        }
        payload = build_notice_payload(
            item, "source-key-2", "", "hash-2", 1797400000000,
            "exam", False, audience={"isEntireUniversity": True},
            important=False, scope="Entire HNBGU",
        )
        self.assertTrue(payload["body"].startswith(excerpt))
        self.assertNotIn("without a downloadable PDF copy", payload["body"])

    @patch("hnbgu_notice_excerpt.has_configured_provider_key", return_value=True)
    @patch("hnbgu_notice_excerpt.chat_completion")
    def test_notice_ai_can_only_select_real_evidence(self, chat, _):
        item = {"title": "Practical examination", "source_last_updated": "21/12/2026",
                "source_link": "https://www.hnbgu.ac.in/exam.pdf",
                "source_page_url": "https://www.hnbgu.ac.in/allwhatsnew"}
        action = "Students must bring their original identity cards."
        pdf = "The timetable is available at the department. " + action
        chat.return_value = {"choices": [{"message": {"content": '{"indices":[1],"body":"pay Rs 999"}'}}],
                             "_campusone_ai_provider": "test"}
        result = describe_notice(item, pdf, allow_ai=True)
        self.assertEqual((result.method, result.text), ("AI_EXTRACT", action))
        item["_notice_excerpt"] = result
        payload = build_notice_payload(item, "k", "private.pdf", "abc", 100, "EXAM", True)
        self.assertEqual(payload["body"], action)
        bucket = {"audience": payload["audience"], "items": [{"title": item["title"],
                  "category": "EXAM", "excerpt": payload["body"], "notice_id": "real-id"}]}
        push = build_notification_digest_payload("urgent", bucket, "key")
        self.assertEqual((push["title"], push["body"], push["target_id"]),
                         (item["title"], action, "real-id"))

    @patch("hnbgu_notice_excerpt.has_configured_provider_key", return_value=True)
    @patch("hnbgu_notice_excerpt.chat_completion")
    def test_invalid_ai_and_timeout_use_only_source_sentences(self, chat, _):
        deadline = "All applicants must submit the forms by 25 December 2026."
        pdf = "Registration is available online for all candidates. " + deadline
        for data in ('{"indices":[-1]}', '{"indices":[true]}', '{"indices":[99]}', 'bad'):
            chat.return_value = {"choices": [{"message": {"content": data}}]}
            result = describe_notice({"title": "Admissions"}, pdf, allow_ai=True)
            self.assertEqual((result.text, result.method), (deadline, "EXCERPT_FALLBACK"))
        chat.side_effect = TimeoutError("private provider failure")
        self.assertEqual(describe_notice({"title": "Admissions"}, pdf, allow_ai=True).text, deadline)

    @patch("hnbgu_notice_excerpt.chat_completion")
    def test_no_ai_for_sparse_sensitive_or_single_sentence_sources(self, chat):
        item = {"title": "Examination", "description": "Download PDF · 355KB"}
        self.assertEqual(describe_notice(item, "Submit to contact@example.org before March.",
                                         allow_ai=True).text, "")
        article = "Candidates must report at the department on 2 January 2027."
        self.assertEqual(describe_notice(item, page_text=article, allow_ai=True).text, article)
        self.assertEqual(describe_notice(item, article + " The fee must be paid online.").text, article)
        chat.assert_not_called()

    def test_urgent_and_routine_digests_persist_inbox_and_link_to_real_notice(self):
        bucket = {
            "audience": {"isEntireUniversity": True},
            "items": [
                {"source_key": "key-1", "notice_id": "notice-uuid-123",
                 "title": "Exam date sheet", "category": "EXAM"},
                {"source_key": "key-2", "notice_id": "notice-uuid-456",
                 "title": "Exam instructions", "category": "EXAM"},
            ],
        }
        for kind in ("urgent", "digest"):
            payload = build_notification_digest_payload(kind, bucket, "a" * 32)
            self.assertTrue(payload["persist_inbox"])
            self.assertEqual(payload["target_type"], "NOTICE")
            self.assertEqual(payload["target_id"], "notice-uuid-123")
            self.assertEqual(payload["dedupe_key"], "a" * 32)
        self.assertEqual(build_notification_digest_payload("urgent", bucket, "a" * 32)["category"], "exam")

    def test_digest_refuses_to_queue_without_a_published_notice_id(self):
        with self.assertRaises(ValueError):
            build_notification_digest_payload(
                "urgent",
                {"audience": {"isEntireUniversity": True},
                 "items": [{"source_key": "key-1", "title": "Exam", "category": "EXAM"}]},
                "b" * 32,
            )

    def test_digest_collapses_repeated_alias_pages_for_same_source(self):
        item = {
            "source_key": "source-406", "notice_id": "notice-406",
            "title": "Office Order No. 406 (Nodal Officer for NATS)",
            "category": "GENERAL", "excerpt": "Nodal Officer responsibilities.",
        }
        bucket = {
            "audience": {"isEntireUniversity": True},
            "items": [item, dict(item), dict(item)],
        }
        payload = build_notification_digest_payload("digest", bucket, "c" * 32)
        self.assertEqual(payload["title"], item["title"])
        self.assertEqual(payload["body"], item["excerpt"])
        self.assertEqual(payload["target_id"], "notice-406")

        second = {**item, "source_key": "source-407", "notice_id": "notice-407", "title": "Second notice"}
        payload = build_notification_digest_payload(
            "digest", {"audience": bucket["audience"], "items": [item, second, dict(item)]}, "d" * 32
        )
        self.assertEqual(payload["title"], "HNBGU: 2 new updates")
        self.assertEqual(payload["body"], f"{item['title']} • Second notice")

    def test_dedupe_digest_items_keeps_first_entry_and_falls_back_to_notice_id(self):
        rows = [
            {"notice_id": "n-1", "title": "First"},
            {"notice_id": "n-1", "title": "Duplicate"},
            {"notice_id": "n-2", "title": "Second"},
            {"title": "No identity"},
        ]
        self.assertEqual([row["title"] for row in dedupe_digest_items(rows)],
                         ["First", "Second", "No identity"])

    def test_academic_source_version_fingerprint_is_stable_and_changes_with_listing_version(self):
        base = {
            "title": "B.Sc. Life Science Assignment",
            "source_last_updated": "15-12-2026",
            "source_link": "https://www.hnbgu.ac.in/sites/default/files/assignment.pdf",
        }
        self.assertEqual(source_version_fingerprint(base), source_version_fingerprint(dict(base)))
        changed = {**base, "source_last_updated": "16-12-2026"}
        self.assertNotEqual(source_version_fingerprint(base), source_version_fingerprint(changed))

    def test_source_item_key_handles_linked_unlinked_and_missing_optional_fields(self):
        linked = {
            "title": "Revised date sheet",
            "source_page_url": "https://www.hnbgu.ac.in/allwhatsnew",
            "source_link": "https://www.hnbgu.ac.in/files/date-sheet.pdf",
            "source_last_updated": "15/12/2026",
        }
        self.assertEqual(source_item_key(linked), source_item_key(dict(linked)))

        unlinked = {
            "title": "University notice",
            "source_page_url": "https://www.hnbgu.ac.in/allwhatsnew",
            "source_link": "",
            "source_last_updated": "15/12/2026",
        }
        self.assertEqual(source_item_key(unlinked), source_item_key(dict(unlinked)))
        self.assertNotEqual(source_item_key(linked), source_item_key(unlinked))

        sparse = {"title": "University notice"}
        self.assertEqual(source_item_key(sparse), source_item_key(dict(sparse)))

    def test_live_progress_payload_reports_pdf_and_ai_counts_before_run_finishes(self):
        payload = build_live_progress_payload(
            {"notices_new": 2, "notices_updated": 3, "notices_unchanged": 4,
             "pdfs_downloaded": 7, "pdfs_failed": 1},
            pages_ok=5, pages_failed=1, records_discovered=42,
            academic_scans=3, academic_events=6, errors_count=2,
        )
        self.assertEqual(payload["pdfs_downloaded"], 7)
        self.assertEqual(payload["pdfs_failed"], 1)
        self.assertEqual(payload["academic_scans"], 3)
        self.assertEqual(payload["academic_events"], 6)
        self.assertEqual(payload["records_discovered"], 42)
        self.assertEqual(payload["notices_updated"], 3)
        self.assertEqual(payload["errors_count"], 2)

    def test_ai_failure_creates_stable_private_review_record(self):
        record_a = build_structured_failure_review(
            "source-123", "https://hnbgu.ac.in/date-sheet.pdf", "hash-abc",
            "Date Sheet for Professional Courses", "All AI providers unavailable.",
            "BBA Semester I\nMBA Semester II",
        )
        record_b = build_structured_failure_review(
            "source-123", "https://hnbgu.ac.in/date-sheet.pdf", "hash-abc",
            "Date Sheet for Professional Courses", "All AI providers unavailable.",
            "BBA Semester I\nMBA Semester II",
        )
        self.assertEqual(record_a["id"], record_b["id"])
        self.assertEqual(record_a["status"] if "status" in record_a else "PENDING", "PENDING")
        self.assertEqual(record_a["proposed_category"], "UNCLASSIFIED")
        self.assertEqual(record_a["confidence"], 0)
        self.assertIn("manual", record_a["reason"].lower())
        self.assertIn("pdf_text_preview", record_a["extracted_payload"])
        self.assertTrue(should_hold_document_for_review(
            structured_candidate=True, ai_status="FAILED"
        ))
        self.assertFalse(should_hold_document_for_review(
            structured_candidate=False, ai_status="FAILED"
        ))
        self.assertFalse(should_hold_document_for_review(
            structured_candidate=True, ai_status="VALIDATED"
        ))

    def test_calendar_ai_failure_creates_idempotent_moderator_review_task(self):
        record_a = build_calendar_failure_review(
            "calendar-source-1",
            "https://hnbgu.ac.in/exam-calendar.pdf",
            "calendar-hash",
            "Examination Schedule",
            "All AI providers exhausted their quotas.",
            "B.Sc. Botany Semester III\\nPlant Physiology exam on 18/12/2026",
            {"status": "FAILED", "provider": "Groq", "model": "test-model", "attempts": [{"status": "429"}]},
        )
        record_b = build_calendar_failure_review(
            "calendar-source-1",
            "https://hnbgu.ac.in/exam-calendar.pdf",
            "calendar-hash",
            "Examination Schedule",
            "All AI providers exhausted their quotas.",
            "B.Sc. Botany Semester III\\nPlant Physiology exam on 18/12/2026",
            {"status": "FAILED", "provider": "Groq", "model": "test-model", "attempts": [{"status": "429"}]},
        )
        self.assertEqual(record_a["id"], record_b["id"])
        self.assertTrue(record_a["id"].startswith("hnbgu_calendar_review_"))
        self.assertEqual(record_a["proposed_category"], "ACADEMIC_CALENDAR")
        self.assertEqual(record_a["confidence"], 0)
        self.assertIn("Moderator", record_a["reason"])
        self.assertEqual(record_a["extracted_payload"]["review_kind"], "ACADEMIC_CALENDAR")
        self.assertEqual(record_a["extracted_payload"]["ai_provider"], "Groq")
        self.assertIn("B.Sc. Botany", record_a["extracted_payload"]["pdf_text_preview"])

    def test_calendar_review_payload_sanitizes_postgres_nul_bytes(self):
        review = build_calendar_failure_review(
            "calendar-source-null",
            "https://hnbgu.ac.in/exam-calendar.pdf",
            "calendar-null-hash",
            "Academic Calendar",
            "AI returned unreadable content.",
            "B.Sc. Botany\x00 Semester III",
            {"status": "FAILED", "response": "invalid\x00 response"},
        )
        with patch("hnbgu_monitor.SESSION.post") as post:
            post.return_value.raise_for_status.return_value = None
            result = publish_structured_academic_content(
                "https://supabase.example",
                "service-role",
                "calendar-source-null",
                {"assignments": [], "exams": [], "syllabus_topics": [], "review": [review]},
                replace_records=False,
            )
        self.assertEqual(result["review"], 1)
        row = post.call_args.kwargs["json"][0]
        self.assertNotIn("\x00", row["extracted_payload"]["pdf_text_preview"])
        self.assertNotIn("\x00", row["extracted_payload"]["ai_response"])
        nested = sanitize_postgres_value({"a": ["left\x00right"]})
        self.assertEqual(nested, {"a": ["leftright"]})

    def test_private_ai_failure_review_does_not_replace_previous_validated_records(self):
        class FakeResponse:
            def raise_for_status(self):
                return None

        review = build_structured_failure_review(
            "source-456", "https://hnbgu.ac.in/date-sheet.pdf", "hash-def",
            "Date Sheet", "AI provider unavailable.", "Source text",
        )
        content = {
            "assignments": [], "exams": [], "syllabus_topics": [],
            "review": [review],
        }
        with patch("hnbgu_monitor.SESSION.post", return_value=FakeResponse()) as post:
            result = publish_structured_academic_content(
                "https://supabase.example", "service-role", "source-456",
                content, replace_records=False,
            )
        self.assertEqual(result["review"], 1)
        self.assertEqual(post.call_count, 1)
        self.assertIn("/rest/v1/academic_content_review_queue", post.call_args[0][0])
        self.assertNotIn("campusone_publish_academic_content", post.call_args[0][0])

    def test_review_only_academic_extraction_keeps_general_notice_visible(self):
        common = {
            "structured_candidate": True,
            "ai_status": "VALIDATED",
            "review_error": False,
            "dry_run": True,
            "title": "Revised Date Sheet for Professional Courses",
        }
        self.assertFalse(should_suppress_notice_feed(
            **common, proposed_count=0, review_count=5, published_count=0
        ))
        self.assertFalse(should_suppress_notice_feed(
            **common, proposed_count=3, review_count=2, published_count=0
        ))
        self.assertTrue(should_suppress_notice_feed(
            **common, proposed_count=3, review_count=0, published_count=0
        ))
        self.assertFalse(should_suppress_notice_feed(
            **{**common, "dry_run": False},
            proposed_count=0, review_count=5, published_count=0,
        ))
        self.assertTrue(should_suppress_notice_feed(
            **{**common, "dry_run": False},
            proposed_count=3, review_count=0, published_count=3,
        ))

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

    def test_generic_department_about_pages_are_not_monitor_sources(self):
        self.assertFalse(is_relevant_source(
            "https://hnbgu.ac.in/school/agriculturescience/forestry/srinagar/about-department"
        ))

    def test_bounded_trace_retention(self):
        from unittest.mock import patch
        import hnbgu_monitor as monitor
        with patch.object(monitor.SESSION, "delete") as delete:
            with patch.object(monitor.sys, "argv", ["monitor", "--dry-run"]):
                monitor.expire_monitor_details("https://test.invalid", "test", 1800000000000)
            monitor.expire_monitor_details("https://test.invalid", "test", 1000)
            delete.assert_not_called()
            monitor.expire_monitor_details("https://test.invalid", "test", 1800000000000)
            self.assertEqual(delete.call_count, 2)
            for call in delete.call_args_list:
                self.assertIn("created_at.lt.1799740800000", call.kwargs["params"]["and"])
                self.assertIn("created_at.gte.", call.kwargs["params"]["and"])

    def test_monitor_batches_info_until_error_or_finish(self):
        import hnbgu_monitor as monitor
        from unittest.mock import patch
        args = ("https://test.invalid", "test", "batch-check")
        with patch.object(monitor.SESSION, "post") as post, patch.object(
                monitor, "monitor_update_run"), patch.object(monitor.time, "monotonic", return_value=1000):
            monitor.monitor_event(*args, "runner", "start")
            for i in range(11):
                monitor.monitor_event(*args, "pdf", str(i))
            self.assertEqual(post.call_count, 1)
            monitor.monitor_event(*args, "item", "error", level="ERROR")
            self.assertEqual(len(post.call_args.kwargs["json"]), 12)
            monitor.monitor_event(*args, "pdf", "last")
            monitor.monitor_event(*args, "runner", "finished")
            self.assertEqual(len(post.call_args.kwargs["json"]), 2)

    def test_monitor_events_refresh_a_throttled_run_heartbeat(self):
        import hnbgu_monitor
        from unittest.mock import patch
        hnbgu_monitor._HEARTBEAT_LAST_WRITE = 0.0
        with patch.object(hnbgu_monitor.SESSION, "post") as post, patch.object(
            hnbgu_monitor, "monitor_update_run"
        ) as update, patch.object(hnbgu_monitor.time, "monotonic", return_value=1000.0):
            post.return_value.raise_for_status.return_value = None
            hnbgu_monitor.monitor_event(
                "https://project.supabase.co", "service-key", "run-uuid",
                "fetch", "Heartbeat test",
            )
        update.assert_called_once_with(
            "https://project.supabase.co", "service-key", "run-uuid", {}
        )

    def test_archive_window_excludes_old_rows_but_keeps_recent_and_undated(self):
        from hnbgu_monitor import is_archived_source_item
        now_ms = 1797336000000  # 2026-12-15 UTC
        self.assertTrue(is_archived_source_item(
            {"source_last_updated": "15/12/2025"}, now_ms=now_ms
        ))
        self.assertFalse(is_archived_source_item(
            {"source_last_updated": "01/12/2026"}, now_ms=now_ms
        ))
        self.assertFalse(is_archived_source_item(
            {"source_last_updated": ""}, now_ms=now_ms
        ))
        self.assertFalse(is_archived_source_item(
            {"source_last_updated": "date unavailable"}, now_ms=now_ms
        ))

    def test_unlinked_navigation_rows_are_filtered_out(self):
        from hnbgu_monitor import is_relevant_notice_row
        self.assertFalse(is_relevant_notice_row("हिन्दी"))
        self.assertFalse(is_relevant_notice_row("University Sports Board"))
        self.assertFalse(is_relevant_notice_row("UCCPS"))
        self.assertTrue(is_relevant_notice_row("Revised Date Sheet for B.Sc. Life Science"))
        self.assertTrue(is_relevant_notice_row("B.Ed. First Semester Merit List"))

    def test_general_career_placement_service_is_not_a_notice_feed(self):
        self.assertFalse(is_relevant_source(
            "https://hnbgu.ac.in/university-career-counselling-placement-service"
        ))

    def test_explicit_placement_notice_page_is_still_discoverable(self):
        self.assertTrue(is_relevant_source(
            "https://hnbgu.ac.in/notice/placement-drive",
            "Placement Drive Notification",
        ))

    def test_pdf_links_are_content_targets_not_listing_pages(self):
        pdf = "https://hnbgu.ac.in/sites/default/files/date-sheet.pdf"
        self.assertTrue(is_relevant_source(pdf, "B.Sc. Life Science Date Sheet"))
        self.assertFalse(is_listing_source_page(pdf, "B.Sc. Life Science Date Sheet"))

    def test_department_notice_listing_remains_discoverable(self):
        self.assertTrue(is_relevant_source(
            "https://hnbgu.ac.in/school/zoology/notice-and-circulars",
            "Department Notices and Circulars",
        ))

    def test_academic_scan_only_targets_calendar_and_exam_documents(self):
        self.assertTrue(is_academic_document_candidate("B.Sc. Life Science Revised Date Sheet"))
        self.assertTrue(is_academic_document_candidate("Office Order: Holiday List 2027"))
        self.assertFalse(is_academic_document_candidate("List of affiliated colleges 2024-25"))
        self.assertFalse(is_academic_document_candidate("Guest faculty recruitment"))

    def test_exam_deadline_is_notified(self):
        self.assertEqual(classify("Revised Date Sheet for Professional Courses"), ("EXAM", True))

    def test_general_admin_order_does_not_notify(self):
        self.assertEqual(classify("Office Order for Affiliation Processing Fees"), ("GENERAL", False))

    def test_official_hnbgu_subdomains_are_allowed_but_external_hosts_are_not(self):
        self.assertTrue(allowed_url("https://online.hnbgu.ac.in/result"))
        self.assertTrue(allowed_url("https://library.hnbgu.ac.in/catalogue"))
        self.assertFalse(allowed_url("https://hnbgu.ac.in.example.com/result"))
        self.assertFalse(allowed_url("https://example.com/hnbgu.ac.in/result"))

    def test_xml_sitemap_discovers_new_official_result_sections(self):
        xml = """
        <urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
          <url><loc>https://www.hnbgu.ac.in/result/2026/bsc-life</loc></url>
          <url><loc>https://online.hnbgu.ac.in/result/2026/list</loc></url>
          <url><loc>https://example.com/result/2026/list</loc></url>
        </urlset>
        """
        soup = BeautifulSoup(xml, "html.parser")
        found = extract_sitemap_locations(soup, "https://www.hnbgu.ac.in/sitemap.xml")
        self.assertEqual(found, [
            "https://hnbgu.ac.in/result/2026/bsc-life",
            "https://online.hnbgu.ac.in/result/2026/list",
        ])

    def test_unrelated_pdf_filename_is_not_attached_to_table_row(self):
        row = BeautifulSoup(
            '<tr><td>हिन्दी</td><td><a href="/sites/default/files/List-of-affiliated-college-2024-25.pdf">Download</a></td></tr>',
            "html.parser",
        ).tr
        self.assertEqual(
            find_pdf_link(row, "https://www.hnbgu.ac.in/notification-circulars"),
            "",
        )

    def test_truncated_ellipsis_document_url_is_not_selected(self):
        row = BeautifulSoup(
            '<tr><td>Extension of temporary affiliation 2027-28</td>'
            '<td><a href="/sites/default/files/Office-Order-%E2%80%A6.pdf">Download PDF</a></td></tr>',
            "html.parser",
        ).tr
        self.assertEqual(
            find_pdf_link(row, "https://www.hnbgu.ac.in/notification-circulars"),
            "",
        )

    def test_matching_date_sheet_pdf_is_selected(self):
        row = BeautifulSoup(
            '<tr><td>Final Date Sheet B.Sc. Life Science</td>'
            '<td><a href="/sites/default/files/Final-Date-Sheet-BSc-Life-Science.pdf">Download PDF</a></td></tr>',
            "html.parser",
        ).tr
        self.assertTrue(find_pdf_link(row, "https://www.hnbgu.ac.in/main-examination").endswith(".pdf"))

    def test_non_pdf_official_destination_is_preserved(self):
        row = BeautifulSoup(
            '<tr><td>Result</td><td><a href="/result/2026/semester-one">Result details</a></td></tr>',
            "html.parser",
        ).tr
        link = find_pdf_link(row, "https://www.hnbgu.ac.in/notification-circulars")
        self.assertEqual(
            link,
            "https://www.hnbgu.ac.in/result/2026/semester-one",
        )

    def test_even_semester_notice_targets_only_even_semesters(self):
        result = classify_content("UFM Decision Even Semester-2026")
        self.assertEqual(result["audience"]["semesters"], [2, 4, 6, 8])
        self.assertFalse(result["audience"]["allSemesters"])
        self.assertEqual(result["audience"]["allCourses"], True)

    def test_first_semester_exam_form_notice_targets_first_semester(self):
        result = classify_content(
            "Regarding Date Extension of Examination Form for First semester 2026-2027"
        )
        self.assertEqual(result["audience"]["semesters"], [1])
        self.assertFalse(result["audience"]["allSemesters"])
        self.assertFalse(result["audience"]["isEntireUniversity"])

    def test_odd_semester_notice_targets_only_odd_semesters(self):
        result = classify_content("UFM Decision Odd Semester-2026")
        self.assertEqual(result["audience"]["semesters"], [1, 3, 5, 7])
        self.assertFalse(result["audience"]["allSemesters"])

    def test_bsc_life_science_notice_targets_only_that_programme(self):
        result = classify_content("B.Sc. Life Science Revised Date Sheet")
        self.assertEqual(result["category"], "EXAM")
        self.assertTrue(result["important"])
        self.assertTrue(result["notify"])
        self.assertEqual(result["audience"]["courseIds"], ["bsc_life"])
        self.assertFalse(result["audience"]["isEntireUniversity"])

    def test_classifier_explains_importance_and_audience_routing(self):
        result = classify_content("B.Sc. Life Science Revised Date Sheet")
        self.assertIn("verified course catalogue", result["routing_reason"])
        self.assertIn("date sheet", result["importance_reason"].lower())
        self.assertIn("date sheet", result["notify_reason"].lower())

    def test_manual_diagnostic_mode_passes_dry_run_without_touching_publish_pipeline(self):
        from unittest.mock import patch
        with patch.dict("os.environ", {
            "SUPABASE_URL": "https://campusone.supabase.co",
            "SUPABASE_SERVICE_ROLE_KEY": "test-service-role"
        }):
            with patch("hnbgu_monitor.sys.argv", ["hnbgu_monitor.py", "--dry-run"]):
                with patch("hnbgu_monitor.start_monitor_run", return_value="run-id"):
                    with patch("hnbgu_monitor.monitor_event"):
                        with patch("hnbgu_monitor.monitor_update_run"):
                            with patch("hnbgu_monitor._run_monitor", return_value=0) as execute:
                                self.assertEqual(run(), 0)
                                execute.assert_called_once_with(
                                    "https://campusone.supabase.co",
                                    "test-service-role",
                                    "run-id",
                                    dry_run=True
                                )

    def test_automatic_duplicate_is_skipped_before_starting_telemetry(self):
        with patch.dict("os.environ", {
            "SUPABASE_URL": "https://campusone.supabase.co",
            "SUPABASE_SERVICE_ROLE_KEY": "test-service-role",
            "CAMPUSONE_AUTOMATIC_MONITOR": "true",
        }), patch("owner_security_push.deliver", return_value=(0,0)), patch("hnbgu_monitor.sys.argv", ["hnbgu_monitor.py"]), \
             patch("hnbgu_monitor.monitor_paused", return_value=False), \
             patch("hnbgu_monitor.dispatch_pending_notifications"), patch("hnbgu_monitor.latest_production_run", return_value={
                 "status": "SUCCESS", "started_at": 1000, "heartbeat_at": 2000
             }), patch("hnbgu_monitor.monitor_now_ms", return_value=3000), \
             patch("hnbgu_monitor.start_monitor_run") as start, \
             patch("hnbgu_monitor._run_monitor") as execute:
            self.assertEqual(run(), 0)
            start.assert_not_called()
            execute.assert_not_called()

    def test_paused_monitor_skips_ingestion_and_push_delivery(self):
        with patch.dict("os.environ", {
            "SUPABASE_URL": "https://campusone.supabase.co",
            "SUPABASE_SERVICE_ROLE_KEY": "test-service-role",
            "CAMPUSONE_AUTOMATIC_MONITOR": "true",
        }), patch("owner_security_push.deliver", return_value=(0,0)), \
             patch("hnbgu_monitor.sys.argv", ["hnbgu_monitor.py"]), \
             patch("hnbgu_monitor.monitor_paused", return_value=True), \
             patch("hnbgu_monitor.dispatch_pending_notifications") as dispatch, \
             patch("hnbgu_monitor.start_monitor_run") as start, \
             patch("hnbgu_monitor._run_monitor") as execute:
            self.assertEqual(run(), 0)
            start.assert_not_called()
            execute.assert_not_called()
            dispatch.assert_not_called()

    def test_missing_baseline_telemetry_prevents_publication(self):
        with patch.dict("os.environ", {
            "SUPABASE_URL": "https://campusone.supabase.co",
            "SUPABASE_SERVICE_ROLE_KEY": "test-service-role",
            "CAMPUSONE_AUTOMATIC_MONITOR": "false",
        }), patch("owner_security_push.deliver", return_value=(0,0)), patch("hnbgu_monitor.sys.argv", ["hnbgu_monitor.py"]), \
             patch("hnbgu_monitor.monitor_paused", return_value=False), \
             patch("hnbgu_monitor.start_monitor_run", return_value=None), \
             patch("hnbgu_monitor._run_monitor") as execute:
            with self.assertRaisesRegex(RuntimeError, "untracked ingestion"):
                run()
            execute.assert_not_called()

    def test_generic_bsc_notice_targets_all_bsc_programmes(self):
        result = classify_content("B.Sc. Semester 2 Examination Schedule")
        self.assertEqual(set(result["audience"]["courseIds"]), {
            "bsc_cs", "bsc_life", "bsc_phy", "bsc_chem", "bsc_math",
            "bsc_bot", "bsc_zoo", "bsc_micro", "bsc_biochem", "bsc_biotech",
            "bsc_geology", "bsc_stats", "bsc_geog", "bsc_anthro", "bsc_econ",
            "bsc_defence", "bsc_yogic", "bsc_forestry", "bsc_horti",
        })
        self.assertEqual(result["audience"]["semesters"], [2])
        self.assertFalse(result["audience"]["allSemesters"])

    def test_postgraduate_botany_notice_is_not_misrouted_to_bsc_botany(self):
        result = classify_content("M.Sc. Botany Admission Notice")
        self.assertNotIn("bsc_bot", result["audience"].get("courseIds", []))
        self.assertTrue(result["audience"]["isEntireUniversity"])

    def test_unsupported_postgraduate_notice_is_not_broadcast_to_same_semester_ug_courses(self):
        result = classify_content("M.Sc. Botany Semester 2 Result Declared")
        self.assertTrue(result["audience"]["isEntireUniversity"])
        self.assertFalse(result["notify"])
        self.assertFalse(result["important"])
        self.assertIn("Audience review required", result["scope"])
        self.assertNotIn("bsc_bot", result["audience"].get("courseIds", []))

    def test_btech_computer_science_is_not_routed_to_bsc_cs(self):
        result = classify_content("B.Tech. Computer Science and Engineering Semester 3 Date Sheet")
        self.assertIn("btech_cse", result["audience"]["courseIds"])
        self.assertNotIn("bsc_cs", result["audience"]["courseIds"])

    def test_semester_only_exam_notice_is_held_for_audience_review(self):
        result = classify_content(
            "Odd Semester Examination Schedule 2026",
            "Odd Semester examination timetable and dates.",
        )
        self.assertEqual(result["audience"], {
            "isEntireUniversity": False,
            "allCampuses": True,
            "campuses": [],
            "allCourses": True,
            "courseIds": [],
            "allSemesters": False,
            "semesters": [1, 3, 5, 7],
            "allSections": True,
            "sections": [],
        })
        self.assertTrue(result["audience_review_required"])
        self.assertFalse(result["notify"])
        self.assertFalse(result["important"])
        self.assertIn("course not identified", result["scope"])
        self.assertIn("held for private audience review", result["routing_reason"])

    def test_navigation_language_links_are_not_notice_items(self):
        self.assertTrue(is_navigation_only_label("English"))
        self.assertTrue(is_navigation_only_label("हिन्दी"))
        self.assertFalse(is_navigation_only_label("English Medium Examination Notice"))

    def test_convocation_committee_and_affiliation_fee_orders_require_staff_review(self):
        committee = classify_content("Office Order No. 338 Reconstitution of 13th Convocation Committee")
        affiliation = classify_content("Office Order for Affiliation Processing Fees")
        self.assertTrue(committee["audience_review_required"])
        self.assertTrue(affiliation["audience_review_required"])
        self.assertFalse(committee["notify"])
        self.assertFalse(affiliation["notify"])

    def test_staff_recruitment_and_governance_notices_never_target_student_courses(self):
        librarian = classify_content(
            "Public Notice- Screening Results for the posts of Librarian and Internal Audit Officer (Deputation)- Group A Non-Teaching",
            "BSc Computer Science Semester 1 examination schedule.",
        )
        research = classify_content(
            "Advertisement of purely temporary positions in the project entitled Environmental Impacts",
            "BSc Economics Semester 2 course and student references.",
        )
        self.assertTrue(librarian["audience_review_required"])
        self.assertTrue(research["audience_review_required"])
        self.assertFalse(librarian["notify"])
        self.assertFalse(research["notify"])
        self.assertNotIn("bsc_cs", librarian["audience"].get("courseIds", []))
        self.assertNotIn("bsc_econ", research["audience"].get("courseIds", []))
        self.assertIn("Staff/governance", librarian["scope"])
        self.assertIn("Staff/governance", research["scope"])

    def test_convocation_remains_a_general_university_notice(self):
        result = classify_content(
            "Notification No. 395 Important Instructions regarding 13th Convocation",
            "BSc CS Semester 1 examination timetable.",
        )
        self.assertFalse(result["audience_review_required"])
        self.assertEqual(result["category"], "GENERAL")
        self.assertEqual(result["audience"], {"isEntireUniversity": True})

    def test_commencement_of_academic_session_is_academic_category(self):
        result = classify_content(
            "Notice regarding commencement of Academic Session B.Ed.M.Ed IV sem Session 2025-27"
        )
        self.assertEqual(result["category"], "ACADEMIC")
        self.assertTrue(result["audience_review_required"])
        self.assertFalse(result["notify"])

    def test_combined_bed_and_med_notice_is_not_narrowed_to_bed_only(self):
        result = classify_content(
            "Commencement of B Ed First Semester and M Ed First Semester Classes session 2026-28"
        )
        self.assertTrue(result["audience_review_required"])
        self.assertFalse(result["notify"])
        self.assertFalse(result["important"])
        self.assertIn("Audience review required", result["scope"])
        self.assertNotIn("bed", result["audience"].get("courseIds", []))

    def test_professional_courses_notice_does_not_narrow_to_first_pdf_course(self):
        result = classify_content(
            "Revised Date Sheet for Professional Courses – 2026",
            "BBA examinations are listed in the first part. BCA and MBA are also included.",
        )
        self.assertEqual(result["audience"], {"isEntireUniversity": True})
        self.assertTrue(result["audience_review_required"])
        self.assertFalse(result["notify"])
        self.assertFalse(result["important"])
        self.assertIn("Professional programmes", result["scope"])
        self.assertNotIn("bba", result["audience"].get("courseIds", []))

    def test_bds_mds_notice_cannot_fall_back_to_bsc_microbiology_from_pdf_text(self):
        result = classify_content(
            "Examination schedule BDS and MDS 2025-26",
            "Department of Microbiology examination schedule and subject list",
        )
        self.assertTrue(result["audience"]["isEntireUniversity"])
        self.assertFalse(result["notify"])
        self.assertFalse(result["important"])
        self.assertIn("Audience review required", result["scope"])
        self.assertNotIn("bsc_micro", result["audience"].get("courseIds", []))

    def test_failed_academic_scan_cache_uses_six_hour_backoff(self):
        now = 3_000_000
        cached_failure = {
            "source_version": "source-v2",
            "status": "FAILED",
            "scanned_at": now - 19 * 60 * 1000,
        }
        expired_failure = {
            "source_version": "source-v2",
            "status": "FAILED",
            "scanned_at": now - 6 * 60 * 60 * 1000 - 1,
        }
        self.assertTrue(is_academic_scan_reusable(cached_failure, "source-v2", now_ms=now))
        self.assertFalse(is_academic_scan_reusable(expired_failure, "source-v2", now_ms=now))

    def test_hide_existing_notice_marks_old_notice_hidden_and_suppresses_push(self):
        class FakeResponse:
            def raise_for_status(self):
                return None

        with patch("hnbgu_monitor.SESSION.patch", return_value=FakeResponse()) as request:
            hide_existing_notice("https://supabase.example", "service-role", "source-key-123")
        args, kwargs = request.call_args
        self.assertEqual(args[0], "https://supabase.example/rest/v1/notices")
        self.assertEqual(kwargs["params"], {"source_key": "eq.source-key-123"})
        self.assertTrue(kwargs["json"]["is_hidden"])
        self.assertFalse(kwargs["json"]["notify_students"])

    def test_academic_scan_cache_reuses_success_and_backs_off_failed_scans(self):
        now = 2_000_000
        parsed = {"source_version": "v1", "status": "PARSED", "scanned_at": now - 1000}
        no_match = {"source_version": "v1", "status": "NO_MATCH", "scanned_at": now - 1000}
        recent_failure = {"source_version": "v1", "status": "FAILED", "scanned_at": now - 60_000}
        old_failure = {"source_version": "v1", "status": "FAILED", "scanned_at": now - 6 * 60 * 60_000 - 1}
        self.assertTrue(is_academic_scan_reusable(parsed, "v1", now_ms=now))
        self.assertTrue(is_academic_scan_reusable(no_match, "v1", now_ms=now))
        self.assertTrue(is_academic_scan_reusable(recent_failure, "v1", now_ms=now))
        self.assertFalse(is_academic_scan_reusable(old_failure, "v1", now_ms=now))
        self.assertFalse(is_academic_scan_reusable(parsed, "v2", now_ms=now))
        self.assertFalse(is_academic_scan_reusable(None, "v1", now_ms=now))

    def test_academic_scan_cache_reuses_structured_routed_and_reviewed_statuses(self):
        now = 2_000_000
        routed = {"source_version": "v1", "status": "STRUCTURED_ROUTED", "scanned_at": now - 1000}
        review = {"source_version": "v1", "status": "STRUCTURED_REVIEW", "scanned_at": now - 1000}
        calendar = {"source_version": "v1", "status": "CALENDAR_PARSED", "scanned_at": now - 1000}
        self.assertTrue(is_academic_scan_reusable(routed, "v1", now_ms=now))
        self.assertTrue(is_academic_scan_reusable(review, "v1", now_ms=now))
        self.assertTrue(is_academic_scan_reusable(calendar, "v1", now_ms=now))

    def test_calendar_ai_includes_hnbgu_academic_events_not_titled_calendar(self):
        self.assertTrue(is_calendar_event_candidate("HNBGU Academic Calendar 2026-27"))
        self.assertTrue(is_calendar_event_candidate("Holiday List for University"))
        self.assertTrue(is_calendar_event_candidate("Final Date Sheet of Odd Semester Professional Courses"))
        self.assertTrue(is_calendar_event_candidate("Commencement of classes for B.Tech 1st Semester"))
        self.assertTrue(is_calendar_event_candidate("Commencement of B.Ed First Semester"))
        self.assertTrue(is_calendar_event_candidate("B.Ed/M.Ed IV Semester session commencement"))
        self.assertTrue(is_calendar_event_candidate(
            "Revised examination time table", "https://www.hnbgu.ac.in/main-examination"
        ))
        self.assertFalse(is_calendar_event_candidate("Assignment Submission Deadline Semester 2"))
        self.assertFalse(is_calendar_event_candidate("BSc CS Semester 1 Syllabus"))
        self.assertFalse(is_calendar_event_candidate("Faculty recruitment interview schedule"))

    def test_official_date_sheet_is_visible_as_a_quiet_reference_notice(self):
        title = "Final date sheet professional courses-2026-27."
        classification = classify_content(
            title,
            "BBA Third Semester BHM Fifth Semester B.Tech Third Semester",
        )
        self.assertTrue(classification["audience_review_required"])
        routed = apply_official_reference_routing(
            classification, title, "https://www.hnbgu.ac.in/files/final-date-sheet-professional.pdf"
        )
        self.assertFalse(routed["audience_review_required"])
        self.assertTrue(routed["audience"])
        self.assertFalse(routed["notify"])
        self.assertFalse(routed["important"])
        self.assertEqual(routed["priority"], "NORMAL")
        self.assertEqual(routed["scope"], "Official HNBGU reference")

    def test_exam_centre_reference_is_visible_without_calendar_ai_or_urgent_push(self):
        title = "Regarding Exam Center for Odd semester Examination 2026-2027."
        classification = classify_content(title, "Odd semester examination centres")
        routed = apply_official_reference_routing(
            classification, title, "https://www.hnbgu.ac.in/exam-center/odd-semester.pdf"
        )
        self.assertFalse(routed["audience_review_required"])
        self.assertTrue(routed["audience"])
        self.assertFalse(routed["notify"])

    def test_postgraduate_date_sheet_stays_in_private_review(self):
        title = "M.Sc. Botany Date Sheet Third Semester"
        classification = classify_content(title, "M.Sc Botany examination schedule")
        self.assertTrue(classification["audience_review_required"])
        routed = apply_official_reference_routing(
            classification, title, "https://www.hnbgu.ac.in/files/msc-botany-date-sheet.pdf"
        )
        self.assertTrue(routed["audience_review_required"])
        self.assertEqual(routed["scope"], classification["scope"])

    def test_faculty_recruitment_exam_schedule_stays_out_of_student_reference_routing(self):
        title = "Faculty Recruitment Exam Schedule"
        classification = classify_content(title, "")
        routed = apply_official_reference_routing(
            classification, title, "https://www.hnbgu.ac.in/recruitment-exam-schedule.pdf"
        )
        self.assertEqual(routed["audience_review_required"], classification["audience_review_required"])
        self.assertEqual(routed["scope"], classification["scope"])

    def test_reference_routing_does_not_override_unrelated_staff_notice_review(self):
        title = "Recruitment of Assistant Registrar"
        classification = classify_content(title, "")
        routed = apply_official_reference_routing(classification, title, "https://www.hnbgu.ac.in/recruitment.pdf")
        self.assertTrue(routed["audience_review_required"])
        self.assertEqual(routed["scope"], classification["scope"])

    def test_exam_center_is_not_treated_as_a_calendar_event_or_ai_extraction_target(self):
        title = "Regarding Exam Center for Odd semester Examination 2026-2027"
        url = "https://www.hnbgu.ac.in/exam-center/odd-semester-examination-schedule.pdf"
        self.assertTrue(is_exam_center_document(title, url))
        self.assertFalse(is_calendar_event_candidate(title, url))

    def test_revised_date_sheet_pdf_filename_matches_examination_dates_row(self):
        html = '''
        <table><tr>
          <td>3</td>
          <td>Revised Examination Dates from 16 to 18 December 2026</td>
          <td><a href="/sites/default/files/2026-12/Revised%20Date%20Sheet%20%28Odd%20Semester%29%202026.pdf">File</a></td>
          <td>13/12/2026</td>
        </tr></table>
        '''
        row = BeautifulSoup(html, "html.parser").select_one("tr")
        self.assertEqual(
            find_pdf_link(row, "https://www.hnbgu.ac.in/allwhatsnew"),
            "https://www.hnbgu.ac.in/sites/default/files/2026-12/Revised%20Date%20Sheet%20%28Odd%20Semester%29%202026.pdf",
        )

    def test_revised_examination_dates_are_calendar_and_student_reference_candidates(self):
        title = "Revised Examination Dates from 16 to 18 December 2026"
        url = "https://www.hnbgu.ac.in/files/revised-examination-dates.pdf"
        self.assertTrue(is_calendar_event_candidate(title, url))
        self.assertTrue(is_deterministic_calendar_document(title, url))
        classification = classify_content(title, "")
        routed = apply_official_reference_routing(classification, title, url)
        self.assertFalse(routed["audience_review_required"])
        self.assertTrue(routed["audience"])
        self.assertFalse(routed["notify"])

    def test_date_sheets_and_holiday_tables_are_deterministic_only(self):
        self.assertTrue(is_deterministic_calendar_document("Final Date Sheet Odd Semester Professional Courses"))
        self.assertTrue(is_deterministic_calendar_document("Office Order Gazette and Restricted Holiday List Year 2027"))
        self.assertTrue(is_deterministic_calendar_document("Revised Examination Time Table"))
        self.assertFalse(is_deterministic_calendar_document("Commencement of classes for B.Ed First Semester"))

    def test_calendar_parser_version_invalidates_only_versioned_document_scans(self):
        item = {
            "title": "Final Date Sheet Odd Semester Professional Courses",
            "source_last_updated": "16-12-2026",
            "source_link": "https://www.hnbgu.ac.in/sites/default/files/date-sheet.pdf",
        }
        original = source_version_fingerprint(item)
        self.assertEqual(original, source_version_fingerprint(item, parser_versioned=False))
        self.assertNotEqual(original, source_version_fingerprint(item, parser_versioned=True))

    def test_exam_form_exam_center_and_internal_assessment_documents_are_ai_candidates(self):
        self.assertTrue(is_student_academic_document_candidate(
            "Regarding Date Extension of Examination Form for First semester 2026-2027"
        ))
        self.assertTrue(is_student_academic_document_candidate(
            "Regarding Exam center for Odd semester Examinations 2026-2027"
        ))
        self.assertTrue(is_student_academic_document_candidate(
            "Regarding Submission of internal theory & internal-external"
        ))

    def test_generic_notice_title_can_be_academic_when_pdf_has_strong_context(self):
        self.assertTrue(is_student_academic_document_candidate(
            "Notification No. 421",
            "Assignment submission deadline for BSc Semester II students. "
            "Submit the internal assignment by the date mentioned below.",
        ))
        self.assertFalse(is_student_academic_document_candidate(
            "Notification No. 421",
            "This notice mentions a course, students and an examination in passing.",
        ))

    def test_staff_recruitment_exam_and_convocation_are_not_student_academic_candidates(self):
        self.assertFalse(is_student_academic_document_candidate(
            "Notice-Screening Result and Schedule of Examination for promotion under LDCE of Assistant Registrar-2026",
            "Examination schedule and course syllabus reference",
        ))
        self.assertFalse(is_student_academic_document_candidate(
            "Notification No. 395 Important Instructions regarding 13th Convocation",
            "BSc CS date sheet and semester examination timetable",
        ))
        self.assertFalse(is_student_academic_document_candidate(
            "Advertisement for Research Associate-I position",
            "Project work and submission deadline information",
        ))

    def test_back_paper_exam_documents_are_structured_academic_candidates(self):
        self.assertTrue(is_student_academic_document_candidate(
            "Special Back-Paper Examination for One Paper and Qualifying Papers"
        ))

    def test_student_academic_document_titles_are_candidates(self):
        self.assertTrue(is_student_academic_document_candidate(
            "Final Date Sheet of Odd Semester Professional Courses Examination 2026"
        ))
        self.assertTrue(is_student_academic_document_candidate(
            "Assignment Submission Deadline Semester 2"
        ))
        self.assertTrue(is_student_academic_document_candidate(
            "Academic Notice for BSc CS Semester 1",
            "The examination schedule and date sheet are attached.",
        ))

    def test_convocation_pdf_course_mentions_do_not_change_category_or_audience(self):
        result = classify_content(
            "Notification No. 395 (Important Instructions regarding the 13th Convocation of the University)",
            "B.Sc. Computer Science Semester 1 date sheet and examination timetable. "
            "BSc CS students should report for the convocation ceremony.",
        )
        self.assertEqual(result["category"], "GENERAL")
        self.assertEqual(result["audience"], {"isEntireUniversity": True})
        self.assertFalse(result["notify"])
        self.assertNotIn("bsc_cs", result["audience"].get("courseIds", []))

    def test_bsc_honours_botany_is_routed_to_bsc_botany(self):
        result = classify_content("B.Sc. (Hons) Botany Semester 2 Examination")
        self.assertEqual(result["audience"]["courseIds"], ["bsc_bot"])

    def test_academic_document_events_are_replaced_via_atomic_rpc_even_when_empty(self):
        from hnbgu_monitor import publish_academic_events

        class FakeResponse:
            def raise_for_status(self):
                return None
            def json(self):
                return 0

        with patch("hnbgu_monitor.SESSION.post", return_value=FakeResponse()) as post:
            count = publish_academic_events("https://supabase.example", "service-key", "doc-key", [])
        self.assertEqual(count, 0)
        args, kwargs = post.call_args
        self.assertEqual(
            args[0],
            "https://supabase.example/rest/v1/rpc/campusone_replace_academic_document_events",
        )
        self.assertEqual(kwargs["json"], {"p_source_document_key": "doc-key", "p_events": []})

    def test_moderate_general_notice_does_not_send_push(self):
        result = classify_content("Office Order for Affiliation Processing Fees")
        self.assertEqual(result["category"], "GENERAL")
        self.assertFalse(result["important"])
        self.assertFalse(result["notify"])

    def test_external_https_result_portal_link_is_preserved_not_crawled(self):
        row = BeautifulSoup(
            '<tr><td>B.Sc. Life Science Result 2026</td>'
            '<td><a href="https://results.example.edu/hnbgu/bsc-life">View Result</a></td></tr>',
            "html.parser",
        ).tr
        destination = find_pdf_link(row, "https://www.hnbgu.ac.in/examination")
        self.assertEqual(
            destination,
            "https://results.example.edu/hnbgu/bsc-life",
        )

    def test_external_result_link_uses_link_attachment_type(self):
        item = {
            "title": "B.Sc. Life Science Result 2026",
            "source_link": "https://results.example.edu/hnbgu/bsc-life",
            "source_page_url": "https://hnbgu.ac.in/examination",
            "source_last_updated": "15/12/2026",
        }
        payload = build_notice_payload(
            item, "d" * 64, "", "e" * 64, 1_797_264_000_000,
            "EXAM", True,
            audience={"isEntireUniversity": False, "allCampuses": True, "campuses": [],
                      "allCourses": False, "courseIds": ["bsc_life"],
                      "allSemesters": True, "semesters": [],
                      "allSections": True, "sections": []},
            important=True,
            scope="bsc_life",
        )
        self.assertEqual(payload["attachment_type"], "LINK")
        self.assertEqual(payload["attachment_url"], item["source_link"])
        self.assertEqual(payload["source_url"], item["source_link"])

    def test_anchor_only_page_can_be_parsed_with_dynamic_link(self):
        class FakeResponse:
            url = "https://www.hnbgu.ac.in/department-updates"
            text = (
                '<html><main><nav><a href="/admission/notice">Admission notice</a></nav>'
                '<ul class="menu"><li><a href="/exam/updates">Exam updates</a></li></ul>'
                '<ul><li><a href="/index.php/admission-form">Admission Form</a></li>'
                '<li><a href="/result/2026/bsc-life">'
                'B.Sc. Life Science Result 2026</a></li></ul></main></html>'
            )
            def close(self):
                pass

        with patch("hnbgu_monitor.fetch", return_value=FakeResponse()):
            items = parse_source_page(FakeResponse.url, allow_anchor_fallback=True)
        self.assertEqual(len(items), 1)
        self.assertEqual(items[0]["source_link"], "https://hnbgu.ac.in/result/2026/bsc-life")

    def test_generic_btech_notice_routes_to_all_verified_btech_branches(self):
        result = classify_content(
            "Commencement of classes for B.Tech. 1st Semester (Academic Session 2026-27)"
        )
        self.assertEqual(
            result["audience"]["courseIds"],
            ["btech_cse", "btech_ece", "btech_it", "btech_me", "btech_ie"],
        )
        self.assertEqual(result["audience"]["semesters"], [1])
        self.assertFalse(result["audience_review_required"])

    def test_mixed_btech_and_bed_notice_stays_in_private_review(self):
        result = classify_content("Commencement of classes for B.Tech and B.Ed 1st Semester")
        self.assertTrue(result["audience_review_required"])
        self.assertEqual(result["audience"]["courseIds"], [])

    def test_official_publication_wins_over_update_and_history_is_silent(self):
        from datetime import datetime, timezone
        from hnbgu_monitor import SourceResponse, apply_recency_policy, resolve_notice_created_at
        url = "https://hnbgu.ac.in/notices"
        page = SourceResponse(url, {}, b"""<table>
            <tr><th>Title</th><th>Published on</th><th>Last updated</th></tr>
            <tr><td>Exam date sheet notice</td><td>01/07/2026</td><td>30/12/2026</td></tr>
            <tr><td>Campus library notice</td><td>30/12/2026</td><td>30/12/2026</td></tr>
            </table>""")
        with patch("hnbgu_monitor.fetch", return_value=page):
            rows = parse_source_page(url)
        dates = [r["source_last_updated"] for r in rows]
        self.assertEqual(dates, ["01/07/2026", "30/12/2026"])
        self.assertLess(resolve_notice_created_at(dates[0]), resolve_notice_created_at(dates[1]))
        now = datetime(2026, 12, 29, 18, 30, tzinfo=timezone.utc)
        for i, date in enumerate(dates):
            policy, queue, _ = apply_recency_policy({"important": i == 0, "notify": i == 0}, date, now=now)
            self.assertEqual(queue, i == 1)
            self.assertEqual(policy["priority"], "NORMAL")
        self.assertFalse(is_recent_source_item("31/12/2026", now))
        self.assertEqual(resolve_notice_created_at(""), 0)

    def test_relative_pdf_in_article_and_extensionless_binary(self):
        from hnbgu_monitor import SourceResponse, download_pdf
        url = "https://hnbgu.ac.in/news/42"
        html = b'<article><p>Exam details</p><a href="../files/Exam%20A.PDF?q=1#page=1">View</a></article>'
        pdf = SourceResponse(url, {"Content-Type": "application/octet-stream"}, b"%PDF-1.6")
        article = []
        with patch("hnbgu_monitor.SOURCE_FETCHER.fetch", side_effect=[
            SourceResponse(url, {"Content-Type": "text/html"}, html), pdf, pdf
        ]) as fetch:
            self.assertEqual(download_pdf(url, article=article), pdf.content)
            self.assertEqual(article, ["Exam details"])
            self.assertEqual(fetch.call_args.args[0], "https://hnbgu.ac.in/files/Exam%20A.PDF?q=1")
            self.assertEqual(download_pdf(url), pdf.content)

    def test_untrusted_or_multiple_article_pdfs_are_not_followed(self):
        from hnbgu_monitor import SourceResponse, download_pdf
        url = "https://hnbgu.ac.in/news/42"
        for links in [b'<a href="https://example.com/file.pdf">View</a>',
                      b'<a href="/a.pdf">A</a><a href="/b.pdf">B</a>']:
            page = SourceResponse(url, {"Content-Type": "text/html"}, b"<article>" + links + b"</article>")
            with patch("hnbgu_monitor.SOURCE_FETCHER.fetch", return_value=page) as fetch:
                self.assertIsNone(download_pdf(url, article=[]))
                fetch.assert_called_once()

    def test_only_verifiably_recent_source_dates_can_trigger_push(self):
        from datetime import datetime, timezone
        now = datetime(2026, 12, 15, 12, 0, tzinfo=timezone.utc)
        self.assertTrue(is_recent_source_item("15/12/2026", now))
        self.assertFalse(is_recent_source_item("14/12/2026", now))
        self.assertFalse(is_recent_source_item("10/12/2026", now))
        self.assertFalse(is_recent_source_item("", now))
        self.assertFalse(is_recent_source_item("Updated recently", now))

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

    def test_assignment_and_syllabus_documents_are_marked_for_reprocessing(self):
        self.assertTrue(is_academic_document_candidate("Assignment notice", "https://www.hnbgu.ac.in/notice.pdf"))
        self.assertTrue(is_academic_document_candidate("B.Sc. Syllabus", "https://www.hnbgu.ac.in/syllabus.pdf"))
        self.assertTrue(is_academic_document_candidate("Scheme of Examination", "https://www.hnbgu.ac.in/exam.pdf"))

    @patch("hnbgu_monitor.SESSION.post")
    def test_review_items_do_not_replace_previously_published_academic_records(self, post):
        post.return_value.raise_for_status.return_value = None
        content = {
            "assignments": [{"id": "valid-row"}],
            "exams": [],
            "syllabus_topics": [],
            "review": [{"id": "review-row", "source_document_key": "source-1"}],
        }
        result = publish_structured_academic_content(
            "https://project.supabase.co", "service-role-test", "source-1",
            content, replace_records=False,
        )
        self.assertEqual(result["assignments"], 0)
        self.assertEqual(result["review"], 1)
        post.assert_called_once()
        self.assertIn("/academic_content_review_queue", post.call_args.args[0])
        self.assertNotIn("/rpc/campusone_publish_academic_content", post.call_args.args[0])

    def test_structured_assignment_requires_source_date_and_exact_course_semester(self):
        source = "B.Sc. Life Science Semester II Cell Biology practical record submission deadline 20 December 2026."
        raw = {"assignments": [{
            "title": "Cell Biology practical record",
            "description": "Submit the practical record.",
            "due_date": "2026-12-20",
            "course": "B.Sc. Life Science",
            "semester": 2,
            "subject": "Cell Biology",
            "confidence": 0.96,
        }]}
        result = validate_academic_content(raw, source, "B.Sc. Life Science Semester II Assignment",
                                           "source-test-1", "https://www.hnbgu.ac.in/a.pdf", "hash")
        self.assertEqual(len(result["assignments"]), 1)
        self.assertEqual(result["assignments"][0]["audience"]["semesters"], [2])

    def test_structured_content_rejects_invented_dates_and_broad_bsc(self):
        source = "B.Sc. Life Science Semester II Cell Biology practical record submission deadline 20 December 2026."
        raw = {"assignments": [{
            "title": "Cell Biology practical record", "description": "Submit the practical record.",
            "due_date": "2026-12-25", "course": "B.Sc.", "semester": 2,
            "subject": "Cell Biology", "confidence": 0.99,
        }]}
        result = validate_academic_content(raw, source, "B.Sc. Semester II Assignment",
                                           "source-test-2", "https://www.hnbgu.ac.in/a.pdf", "hash")
        self.assertEqual(result["assignments"], [])
        self.assertEqual(len(result["review"]), 1)

    def test_syllabus_topics_require_source_evidence_and_unit_number(self):
        source = "B.Sc. Life Science Semester II Cell Biology Unit 1 Cell Structure and Function."
        raw = {"syllabus_topics": [{
            "subject": "Cell Biology", "unit_number": 1,
            "topic_title": "Cell Structure and Function", "course": "B.Sc. Life Science",
            "semester": 2, "confidence": 0.97,
        }]}
        result = validate_academic_content(raw, source, "B.Sc. Life Science Semester II Syllabus",
                                           "source-test-3", "https://www.hnbgu.ac.in/s.pdf", "hash")
        self.assertEqual(len(result["syllabus_topics"]), 1)

    def test_notice_without_pdf_exposes_the_listing_as_an_action(self):
        item = {
            "title": "General university update",
            "source_link": "",
            "source_page_url": "https://hnbgu.ac.in/notification-circulars?page=0",
            "source_last_updated": "14/12/2026",
        }
        payload = build_notice_payload(item, "c" * 64, "", "", 1_797_264_000_000, "GENERAL", False)
        self.assertEqual(payload["source_url"], item["source_page_url"])
        self.assertEqual(payload["attachment_type"], "LINK")
        self.assertEqual(payload["attachment_url"], item["source_page_url"])
        self.assertFalse(payload["notify_students"])


    def test_monitor_item_rows_are_normalized_to_identical_database_columns(self):
        rows = [
            {"run_id": "run-uuid", "title": "New notice", "decision": "NEW",
             "ai_attempts": [{"provider": "groq", "status": "SUCCESS"}],
             "unexpected_runtime_key": "must not reach PostgREST"},
            {"run_id": "run-uuid", "title": "Skipped notice", "decision": "SKIPPED",
             "pdf_bytes": 123},
        ]
        normalized = [normalize_monitor_item_row(row) for row in rows]
        self.assertEqual(set(normalized[0]), set(normalized[1]))
        self.assertNotIn("unexpected_runtime_key", normalized[0])
        self.assertEqual(normalized[1]["ai_attempts"], [])
        self.assertEqual(normalized[1]["structured_ai_attempts"], [])
        self.assertEqual(normalized[1]["audience"], {})
        self.assertFalse(normalized[1]["notify_students"])

    def test_monitor_item_batch_persists_uniform_rows(self):
        rows = [
            {"run_id": "run-uuid", "title": "A", "decision": "NEW"},
            {"run_id": "run-uuid", "title": "B", "decision": "UNCHANGED", "source_hash": "abc"},
        ]
        with patch("hnbgu_monitor.SESSION.post") as post:
            post.return_value.raise_for_status.return_value = None
            failed = save_monitor_items("https://project.supabase.co", "service-role", rows)
        self.assertEqual(failed, 0)
        self.assertEqual(post.call_count, 1)
        payload = post.call_args.kwargs["json"]
        self.assertEqual(len(payload), 2)
        self.assertEqual(set(payload[0]), set(payload[1]))
        self.assertEqual(payload[0]["title"], "A")
        self.assertEqual(payload[1]["source_hash"], "abc")

    def test_monitor_item_batch_pgrst102_falls_back_to_single_row_inserts(self):
        class FailedBatch:
            text = '{"code":"PGRST102","message":"All object keys must match"}'
            def raise_for_status(self):
                raise RuntimeError("400 Bad Request")

        class SuccessfulInsert:
            text = ""
            def raise_for_status(self):
                return None

        with patch("hnbgu_monitor.SESSION.post", side_effect=[
            FailedBatch(), SuccessfulInsert(), SuccessfulInsert()
        ]) as post:
            failed = save_monitor_items(
                "https://project.supabase.co", "service-role",
                [{"run_id": "run-uuid", "title": "A"}, {"run_id": "run-uuid", "title": "B"}],
            )
        self.assertEqual(failed, 0)
        self.assertEqual(post.call_count, 3)
        self.assertEqual(len(post.call_args_list[0].kwargs["json"]), 2)
        self.assertEqual(len(post.call_args_list[1].kwargs["json"]), 1)
        self.assertEqual(len(post.call_args_list[2].kwargs["json"]), 1)

    def test_monitor_item_rows_strip_postgres_incompatible_null_bytes(self):
        normalized = normalize_monitor_item_row({
            "run_id": "run-uuid",
            "title": "Recorded\x00 lecture",
            "audience": {"course": "B.Sc.\x00 Botany"},
            "ai_response": "model\x00 output",
            "extracted_events": [{"title": "Exam\x00 date"}],
        })
        self.assertEqual(normalized["title"], "Recorded lecture")
        self.assertEqual(normalized["audience"]["course"], "B.Sc. Botany")
        self.assertEqual(normalized["ai_response"], "model output")
        self.assertEqual(normalized["extracted_events"][0]["title"], "Exam date")

    def test_youtube_video_links_are_excluded_from_notice_rows(self):
        row = BeautifulSoup(
            '<tr><td>Notice: Recorded Lecture</td>'
            '<td><a href="https://www.youtube.com/watch?v=abc123">Watch Video</a></td></tr>',
            "html.parser",
        ).tr
        self.assertTrue(is_video_url("https://youtu.be/abc123"))
        self.assertTrue(is_video_url("https://vimeo.com/123456789"))
        self.assertTrue(is_video_url("https://www.dailymotion.com/video/x8abcde"))
        self.assertTrue(is_video_url("https://dai.ly/x8abcde"))
        self.assertEqual(find_pdf_link(row, "https://www.hnbgu.ac.in/notification-circulars"), "")

        class FakeResponse:
            url = "https://www.hnbgu.ac.in/notification-circulars"
            text = (
                '<html><table><tr><td>Notice: Recorded Lecture</td>'
                '<td><a href="https://www.youtube.com/watch?v=abc123">Watch Video</a></td>'
                '</tr></table></html>'
            )
            def close(self):
                pass

        with patch("hnbgu_monitor.fetch", return_value=FakeResponse()):
            parsed = parse_source_page(FakeResponse.url)
        self.assertEqual(len(parsed), 1)
        self.assertEqual(parsed[0]["title"], "Notice: Recorded Lecture")
        self.assertEqual(parsed[0]["source_link"], "https://www.youtube.com/watch?v=abc123")
        self.assertTrue(is_video_url(parsed[0]["source_link"]))

    def test_hindi_script_notice_titles_are_not_added_to_canonical_feed(self):
        self.assertTrue(contains_devanagari("प्रवेश परीक्षा सूचना"))
        self.assertFalse(contains_devanagari("B.Sc. Life Science Date Sheet"))

        class FakeResponse:
            url = "https://www.hnbgu.ac.in/notification-circulars"
            text = (
                '<html><table>'
                '<tr><td>प्रवेश परीक्षा सूचना</td><td><a href="/hindi-notice.pdf">Download</a></td></tr>'
                '<tr><td>Revised Examination Date Sheet</td><td><a href="/date-sheet.pdf">Download</a></td></tr>'
                '</table></html>'
            )
            def close(self):
                pass

        with patch("hnbgu_monitor.fetch", return_value=FakeResponse()):
            items = parse_source_page(FakeResponse.url)
        self.assertEqual(len(items), 1)
        self.assertEqual(items[0]["title"], "Revised Examination Date Sheet")

    def test_notice_payload_refuses_video_and_hindi_source_content(self):
        base = {
            "title": "Official update",
            "source_link": "https://www.youtube.com/watch?v=abc123",
            "source_page_url": "https://www.hnbgu.ac.in/notification-circulars",
            "source_last_updated": "16/12/2026",
        }
        with self.assertRaisesRegex(ValueError, "YouTube/video"):
            build_notice_payload(base, "a" * 64, "", "b" * 64, 1, "GENERAL", False)

        base["source_link"] = ""
        base["title"] = "सूचना और आदेश"
        with self.assertRaisesRegex(ValueError, "Hindi-script"):
            build_notice_payload(base, "a" * 64, "", "b" * 64, 1, "GENERAL", False)


    def test_hindi_localized_hnbgu_pages_are_never_crawled_or_published(self):
        self.assertTrue(is_hindi_locale_url("https://hnbgu.ac.in/hi/notification-circulars"))
        self.assertTrue(is_hindi_locale_url("https://hnbgu.ac.in/index.php/hi/academic-calendar"))
        self.assertFalse(is_hindi_locale_url("https://hnbgu.ac.in/notification-circulars"))

        with patch("hnbgu_monitor.fetch") as fetch_mock:
            self.assertEqual(parse_source_page("https://hnbgu.ac.in/hi/notification-circulars"), [])
            fetch_mock.assert_not_called()

        localized_item = {
            "title": "English text copied from a Hindi page",
            "source_link": "https://hnbgu.ac.in/sites/default/files/file.pdf",
            "source_page_url": "https://hnbgu.ac.in/hi/notification-circulars",
            "source_last_updated": "16/12/2026",
        }
        with self.assertRaisesRegex(ValueError, "Hindi-localized"):
            build_notice_payload(localized_item, "a" * 64, "", "b" * 64, 1, "GENERAL", False)


    def test_legacy_hindi_notice_cleanup_hides_only_matching_auto_rows(self):
        class FakeResponse:
            def __init__(self, rows=None):
                self.rows = rows or []
            def raise_for_status(self):
                return None
            def json(self):
                return self.rows

        menu = dict(source_page_url="https://hnbgu.ac.in/examination",
                    source_url="https://hnbgu.ac.in/index.php/admission-form",
                    attachment_url="https://hnbgu.ac.in/index.php/admission-form",
                    attachment_type="LINK", source_last_updated="", notify_students=False)
        get_rows = [
            dict(menu, id="menu"),
            dict(menu, id="dated", source_last_updated="2026-12-18"),
            dict(menu, id="document", attachment_type="PDF", attachment_url="private.pdf"),
            {"id": "legacy-hindi-title", "title": "प्रवेश सूचना"},
            {"id": "legacy-hindi-url", "title": "Admission Update",
             "source_page_url": "https://hnbgu.ac.in/hi/notification-circulars"},
            {"id": "english-row", "title": "B.Sc. Life Science Date Sheet",
             "source_page_url": "https://hnbgu.ac.in/notification-circulars"},
        ]
        with patch("hnbgu_monitor.SESSION.get", return_value=FakeResponse(get_rows)) as get:
            with patch("hnbgu_monitor.SESSION.patch", return_value=FakeResponse()) as patch_rows:
                hidden = hide_legacy_auto_notices(
                    "https://project.supabase.co", "service-role-test"
                )
        self.assertEqual(hidden, 3)
        get.assert_called_once()
        patch_rows.assert_called_once()
        self.assertEqual(
            patch_rows.call_args.kwargs["params"]["id"],
            "in.(menu,legacy-hindi-title,legacy-hindi-url)",
        )
        self.assertEqual(
            patch_rows.call_args.kwargs["json"]["is_hidden"], True
        )
        self.assertEqual(
            patch_rows.call_args.kwargs["json"]["notify_students"], False
        )


    def test_upload_pdf_retries_transient_520_and_reuses_idempotent_path(self):
        class FakeResponse:
            def __init__(self, status_code):
                self.status_code = status_code
                self.closed = False
            def raise_for_status(self):
                if self.status_code >= 400:
                    raise RuntimeError(f"HTTP {self.status_code}")
            def close(self):
                self.closed = True

        transient = FakeResponse(520)
        success = FakeResponse(200)
        pdf_bytes = b"%PDF-1.7 test-content"
        with patch("hnbgu_monitor.SESSION.post", side_effect=[transient, success]) as post:
            with patch("hnbgu_monitor.time.sleep") as sleep:
                attachment_url, digest = upload_pdf(
                    "https://project.supabase.co", "service-role-test", pdf_bytes
                )

        expected_digest = hashlib.sha256(pdf_bytes).hexdigest()
        expected_path = f"official/{expected_digest}.pdf"
        self.assertEqual(digest, expected_digest)
        self.assertTrue(attachment_url.endswith(
            f"/storage/v1/object/authenticated/hnbgu-official-documents/{expected_path}"
        ))
        self.assertEqual(post.call_count, 2)
        self.assertEqual(post.call_args_list[0].kwargs["data"], pdf_bytes)
        self.assertEqual(post.call_args_list[0].args, post.call_args_list[1].args)
        self.assertEqual(post.call_args_list[0].kwargs["headers"], post.call_args_list[1].kwargs["headers"])
        self.assertEqual(post.call_args_list[0].kwargs["headers"]["x-upsert"], "true")
        self.assertTrue(transient.closed)
        sleep.assert_called_once_with(1)

    def test_upload_pdf_does_not_retry_permanent_forbidden_response(self):
        class ForbiddenResponse:
            status_code = 403
            def raise_for_status(self):
                raise RuntimeError("HTTP 403 Forbidden")
            def close(self):
                pass

        with patch("hnbgu_monitor.SESSION.post", return_value=ForbiddenResponse()) as post:
            with patch("hnbgu_monitor.time.sleep") as sleep:
                with self.assertRaisesRegex(RuntimeError, "403"):
                    upload_pdf("https://project.supabase.co", "service-role-test", b"%PDF-test")

        post.assert_called_once()
        sleep.assert_not_called()

    def test_upload_pdf_retries_connection_reset(self):
        class SuccessResponse:
            status_code = 200
            def raise_for_status(self):
                return None
            def close(self):
                pass

        with patch(
            "hnbgu_monitor.SESSION.post",
            side_effect=[requests.exceptions.ConnectionError("connection reset"), SuccessResponse()],
        ) as post, patch("hnbgu_monitor.time.sleep") as sleep:
            url, digest = upload_pdf("https://project.supabase.co", "service-role-test", b"%PDF-test")

        self.assertTrue(url.endswith(f"/official/{digest}.pdf"))
        self.assertEqual(post.call_count, 2)
        sleep.assert_called_once_with(1)


    def test_missing_private_pdf_attachment_is_retried_from_external_link_fallback(self):
        pdf_url = "https://hnbgu.ac.in/sites/default/files/2026-12/exam%20answer%20key.pdf?download=1"
        previous = {
            "attachment_url": pdf_url,
            "attachment_type": "LINK",
        }
        self.assertTrue(should_retry_private_pdf_attachment(pdf_url, previous))

    def test_private_pdf_attachment_is_not_retried_when_already_uploaded(self):
        pdf_url = "https://hnbgu.ac.in/sites/default/files/2026-12/exam-answer-key.pdf"
        previous = {
            "attachment_url": "https://project.supabase.co/storage/v1/object/authenticated/hnbgu-official-documents/official/abc.pdf",
            "attachment_type": "PDF",
        }
        self.assertFalse(should_retry_private_pdf_attachment(pdf_url, previous))

    def test_missing_attachment_url_is_retried_and_non_pdf_external_links_are_not(self):
        self.assertTrue(should_retry_private_pdf_attachment(
            "https://hnbgu.ac.in/sites/default/files/document.pdf",
            {"attachment_url": "", "attachment_type": "NONE"},
        ))
        self.assertFalse(should_retry_private_pdf_attachment(
            "https://hnbgu.ac.in/results/entrance-result",
            {"attachment_url": "https://hnbgu.ac.in/results/entrance-result", "attachment_type": "LINK"},
        ))
        self.assertFalse(should_retry_private_pdf_attachment("", {"attachment_url": "", "attachment_type": "NONE"}))

    def test_parse_date_optional_supports_iso_ordinals_and_rejects_unverifiable_values(self):
        from datetime import datetime, timezone
        from hnbgu_monitor import parse_date_optional
        _, iso_ms = parse_date_optional("2026-12-29")
        self.assertEqual(
            iso_ms,
            int(datetime(2026, 12, 29, tzinfo=timezone.utc).timestamp() * 1000),
        )
        _, ord_ms = parse_date_optional("Last Updated: 29th December 2026 (Revised)")
        self.assertEqual(ord_ms, iso_ms)
        self.assertIsNone(parse_date_optional("")[1])
        self.assertIsNone(parse_date_optional("Updated recently")[1])
        self.assertIsNone(parse_date_optional("01/01/1970")[1])

    def test_archive_window_uses_old_upload_url_month_for_undated_rows(self):
        from hnbgu_monitor import is_archived_source_item
        now_ms = 1798627200000  # 2026-12-30 UTC
        self.assertTrue(is_archived_source_item({
            "source_last_updated": "",
            "source_link": "https://hnbgu.ac.in/sites/default/files/2025-11/old-exam.pdf",
        }, now_ms=now_ms))
        self.assertFalse(is_archived_source_item({
            "source_last_updated": "",
            "source_link": "https://hnbgu.ac.in/sites/default/files/2026-12/fresh-exam.pdf",
        }, now_ms=now_ms))

    def test_apply_recency_policy_gates_both_importance_and_push_windows(self):
        from datetime import datetime, timezone
        from hnbgu_monitor import apply_recency_policy
        now = datetime(2026, 12, 30, 12, 0, tzinfo=timezone.utc)
        base = classify_content("B.Sc. Life Science Revised Date Sheet")
        self.assertTrue(base["important"])
        self.assertTrue(base["notify"])

        fresh, push_ok, imp_ok = apply_recency_policy(base, "30/12/2026", now=now)
        self.assertEqual((fresh["priority"], fresh["important"], fresh["notify"], push_ok, imp_ok),
                         ("HIGH", True, True, True, True))

        recent, push_ok, imp_ok = apply_recency_policy(base, "26/12/2026", now=now)
        self.assertEqual((recent["priority"], recent["important"], recent["notify"], push_ok, imp_ok),
                         ("HIGH", True, False, False, True))

        stale, push_ok, imp_ok = apply_recency_policy(base, "15/12/2026", now=now)
        self.assertEqual((stale["priority"], stale["important"], stale["notify"], push_ok, imp_ok),
                         ("NORMAL", False, False, False, False))
        self.assertIn("Demoted to NORMAL", stale["importance_reason"])

        undated, push_ok, imp_ok = apply_recency_policy(base, "", now=now)
        self.assertEqual((undated["priority"], undated["important"], undated["notify"], push_ok, imp_ok),
                         ("NORMAL", False, False, False, False))

    def test_resolve_notice_created_at_never_bumps_old_or_undated_rows_to_now(self):
        from datetime import datetime, timezone
        from hnbgu_monitor import resolve_notice_created_at
        now_ms = int(datetime(2026, 12, 30, 12, 0, tzinfo=timezone.utc).timestamp() * 1000)
        old_saved = int(datetime(2026, 10, 5, 0, 0, tzinfo=timezone.utc).timestamp() * 1000)
        self.assertEqual(
            resolve_notice_created_at("", previous_created_at=old_saved, now_ms=now_ms),
            old_saved,
        )
        month_fallback = resolve_notice_created_at(
            "",
            source_url="https://hnbgu.ac.in/sites/default/files/2026-08/old.pdf",
            now_ms=now_ms,
        )
        expected_end = int(datetime(2026, 8, 31, 23, 59, 59, tzinfo=timezone.utc).timestamp() * 1000)
        self.assertEqual(month_fallback, expected_end)

    def test_source_item_key_deduplicates_unlinked_index_php_alias_pages(self):
        item_a = {
            "title": "Notification Regarding Special Back papers examination-2026-27",
            "source_page_url": "https://www.hnbgu.ac.in/allwhatsnew",
            "source_link": "",
            "source_last_updated": "29/12/2026",
        }
        item_b = {
            "title": "Notification Regarding Special Back papers examination-2026-27",
            "source_page_url": "https://hnbgu.ac.in/index.php/allwhatsnew/",
            "source_link": "",
            "source_last_updated": "29/12/2026",
        }
        self.assertEqual(source_item_key(item_a), source_item_key(item_b))

    def test_build_notice_payload_preserves_is_hidden_flag(self):
        item = {
            "title": "Official notice",
            "source_link": "https://hnbgu.ac.in/notice.pdf",
            "source_page_url": "https://hnbgu.ac.in/allwhatsnew",
            "source_last_updated": "16-12-2026",
        }
        payload = build_notice_payload(
            item, "k", "", "h", 1797400000000, "EXAM", False, important=False, is_hidden=True
        )
        self.assertTrue(payload["is_hidden"])
        self.assertEqual(payload["priority"], "NORMAL")

    def test_demote_stale_auto_notice_priorities_only_touches_old_unpinned_auto_rows(self):
        from datetime import datetime, timezone
        from unittest.mock import Mock
        from hnbgu_monitor import demote_stale_auto_notice_priorities
        now = datetime(2026, 12, 30, 12, 0, tzinfo=timezone.utc)
        get_resp = Mock()
        get_resp.raise_for_status.return_value = None
        get_resp.json.return_value = [
            {"id": "fresh-id", "source_last_updated": "28/12/2026", "source_url": "", "attachment_url": "", "priority": "HIGH"},
            {"id": "stale-id", "source_last_updated": "10/12/2026", "source_url": "", "attachment_url": "", "priority": "HIGH"},
            {"id": "undated-id", "source_last_updated": "", "source_url": "https://hnbgu.ac.in/sites/default/files/2026-09/x.pdf", "attachment_url": "", "priority": "URGENT"},
        ]
        patch_resp = Mock()
        patch_resp.raise_for_status.return_value = None
        with patch("hnbgu_monitor.SESSION.get", return_value=get_resp) as get_mock, \
             patch("hnbgu_monitor.SESSION.patch", return_value=patch_resp) as patch_mock:
            demoted = demote_stale_auto_notice_priorities("https://project.supabase.co", "service-key", now=now)
        self.assertEqual(demoted, 2)
        self.assertEqual(get_mock.call_args.kwargs["params"]["source_origin"], "eq.HNBGU_AUTO")
        self.assertEqual(get_mock.call_args.kwargs["params"]["is_pinned"], "eq.false")
        self.assertEqual(patch_mock.call_args.kwargs["params"]["id"], "in.(stale-id,undated-id)")
        self.assertEqual(patch_mock.call_args.kwargs["json"]["priority"], "NORMAL")
        self.assertFalse(patch_mock.call_args.kwargs["json"]["notify_students"])


if __name__ == "__main__":
    unittest.main()
