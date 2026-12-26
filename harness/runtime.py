"""Compile the trusted Fabric adapter and launch disposable Minecraft servers."""

import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
from .registry import ROOT, load_task

BUILD = ROOT / "build" / "benchmark"
LIB = BUILD / "build/lib"
LAB = BUILD / "lab"


def mod(task):
    return BUILD / f"{task.id}.jar"


def prepare(task=None):
    BUILD.mkdir(parents=True, exist_ok=True)
    if not (LIB / "gametest.jar").exists() or not list(LAB.glob("fabric-carpet*.jar")):
        (BUILD / "build").mkdir(exist_ok=True)
        subprocess.run(
            [sys.executable, ROOT / "archive/version_261225/setup.py"],
            cwd=BUILD,
            env={**os.environ, "CLEVERMAN_LAB": str(LAB)},
            check=True,
        )
    compile_adapter(task or load_task())


def compile_adapter(task):
    with tempfile.TemporaryDirectory(dir=BUILD) as classes:
        _compile(task, Path(classes))


def _compile(task, output):
    src = ROOT / "environment"
    subprocess.run(
        [
            "javac",
            "-J-Duser.language=en",
            "-proc:none",
            "--release",
            "25",
            "-cp",
            os.pathsep.join([str(LIB / "*"), str(LAB / "*")]),
            "-d",
            output,
            *src.glob("*.java"),
            *task.directory.rglob("*.java"),
        ],
        check=True,
    )
    subprocess.run(
        [
            "jar",
            "cf",
            mod(task),
            "-C",
            output,
            ".",
            "-C",
            src,
            "fabric.mod.json",
            "-C",
            src,
            "bench.mixins.json",
        ],
        check=True,
    )


def snapshot(seed, task):
    return BUILD / f"26.3-{task.key}-{seed}.blocks.gz"


def launch(work, seed, port, token, limit, log, task):
    mods = work / "mods"
    mods.mkdir()
    for f in [*LAB.glob("fabric-*.jar"), LIB / "gametest.jar", mod(task)]:
        shutil.copy2(f, mods)
    cp = os.pathsep.join(
        str(f)
        for f in sorted(LIB.glob("*.jar"))
        if (not f.name.startswith("fabric-") or f.name.startswith("fabric-loader-"))
        and f.name != "gametest.jar"
    )
    return subprocess.Popen(
        [
            "java",
            "-Xmx2G",
            "-Dfabric-api.gametest",
            f"-Dbench.snapshot={snapshot(seed, task)}",
            f"-Dbench.task={task.adapter}",
            f"-Dbench.scenario={task.scenario}",
            f"-Dbench.difficulty={task.difficulty.upper()}",
            f"-Dbench.mobs={str(task.spawn_mobs).lower()}",
            f"-Dbench.seed={seed}",
            f"-Dbench.port={port}",
            f"-Dbench.token={token}",
            f"-Dbench.ticks={limit}",
            "-cp",
            cp,
            "net.fabricmc.loader.impl.launch.knot.KnotServer",
            "nogui",
        ],
        cwd=work,
        stdout=log,
        stderr=subprocess.STDOUT,
    )
