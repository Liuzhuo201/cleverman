"""Opt in to a real Minecraft server with CLEVERMAN_INTEGRATION=1."""

import os
import json
from pathlib import Path
import tempfile
import unittest

from .episode import frames, play
from .registry import load_task
from .runtime import ROOT, prepare


@unittest.skipUnless(os.getenv("CLEVERMAN_INTEGRATION") == "1", "requires Minecraft")
class MinecraftSmokeTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        prepare()

    def test_scout_breaks_wool(self):
        code = (ROOT / "policies/baselines/scout.js").read_text(encoding="utf8")
        with tempfile.TemporaryDirectory() as tmp:
            episode = Path(tmp) / "scout"
            try:
                result = play(code, 7, episode)
                self.assertGreater(result["score"], 0, result)
                self.assertEqual(
                    result["score"],
                    load_task().evaluator.score(
                        "success", result["ticks"], load_task().max_ticks
                    ),
                )
                self.assertEqual(result["reason"], "success")
                ticks = []
                actions = []
                for frame in frames(episode):
                    ticks.append(frame["obs"]["tick"])
                    if "action" in frame:
                        actions.append(frame["action"])
                    if ticks[-1] == 0:
                        start = frame["obs"]["position"]
                        self.assertNotIn("wool", frame["obs"])
                    if "wool" in frame["obs"]:
                        target = frame["obs"]["wool"]
                self.assertEqual(ticks, list(range(result["ticks"] + 1)))
                self.assertEqual(frame["end"], result["reason"])
                self.assertEqual(frame["score"], result["score"])
                self.assertGreater(abs(target[0] + 0.5 - start[0]), 30)
                self.assertGreater(target[1] - start[1], 12)
                # The unmarked variant should admit exactly this sequence of moves.
                # This is a geometry check, not an autonomous policy evaluation.
                episode = Path(tmp) / "unmarked"
                replay = (
                    "const actions="
                    + json.dumps(actions, separators=(",", ":"))
                    + ";function act(o){return actions[o.tick]||{stop:true}}"
                )
                other = play(replay, 7, episode, task=load_task(scenario="unmarked"))
                self.assertNotEqual(other["snapshot"], result["snapshot"])
                self.assertEqual(other["score"], result["score"], other)
                initial = next(frames(episode))
                self.assertFalse(
                    any("coarse_dirt" in p["state"] for p in initial["palette"])
                )
            except Exception:
                log = episode / "server.log"
                if log.exists():
                    print(log.read_text(encoding="utf8", errors="replace")[-4000:])
                raise

    def test_terrain_is_protected(self):
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp) / "attack"
            code = "function act(){return {pitch:90,attack:true}}"
            result = play(code, 42, folder, limit=40)
            self.assertEqual((result["reason"], result["score"]), ("timeout", 0))
            trace = list(frames(folder))
            self.assertEqual(len(trace), 41)
            self.assertIn("aim", trace[1]["obs"])
            for frame in trace[:-1]:
                self.assertTrue(frame["requested"]["attack"])
                self.assertFalse(frame["action"]["attack"])
            self.assertEqual(trace[-1]["obs"]["position"], trace[0]["obs"]["position"])

    def test_fall(self):
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp) / "fall"
            code = """let start;
            function act(o){
              start ??= o.position[0];
              return {yaw:90,forward:o.position[0]>start-4 ? 1 : 0,jump:o.wall && o.ground};
            }"""
            result = play(code, 42, folder, limit=100)
            self.assertEqual((result["reason"], result["score"]), ("bounds", 0))
            trace = list(frames(folder))
            self.assertLess(
                trace[-1]["obs"]["position"][1], trace[0]["obs"]["position"][1] - 6
            )
