"""One development world per submission and one withheld evaluation per trial."""

import hashlib
import itertools
import json
from pathlib import Path
import subprocess
from .registry import ROOT, load_task
from .episode import frames, inspect, play


def revision():
    try:
        return subprocess.check_output(
            ["git", "rev-parse", "HEAD"], cwd=ROOT, stderr=subprocess.DEVNULL, text=True
        ).strip()
    except (OSError, subprocess.CalledProcessError):
        return None


def save(path, obj):
    path.write_text(json.dumps(obj, indent=2), encoding="utf8")


def distance(left, right):
    """Normalized Levenshtein on discrete actions plus aligned positional error."""

    def actions(path):
        return [
            (f["action"], f["obs"]["position"]) for f in frames(path) if "action" in f
        ]

    def token(a):
        return (
            round(a.get("yaw", 0) / 15) % 24,
            round(a.get("pitch", 0) / 15),
            round(a.get("forward", 0) * 2),
            a.get("attack"),
            a.get("jump"),
            a.get("stop"),
        )

    results = [json.loads((Path(d) / "result.json").read_text()) for d in (left, right)]
    if any(
        results[0].get(k) != results[1].get(k) for k in ("snapshot", "initial_frame")
    ):
        return {"comparison": "world mismatch"}
    a, b = actions(left), actions(right)
    row = list(range(len(b) + 1))
    targets = [token(y) for y, _ in b]
    for i, (x, _) in enumerate(a, 1):
        r = [i]
        key = token(x)
        for j, y in enumerate(targets, 1):
            r.append(min(row[j] + 1, r[-1] + 1, row[j - 1] + int(key != y)))
        row = r
    n = min(len(a), len(b))
    mse = (
        sum(sum((s - t) ** 2 for s, t in zip(x, y)) for (_, x), (_, y) in zip(a, b)) / n
        if n
        else None
    )
    return {
        "action_edit": row[-1] / max(1, len(a), len(b)),
        "aligned_ticks": n,
        "position_rmse_blocks": mse**0.5 if n else None,
    }


def feedback(folder, entry, task=None):
    task = task or load_task()
    entry = {k: v for k, v in entry.items() if k not in ("snapshot", "initial_frame")}
    data = {
        "previous_code": (folder / "policy.js").read_text(encoding="utf8"),
        "result": entry,
    }
    if "error" in entry:
        return data
    t = next((n for n, event in entry["events"] if "wall" in event), entry["ticks"])
    frame = inspect(folder / "dev", t)
    flat = itertools.chain.from_iterable(
        row for layer in frame.pop("cube_yzx") for row in layer
    )
    frame["cube_yzx_runs"] = [[k, len(list(g))] for k, g in itertools.groupby(flat)]
    data["debug"] = frame
    data["format"] = (
        "Debug cube includes occluded cells. 17^3 palette indices, x fastest then z then y from origin, runs [index,count]. Timeline samples [tick,position,yaw,pitch,wall,"
        + task.evaluator.SAMPLE_LABEL
        + ",action]."
    )
    data["samples"] = []
    for f in frames(folder / "dev"):
        o = f["obs"]
        if (
            o["tick"] % 20 == 0
            or abs(o["tick"] - t) <= 4
            or any(o["tick"] == n for n, _ in entry["events"])
        ):
            data["samples"].append(
                [
                    o["tick"],
                    o["position"],
                    o["yaw"],
                    o["pitch"],
                    o["wall"],
                    task.evaluator.sample(o),
                    f.get("action"),
                ]
            )
    return data


def trial(
    root,
    dev,
    holdout,
    attempts,
    source=None,
    *,
    model=None,
    task=None,
    skills="none",
    advice="disabled",
):
    task = task or load_task()
    if skills not in ("none", "atomic") or advice not in ("disabled", "enabled"):
        raise ValueError("Unknown assistance setting")
    library = ROOT / "harness/skills"
    helpers = (
        (library / "atomic.js").read_text(encoding="utf8") if skills == "atomic" else ""
    )
    tips = (
        (library / "ADVICE.md").read_text(encoding="utf8")
        if advice == "enabled"
        else ""
    )
    instructions = task.instructions
    if helpers:
        instructions += (
            "\nAlready provided in the JS context. Do not redeclare:\n" + helpers
        )
    if tips:
        instructions += "\nAdvice:\n" + tips
    root = Path(root)
    if not 1 <= attempts <= task.max_attempts or dev == holdout:
        raise ValueError(
            f"Choose 1..{task.max_attempts} submissions and distinct seeds"
        )
    if (source is None) == (model is None):
        raise ValueError("Choose exactly one local policy or model")
    root.mkdir(parents=True, exist_ok=False)
    report = {"attempts": [], "status": "running"}
    save(
        root / "manifest.json",
        dict(
            run_id=root.name,
            dev=dev,
            holdout=holdout,
            **task.metadata(),
            game="26.3",
            harness_commit=revision(),
            attempts=attempts if model else 1,
            provider=model.provider if model else "local",
            model=model.model if model else None,
            skills=skills,
            advice=advice,
            skills_sha256=hashlib.sha256(helpers.encode()).hexdigest()
            if helpers
            else None,
            advice_sha256=hashlib.sha256(tips.encode()).hexdigest() if tips else None,
        ),
    )
    prev = None
    for i in range(1, attempts + 1):
        if model is not None:
            code, meta = model.generate(
                feedback(prev, report["attempts"][-1], task) if prev else None,
                instructions=instructions,
            )
        else:
            code, meta = source.read_text(encoding="utf8"), {"model": "local"}
        folder = root / str(i)
        folder.mkdir()
        (folder / "policy.js").write_bytes(code.encode())
        save(folder / "model.json", meta)
        entry = {"attempt": i, "sha256": hashlib.sha256(code.encode()).hexdigest()}
        report["attempts"].append(entry)
        save(root / "report.json", report)
        entry.update(play(code, dev, folder / "dev", task=task, helpers=helpers))
        if prev and all((d / "dev/trace.jsonl.gz").exists() for d in (prev, folder)):
            entry.update(distance(prev / "dev", folder / "dev"))
        save(root / "report.json", report)
        print(json.dumps(entry), flush=True)
        prev = folder
        if source is not None:
            break
    selected = max(report["attempts"], key=lambda e: (e["score"], e["attempt"]))
    report["selected"] = selected["attempt"]
    report["development_best"] = selected["score"]
    report["development_last"] = report["attempts"][-1]["score"]
    code = (root / str(selected["attempt"]) / "policy.js").read_bytes().decode()
    if hashlib.sha256(code.encode()).hexdigest() != selected["sha256"]:
        raise RuntimeError("Policy changed after submission")
    report["holdout"] = play(
        code, holdout, root / "holdout", task=task, helpers=helpers
    )
    report.update(status="finished", score=report["holdout"]["score"])
    save(root / "report.json", report)
    print("Holdout", report["holdout"], flush=True)
    return report
