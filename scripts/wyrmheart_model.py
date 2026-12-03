"""Voxel model of the suspended Wyrm Heart and its glass-sided forge."""
def crucible_model(active):
    textures = dict(iron="pad_gasket", plate="pad_lower", edge="pad_cast", copper="pad_copper",
                    brass="pad_copper_edge", scale="borer_edge", dark="shadow", lamp="pad_lamp",
                    heart="wyrmheart_pulse" if active else "wyrmheart_facet")
    textures = {key: "hexagens:block/" + name for key, name in textures.items()}
    textures.update(glass="minecraft:block/glass", particle="hexagens:block/pad_gasket")
    elements = []
    faces = ("north", "south", "east", "west", "up", "down")

    def box(material, start, end, light=0, sides=faces, uv=None):
        element = {"from": start, "to": end, "faces": {side: {"texture": "#" + material} for side in sides}}
        if light:
            element["light_emission"] = light
        if uv:
            for face in element["faces"].values():
                face["uv"] = uv
        elements.append(element)

    # The plinth carries the copper jaws; the roof is carried by four corner posts.
    box("iron", [1,0,1], [15,1,15])
    box("edge", [1.5,1,1.5], [14.5,1.5,14.5])
    box("plate", [2,1.5,2], [14,3.5,14])
    box("iron", [2,3.5,2], [14,4,14])
    box("dark", [3,4,3], [13,4.25,13])
    for x in (2,12.5):
        for z in (2,12.5):
            box("iron", [x,4,z], [x+1.5,13,z+1.5])
            box("copper", [x-.125,4,z-.125], [x+1.625,4.75,z+1.625])
            box("edge", [x-.125,12.25,z-.125], [x+1.625,13.25,z+1.625])
    for x in (5.25,9.75):
        for z in (6,9):
            box("copper", [x,4.25,z], [x+1,5.1,z+1])
            box("brass", [x+.125,5.1,z+.125], [x+.875,5.6,z+.875])
    for side, start, end in (
        ("north",[3.5,4.5,2.5],[12.5,12.5,2.5]), ("south",[3.5,4.5,13.5],[12.5,12.5,13.5]),
        ("west",[2.5,4.5,3.5],[2.5,12.5,12.5]), ("east",[13.5,4.5,3.5],[13.5,12.5,12.5])):
        box("glass", start, end, sides=(side,), uv=[0,0,16,16])
    box("plate", [1.75,13,1.75], [14.25,14.5,14.25])
    box("iron", [2.5,14.5,2.5], [13.5,15.25,13.5])
    box("edge", [3.5,15.25,3.5], [12.5,15.75,12.5])
    box("copper", [6.25,15.75,6.25], [9.75,16,9.75])
    box("lamp", [7,16,7], [9,16,9], 12, ("up",))
    for z in (1.8,13.95):
        box("copper", [6.5,1.55,z], [9.5,3.45,z+.25])
        box("dark", [6.9,1.8,z-.05], [9.1,3.2,z+.3])
        box("lamp", [7.45,2.1,z-.1], [8.55,2.95,z+.35], 12)
    for x in (2.5,11.75):
        for z in (1.5,13.95):
            box("copper", [x,13.35,z], [x+1.5,14.25,z+.55])
    # A tapered, crystalline organ with real depth and two backswept scales.
    glow = 11 if active else 5
    for x0,y0,z0,x1,y1,z1 in (
        (7.5,5.75,7.5,8.5,6.5,8.5),(6.75,6.5,6.9,9.25,7.25,9.1),
        (6,7.25,6.5,10,8,9.5),(5.25,8,6.15,10.75,9.5,9.85),
        (5.5,9.5,6.5,7.75,10.25,9.5),(8.25,9.5,6.5,10.5,10.25,9.5)):
        box("heart", [x0,y0,z0], [x1,y1,z1], glow)
    for mirror in (False,True):
        for x0,y0,z0,x1,y1,z1 in (
            (5,8.75,6.4,6.25,10,9.7),(4.75,9.75,6.75,5.75,10.75,9.5),
            (5,10.75,7,6,11.5,9.4),(5.5,11.5,7.5,6.5,12,9.5),
            (6,12,8,6.75,12.45,9.25)):
            if mirror: x0,x1 = 16-x1,16-x0
            box("scale", [x0,y0,z0],[x1,y1,z1])
    for x,y in ((6.25,8),(7,8.25),(7.75,8.5),(8.5,9),(9.25,9.25)):
        for z in (6.13,9.85):
            box("lamp", [x,y,z],[x+.75,y+.35,z+.02], 15)
    return {"parent":"minecraft:block/block","textures":textures,"elements":elements}
