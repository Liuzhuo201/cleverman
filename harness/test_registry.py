"""Check task discovery and configuration without Java, API keys or network."""

import io
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch, Mock

import tasks
from .__main__ import main
from .episode import exchange, worker
from .registry import load_task, ROOT
from .runtime import snapshot
from .trial import trial


class RegistryTest(unittest.TestCase):
    def setUp(self):
        self.root = Path(self.enterContext(tempfile.TemporaryDirectory()))

    def cli(self, *args):
        with (
            patch("sys.argv", ["harness", *args]),
            patch("sys.stdout", new_callable=io.StringIO) as output,
        ):
            main()
            return output.getvalue()

    def test_cli_description_and_selection(self):
        with (
            patch("harness.__main__.prepare") as prepare,
            patch("harness.model._read_env") as read,
        ):
            self.assertIn("find_red_wool", self.cli("tasks"))
            marked = json.loads(self.cli("describe", "find_red_wool"))
            other = json.loads(
                self.cli("describe", "find_red_wool", "--scenario", "unmarked")
            )
            self.assertEqual(marked["scenario"], "ridge")
            self.assertEqual(marked["baseline"], "scout.js")
            self.assertIsNone(other["baseline"])
            self.assertNotIn("coarse_dirt", other["instructions"])
            for args in [
                ["--task", "../outside"],
                ["--scenario", "unknown"],
                ["--scenario", "unmarked"],
                ["--model", "unused"],
                ["--advice", "enabled"],
                ["--dev", "7"],
            ]:
                with (
                    patch("sys.stderr", new_callable=io.StringIO),
                    self.assertRaises(SystemExit),
                ):
                    self.cli("run", *args)
            prepare.assert_not_called()
            read.assert_not_called()
        self.assertNotEqual(
            snapshot(42, load_task()), snapshot(42, load_task(scenario="unmarked"))
        )

    def test_discover_another_task(self):
        folder = self.root / "tasks" / "fixture"
        folder.mkdir(parents=True)
        (folder / "__init__.py").touch()
        (folder / "task.yaml").write_text("""id: fixture
name: Fixture
version: 3
adapter: bench.TestTask
difficulty: easy
spawn_mobs: true
max_ticks: 75
max_attempts: 2
scoring: fixture-v1
default_scenario: quiet
scenarios:
  quiet:
    version: 2
    description: Wait.
""")
        (folder / "INSTRUCTIONS.md").write_text("{scenario} Limit {ticks}.")
        (folder / "evaluator.py").write_text("""SAMPLE_LABEL = 'state'
def score(reason,tick,limit): return 17
def milestones(obs): return []
def sample(obs): return None
""")
        with (
            patch("harness.registry.ROOT", self.root),
            patch.object(tasks, "__path__", [str(folder.parent)]),
        ):
            self.assertIn("fixture v3", self.cli("tasks"))
            task = load_task("fixture")
            self.assertEqual(task.instructions, "Wait. Limit 75.")
            self.assertEqual(task.evaluator.score("success", 0, 75), 17)
            with self.assertRaises(ValueError):
                trial(self.root / "trial", 1, 2, 3, task=task, model=Mock())
            with (
                patch("harness.__main__.prepare") as prepare,
                patch("harness.__main__.trial") as run,
            ):
                self.cli("run", "--task", "fixture", "--policy", "example.js")
                prepare.assert_called_once_with(task)
                self.assertEqual(run.call_args.args[3], 2)
                self.assertEqual(run.call_args.kwargs["task"], task)

    def test_model_override_and_assistance(self):
        with (
            patch("harness.__main__.prepare"),
            patch("harness.model._read_env", return_value={}),
            patch.dict(
                "os.environ",
                {
                    "OPENAI_BASE_URL": "https://fixture.test/v1",
                    "OPENAI_API_KEY": "unused",
                },
            ),
            patch("harness.__main__.trial") as run,
        ):
            self.cli(
                "run",
                "--openai",
                "--model",
                "example",
                "--scenario",
                "unmarked",
                "--skills",
                "atomic",
                "--advice",
                "enabled",
            )
            self.assertEqual(run.call_args.kwargs["model"].model, "example")
            task = run.call_args.kwargs["task"]
            self.assertEqual(task.scenario, "unmarked")
        model = Mock(provider="openai", model="example")
        model.generate.return_value = ("function act(){return {stop:true}}", {})
        with patch(
            "harness.trial.play", return_value=dict(score=0, reason="stop")
        ) as play:
            trial(
                self.root / "trial",
                42,
                7,
                1,
                model=model,
                task=task,
                skills="atomic",
                advice="enabled",
            )
            prompt = model.generate.call_args.kwargs["instructions"]
            self.assertIn(task.instructions, prompt)
            self.assertIn("skills.lookAt", prompt)
            self.assertIn("Advice:", prompt)
            self.assertEqual(play.call_count, 2)
            for call in play.call_args_list:
                self.assertEqual(call.kwargs["task"], task)
                self.assertIn("skills.lookAt", call.kwargs["helpers"])
        manifest = json.loads((self.root / "trial/manifest.json").read_text())
        self.assertEqual(manifest["scenario"], "unmarked")
        self.assertEqual(manifest["model"], "example")
        self.assertEqual(len(manifest["skills_sha256"]), 64)

    def test_atomic_skills(self):
        helpers = (ROOT / "harness/skills/atomic.js").read_text()
        code = """function act(o){return [skills.lookAt([0,0,0],[1,0,0]).yaw,
            skills.offset([257,10,8],[256,11,8]),skills.ray(o,0,45),skills.ray(o,0,60)]}"""
        ray = [0, 45, [1, 2, 3], "stone"]
        with worker(code, self.root, helpers) as process:
            self.assertEqual(
                exchange(process, {"rays": [ray]}), [-90, [1, -1, 0], ray, None]
            )
        with worker("function act(){return typeof skills}", self.root) as process:
            self.assertEqual(exchange(process, {}), "undefined")
