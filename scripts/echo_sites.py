"""Turn each ruin's floor plan and three remembered moments into pack resources."""
import json

from ore_lift import encode_template
from echo_architecture import workshop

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
        fabric = workshop(key)
        tag, scenery = template(site, block_id, gated, fabric)
        entries[f"{DATA}/structure/{key}.nbt"] = tag
        scene = camera(site, scenery, key, lang)
        emit(f"{ASSETS}/memories/{key}", scene)
        emit(f"{ASSETS}/blockstates/{key}_stone", {"variants": {"": {"model": NS + ":block/witness_stone"}}})
        # Trees decorate before this pass, so the authored doorways and work apron stay open.
        emit(f"{DATA}/worldgen/structure/{key}", dict(structure, step="top_layer_modification",
             biomes=f"#{NS}:{region}", start_pool=f"{NS}:{key}"))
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


def template(site, block_id, gated, fabric):
    rows = site["plan"]
    palette, layout, marks = [], {}, {}
    def put(x, y, z, block, properties=None):
        if "[" in block:
            block, raw = block[:-1].split("[")
            properties = dict(entry.split("=") for entry in raw.split(","))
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
    ax, az = marks["@"]
    # Work takes place in the apron in front of the building. The stone stays reachable.
    for x in range(-3,4):
        for z in range(-3,0):
            put(ax+x,0,az+z,site["floor"])
            for y in range(1,5):
                put(ax+x,y,az+z,"air")

    scenery = {}
    stationary = {tuple(b["from"]) for b in site["beats"] if b["from"] == b["to"]}
    for block,*points in site["fixtures"]:
        for point in points:
            if tuple(point) not in stationary:
                scenery[tuple(point)] = block
    # Carve interiors only under standing architecture. No bounding-box air fill in the countryside.
    tops = {}
    for (x,y,z),(block,standing) in fabric.items():
        if standing:
            tops[x,z] = max(tops.get((x,z),0),y)
        if y>0:
            scenery[x,y-1,z] = block
    for (x,z),top in tops.items():
        put(ax+x,0,az+z,site["floor"])
        for y in range(1,top+1):
            put(ax+x,y,az+z,"air")
    for (x,y,z),(block,standing) in fabric.items():
        if standing:
            put(ax+x,y,az+z,block)
    # Spans may lie beyond the original yard. Move the NBT origin, keeping the memory stone as the pivot.
    minimum = [min(p[i] for p in layout) for i in range(3)]
    size = [max(p[i] for p in layout)-minimum[i]+1 for i in range(3)]
    for point, record in layout.items():
        record["pos"] = [v-low for v,low in zip(point,minimum)]
    by_state = {}
    for point, block in sorted(scenery.items()):
        by_state.setdefault(block,[]).append(point)
    return encode_template(size, palette, layout), by_state


def camera(site, scenery, key, lang):
    beats = site["beats"]
    if len(beats) != 3 or len({b["line"] for b in beats}) != 3:
        raise ValueError(f"Expected three distinct moments at {key}")
    frames, captions, subjects = [], [], []
    for i, beat in enumerate(beats):
        at = round(i / 3, 5)
        start, end = beat["from"], beat["to"]
        scale = beat.get("scale", 1 if start == end else .64)
        if beat.get("kind") == "item":
            scale = beat.get("scale",.72)
        subject = {"at": at, "subject": beat["subject"], "from": start, "to": end,
                   "scale": scale, "yaw": 150 if beat["angle"] == "right" else 205,
                   "sound": beat["sound"]}
        for field in ("via", "kind", "state", "switch"):
            if field in beat:
                subject[field] = beat[field]
        subjects.append(subject)
        offset = ANGLES[beat["angle"]]
        if i == 0:
            # Let the entire shop come back into view before following the hands and tools.
            side = 1 if site["approach"][0]>0 else -1
            for t in (0,.115):
                frames.append({"at":t, "eye":[side*4.4,3.9,6.3], "target":[0,1.3,-2]})
        for t, position in ((.19 if i==0 else at,start),(round((i+.86)/3,5),end)):
            target = plus(position,(0,.18,0))
            frames.append({"at":t, "eye":plus(target,[v*1.24 for v in offset]),"target":target})
        caption = f"echoes.memory.{key}.{i+1}"
        lang[caption] = beat["line"]
        captions.append({"at": at, "text": caption})
    frames.append(dict(frames[-1], at=1))
    return {"wideOffset": site["approach"], "captions": captions, "camera": frames, "subjects": subjects,
            "scenery": scenery, "worker": site["worker"]}
