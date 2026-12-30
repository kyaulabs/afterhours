"""Exercise AfterHours' own Fabric mods in integrated or two-player dedicated survival."""
import argparse
import hashlib
import json
import os
import shutil
import socket
import subprocess
import tempfile
import time
import uuid
from contextlib import ExitStack
from pathlib import Path
from zipfile import ZipFile

from smoke_prism import DIST, PACK, ROOT, cached_download, classpath, install_pack, single_client, write_args

# Mojang's published 26.3 dedicated bundler. Each nested artifact has its own SHA-256.
SERVER_SHA1 = "33680f5f2ac32864d6d7cf5e56a705fdb3e05f4c"


def server_classpath(prism, loader):
    bundled = cached_download(DIST / "smoke-cache/server-26.3.jar",
                              f"https://piston-data.mojang.com/v1/objects/{SERVER_SHA1}/server.jar",
                              62294556, "sha1", SERVER_SHA1)
    jars = []
    metadata = prism / "meta/net.fabricmc.fabric-loader" / f"{loader}.json"
    for library in json.loads(metadata.read_text())["libraries"]:
        group, name, version = library["name"].split(":")
        jars.append(prism / "libraries" / group.replace(".", "/") / name / version / f"{name}-{version}.jar")
    with ZipFile(bundled) as archive:
        for folder in ("libraries", "versions"):
            for line in archive.read(f"META-INF/{folder}.list").decode().splitlines():
                sha, _, relative = line.split("\t")
                target = DIST / "smoke-cache/server" / relative
                if not target.exists() or hashlib.sha256(target.read_bytes()).hexdigest() != sha:
                    data = archive.read(f"META-INF/{folder}/{relative}")
                    if hashlib.sha256(data).hexdigest() != sha:
                        raise ValueError(relative)
                    target.parent.mkdir(exist_ok=True, parents=True)
                    target.write_bytes(data)
                jars.append(target)
    return ";".join(jar.as_posix() for jar in jars)


def probe_jar(tmp, jdk, cp, game):
    libraries = [cp, *(jar.as_posix() for jar in (game / "mods").glob("*.jar"))]
    libraries.extend(p.as_posix() for p in (DIST / "epoch-compiler").glob("*.jar"))
    tech = next((game / "mods").glob("TechReborn-*.jar"))
    with ZipFile(tech) as packed:
        core = next(path for path in packed.namelist() if path.startswith("META-INF/jars/RebornCore-"))
        nested = tmp / "reborncore.jar"
        nested.write_bytes(packed.read(core))
        libraries.append(nested.as_posix())
    classes = tmp / "classes"
    classes.mkdir()
    sources = sorted((ROOT / "scripts/firstparty").glob("*.java"))
    write_args(tmp / "compile.args", ["-d", classes.as_posix(), "-cp", ";".join(libraries),
                                      *(source.as_posix() for source in sources)])
    subprocess.run([jdk / "javac.exe", "@compile.args"], cwd=tmp, check=True)
    target = tmp / "firstparty-qa.jar"
    with ZipFile(target, "w") as jar:
        for file in classes.rglob("*.class"):
            jar.write(file, file.relative_to(classes).as_posix())
        jar.writestr("fabric.mod.json", json.dumps({
            "schemaVersion": 1, "id": "afterhours_local_qa", "version": "1.0.0", "environment": "*",
            "entrypoints": {"main": ["net.kyaulabs.hexagens.SessionProbe"], "client": ["net.kyaulabs.hexagens.SessionClient"],
                            "jei_mod_plugin": ["net.kyaulabs.hexagens.EncoderJeiTrial"]},
            "mixins": [{"config": "exhaust-probe.mixins.json", "environment": "client"}],
        }))
        jar.writestr("exhaust-probe.mixins.json", json.dumps({
            "required": True, "package": "net.kyaulabs.hexagens.qa", "compatibilityLevel": "JAVA_25",
            "client": ["ExhaustStreams", "ExhaustSmoke"], "injectors": {"defaultRequire": 1},
        }))
    return target


def launch(stack, jdk, cwd, args, log, *, client=False):
    write_args(cwd / "qa-launch.args", args)
    output = stack.enter_context(log.open("wb"))
    if client:
        from qa_desktop import isolated_client
        return stack.enter_context(isolated_client([jdk / "javaw.exe", "@qa-launch.args"], cwd, output))
    proc = subprocess.Popen([jdk / "java.exe", "@qa-launch.args"], stdin=subprocess.PIPE,
                            cwd=cwd, stdout=output, stderr=subprocess.STDOUT)
    def close():
        if proc.poll() is None:
            proc.terminate()
        try:
            proc.wait(15)
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait()
        proc.stdin.close()
    stack.callback(close)
    return proc


def wait_for(test, processes, timeout, signals):
    deadline = time.monotonic() + timeout
    while not test():
        failures = list(signals.glob("error-*"))
        if failures:
            raise RuntimeError(failures[0].read_text(encoding="utf-8"))
        for name, proc in processes.items():
            status = proc.poll()
            if status is not None:
                raise RuntimeError(f"{name} closed with {status}. See the firstparty logs under dist.")
        if time.monotonic() > deadline:
            raise TimeoutError(f"Timed out waiting for {processes.keys()}. Signals: {sorted(p.name for p in signals.iterdir())}")
        time.sleep(.5)


def run(instance, tmp, dedicated, atlas, modules_only, angler_only=False, air_only=False, hunts_only=False, gap_only=False, rack_only=False, graves_only=False, trident_only=False):
    prism = instance.parent.parent
    cp, assets, jdk = classpath(prism, instance, True)
    index = json.loads((PACK / "modrinth.index.json").read_text())
    deps = index["dependencies"]
    if deps["minecraft"] != "26.3":
        raise ValueError("Update the dedicated server pin for this Minecraft version")
    archive = DIST / f"AfterHours-{index['versionId']}.mrpack"
    mode = "dedicated" if dedicated else "singleplayer"
    players = ["HexTester", "HexWitness"] if dedicated else ["HexTester"]
    games = {}
    for name in players:
        game = tmp / name
        game.mkdir()
        install_pack(archive, instance / "minecraft", game, True)
        with (game / "options.txt").open("a", encoding="utf-8") as options:
            options.write('\npauseOnLostFocus:false\nonboardAccessibility:false\ntutorialStep:none\nrenderDistance:5\nsimulationDistance:5\nmaxFps:35\n')
        # Inspect the suit's blended exhaust under the pack shaders and on two vanilla-rendered clients.
        if not (angler_only or trident_only) and (dedicated or not (modules_only or air_only or hunts_only or gap_only or rack_only)):
            with (game / "config/iris.properties").open("a", encoding="utf-8") as iris:
                iris.write("\nenableShaders=false\n")
        games[name] = game
    probe = probe_jar(tmp, jdk, cp, games[players[0]])
    common = ["-Xms512m", "--enable-native-access=ALL-UNNAMED", f"-Dfabric.addMods={probe.as_posix()}",
              f"-Dafterhours.qa.dir={tmp.as_posix()}", f"-Dafterhours.qa.mode={mode}"]
    port = 0
    if dedicated:
        server = tmp / "server"
        server.mkdir()
        install_pack(archive, instance / "minecraft", server, True, "server")
        server_cp = server_classpath(prism, deps["fabric-loader"])
        with socket.socket() as endpoint:
            endpoint.bind(("127.0.0.1", 0))
            port = endpoint.getsockname()[1]
        (server / "eula.txt").write_text("eula=true\n")
        allowed = [{"name": name, "uuid": str(uuid.UUID(bytes=hashlib.md5(
            ("OfflinePlayer:" + name).encode()).digest(), version=3))} for name in players]
        (server / "whitelist.json").write_text(json.dumps(allowed))
        (server / "server.properties").write_text(
            f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\n"
            "white-list=true\nenforce-whitelist=true\n"
            "spawn-protection=0\nview-distance=5\nsimulation-distance=5\nlevel-seed=8723101\n"
            "enable-rcon=false\nenable-query=false\nmanagement-server-enabled=false\n")
    phases = (["trident"] if trident_only else ["graves"] if graves_only else ["rack"] if rack_only else ["gap"] if gap_only else ["hunts"] if hunts_only else ["air"] if air_only else ["angler"] if angler_only else ["modules", "air"] if modules_only
              else ["play", "reload", "air"] if dedicated else ["play", "air"])
    for phase in phases:
        signals = tmp / phase
        signals.mkdir()
        with ExitStack() as stack:
            processes = {}
            flags = [*common, f"-Dafterhours.qa.phase={phase}", f"-Dafterhours.qa.atlas={str(atlas).lower()}"]
            if dedicated:
                log = DIST / f"firstparty-{mode}-{phase}-server.log"
                proc = launch(stack, jdk, server, ["-Xmx4g", *flags, "-cp", server_cp,
                              "net.fabricmc.loader.impl.launch.knot.KnotServer", "nogui"], log)
                processes["server"] = proc
                wait_for(lambda: (signals / "listening").exists(), processes, 240, signals)
            for i, name in enumerate(players):
                game = games[name]
                log = DIST / f"firstparty-{mode}-{phase}-{name}.log"
                processes[name] = launch(stack, jdk, game, ["-Xmx4g", *flags, f"-Dafterhours.qa.port={port}",
                    f"-XX:ErrorFile={DIST.as_posix()}/firstparty-{mode}-{phase}-{name}-fatal.log",
                    "-cp", cp, "net.fabricmc.loader.impl.launch.knot.KnotClient", "--username", name,
                    "--uuid", f"0000000000004000800000000000000{i+1}", "--accessToken", "0", "--version", deps["minecraft"],
                    "--gameDir", game.as_posix(), "--assetsDir", (prism / "assets").as_posix(), "--assetIndex", assets,
                    "--width", "1280" if rack_only and i==0 else "960" if i == 0 or angler_only or rack_only or graves_only else "720",
                    "--height", "720" if rack_only else "540" if i == 0 or angler_only or graves_only else "405"], log, client=True)
                if dedicated and i == 0:
                    wait_for(lambda: (signals / f"joined-{name}").exists(), processes, 240, signals)
            wait_for(lambda: (signals / "passed").is_file(), processes, 1500 if atlas else 510, signals)
            for name in players:
                status = processes[name].wait(40)
                if status:
                    raise RuntimeError(f"{name} exited with {status:#x} after the gameplay checks")
            if dedicated:
                proc.stdin.write(b"stop\n")
                proc.stdin.flush()
                if proc.wait(60):
                    raise RuntimeError("Dedicated server did not save and stop cleanly")
        if phase == "trident":
            for name in players:
                capture = DIST / "trident-views" / mode / name
                capture.mkdir(parents=True, exist_ok=True)
                for shot in (games[name] / "screenshots").glob("trident-*.png"):
                    shutil.copyfile(shot, capture / shot.name)
        elif phase == "rack":
            for name in players:
                capture = DIST / "phase-rack" / mode / name
                capture.mkdir(parents=True, exist_ok=True)
                for shot in (games[name] / "screenshots").glob("phase-*.png"):
                    shutil.copyfile(shot, capture / shot.name)
        elif phase == "gap":
            for name in players:
                capture = DIST / "gap-rail" / mode / name
                capture.mkdir(parents=True, exist_ok=True)
                for shot in (games[name] / "screenshots").glob("gap-*.png"):
                    shutil.copyfile(shot, capture / shot.name)
        elif phase == "hunts":
            for name in players:
                capture = DIST / "end-game" / mode / name
                capture.mkdir(parents=True, exist_ok=True)
                for shot in (games[name] / "screenshots").glob("hunt-*.png"):
                    shutil.copyfile(shot, capture / shot.name)
        elif phase == "air":
            for name in players:
                capture = DIST / "void-life-support" / mode / name
                capture.mkdir(parents=True, exist_ok=True)
                for shot in (games[name] / "screenshots").glob("void-air-*.png"):
                    shutil.copyfile(shot, capture / shot.name)
        elif phase == "angler":
            for name in players:
                capture = DIST / "void-angler" / mode / name
                capture.mkdir(parents=True, exist_ok=True)
                for shot in (games[name] / "screenshots").glob("angler-*.png"):
                    shutil.copyfile(shot, capture / shot.name)
        elif phase not in ("reload", "graves"):
            if phase == "modules":
                for name in players:
                    capture = DIST / "hex-attachments" / mode / name
                    capture.mkdir(parents=True, exist_ok=True)
                    for shot in (games[name] / "screenshots").glob("attachments-*.png"):
                        shutil.copyfile(shot, capture / shot.name)
            previews = [kind + state for kind in ("", "armor-", "battery-") for state in ("empty", "half", "full")]
            for view in ("inventory", "hotbar", *previews):
                shutil.copyfile(games[players[0]] / "screenshots" / f"energy-bars-{view}.png",
                                DIST / f"energy-bars-{mode}-{view}.png")
        print(f"Passed {mode} {phase}", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("instance", type=Path)
    parser.add_argument("--dedicated", action="store_true")
    scope = parser.add_mutually_exclusive_group()
    scope.add_argument("--atlas", action="store_true", help="Also complete every Echo and the Meridian reward with a second player present")
    scope.add_argument("--modules-only", action="store_true", help="Stop after exercising the 17 Hexes, four upgrades and fall controls")
    scope.add_argument("--angler-only", action="store_true", help="Check exclusive Void spawns and record the synchronized bite with pack shaders")
    scope.add_argument("--rack-only", action="store_true", help="Exercise warehouse storage and real machine patterns")
    scope.add_argument("--graves-only", action="store_true", help="Check first-death recovery and multiplayer ownership")
    scope.add_argument("--trident-only", action="store_true", help="Check the Infinity Trident recipe, throw, Loyalty and client models")
    scope.add_argument("--gap-only", action="store_true", help="Transfer occupied and loaded carts through paired Gap Rails")
    scope.add_argument("--hunts-only", action="store_true", help="Craft, summon and defeat the four End Game bosses")
    scope.add_argument("--air-only", action="store_true", help="Check the passive visor seal, exposure, HUD and private countdown")
    parser.add_argument("--accept-eula", action="store_true", help="Confirm acceptance of the Minecraft dedicated-server EULA for this temporary server")
    args = parser.parse_args()
    if args.dedicated and not args.accept_eula:
        parser.error("The dedicated server requires --accept-eula")
    if args.dedicated and args.graves_only:
        # This inventory test runs two clients and does not need the host's audio device.
        os.environ.setdefault("ALSOFT_DRIVERS", "null")
    if args.atlas and not args.dedicated:
        parser.error("Use --dedicated with --atlas, or smoke_prism.py for the singleplayer discovery atlas")
    DIST.mkdir(exist_ok=True)
    with single_client(), tempfile.TemporaryDirectory(dir=DIST, prefix="firstparty-") as tmp:
        run(args.instance.resolve(strict=True), Path(tmp).resolve(), args.dedicated, args.atlas, args.modules_only, args.angler_only, args.air_only, args.hunts_only, args.gap_only, args.rack_only, args.graves_only, args.trident_only)
