"""Build a vanilla structure template for the two-deck ore lift, in local east-facing coordinates."""
import gzip
import io
import struct


def _string(value):
    data = value.encode("utf-8")
    return struct.pack(">H", len(data)) + data


def _nbt(value):
    """Only the NBT types used by this template and its dropper inventory."""
    if isinstance(value, bytes):
        return 1, value
    if isinstance(value, int):
        return 3, struct.pack(">i", value)
    if isinstance(value, str):
        return 8, _string(value)
    if isinstance(value, list):
        parts = [_nbt(item) for item in value]
        kind = parts[0][0] if parts else 0
        if any(t != kind for t, _ in parts):
            raise ValueError("NBT lists must share a tag type")
        return 9, struct.pack(">Bi", kind, len(parts)) + b"".join(data for _, data in parts)
    if isinstance(value, dict):
        fields = bytearray()
        for name, child in value.items():
            kind, data = _nbt(child)
            fields.extend(bytes([kind]) + _string(name) + data)
        return 10, bytes(fields) + b"\0"
    raise TypeError(type(value))


def ore_lift_template():
    palette, layout = [], {}

    def put(x, y, z, block, entity=None, **state):
        entry = {"id": block if ":" in block else "minecraft:" + block}
        if state:
            entry["properties"] = state
        if entry not in palette:
            palette.append(entry)
        layout[x, y, z] = {"pos": [x, y, z], "state": palette.index(entry)}
        if entity:
            layout[x, y, z]["nbt"] = entity

    # The open frontage faces south. Cut out the interior on sloping sites.
    for x in range(9):
        for z in range(8):
            put(x, 0, z, "cobblestone" if (x + 2*z) % 5 else "mossy_cobblestone")
            for y in range(1, 5):
                put(x, y, z, "air")
            if z <= 5:
                put(x, 5, z, "spruce_slab", type="bottom")
    for x in (0, 8):
        for z in (0, 5):
            for y in range(1, 5):
                put(x, y, z, "stripped_spruce_log", axis="y")
    for x in range(9):
        put(x, 4, 0, "stripped_spruce_log", axis="x")
        put(x, 4, 5, "stripped_spruce_log", axis="x")
        for y in (1, 2):
            put(x, y, 0, "stone_bricks" if (x+y) % 4 else "cracked_stone_bricks")
    for x in range(4, 8):
        put(x, 1, 2, "spruce_planks")
    put(7, 1, 3, "spruce_stairs", facing="north")
    put(1, 3, 0, "torch")
    put(7, 3, 0, "torch")
    # A short tram siding leads into the timber headframe. Hang the hoist chain
    # over the cradle and leave both the deck and the delivery hoppers accessible.
    for x in (1, 2, 3):
        put(x, 1, 2, "rail", shape="east_west")
    for z in range(1, 5):
        put(4, 4, z, "stripped_spruce_log", axis="z")
    put(4, 3, 3, "iron_chain", axis="y")
    put(4, 3, 1, "lantern", hanging="true")
    for x in (6, 7):
        put(x, 1, 1, "spruce_planks")
    put(6, 2, 1, "spruce_fence", east="true")
    put(7, 2, 1, "spruce_fence", west="true")

    # A real dropper lifts ore into two hoppers. The comparator reads the second
    # hopper, where the hopper-to-hopper cooldown produces a visible receipt.
    put(3, 1, 3, "afterhours_relics:archive_relay", facing="east")
    put(4, 1, 3, "dropper", {"id":"minecraft:dropper","Items":[
        {"Slot":bytes([0]),"id":"minecraft:raw_iron","count":32}]}, facing="up")
    for x in (4, 5):
        put(x, 2, 3, "hopper", facing="east")
    put(6, 2, 3, "barrel", facing="south")
    for x, z in ((5, 4), (5, 5), (4, 5), (3, 5), (2, 5)):
        put(x, 1, z, "stone_bricks")
    put(5, 2, 4, "comparator", facing="north", mode="compare")
    # Worldgen does not give dust a normal player-placement update in every rotation.
    put(5, 2, 5, "redstone_wire", north="side", west="side")
    # A single ingot gives the comparator only strength one. Boost it before
    # the wire descends, so the arriving load can actually ring the sender.
    put(4, 2, 5, "repeater", facing="east", delay="1")
    put(3, 2, 5, "redstone_wire", east="side", west="side")
    put(2, 2, 5, "redstone_wire", east="side", north="side")
    put(2, 1, 3, "redstone_wire", south="side", east="side")
    # (2,1,4) is the missing return contact, one step below the comparator run.
    return encode_template([9, 6, 8], palette, layout)


def encode_template(size, palette, layout):
    tag = {"DataVersion":5023, "size":size, "palette":palette,
           "blocks":list(layout.values()), "entities":[]}
    _, data = _nbt(tag)
    buffer = io.BytesIO()
    with gzip.GzipFile(fileobj=buffer, mode="wb", compresslevel=0, mtime=0) as archive:
        archive.write(b"\x0a\x00\x00" + data)
    return buffer.getvalue()
