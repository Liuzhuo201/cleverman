import io
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from .__main__ import main
from .model import PolicyModel, PROMPT
from .runtime import ROOT


class ModelTests(unittest.TestCase):
    def setUp(self):
        self.root = Path(self.enterContext(tempfile.TemporaryDirectory()))
        self.enterContext(patch("harness.model.ROOT", self.root))
        self.enterContext(patch.dict(os.environ, {}, clear=True))
        self.post = self.enterContext(patch("harness.model.requests.post"))
        self.env = self.root / ".env"

    def test_example_configures_both_apis(self):
        example = (ROOT / "env.example").read_text(encoding="utf8")
        self.env.write_text(
            example.replace("OPENAI_API_KEY=\n", "OPENAI_API_KEY=first\n").replace(
                "ANTHROPIC_AUTH_TOKEN=\n", "ANTHROPIC_AUTH_TOKEN=second\n"
            ),
            encoding="utf-8-sig",
        )
        openai = PolicyModel.from_env("openai")
        anthropic = PolicyModel.from_env("anthropic")
        self.assertEqual(openai.endpoint, "https://api.openai.com/v1/chat/completions")
        self.assertEqual(anthropic.endpoint, "https://api.anthropic.com/v1/messages")
        self.assertEqual(openai.headers, {"Authorization": "Bearer first"})
        self.assertEqual(anthropic.headers["Authorization"], "Bearer second")

    def test_credentials_are_scoped_to_the_selected_api(self):
        os.environ.update(
            OPENAI_BASE_URL="https://first.test/v1",
            ANTHROPIC_BASE_URL="https://second.test",
            ANTHROPIC_AUTH_TOKEN="token",
        )
        with self.assertRaisesRegex(ValueError, "OPENAI_API_KEY"):
            PolicyModel.from_env("openai")
        os.environ.update(OPENAI_API_KEY="first", ANTHROPIC_API_KEY="second")
        with self.assertRaisesRegex(ValueError, "exactly one"):
            PolicyModel.from_env("anthropic")
        self.assertEqual(PolicyModel.from_env("openai").model, "gpt-4.1-mini")

    def test_openai_request(self):
        self.env.write_text(
            "OPENAI_BASE_URL='https://example.test/gateway/v1/'\nOPENAI_API_KEY=file\n"
        )
        os.environ.update(OPENAI_API_KEY="shell", OPENAI_MODEL="custom")
        self.post.return_value.json.return_value = {
            "choices": [{"message": {"content": '{"code":"policy"}'}}],
            "model": "custom-1",
            "usage": {"total_tokens": 9},
        }
        code, meta = PolicyModel.from_env("openai").generate()
        self.assertEqual(code, "policy")
        self.assertEqual(
            meta,
            {"provider": "openai", "model": "custom-1", "usage": {"total_tokens": 9}},
        )
        args, kwargs = self.post.call_args
        self.assertEqual(args[0], "https://example.test/gateway/v1/chat/completions")
        self.assertEqual(kwargs["headers"], {"Authorization": "Bearer shell"})
        self.assertFalse(kwargs["allow_redirects"])
        payload = kwargs["json"]
        self.assertEqual(payload["model"], "custom")
        self.assertEqual(payload["messages"][0], {"role": "system", "content": PROMPT})
        self.assertEqual(payload["messages"][1]["role"], "user")
        self.assertEqual(payload["response_format"], {"type": "json_object"})
        self.assertNotIn("thinking", payload)

    def test_anthropic_request_with_feedback(self):
        os.environ.update(
            ANTHROPIC_BASE_URL="https://example.test/anthropic/v1/",
            ANTHROPIC_API_KEY="key",
            ANTHROPIC_MODEL="custom",
        )
        self.post.return_value.json.return_value = {
            "content": [
                {"type": "thinking", "thinking": "ignored"},
                {"type": "text", "text": '{"code":'},
                {"type": "text", "text": '"revision"}'},
            ]
        }
        feedback = {"previous_code": "first", "result": {"score": 0}}
        code, meta = PolicyModel.from_env("anthropic").generate(feedback)
        self.assertEqual(code, "revision")
        self.assertEqual(
            meta, {"provider": "anthropic", "model": "custom", "usage": {}}
        )
        args, kwargs = self.post.call_args
        self.assertEqual(args[0], "https://example.test/anthropic/v1/messages")
        self.assertEqual(
            kwargs["headers"], {"x-api-key": "key", "anthropic-version": "2023-06-01"}
        )
        payload = kwargs["json"]
        self.assertEqual(payload["system"], PROMPT)
        self.assertEqual(payload["model"], "custom")
        self.assertNotIn("response_format", payload)
        (message,) = payload["messages"]
        self.assertEqual(message["role"], "user")
        self.assertIn(json.dumps(feedback), message["content"])

    def test_invalid_responses(self):
        os.environ.update(OPENAI_BASE_URL="https://example.test", OPENAI_API_KEY="key")
        model = PolicyModel.from_env("openai")
        for text in ("invalid", "{}", '{"code":""}', json.dumps({"code": "x" * 65537})):
            self.post.return_value.json.return_value = {
                "choices": [{"message": {"content": text}}]
            }
            with self.assertRaises(ValueError):
                model.generate()

    def test_run_selection(self):
        os.environ.update(
            OPENAI_BASE_URL="https://first.test/v1",
            OPENAI_API_KEY="first",
            ANTHROPIC_BASE_URL="https://second.test",
            ANTHROPIC_AUTH_TOKEN="second",
        )
        self.enterContext(patch("harness.__main__.prepare"))
        self.enterContext(patch("sys.stdout", new_callable=io.StringIO))
        run = self.enterContext(patch("harness.__main__.trial"))
        for provider in ("openai", "anthropic"):
            with patch("sys.argv", ["harness", "run", f"--{provider}"]):
                main()
            args, kwargs = run.call_args
            self.assertTrue(args[0].name.endswith("-" + provider))
            self.assertIsNone(args[4])
            self.assertEqual(kwargs["model"].provider, provider)
        with patch("harness.model._read_env") as read:
            for flags in ([], ["--policy", "mine.js"]):
                with patch("sys.argv", ["harness", "run", *flags]):
                    main()
                args, kwargs = run.call_args
                self.assertEqual(args[4].name, "mine.js" if flags else "scout.js")
                self.assertIsNone(kwargs["model"])
            read.assert_not_called()

    def test_invalid_selection_fails_before_setup(self):
        os.environ.update(
            ANTHROPIC_BASE_URL="https://example.test", ANTHROPIC_AUTH_TOKEN="token"
        )
        prepare = self.enterContext(patch("harness.__main__.prepare"))
        self.enterContext(patch("sys.stderr", new_callable=io.StringIO))
        for flags in (
            ["--openai"],
            ["--openai", "--anthropic"],
            ["--anthropic", "--policy", "mine.js"],
        ):
            with (
                patch("sys.argv", ["harness", "run", *flags]),
                self.assertRaises(SystemExit) as exc,
            ):
                main()
            self.assertEqual(exc.exception.code, 2)
        prepare.assert_not_called()
        self.post.assert_not_called()
