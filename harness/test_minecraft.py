"""Opt in to a real Minecraft server with CLEVERMAN_INTEGRATION=1."""

import os
from pathlib import Path
import tempfile
import unittest

from .episode import frames, play
from .runtime import ROOT, prepare


@unittest.skipUnless(os.getenv("CLEVERMAN_INTEGRATION") == "1", "requires Minecraft")
class MinecraftSmokeTest(unittest.TestCase):
    def test_scout_breaks_wool(self):
        prepare()
        code = (ROOT / "policies/baselines/scout.js").read_text(encoding="utf8")
        with tempfile.TemporaryDirectory() as tmp:
            episode = Path(tmp) / "scout"
            try:
                result = play(code, 7, episode)
                self.assertEqual(result["score"], 1, result)
                self.assertEqual(result["reason"], "success")
                ticks = []
                for frame in frames(episode):
                    ticks.append(frame["obs"]["tick"])
                self.assertEqual(ticks, list(range(result["ticks"] + 1)))
                self.assertEqual(frame["end"], result["reason"])
            except Exception:
                log = episode / "server.log"
                if log.exists():
                    print(log.read_text(encoding="utf8", errors="replace")[-4000:])
                raise
