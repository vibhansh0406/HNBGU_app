import os
import unittest
from unittest.mock import patch

from hnbgu_ai_router import AIProviderError, chat_completion, has_configured_provider_key, PROVIDERS


class FakeResponse:
    def __init__(self, status, payload=None, text=""):
        self.status_code = status
        self._payload = payload or {}
        self.text = text

    def json(self):
        return self._payload


class FakeSession:
    def __init__(self, post_responses, catalogue=None):
        self.post_responses = list(post_responses)
        self.posted_models = []
        self.posted_payloads = []
        self.catalogue = catalogue

    def get(self, *args, **kwargs):
        if self.catalogue is not None:
            return FakeResponse(200, self.catalogue)
        # Simulate an unavailable catalogue: configured model candidates remain usable.
        return FakeResponse(503, text="catalogue unavailable")

    def post(self, url, **kwargs):
        model = kwargs["json"]["model"]
        self.posted_models.append((url, model))
        self.posted_payloads.append(dict(kwargs.get("json") or {}))
        return self.post_responses.pop(0)


class AIRouterTests(unittest.TestCase):
    def tearDown(self):
        for key in (
            "HNBGU_AI_PROVIDER_ORDER", "GROQ_API_KEY", "OPENROUTER_API_KEY",
            "SAMBANOVA_API_KEY", "CLOUDFLARE_API_TOKEN", "CLOUDFLARE_ACCOUNT_ID",
            "HNBGU_GROQ_MODELS", "HNBGU_OPENROUTER_MODELS", "HNBGU_CLOUDFLARE_MODELS",
        ):
            os.environ.pop(key, None)

    def test_groq_gpt_oss_uses_current_token_parameter_and_hides_reasoning(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "groq",
            "GROQ_API_KEY": "test-groq",
            "HNBGU_GROQ_MODELS": "openai/gpt-oss-120b",
        })
        session = FakeSession([
            FakeResponse(200, {"choices": [{"message": {"content": '{"events":[]}'}}]}),
        ])
        result = chat_completion(
            [{"role": "user", "content": "return JSON"}],
            max_tokens=2400,
            response_format={"type": "json_object"},
            session=session,
        )
        payload = session.posted_payloads[0]
        self.assertEqual(result["_campusone_ai_provider"], "groq")
        self.assertEqual(payload["max_completion_tokens"], 2400)
        self.assertNotIn("max_tokens", payload)
        self.assertIs(payload["include_reasoning"], False)
        self.assertEqual(payload["response_format"], {"type": "json_object"})

    def test_non_groq_provider_keeps_openai_compatible_max_tokens(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "openrouter",
            "OPENROUTER_API_KEY": "test-openrouter",
            "HNBGU_OPENROUTER_MODELS": "router-model",
        })
        session = FakeSession([
            FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]}),
        ])
        chat_completion([{"role": "user", "content": "test"}], max_tokens=1234, session=session)
        payload = session.posted_payloads[0]
        self.assertEqual(payload["max_tokens"], 1234)
        self.assertNotIn("max_completion_tokens", payload)

    def test_groq_error_message_is_saved_for_diagnostics(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "groq",
            "GROQ_API_KEY": "test-groq",
            "HNBGU_GROQ_MODELS": "llama-3.3-70b-versatile",
        })
        session = FakeSession([
            FakeResponse(400, {"error": {"code": "invalid_request", "message": "Unsupported parameter: max_tokens"}}, text='{"error":{"code":"invalid_request","message":"Unsupported parameter: max_tokens"}}'),
        ])
        with self.assertRaises(AIProviderError) as raised:
            chat_completion([{"role": "user", "content": "test"}], session=session)
        attempt = next(row for row in raised.exception.attempts if row.get("provider") == "groq" and row.get("model") == "llama-3.3-70b-versatile")
        self.assertEqual(attempt["error_code"], "invalid_request")
        self.assertIn("Unsupported parameter", attempt["error_message"])

    def test_retired_model_is_skipped_and_next_model_is_used(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "groq,openrouter",
            "GROQ_API_KEY": "test-groq",
            "OPENROUTER_API_KEY": "test-openrouter",
            "HNBGU_GROQ_MODELS": "retired-model,working-model",
            "HNBGU_OPENROUTER_MODELS": "backup-model",
        })
        session = FakeSession([
            FakeResponse(404, text='{"error":{"code":"model_not_found"}}'),
            FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]}),
        ])
        result = chat_completion([{"role": "user", "content": "test"}], session=session)
        self.assertEqual(session.posted_models[0][1], "retired-model")
        self.assertEqual(session.posted_models[1][1], "working-model")
        self.assertEqual(result["_campusone_ai_model"], "working-model")
        self.assertEqual([row["status"] for row in result["_campusone_ai_attempts"]], ["HTTP_404", "SUCCESS"])

    def test_empty_200_response_fails_over_to_next_provider(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "groq,openrouter",
            "GROQ_API_KEY": "test-groq",
            "OPENROUTER_API_KEY": "test-openrouter",
            "HNBGU_GROQ_MODELS": "groq-model",
            "HNBGU_OPENROUTER_MODELS": "router-model",
        })
        session = FakeSession([
            FakeResponse(200, {"choices": [{"message": {"content": None}}]}),
            FakeResponse(200, {"choices": [{"message": {"content": '{"events":[]}'}}]}),
        ])
        result = chat_completion(
            [{"role": "user", "content": "test"}],
            response_format={"type": "json_object"},
            session=session,
        )
        self.assertEqual(result["_campusone_ai_provider"], "openrouter")
        self.assertEqual(
            [row["status"] for row in result["_campusone_ai_attempts"]],
            ["EMPTY_CONTENT", "SUCCESS"],
        )

    def test_invalid_json_200_response_fails_over_to_next_provider(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "groq,openrouter",
            "GROQ_API_KEY": "test-groq",
            "OPENROUTER_API_KEY": "test-openrouter",
            "HNBGU_GROQ_MODELS": "groq-model",
            "HNBGU_OPENROUTER_MODELS": "router-model",
        })
        session = FakeSession([
            FakeResponse(200, {"choices": [{"message": {"content": "not-json"}}]}),
            FakeResponse(200, {"choices": [{"message": {"content": '{"events":[]}'}}]}),
        ])
        result = chat_completion(
            [{"role": "user", "content": "test"}],
            response_format={"type": "json_object"},
            session=session,
        )
        self.assertEqual(result["_campusone_ai_provider"], "openrouter")
        self.assertEqual(
            [row["status"] for row in result["_campusone_ai_attempts"]],
            ["INVALID_JSON_CONTENT", "SUCCESS"],
        )

    def test_provider_failover_after_rate_limit(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "groq,openrouter",
            "GROQ_API_KEY": "test-groq",
            "OPENROUTER_API_KEY": "test-openrouter",
            "HNBGU_GROQ_MODELS": "groq-model",
            "HNBGU_OPENROUTER_MODELS": "router-model",
        })
        session = FakeSession([
            FakeResponse(429, text="rate limit exceeded"),
            FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]}),
        ])
        result = chat_completion([{"role": "user", "content": "test"}], session=session)
        self.assertEqual(result["_campusone_ai_provider"], "openrouter")
        self.assertIn("router-model", [model for _, model in session.posted_models])

    def test_newly_published_provider_model_is_prioritized_automatically(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "groq",
            "GROQ_API_KEY": "test-groq",
            "HNBGU_GROQ_MODELS": "llama-3.3-70b-versatile",
        })
        session = FakeSession(
            [FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]})],
            {"data": [
                {"id": "whisper-large-v3"},
                {"id": "llama-3.3-70b-versatile"},
                {"id": "llama-4-scout-17b-instruct"},
            ]},
        )
        result = chat_completion([{"role": "user", "content": "test"}], session=session)
        self.assertEqual(session.posted_models[0][1], "llama-4-scout-17b-instruct")
        self.assertEqual(result["_campusone_ai_model"], "llama-4-scout-17b-instruct")

    def test_new_model_failure_falls_through_to_next_live_model_then_provider(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "groq,sambanova",
            "GROQ_API_KEY": "test-groq",
            "SAMBANOVA_API_KEY": "test-sambanova",
            # Keep Groq's configured fallback set equal to the two live test models.
            # Otherwise its additional static fallback models consume the SambaNova
            # success response and the test does not actually exercise provider failover.
            "HNBGU_GROQ_MODELS": "llama-4-scout-17b-instruct,llama-3.3-70b-versatile",
        })
        session = FakeSession(
            [
                FakeResponse(404, text="model_not_found"),
                FakeResponse(429, text="rate limit"),
                FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]}),
            ],
            {"data": [
                {"id": "llama-4-scout-17b-instruct"},
                {"id": "llama-3.3-70b-versatile"},
            ]},
        )
        # Groq's live models fail; the same live catalogue is exposed to SambaNova.
        result = chat_completion([{"role": "user", "content": "test"}], session=session)
        self.assertEqual(result["_campusone_ai_provider"], "sambanova")
        self.assertEqual(session.posted_models[-1][1], "llama-4-scout-17b-instruct")
        attempts = result["_campusone_ai_attempts"]
        self.assertEqual(attempts[-1]["provider"], "sambanova")
        self.assertEqual(attempts[-1]["status"], "SUCCESS")

    def test_openrouter_dynamic_discovery_never_uses_paid_models(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "openrouter",
            "OPENROUTER_API_KEY": "test-openrouter",
        })
        session = FakeSession(
            [
                FakeResponse(404, text="model not found"),
                FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]}),
            ],
            {"data": [
                {"id": "vendor/paid-model"},
                {"id": "vendor/free-model:free"},
            ]},
        )
        result = chat_completion([{"role": "user", "content": "test"}], session=session)
        self.assertEqual([model for _, model in session.posted_models],
                         ["openrouter/free", "vendor/free-model:free"])
        self.assertEqual(result["_campusone_ai_provider"], "openrouter")

    def test_each_supported_provider_key_enables_ai_fallback(self):
        supported_keys = ("GROQ_API_KEY", "OPENROUTER_API_KEY", "SAMBANOVA_API_KEY", "CLOUDFLARE_API_TOKEN")
        for key in supported_keys:
            with self.subTest(key=key):
                with patch.dict(os.environ, {key: "test-key"}, clear=True):
                    self.assertTrue(has_configured_provider_key())

    def test_cloudflare_provider_uses_account_scoped_workers_ai_endpoint(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "cloudflare",
            "CLOUDFLARE_API_TOKEN": "test-cloudflare-token",
            "CLOUDFLARE_ACCOUNT_ID": "0123456789abcdef0123456789abcdef",
            "HNBGU_CLOUDFLARE_MODELS": "@cf/meta/llama-3.1-8b-instruct",
        })
        session = FakeSession([
            FakeResponse(200, {"choices": [{"message": {"content": "cloudflare response"}}]}),
        ])
        result = chat_completion([{"role": "user", "content": "test"}], session=session)
        self.assertEqual(result["_campusone_ai_provider"], "cloudflare")
        self.assertEqual(session.posted_models[0][0], "https://api.cloudflare.com/client/v4/accounts/0123456789abcdef0123456789abcdef/ai/v1/chat/completions")

    def test_cloudflare_quota_failure_skips_remaining_models_and_falls_back(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "cloudflare,groq",
            "CLOUDFLARE_API_TOKEN": "test-cloudflare-token",
            "CLOUDFLARE_ACCOUNT_ID": "0123456789abcdef0123456789abcdef",
            "GROQ_API_KEY": "test-groq",
            "HNBGU_CLOUDFLARE_MODELS": "@cf/meta/llama-3.1-8b-instruct,@cf/openai/gpt-oss-20b",
            "HNBGU_GROQ_MODELS": "backup-model",
        })
        session = FakeSession([
            FakeResponse(429, text="rate limit"),
            FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]}),
        ])
        result = chat_completion([{"role": "user", "content": "test"}], session=session)
        self.assertEqual(result["_campusone_ai_provider"], "groq")
        self.assertEqual(len(session.posted_models), 2)

    def test_cloudflare_missing_account_id_is_skipped(self):
        with patch.dict(os.environ, {
            "HNBGU_AI_PROVIDER_ORDER": "cloudflare",
            "CLOUDFLARE_API_TOKEN": "test-token",
        }, clear=True):
            with self.assertRaisesRegex(RuntimeError, "CLOUDFLARE_ACCOUNT_ID"):
                chat_completion([{"role": "user", "content": "test"}], session=FakeSession([]))

    def test_retired_provider_keys_do_not_enable_ai_fallback(self):
        retired_keys = ("GEMINI_API_KEY", "CEREBRAS_API_KEY", "TOGETHER_API_KEY", "FIREWORKS_API_KEY", "MISTRAL_API_KEY")
        for key in retired_keys:
            with self.subTest(key=key):
                with patch.dict(os.environ, {key: "test-key"}, clear=True):
                    self.assertFalse(has_configured_provider_key())

    def test_no_keys_fails_with_actionable_message(self):
        with patch.dict(os.environ, {"HNBGU_AI_PROVIDER_ORDER": "groq"}, clear=True):
            with self.assertRaisesRegex(RuntimeError, "No AI provider key"):
                chat_completion([{"role": "user", "content": "test"}], session=FakeSession([]))


    def test_cloudflare_defaults_use_supported_models_and_chat_completions_endpoint(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "cloudflare",
            "CLOUDFLARE_API_TOKEN": "test-cloudflare",
            "CLOUDFLARE_ACCOUNT_ID": "test-account",
        })
        session = FakeSession([
            FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]})
        ])
        result = chat_completion(
            [{"role": "user", "content": "test"}],
            response_format={"type": "json_object"},
            session=session,
        )
        self.assertEqual(session.posted_models, [
            ("https://api.cloudflare.com/client/v4/accounts/test-account/ai/v1/chat/completions",
             "@cf/meta/llama-3.1-8b-instruct-fast")
        ])
        self.assertEqual(result["_campusone_ai_provider"], "cloudflare")
        self.assertEqual(result["_campusone_ai_model"], "@cf/meta/llama-3.1-8b-instruct-fast")



if __name__ == "__main__":
    unittest.main()


    def test_not_found_model_is_cached_and_skipped_on_later_pdf_calls(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "groq",
            "GROQ_API_KEY": "test-groq",
            "HNBGU_GROQ_MODELS": "retired-model,working-model",
        })
        first_session = FakeSession([
            FakeResponse(404, text='{"error":{"code":"model_not_found"}}'),
            FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]}),
        ])
        first = chat_completion(
            [{"role": "user", "content": "first document"}],
            session=first_session,
        )
        self.assertEqual(first["_campusone_ai_model"], "working-model")
        self.assertIn("retired-model", _RETIRED_MODELS["groq"])

        second_session = FakeSession([
            FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]}),
        ])
        second = chat_completion(
            [{"role": "user", "content": "second document"}],
            session=second_session,
        )
        self.assertEqual(second["_campusone_ai_model"], "working-model")
        self.assertEqual([model for _, model in second_session.posted_models], ["working-model"])


    def test_provider_429_is_cached_for_remaining_documents_in_monitor_run(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "groq,openrouter",
            "GROQ_API_KEY": "test-groq",
            "OPENROUTER_API_KEY": "test-openrouter",
            "HNBGU_GROQ_MODELS": "groq-model-a,groq-model-b",
            "HNBGU_OPENROUTER_MODELS": "openrouter/free",
        })
        first_session = FakeSession([
            FakeResponse(429, text="first Groq model rate limited"),
            FakeResponse(429, text="alternate Groq model rate limited"),
            FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]}),
        ])
        first = chat_completion(
            [{"role": "user", "content": "first document"}],
            session=first_session,
        )
        self.assertEqual(first["_campusone_ai_provider"], "openrouter")
        self.assertEqual(_PROVIDER_COOLDOWNS["groq"], "HTTP_429")
        self.assertEqual(
            [model for _, model in first_session.posted_models],
            ["groq-model-a", "groq-model-b", "openrouter/free"],
        )

        second_session = FakeSession([
            FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]}),
        ])
        second = chat_completion(
            [{"role": "user", "content": "second document"}],
            session=second_session,
        )
        self.assertEqual(second["_campusone_ai_provider"], "openrouter")
        self.assertEqual(
            [model for _, model in second_session.posted_models],
            ["openrouter/free"],
        )


    def test_groq_429_tries_one_alternate_model_before_provider_cooldown(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "groq,openrouter",
            "GROQ_API_KEY": "test-groq",
            "OPENROUTER_API_KEY": "test-openrouter",
            "HNBGU_GROQ_MODELS": "groq-model-a,groq-model-b",
            "HNBGU_OPENROUTER_MODELS": "openrouter-model",
        })
        session = FakeSession([
            FakeResponse(429, text="model rate limit"),
            FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]}),
        ])
        result = chat_completion([{"role": "user", "content": "test"}], session=session)
        self.assertEqual(result["_campusone_ai_provider"], "groq")
        self.assertEqual([model for _, model in session.posted_models],
                         ["groq-model-a", "groq-model-b"])
        self.assertNotIn("groq", _PROVIDER_COOLDOWNS)


    def test_openrouter_free_alias_429_falls_through_to_direct_free_model(self):
        os.environ.update({
            "HNBGU_AI_PROVIDER_ORDER": "openrouter",
            "OPENROUTER_API_KEY": "test-openrouter",
        })
        session = FakeSession(
            [
                FakeResponse(429, text="free router rate limit"),
                FakeResponse(200, {"choices": [{"message": {"content": "{}"}}]}),
            ],
            {"data": [
                {"id": "vendor/paid-model"},
                {"id": "vendor/free-model:free"},
            ]},
        )
        result = chat_completion([{"role": "user", "content": "test"}], session=session)
        self.assertEqual(
            [model for _, model in session.posted_models],
            ["openrouter/free", "vendor/free-model:free"],
        )
        self.assertEqual(result["_campusone_ai_provider"], "openrouter")
        self.assertNotIn("openrouter", _PROVIDER_COOLDOWNS)
