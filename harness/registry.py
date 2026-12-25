"""Discover trusted task modules from the repository. Never import a CLI path."""

from dataclasses import dataclass
from importlib import import_module
from pathlib import Path
import re
from types import ModuleType

import yaml

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_TASK = "find_red_wool"
ID = re.compile(r"[a-z][a-z0-9_]*")


@dataclass(frozen=True)
class Task:
    id: str
    name: str
    version: int
    adapter: str
    difficulty: str
    spawn_mobs: bool
    max_ticks: int
    max_attempts: int
    scoring: str
    scenario: str
    scenarios: tuple[str, ...]
    scenario_version: int
    baseline: Path | None
    instructions: str
    evaluator: ModuleType

    @property
    def directory(self):
        return ROOT / "tasks" / self.id

    @property
    def key(self):
        return f"{self.id}-v{self.version}-{self.scenario}-v{self.scenario_version}"

    def metadata(self):
        return dict(
            task=self.id,
            task_version=self.version,
            scenario=self.scenario,
            scenario_version=self.scenario_version,
            ticks=self.max_ticks,
            scoring=self.scoring,
            difficulty=self.difficulty,
            spawn_mobs=self.spawn_mobs,
        )


def catalog():
    return {
        p.parent.name: p
        for p in sorted((ROOT / "tasks").glob("*/task.yaml"))
        if ID.fullmatch(p.parent.name)
    }


def load_task(name=DEFAULT_TASK, scenario=None):
    path = catalog().get(name)
    if path is None:
        raise ValueError(f"Unknown task {name!r}. Run python -m harness tasks.")
    try:
        cfg = yaml.safe_load(path.read_text(encoding="utf8"))
        if not isinstance(cfg, dict) or not isinstance(cfg["scenarios"], dict):
            raise ValueError("Expected mappings for the task and its scenarios")
        if cfg["id"] != name:
            raise ValueError("id must match the task directory")
        default = cfg["default_scenario"]
        scenarios = cfg["scenarios"]
        if default not in scenarios or not all(ID.fullmatch(k) for k in scenarios):
            raise ValueError("Invalid scenario names or default")
        scene = default if scenario is None else scenario
        if scene not in scenarios:
            raise ValueError(
                f"Unknown scenario {scene!r}. Choose from {', '.join(scenarios)}"
            )
        options = scenarios[scene]
        for value, upper in [
            (cfg["max_ticks"], 2900),
            (cfg["max_attempts"], 5),
            (cfg["version"], 9999),
            (options["version"], 9999),
        ]:
            if type(value) is not int or not 1 <= value <= upper:
                raise ValueError(
                    f"Expected an integer from 1 to {upper}, got {value!r}"
                )
        if (
            cfg["difficulty"] not in ("peaceful", "easy", "normal", "hard")
            or type(cfg["spawn_mobs"]) is not bool
        ):
            raise ValueError("Invalid world settings")
        if not isinstance(options, dict) or not isinstance(options["description"], str):
            raise ValueError("Scenario requires a description")
        if not re.fullmatch(r"bench\.[A-Za-z][A-Za-z0-9_]*", cfg["adapter"]):
            raise ValueError("Expected a Java adapter in package bench")
        baseline = options.get("baseline")
        if baseline:
            if Path(baseline).name != baseline or not baseline.endswith(".js"):
                raise ValueError("Use a baseline filename")
            baseline = ROOT / "policies/baselines" / baseline
            if not baseline.is_file():
                raise ValueError(f"Missing baseline {baseline}")
        instructions = (
            (path.parent / "INSTRUCTIONS.md")
            .read_text(encoding="utf8")
            .format(ticks=cfg["max_ticks"], scenario=options["description"])
            .strip()
        )
        evaluator = import_module(f"tasks.{name}.evaluator")
        if not all(
            callable(getattr(evaluator, k, None))
            for k in ("score", "milestones", "sample")
        ) or not isinstance(getattr(evaluator, "SAMPLE_LABEL", None), str):
            raise ValueError("Missing evaluator hooks")
        return Task(
            name,
            cfg["name"],
            cfg["version"],
            cfg["adapter"],
            cfg["difficulty"],
            cfg["spawn_mobs"],
            cfg["max_ticks"],
            cfg["max_attempts"],
            cfg["scoring"],
            scene,
            tuple(scenarios),
            options["version"],
            baseline,
            instructions,
            evaluator,
        )
    except (KeyError, TypeError, ValueError, ImportError, OSError, yaml.YAMLError) as e:
        raise ValueError(f"{path}: {e}") from e
