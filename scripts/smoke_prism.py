"""Run a disposable, offline single-player test with a cached 64-bit Windows Prism instance."""

import argparse
import configparser
import hashlib
import json
import re
import shlex
import shutil
import statistics
import subprocess
import tempfile
from contextlib import contextmanager
from pathlib import Path
from urllib.request import Request, urlopen
from zipfile import ZipFile

from build import DIST, PACK, ROOT, check_files


@contextmanager
def single_client():
    import msvcrt

    # Windows releases the byte-range lock even if the test process is interrupted.
    with (DIST / "prism-client.lock").open("a+b") as guard:
        guard.seek(0)
        try:
            msvcrt.locking(guard.fileno(), msvcrt.LK_NBLCK, 1)
        except PermissionError:
            raise SystemExit("An AfterHours smoke test is already running. Wait for its client to close.") from None
        yield


def cached_download(path, url, size, algorithm, digest):
    if path.is_file() and path.stat().st_size == size and hashlib.new(algorithm, path.read_bytes()).hexdigest() == digest:
        return path
    with urlopen(Request(url, headers={"User-Agent": "kyaulabs/afterhours smoke test"}), timeout=60) as response:
        data = response.read()
    if len(data) != size or hashlib.new(algorithm, data).hexdigest() != digest:
        raise ValueError(f"Smoke download differs from published file: {path.name}")
    path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as staged:
        staged.write(data)
    Path(staged.name).replace(path)
    return path


def classpath(prism, instance, download_missing=False):
    libraries = []
    components = json.loads((instance / "mmc-pack.json").read_text())["components"]
    for component in reversed(components):
        meta = prism / "meta" / component["uid"] / (component["version"] + ".json")
        info = json.loads(meta.read_text(encoding="utf-8"))
        rows = list(info.get("libraries", []))
        if "mainJar" in info:
            rows.append(info["mainJar"])
            asset_index = info["assetIndex"]["id"]
            runtime = info["compatibleJavaName"]
        for row in rows:
            if row.get("downloads") == {}:
                continue  # Prism metadata can include a native variant with no artifact.
            rules = row.get("rules", [])
            allowed = not rules
            for rule in rules:
                os_rule = rule.get("os", {})
                if os_rule.get("name", "windows") == "windows" and os_rule.get("arch", "x86_64") in {"x86_64", "amd64"}:
                    allowed = rule["action"] == "allow"
            if allowed:
                group, artifact, version, *classifier = row["name"].split(":")
                jar = "-".join([artifact, version, *classifier]) + ".jar"
                path = prism / "libraries" / Path(*group.split(".")) / artifact / version / jar
                if not path.is_file():
                    if not download_missing:
                        raise FileNotFoundError(f"Prism library missing: {path}")
                    artifact = row["downloads"]["artifact"]
                    if not artifact["url"].startswith("https://libraries.minecraft.net/"):
                        raise ValueError(f"Expected a Mojang library URL for {jar}")
                    path = cached_download(DIST / "smoke-cache/libraries" / jar, artifact["url"],
                                           artifact["size"], "sha1", artifact["sha1"])
                libraries.append(path.as_posix())
    return ";".join(libraries), asset_index, prism / "java" / runtime / "bin"


def write_args(path, args):
    path.write_text("\n".join('"' + str(arg) + '"' for arg in args), encoding="utf-8")


def install_pack(archive_path, live, game, download_missing=False, side="client"):
    with ZipFile(archive_path) as archive:
        index = json.loads(archive.read("modrinth.index.json"))
        check_files(index, False)
        for entry in index["files"]:
            if entry["env"][side] == "unsupported":
                continue
            source = live / entry["path"]
            if not source.is_file() and download_missing:
                source = cached_download(DIST / "smoke-cache" / entry["path"], entry["downloads"][0],
                                         entry["fileSize"], "sha512", entry["hashes"]["sha512"])
            if hashlib.sha512(source.read_bytes()).hexdigest() != entry["hashes"]["sha512"]:
                raise ValueError(f"Installed download differs from pack: {source.name}")
            dest = game / entry["path"]
            dest.parent.mkdir(exist_ok=True, parents=True)
            shutil.copyfile(source, dest)
        for prefix in ("overrides/", f"{side}-overrides/"):
            for name in archive.namelist():
                if name.startswith(prefix) and not name.endswith("/"):
                    dest = (game / name.removeprefix(prefix)).resolve()
                    if not dest.is_relative_to(game):
                        raise ValueError(f"Invalid archive path: {name}")
                    dest.parent.mkdir(exist_ok=True, parents=True)
                    dest.write_bytes(archive.read(name))
    return index


def run(args, tmp):
    game = tmp / "game"
    game.mkdir()
    parts = json.loads((PACK / "modrinth.index.json").read_text())
    archive = DIST / f"AfterHours-{parts['versionId']}.mrpack"
    index = install_pack(archive, args.instance / "minecraft", game, args.download_missing)
    components = {c["uid"]: c["version"] for c in json.loads((args.instance / "mmc-pack.json").read_text())["components"]}
    if (index["dependencies"]["minecraft"] != components["net.minecraft"] or
            index["dependencies"]["fabric-loader"] != components["net.fabricmc.fabric-loader"]):
        raise ValueError("Prism instance and pack must use the same Minecraft and Fabric versions")
    options = game / "options.txt"
    defaults = dict(line.split(":", 1) for line in options.read_text().splitlines() if ":" in line)
    with options.open("a", encoding="utf-8") as settings:
        settings.write('\npauseOnLostFocus:false\nonboardAccessibility:false\ntutorialStep:none\ninactivityFpsLimit:"minimized"\n')
    if not args.menu_only:
        # The multimeter's first-run hint obscures workbench and blueprint captures.
        meter_options = game / "config/redstone_multimeter/options.txt"
        with meter_options.open("a", encoding="utf-8") as settings:
            settings.write("\nhidden.tutorialStep=none\n")
    prism = args.instance.parent.parent
    cp, assets, jdk = classpath(prism, args.instance, args.download_missing)
    probes = sorted((ROOT / "scripts/smoke").glob("*Probe.java"))
    for probe in probes:
        shutil.copyfile(probe, tmp / probe.name)
    mods = sorted((game / "mods").glob("*.jar"))
    # Fabric Loader exposes nested modules at runtime. javac needs the transfer and energy APIs on disk.
    probe_jars = list(mods)
    for mod in mods:
        if not mod.name.startswith(("fabric-api-", "TechReborn-")):
            continue
        with ZipFile(mod) as bundle:
            for path in bundle.namelist():
                name = Path(path).name
                if name.startswith(("fabric-transfer-api-", "fabric-api-lookup-api-", "fabric-menu-api-",
                                    "fabric-events-interaction-", "fabric-lifecycle-events-", "fabric-api-base-", "energy-")) and name.endswith(".jar"):
                    library = tmp / name
                    library.write_bytes(bundle.read(path))
                    probe_jars.append(library)
    probe_cp = ";".join([cp, *(jar.as_posix() for jar in probe_jars)])
    write_args(tmp / "compile.args", ["-classpath", probe_cp, *(probe.name for probe in probes)])
    subprocess.run([jdk / "javac.exe", "@compile.args"], cwd=tmp, check=True)
    probe = tmp / "probe.jar"
    with ZipFile(probe, "w") as jar:
        for compiled in tmp.glob("*.class"):
            jar.write(compiled, compiled.name)
        jar.write(ROOT / "scripts/smoke/camera_fixture.json", "assets/afterhours_local_qa/memories/test_track.json")
        jar.writestr("fabric.mod.json", json.dumps({
            "schemaVersion": 1, "id": "afterhours_local_qa", "version": "1.0.0",
            "environment": "client", "entrypoints": {"client": ["HexagenProbe" if args.hexagens_only else "MenuProbe" if args.menu_only else "WorldProbe"]},
        }))
    width, height = args.size.split("x")
    launcher = configparser.ConfigParser(interpolation=None, strict=False)
    launcher.read([prism / "prismlauncher.cfg"], encoding="utf-8-sig")
    settings = configparser.ConfigParser(interpolation=None, strict=False)
    settings.read(args.instance / "instance.cfg", encoding="utf-8-sig")
    local = settings["General"]
    memory = local if local.getboolean("OverrideMemory", fallback=False) else launcher["General"]
    options_source = local if local.getboolean("OverrideJavaArgs", fallback=False) else launcher["General"]
    # Prism uses the global value when an enabled override has no stored value of its own.
    effective_args = options_source.get("JvmArgs", launcher["General"].get("JvmArgs", ""))
    java_args = args.jvm_arg if args.jvm_arg is not None else shlex.split(effective_args)
    if args.journal_only:
        java_args = [*java_args, "-Dafterhours.journalOnly=true"]
    write_args(game / "launch.args", [
        f"-Xms{memory.getint('MinMemAlloc', 512)}m", f"-Xmx{memory.getint('MaxMemAlloc', 4096)}m", *java_args,
        "-Xlog:gc,safepoint", "--enable-native-access=ALL-UNNAMED", f"-Dfabric.addMods={probe.as_posix()}",
        "-cp", cp, "net.fabricmc.loader.impl.launch.knot.KnotClient", "--username", "AfterHoursQA",
        "--uuid", "00000000000040008000000000000001", "--accessToken", "0", "--version", components["net.minecraft"],
        "--gameDir", game.as_posix(), "--assetsDir", (prism / "assets").as_posix(), "--assetIndex", assets,
        "--width", width, "--height", height, "--disableMultiplayer",
    ])
    log = DIST / ("hexagens-smoke.log" if args.hexagens_only else f"menu-{args.size}.log" if args.menu_only else "journal-smoke.log" if args.journal_only else "smoke.log")
    run_log = tmp / "smoke.log"
    try:
        from qa_desktop import isolated_client
        with run_log.open("wb") as output, isolated_client([jdk / "javaw.exe", "@launch.args"], game, output) as client:
            status = client.wait(300 if args.menu_only else 1500)
            if status:
                raise RuntimeError(f"Minecraft exited with {status}. See {log}")
        result = run_log.read_text(encoding="utf-8", errors="replace")
    finally:
        run_log.replace(log)
        for shot in (game / "screenshots").glob("hexagen-*.png"):
            shutil.copyfile(shot, DIST / shot.name)
        if args.menu_only:
            for shot in (game / "screenshots").glob("menu-*.png"):
                shutil.copyfile(shot, DIST / f"{shot.stem}-{args.size}.png")
        gallery = DIST / "echo-atlas"
        gallery.mkdir(exist_ok=True)
        for shot in (game / "screenshots").glob("atlas-*.png"):
            shutil.copyfile(shot, gallery / shot.name)
    pauses = sorted(int(ns) / 1e6 for ns in re.findall(r'Safepoint "(?:G1|Z)[^"]*".*Total: (\d+) ns', result))
    if pauses:
        print(f"GC safepoints ({len(pauses)}): p95 {pauses[(len(pauses) * 95 - 1) // 100]:.2f} ms, max {pauses[-1]:.2f} ms")
    iris_config = PACK / "client-overrides/config/iris.properties"
    selected = dict(line.split("=", 1) for line in iris_config.read_text().splitlines() if "=" in line)["shaderPack"]
    if not (game / "shaderpacks" / selected / "shaders/world0/dh_terrain.vsh").is_file():
        raise ValueError(f"Missing patched shader for Distant Horizons: {selected}")
    for marker in ("Distant Horizons client Initialized.", "Using graphics backend OpenGL",
                   "Using shaderpack: " + selected, "Profile: ULTRA", "Creating pipeline for dimension minecraft:overworld"):
        if marker not in result:
            raise ValueError(f"Missing {marker!r} in {log}")
    if re.search("falling back to vanilla|failed to create shader rendering pipeline", result, re.I):
        raise ValueError(f"Shader fallback in {log}")
    if args.hexagens_only:
        if "-Dafterhours.showHexes=true" in (args.jvm_arg or []):
            shown=set(re.findall(r"AFTERHOURS_HEX_TOOLTIP (\w+)",result))
            from hexagens import ARMOR, HEXES
            expected = set(ARMOR) | {key + "_hex" for key in HEXES} | {"high_capacity_cell", "high_output_regulator", "silk_lining", "vein_follower"}
            if shown!=expected or any(not (game/"screenshots"/f"hexagen-tooltip-{item}.png").is_file() for item in expected):
                raise ValueError(f"Incomplete Hex workbench gallery in {log}")
            if not (game/"screenshots/hexagen-bench-ingredients.png").is_file():
                raise ValueError(f"Missing workbench ingredient preview in {log}")
        if re.search(r"Failed to load palette image hexagens:|Missing texture(?:s| references)? in model hexagens:|Unable to load model[^\n]*hexagens:|Rejecting block model hexagens:", result, re.I):
            raise ValueError(f"Missing Hexagens block textures in {log}")
        for marker in ["AFTERHOURS_HEXAGENS_OK", "AFTERHOURS_BORER_CUT elapsed_ticks=80", "AFTERHOURS_BORER_OPEN elapsed_ticks=720", "AFTERHOURS_PORTAL_EDGE_OK",
                       "AFTERHOURS_VOID_ROCKS_OK", "AFTERHOURS_REFINED_VOIDSTONE_OK", "AFTERHOURS_INFINITY_CRYSTAL_OK", "AFTERHOURS_CHARGING_STATION_OK",
                       "AFTERHOURS_POWER_UNITS_OK", "AFTERHOURS_INFINITY_OK", "AFTERHOURS_ORE_MESH_OK", "AFTERHOURS_OMEGA_OK",
                       *("AFTERHOURS_HEX_BENCH_OK " + face for face in ("north", "east", "south", "west"))]:
            if marker not in result:
                raise ValueError(f"Missing {marker!r} in {log}")
        subprocess.run([jdk / "java.exe", "-cp", tmp, "VoidSkyProbe",
                        game / "screenshots/hexagen-void.png", game / "screenshots/hexagen-void-turned.png"], check=True)
        print("Bench placement, crafting, two-way bore, islands, suit power and Vector flight verified")
        return
    if args.menu_only:
        if "AFTERHOURS_MENU_OK" not in result:
            raise ValueError(f"Missing title screen verification in {log}")
        print(f"Title controls, resource reload and terrain entry verified at {args.size}")
        return
    world_markers = () if args.journal_only else ("AFTERHOURS_ECHOES_OK", "AFTERHOURS_CINEMA_OK", "AFTERHOURS_ATLAS_OK", "AFTERHOURS_WORLD_OK", "Set the weather to rain")
    for marker in ("AFTERHOURS_EPOCHS_OK", "AFTERHOURS_METER_OK", "AFTERHOURS_INDUSTRY_OK", "AFTERHOURS_VILLAGE_OK",
                   "AFTERHOURS_JOURNEYMAP_OK", "AFTERHOURS_JOURNAL_OK", "AFTERHOURS_JER_TRADES_OK", "AFTERHOURS_OVERFLOW_OK",
                   "AFTERHOURS_POWER_UNITS_OK",
                   *world_markers):
        if marker not in result:
            raise ValueError(f"Missing {marker!r} in {log}")
    if error := re.search(r"Mod \S+ provides a broken implementation of ModMenuApi", result):
        raise ValueError(f"{error.group()}. See {log}")
    previews = [f"3d-{scene}{angle}" for scene in ("pulse", "switchboard", "smelter", "column", "reactor_room",
                                                   "soup_stove", "power_siding", "goods_shed", "dispatch_bench","hex_workbench","gap_rail","phase_factory")
                for angle in ("", "-turned")]
    for chapter in ("wood", "iron", "charcoal", "pneumatics", "signal_work", "automation", "industry", "atomic",
                    "pantry", "village_kitchen", "freight", "echoes", "hexcraft", "starfield", "infinitum",
                    "end_game", "seam-bait-source", "end-smelter", "starfield-unlocked", "atomic-complete", "wood-complete", *previews):
        name = f"journal-{chapter}.png"
        shutil.copyfile(game / "screenshots" / name, DIST / name)
    if args.journal_only:
        print("Journal tabs, quest progression and rotatable blueprints verified")
        return
    record = json.loads((game / "saves/AfterHoursQA/players/advancements/00000000-0000-4000-8000-000000000001.json").read_text())
    with ZipFile(game / "mods/afterhours-relics.jar") as relics:
        survey = json.loads(relics.read("echoes_field_notes.json"))
    milestones = ["afterhours_relics:field_notes/" + site for site in survey]
    milestones.extend(("afterhours_relics:complete_survey", "afterhours_relics:meridian", "afterhours_relics:folio_claimed",
                       "afterhours_epochs:take_rubbing", "afterhours_epochs:last_leaf"))
    if missing := [key for key in milestones if not record.get(key, {}).get("done")]:
        raise ValueError(f"The saved player record is missing {missing}")
    rows = re.findall(r"AFTERHOURS_SAMPLE (clear|rain) (\d+) (\d+x\d+) (\d+) (\d+)", result)
    for weather in ("clear", "rain"):
        samples = [int(fps) for phase, fps, size, render, sim in rows
                   if (phase, size, render, sim) == (weather, args.size, defaults["renderDistance"], defaults["simulationDistance"])]
        if len(samples) != 20:
            raise ValueError(f"Expected 20 {weather} samples at the configured resolution and distances. See {log}")
        print(f"{weather}: median {statistics.median(samples):g} FPS, range {min(samples)}-{max(samples)}")
    shutil.copyfile(game / "screenshots/ore-lift.png", DIST / "ore-lift.png")
    for scene in ("lens", "approach", "fade", "transition", "worker", "cargo", "return"):
        name = f"memory-{scene}.png"
        shutil.copyfile(game / "screenshots" / name, DIST / name)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("instance", type=Path, help="Cached instance under Prism's instances directory")
    parser.add_argument("--download-missing", action="store_true", help="Cache missing, hash-verified pack files and Mojang runtime libraries under dist/")
    parser.add_argument("--size", default="1280x720", help="Framebuffer size, e.g. 3440x1440")
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument("--journal-only", action="store_true", help="Check every journal tab, recipe gate and blueprint without replaying the memory atlas")
    modes.add_argument("--menu-only", action="store_true", help="Check the title controls and loading screens, then enter a fresh world")
    modes.add_argument("--hexagens-only", action="store_true", help="Play the Hex Workbench, bore and suit progression in a disposable world")
    parser.add_argument("--jvm-arg", action="append", help="Override the instance JVM arguments for this test. Repeat per flag.")
    args = parser.parse_args()
    args.instance = args.instance.resolve(strict=True)
    if not re.fullmatch(r"[1-9]\d*x[1-9]\d*", args.size):
        parser.error("Expected WIDTHxHEIGHT")
    DIST.mkdir(exist_ok=True)
    with single_client(), tempfile.TemporaryDirectory(prefix="smoke-", dir=DIST) as directory:
        run(args, Path(directory).resolve())
