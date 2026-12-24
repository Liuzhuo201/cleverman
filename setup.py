import concurrent.futures
import hashlib
import os
import pathlib
import zipfile

import requests

base = pathlib.Path(os.environ.get("CLEVERMAN_LAB", "D:/mc/Cleverman-lab/26.3"))
base.mkdir(parents=True, exist_ok=True)
lib = pathlib.Path("build/lib")
lib.mkdir(exist_ok=True, parents=True)


def fetch(url, file, sha=None):
    if not file.exists():
        r = requests.get(url, timeout=90)
        r.raise_for_status()
        if sha:
            assert hashlib.sha1(r.content).hexdigest() == sha
        file.write_bytes(r.content)


def mc():
    d = requests.get(
        next(
            v["url"]
            for v in requests.get(
                "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
            ).json()["versions"]
            if v["id"] == "26.3"
        )
    ).json()["downloads"]["server"]
    f = lib.parent / "bundle.jar"
    fetch(d["url"], f, d["sha1"])
    with zipfile.ZipFile(f) as z:
        for n in z.namelist():
            if n.endswith(".jar"):
                (lib / n.split("/")[-1]).write_bytes(z.read(n))


def loader():
    p = requests.get(
        "https://meta.fabricmc.net/v2/versions/loader/26.3/0.20.1/server/json"
    ).json()

    def dep(x):
        g, a, v = x["name"].split(":")
        n = f"{a}-{v}.jar"
        fetch(x["url"] + g.replace(".", "/") + "/" + a + "/" + v + "/" + n, lib / n)

    with concurrent.futures.ThreadPoolExecutor(8) as ex:
        list(ex.map(dep, p["libraries"]))


for version in ["yt9oDFOj", "uim1dISX"]:
    data = requests.get(
        "https://api.modrinth.com/v2/version/" + version, timeout=30
    ).json()
    f = next(x for x in data["files"] if x["primary"])
    target = base / pathlib.Path(f["filename"]).name
    fetch(f["url"], target, f["hashes"]["sha1"])
    if hashlib.sha512(target.read_bytes()).hexdigest() != f["hashes"]["sha512"]:
        raise ValueError("Invalid checksum: " + str(target))
gt = "4.0.41+3434d6d95d"
fetch(
    f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-gametest-api-v1/{gt}/fabric-gametest-api-v1-{gt}.jar",
    lib / "gametest.jar",
)
with zipfile.ZipFile(base / "fabric-api-0.170.0+26.3.jar") as z:
    for n in z.namelist():
        if n.endswith(".jar"):
            (lib / n.split("/")[-1]).write_bytes(z.read(n))
with concurrent.futures.ThreadPoolExecutor() as ex:
    list(ex.map(lambda f: f(), [mc, loader]))
