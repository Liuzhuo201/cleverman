import gzip
import json
import math
from pathlib import Path
import tempfile
import unittest
from unittest.mock import Mock, patch

from harness.episode import (
    inspect,
    worker,
    exchange,
    PolicyError,
    validate,
)
from harness.registry import load_task
from harness.trial import trial, distance, feedback
from harness.__main__ import run_path


class PilotTests(unittest.TestCase):
    def test_time_score(self):
        task = load_task()
        LIMIT = task.max_ticks

        def score(reason, tick):
            return task.evaluator.score(reason, tick, LIMIT)

        values = [score("success", tick) for tick in range(LIMIT + 1)]
        self.assertTrue(all(a > b for a, b in zip(values, values[1:])))
        self.assertEqual(values[0], 100)
        self.assertEqual(values[LIMIT // 2], 50)
        self.assertEqual(values[-1], 0)
        self.assertEqual(score("success", LIMIT + 1), 0)
        for reason in (
            "timeout",
            "bounds",
            "policy_error",
            "death",
            "stop",
            "target_loss",
        ):
            self.assertEqual(score(reason, 1), 0)

    def test_speed_revision(self):
        def evaluate(code, seed, folder, *, task, helpers):
            folder.mkdir()
            points = {"slow": 30, "fast": 75, "last": 60}[code]
            return dict(score=points, reason="success", ticks=1200 - 12 * points)

        with (
            patch("harness.trial.play", side_effect=evaluate) as play,
            patch("harness.trial.feedback", return_value={}),
        ):
            model = Mock(provider="test", model="fixture")
            model.generate.side_effect = [(c, {}) for c in ("slow", "fast", "last")]
            report = trial(self.root / "speed", 42, 7, 3, model=model)
            self.assertEqual(report["selected"], 2)
            self.assertEqual(report["development_last"], 60)
            self.assertEqual(play.call_args.args[:2], ("fast", 7))

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)

    def test_run_paths(self):
        with patch("harness.__main__.ROOT", self.root):
            base = self.root / "runs"
            first = run_path(None, "scout")
            self.assertEqual(first.parent, base)
            self.assertRegex(first.name, r"^\d{8}T\d{6}Z-[0-9a-f]{8}-scout$")
            self.assertNotEqual(first, run_path(base, "scout"))
            self.assertTrue(run_path(base / "demo", "scout").name.endswith("-demo"))
            self.assertEqual(run_path(self.root / "custom", "x"), self.root / "custom")

    def test_control_limits(self):
        o = {"yaw": 5, "pitch": 1}
        self.assertEqual(validate({}, o)["yaw"], 5)
        for a in (
            {"yaw": math.nan},
            {"forward": True},
            {"attack": 1},
            {"pitch": 91},
            {"command": "op"},
            None,
        ):
            with self.assertRaises(PolicyError):
                validate(a, o)

    def test_js_isolated_state_and_time(self):
        with worker(
            "let n=0; function act(){return {yaw:++n,attack:typeof require==='function'}}",
            self.root,
        ) as p:
            self.assertEqual(exchange(p, {}), {"yaw": 1, "attack": False})
            self.assertEqual(exchange(p, {})["yaw"], 2)
        with self.assertRaises(PolicyError):
            with worker("function act(){while(true){}}", self.root) as p:
                exchange(p, {})

    def test_trace(self):
        folder = self.root / "dev"
        folder.mkdir()
        (self.root / "policy.js").write_text("source")
        (folder / "result.json").write_text("{}")
        with gzip.open(folder / "trace.jsonl.gz", "wt") as f:
            for i in range(2):
                o = dict(tick=i, position=[-0.25, 2, 0], yaw=0, pitch=0, wall=False)
                cells = (
                    [[-1, 2, 0, 1]]
                    if i
                    else [
                        [x, y, z, 0]
                        for x in range(-9, 8)
                        for y in range(-6, 11)
                        for z in range(-8, 9)
                    ]
                )
                f.write(
                    json.dumps(
                        dict(
                            obs=o,
                            cells=cells,
                            palette=[] if i else ["air", "stone"],
                            action={},
                        )
                    )
                    + "\n"
                )
        self.assertEqual(inspect(folder, 1, 0)["cube_yzx"], [[[1]]])
        data = feedback(self.root, {"ticks": 1, "events": []})
        self.assertEqual(sum(n for _, n in data["debug"]["cube_yzx_runs"]), 4913)
        self.assertEqual(distance(folder, folder)["action_edit"], 0)

    def test_budget_and_holdout(self):
        def evaluate(code, seed, folder, *, task, helpers):
            folder.mkdir()
            return dict(score=int(seed == 7), error="example")

        model = Mock(provider="test", model="fixture")
        model.generate.return_value = ("policy", {})
        with patch("harness.trial.play", side_effect=evaluate) as play:
            report = trial(self.root / "run", 42, 7, 5, model=model)
            self.assertEqual(model.generate.call_count, 5)
            self.assertIsNone(model.generate.call_args_list[0].args[0])
            self.assertEqual(
                model.generate.call_args.args[0]["previous_code"], "policy"
            )
            self.assertEqual([c.args[1] for c in play.call_args_list], [42] * 5 + [7])
            self.assertEqual(report["score"], 1)
        with self.assertRaises(ValueError):
            trial(self.root / "bad", 42, 7, 6, model=model)
        with self.assertRaises(ValueError):
            trial(self.root / "leak", 42, 42, 2, model=model)


if __name__ == "__main__":
    unittest.main()
