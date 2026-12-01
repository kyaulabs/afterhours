"""Turn each ruin's floor plan and three remembered moments into pack resources."""
import json

from ore_lift import encode_template

NS = "afterhours_relics"
DATA = f"data/{NS}"
ASSETS = f"assets/{NS}"
REGIONS = {
    "farmland": ["plains", "sunflower_plains", "meadow"],
    "woodland": ["forest", "birch_forest", "flower_forest", "taiga"],
    "wetland": ["swamp", "mangrove_swamp", "river", "beach"],
    "upland": ["windswept_hills", "windswept_gravelly_hills", "meadow", "stony_peaks"],
    "dryland": ["desert", "savanna", "badlands", "wooded_badlands"],
    "snowfield": ["snowy_plains", "snowy_taiga", "grove", "frozen_peaks"],
}

# Start and finish offsets from the point marked on the floor plan, in blocks.
MOTION = {
    "walk": ((-.65, -.50, 0), (.65, -.50, 0)),
    "wait": ((0, -.50, 0), (0, -.50, 0)),
    "carry": ((-.85, .55, 0), (.85, .55, 0)),
    "slide": ((.80, -.12, 0), (-.80, -.12, 0)),
    "lift": ((0, -.12, 0), (0, 1.45, 0)),
    "lower": ((0, 1.48, 0), (0, -.10, 0)),
    "stand": ((0, 0, 0), (0, 0, 0)),
    "press": ((0, .94, 0), (0, .04, 0)),
    "float": ((-.6, .16, .1), (.6, .30, -.2)),
}
ANGLES = {"left": (-1.65, 1.30, 2.85), "right": (1.65, 1.25, 2.85),
          "high": (.45, 2.40, 2.65), "low": (-.30, .65, 2.65),
          "wide": (-.90, 1.95, 3.65), "close": (.45, .90, 2.20)}


def plus(a, b):
    return [round(x + y, 3) for x, y in zip(a, b, strict=True)]


def compile_sites(source, entries):
    def emit(path, value):
        entries[path + ".json"] = (json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n").encode()

    lang_path = f"{ASSETS}/lang/en_us"
    lang = json.loads(entries[lang_path + ".json"])
    structure = json.loads(entries[f"{DATA}/worldgen/structure/ore_lift.json"])
    pool = json.loads(entries[f"{DATA}/worldgen/template_pool/ore_lift.json"])
    gates = json.loads((source.parent / "epochs/gates.json").read_text(encoding="utf-8"))
    gated = {item for items in gates.values() for item in items}
    for region, biomes in REGIONS.items():
        emit(f"{DATA}/tags/worldgen/biome/{region}", {"values": ["minecraft:" + name for name in biomes]})
        lang["echoes.region." + region] = ", ".join(b.replace("_", " ") for b in biomes)
    lang["echoes.region.lift"] = "plains, meadows, forests or taiga"
    index = {"ore_lift": "lift"}
    choices = []
    for file in sorted((source / "sites").glob("*.json")):
        site = json.loads(file.read_text(encoding="utf-8"))
        key = file.stem
        region = site["region"]
        if region not in REGIONS or key in index:
            raise ValueError(f"Invalid site or region: {key}")
        index[key] = region
        block_id = f"{NS}:{key}_stone"
        lang["echoes.site." + key] = site["title"]
        lang["echoes.hint." + key] = site["hint"]
        lang[f"block.{NS}.{key}_stone"] = site["title"] + " · Witness Stone"
        tag, marks = template(site, block_id, gated)
        entries[f"{DATA}/structure/{key}.nbt"] = tag
        scene = camera(site, marks, key, lang)
        emit(f"{ASSETS}/memories/{key}", scene)
        emit(f"{ASSETS}/blockstates/{key}_stone", {"variants": {"": {"model": NS + ":block/witness_stone"}}})
        emit(f"{DATA}/worldgen/structure/{key}", dict(structure, biomes=f"#{NS}:{region}", start_pool=f"{NS}:{key}"))
        pool["elements"][0]["element"]["location"] = f"{NS}:{key}"
        emit(f"{DATA}/worldgen/template_pool/{key}", pool)
        choices.append({"structure": f"{NS}:{key}", "weight": 1})
    if len(index) < 25:
        raise ValueError("Expected at least 25 distinct memories")
    for key in index:
        sprite = f"{NS}:item/rubbings/{key}"
        if f"{ASSETS}/textures/item/rubbings/{key}.png" not in entries:
            raise ValueError(f"Missing rubbing artwork for {key}")
        model = f"{NS}:item/rubbings/{key}"
        emit(f"{ASSETS}/models/item/rubbings/{key}", {"parent": "minecraft:item/generated", "textures": {"layer0": sprite}})
        emit(f"{ASSETS}/items/rubbings/{key}", {"model": {"type": "minecraft:model", "model": model}})
        emit(f"{DATA}/advancement/field_notes/{key}", {"criteria": {
            name: {"trigger": "minecraft:impossible"} for name in ("seen", "copied")}})
    emit(f"{DATA}/worldgen/structure_set/witness_sites", {"structures": choices, "placement": {
        "type": "minecraft:random_spread", "spacing": 17, "separation": 8, "salt": 11473109}})
    emit(f"{DATA}/tags/worldgen/structure/witness_sites", {"values": [f"{NS}:{key}" for key in index]})
    emit("echoes_field_notes", index)
    for goal in ("complete_survey", "meridian", "folio_claimed"):
        emit(f"{DATA}/advancement/{goal}", {"criteria": {"found": {"trigger": "minecraft:impossible"}}})
    emit(f"{ASSETS}/items/site_rubbing", {"model": {"type": "minecraft:model", "model": NS + ":item/rubbings/ore_lift"}})
    emit(lang_path, lang)


def template(site, block_id, gated):
    rows = site["plan"]
    width = max(map(len, rows))
    palette, layout, marks = [], {}, {}
    def put(x, y, z, block, properties=None):
        full = block if ":" in block else "minecraft:" + block
        if full != block_id and (full in gated or full.split(":")[0] + ":*" in gated):
            raise ValueError(f"{site['title']}: gated physical block {full}")
        state = {"id": full}
        if properties:
            state["properties"] = properties
        if state not in palette:
            palette.append(state)
        layout[x, y, z] = {"pos": [x, y, z], "state": palette.index(state)}

    height = max(6, max(len(column) + 1 for column in site["columns"].values()))
    for z, row in enumerate(rows):
        for x, glyph in enumerate(row):
            if glyph == "_":
                continue
            put(x, 0, z, site["floor"])
            # Keep the open stage clear without cutting a rectangular clearing around the ruin.
            for y in range(1, height):
                put(x, y, z, "air")
            if glyph in "@123":
                if glyph in marks:
                    raise ValueError(f"Repeated floor marker {glyph} at {site['title']}")
                marks[glyph] = (x, z)
                if glyph == "@":
                    put(x, 1, z, block_id, {"facing": "east"})
            elif glyph != ".":
                for y, block in enumerate(site["columns"][glyph], 1):
                    put(x, y, z, block)
    if set(marks) != set("@123"):
        raise ValueError(f"Missing anchor or shot at {site['title']}")
    return encode_template([width, height, len(rows)], palette, layout), marks


def camera(site, marks, key, lang):
    beats = site["beats"]
    if len(beats) != 3 or len({b["line"] for b in beats}) != 3:
        raise ValueError(f"Expected three distinct moments at {key}")
    frames, captions, subjects = [], [], []
    for i, beat in enumerate(beats):
        at = round(i / 3, 5)
        x, z = marks[str(i + 1)]
        point = [x - marks["@"][0], 0, z - marks["@"][1]]
        start, end = (plus(point, offset) for offset in MOTION[beat["motion"]])
        actor = beat["subject"] == "villager"
        if actor != (beat["motion"] in ("wait", "walk")):
            raise ValueError(f"Wrong subject for motion at {key}")
        scale = .94 if actor else (1 if beat["motion"] == "stand" else .57)
        subjects.append({"at": at, "subject": beat["subject"], "from": start, "to": end,
                         "scale": scale, "yaw": 150 if beat["angle"] == "right" else 205,
                         "sound": beat["sound"]})
        offset = ANGLES[beat["angle"]]
        head = (0, 1.10 if actor else .12, 0)
        for t, position, ease in ((at, start, 1), (round((i + .86) / 3, 5), end, .92)):
            target = plus(position, head)
            eye = plus(target, [v * ease for v in offset])
            frames.append({"at": t, "eye": eye, "target": target})
        caption = f"echoes.memory.{key}.{i+1}"
        lang[caption] = beat["line"]
        captions.append({"at": at, "text": caption})
    frames.append(dict(frames[-1], at=1))
    return {"wideOffset": site["approach"], "captions": captions, "camera": frames, "subjects": subjects}
