import os
import shutil
import subprocess
import sys
from pathlib import Path

build = Path("build").resolve()
lab = Path(os.environ.get("CLEVERMAN_LAB", "D:/mc/Cleverman-lab/26.3")).resolve()
lib = build / "lib"
game = lab / "headless"
mods = game / "mods"
mods.mkdir(exist_ok=True, parents=True)
(game / "reports").mkdir(exist_ok=True, parents=True)


def compile_mod(folder, name):
    out = build / name
    out.mkdir(exist_ok=True, parents=True)
    subprocess.run(
        [
            "javac", "-J-Duser.language=en",
            "-proc:none",
            "--release",
            "25",
            "-cp",
            os.pathsep.join(map(str, [lib / "*", lab / "*", build / "cleverman"])),
            "-d",
            out,
            *Path(folder).glob("*.java"),
        ],
        check=True,
    )
    subprocess.run(
        [
            "jar",
            "cf",
            build / (name + ".jar"),
            "-C",
            out,
            ".",
            "-C",
            folder,
            "fabric.mod.json",
            *(["-C", folder, "assets"] if (Path(folder) / "assets").exists() else []),
        ],
        check=True,
    )
    shutil.copy2(build / (name + ".jar"), mods)


compile_mod("src", "cleverman")
suite = next((s for s in ("test","mountain","water","tools","battle","rest","forge","patrol","threats","wild") if s in sys.argv), None)
if suite:
    compile_mod("tests", "trials")
    for f in [*lab.glob("fabric-*.jar"), lib / "gametest.jar"]:
        shutil.copy2(f, mods)
    cp = os.pathsep.join(
        str(f)
        for f in lib.glob("*.jar")
        if (not f.name.startswith("fabric-") or f.name.startswith("fabric-loader-"))
        and f.name != "gametest.jar"
    )
    subprocess.run(
        [
            "java",
            "-Xmx2G",
            "-Dfabric-api.gametest",
            "-Dfabric-api.gametest.filter=clever_trials:trials_" + ("forage" if suite=="test" else suite),
            "-Dfabric-api.gametest.report-file=reports/report.xml",
            "-cp",
            cp,
            "net.fabricmc.loader.impl.launch.knot.KnotServer",
            "nogui",
        ],
        cwd=game,
        check=True,
        timeout=150,
    )
