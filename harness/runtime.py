"""Compile the trusted Fabric adapter and launch disposable Minecraft servers."""

import os
from pathlib import Path
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
BUILD = ROOT / "build" / "benchmark"
LIB = BUILD / "build/lib"
LAB = BUILD / "lab"
MOD = BUILD / "woolbench.jar"


def prepare():
    BUILD.mkdir(parents=True, exist_ok=True)
    if not (LIB / "gametest.jar").exists() or not list(LAB.glob("fabric-carpet*.jar")):
        (BUILD / "build").mkdir(exist_ok=True)
        subprocess.run(
            [sys.executable, ROOT / "archive/version_261225/setup.py"],
            cwd=BUILD,
            env={**os.environ, "CLEVERMAN_LAB": str(LAB)},
            check=True,
        )
    compile_adapter()


def compile_adapter():
    src = ROOT / "environment"
    output = BUILD / "classes"
    output.mkdir(exist_ok=True, parents=True)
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
        ],
        check=True,
    )
    subprocess.run(
        [
            "jar",
            "cf",
            MOD,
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


def snapshot(seed):
    return BUILD / f"26.3-ridge-v1-{seed}.blocks.gz"


def launch(work, seed, port, token, limit, log):
    mods = work / "mods"
    mods.mkdir()
    for f in [*LAB.glob("fabric-*.jar"), LIB / "gametest.jar", MOD]:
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
            f"-Dbench.snapshot={snapshot(seed)}",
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
