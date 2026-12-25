import contextlib
import gzip
import hashlib
import json
import math
import os
from pathlib import Path
import secrets
import socket
import subprocess
import sys
import tempfile
import time
from .registry import load_task
from .runtime import launch, ROOT, snapshot


class PolicyError(Exception):
    pass


def validate(a, obs):
    defaults = dict(
        yaw=obs["yaw"],
        pitch=obs["pitch"],
        forward=0,
        jump=False,
        attack=False,
        stop=False,
    )
    if type(a) is not dict or a.keys() - defaults.keys():
        raise PolicyError("expected object with only " + ", ".join(defaults))
    result = defaults | a
    for k, b in (("yaw", 360), ("pitch", 90), ("forward", 1)):
        if type(result[k]) not in (int, float) or not -b <= result[k] <= b:
            raise PolicyError(f"{k} must be a number in [-{b},{b}]")
    for k in ("attack", "jump", "stop"):
        if type(result[k]) is not bool:
            raise PolicyError(k + " must be boolean")
    if result.pop("stop"):
        return {"stop": True}
    return result


def exchange(proc, data):
    proc.stdin.write(json.dumps(data) + "\n")
    proc.stdin.flush()
    line = proc.stdout.readline(20000)
    if line.strip() == "ready":
        return
    if not line:
        raise PolicyError("policy process exited")
    obj = json.loads(line)
    if "error" in obj:
        raise PolicyError(obj["error"])
    try:
        return json.loads(obj["action"])
    except (ValueError, RecursionError) as e:
        raise PolicyError("invalid serialized action") from e


@contextlib.contextmanager
def worker(code, cwd, helpers=""):
    env = {
        k: v
        for k, v in os.environ.items()
        if k.upper()
        in {"SYSTEMROOT", "PATH", "USERPROFILE", "PYTHONUSERBASE", "TEMP", "TMP"}
    }
    p = subprocess.Popen(
        [
            sys.executable,
            "-E" if not os.getenv("PYTHONUSERBASE") else "-B",
            str(ROOT / "harness/worker.py"),
        ],
        cwd=cwd,
        env=env,
        text=True,
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        encoding="utf-8",
    )
    try:
        if len(code.encode()) > 65536:
            raise PolicyError("source exceeds 64 KiB")
        exchange(p, [helpers, code])
        yield p
    finally:
        p.kill()
        p.wait()
        p.stdin.close()
        p.stdout.close()


def play(code, seed, dest, limit=None, *, task=None, helpers=""):
    task = task or load_task()
    if limit is None:
        limit = task.max_ticks
    if not 1 <= limit <= task.max_ticks:
        raise ValueError("Invalid episode limit")
    dest = Path(dest)
    dest.mkdir(parents=True, exist_ok=False)
    result = {"score": 0, "ticks": 0, "reason": "policy_error", "events": []}
    try:
        with (
            tempfile.TemporaryDirectory() as tmp,
            worker(code, tmp, helpers) as p,
            socket.socket() as listener,
            (dest / "server.log").open("wb") as log,
            gzip.open(dest / "trace.jsonl.gz", "wt", encoding="utf8") as trace,
        ):
            listener.bind(("127.0.0.1", 0))
            listener.listen()
            listener.settimeout(1)
            token = secrets.token_hex(24)
            server = launch(
                Path(tmp), seed, listener.getsockname()[1], token, limit, log, task
            )
            deadline = time.monotonic() + 180
            try:
                while True:
                    if server.poll() is not None or time.monotonic() > deadline:
                        raise RuntimeError(
                            f"Minecraft startup failed, see {dest}/server.log"
                        )
                    try:
                        conn, _ = listener.accept()
                        break
                    except socket.timeout:
                        continue
                with conn, conn.makefile("rb") as stream:
                    conn.settimeout(60)
                    if stream.readline(100).strip() != token.encode():
                        raise RuntimeError("invalid server handshake")
                    stall = 0
                    seen = set()
                    while True:
                        raw = stream.readline(4 << 20)
                        if not raw or time.monotonic() > deadline:
                            raise RuntimeError(
                                f"Minecraft interrupted, see {dest}/server.log"
                            )
                        frame = json.loads(raw)
                        obs = frame["obs"]
                        t = obs["tick"]
                        result["ticks"] = t
                        if t == 0:
                            result["snapshot"] = hashlib.sha256(
                                snapshot(seed, task).read_bytes()
                            ).hexdigest()
                            result["initial_frame"] = hashlib.sha256(
                                json.dumps(frame, sort_keys=True).encode()
                            ).hexdigest()
                        for event in task.evaluator.milestones(obs):
                            if event not in seen:
                                seen.add(event)
                                result["events"].append([t, event])
                        if "end" not in frame:
                            try:
                                start = time.perf_counter()
                                request = exchange(p, obs)
                                frame["decision_ms"] = (
                                    time.perf_counter() - start
                                ) * 1000
                                frame["requested"] = request
                                action = validate(request, obs)
                                if "stop" in action:
                                    frame["end"] = "stop"
                            except (PolicyError, ValueError, BrokenPipeError) as exc:
                                result["error"] = str(exc)[:500]
                                action = {"stop": True}
                                frame["end"] = "policy_error"
                            frame["action"] = action
                            conn.sendall((json.dumps(action) + "\n").encode())
                            if not action.get("stop"):
                                frame["action"] = json.loads(stream.readline(4096))
                            stall = (
                                stall + 1
                                if obs["wall"] and action.get("forward")
                                else 0
                            )
                            if stall == 8:
                                result["events"].append([t, "wall contact for 8 ticks"])
                        if "end" in frame:
                            result.update(
                                reason=frame["end"],
                                score=task.evaluator.score(frame["end"], t, limit),
                            )
                            frame["score"] = result["score"]
                        trace.write(json.dumps(frame, separators=(",", ":")) + "\n")
                        if "end" in frame:
                            break
                if server.wait(timeout=45) != 0:
                    raise RuntimeError(f"Minecraft failed, see {dest}/server.log")
            finally:
                if server.poll() is None:
                    server.kill()
                    server.wait()
    except PolicyError as e:
        result["error"] = str(e)
    (dest / "result.json").write_text(json.dumps(result, indent=2))
    return result


def frames(folder):
    with gzip.open(Path(folder) / "trace.jsonl.gz", "rt") as f:
        for line in f:
            yield json.loads(line)


def inspect(folder, tick, radius=8):
    if not 0 <= radius <= 8:
        raise ValueError("radius must be 0..8")
    palette = []
    cells = {}
    for frame in frames(folder):
        obs = frame["obs"]
        palette.extend(frame.pop("palette"))
        if obs["tick"] % 100 == 0:
            cells.clear()
        for x, y, z, i in frame.pop("cells"):
            cells[x, y, z] = i
        if obs["tick"] == tick:

            def axis(n):
                v = math.floor(n)
                return range(v - radius, v + radius + 1)

            xs, ys, zs = map(axis, obs["position"])
            frame["origin"] = [xs.start, ys.start, zs.start]
            frame["palette"] = palette
            frame["cube_yzx"] = [[[cells[x, y, z] for x in xs] for z in zs] for y in ys]
            return frame
    raise ValueError("tick outside trace")
