"""Build the approved Infinity Trident on a 48-texel grid.

Run Blender in background mode with --python hexagens/art/infinity_trident.py.
The closed source meshes are retained in the Blender master. Minecraft uses the
same baked mesh for the held and thrown trident.
"""
import bmesh
import bpy
from pathlib import Path
import sys

ART = Path(__file__).resolve().parent
sys.path.insert(0, str(ART))
from infinity import ASSETS, PALETTE, display_color, parts, png, prism, box, write_json
from pixelgrid import bake

STONES = {
    "trident_stone": (19, 19, 19, 255),
    "trident_bevel": (28, 27, 29, 255),
    "trident_crystal_violet": (141, 66, 240, 222),
    "trident_crystal_blue": (49, 72, 206, 228),
    "trident_crystal_azure": (48, 156, 244, 229),
    "trident_crystal_ice": (155, 239, 255, 239),
}

PART_NAMES = []


def solid(name, faces):
    vertices, polygons = faces
    parts.append((vertices, polygons))
    PART_NAMES.append(name)


def surround(name, cx, sections, bands, caps):
    # Each course is an octagonal section with planar main faces and cut corners.
    profile = [(-.65, -1), (.65, -1), (1, -.65), (1, .65),
               (.65, 1), (-.65, 1), (-1, .65), (-1, -.65)]
    verts = [(cx + shift + sx * width, y, sz * depth)
             for y, width, depth, shift in sections for sx, sz in profile]
    faces = [(list(range(8)), caps[0])]
    for band, finishes in enumerate(bands):
        base = 8 * band
        for i, key in enumerate(finishes):
            j = (i + 1) % 8
            faces.append(([base + i, base + j, base + j + 8, base + i + 8], key))
    faces.append((list(range(len(verts) - 8, len(verts)))[::-1], caps[1]))
    solid(name, (verts, faces))


def flat(name, profile, depth, finish):
    prism(profile, depth, finish)
    PART_NAMES.append(name)


def plate(name, x1, y1, x2, y2, depth, finish):
    box(x1, y1, x2, y2, depth, finish)
    PART_NAMES.append(name)


def tine(name, x, y, width, tall, tip_offset):
    dark, mid, bright, ice = ("trident_crystal_" + color for color in ("violet", "blue", "azure", "ice"))
    surround(name, x, [
        (y, width * .65, width * .58, 0),
        (y + tall * .33, width, width * .79, 0),
        (y + tall * .61, width * .96, width * .72, tip_offset * .25),
        (y + tall * .81, width * .55, width * .46, tip_offset * .58),
        (y + tall - .55, width * .13, width * .17, tip_offset),
        (y + tall, .19, .17, tip_offset),
    ], [(dark, mid, dark, bright, mid, dark, mid, bright),
        (mid, bright, mid, bright, mid, dark, dark, mid),
        (mid, ice, bright, ice, mid, bright, mid, bright),
        (bright, ice, ice, ice, bright, ice, bright, ice), (ice,) * 8], (dark, ice))


stone = ("trident_stone", "trident_bevel") * 4
surround("Voidstone shaft", 24, [(2, 1.05, 1.2, 0), (4, 1.55, 1.65, 0), (26.5, 1.55, 1.65, 0),
                                 (29, 1.32, 1.4, 0)], [stone] * 3, ("carbon", "carbon"))
surround("Ribbed grip", 24, [(2.8, 1.65, 1.7, 0), (4, 1.85, 1.85, 0), (9.5, 1.85, 1.85, 0),
                             (10.4, 1.55, 1.65, 0)], [("wrap", "carbon") * 4] * 3, ("carbon", "carbon"))
for y in (4.6, 6.6, 8.6):
    surround(f"Grip ridge {y}", 24, [(y, 2.55, 2.55, 0), (y + .76, 2.55, 2.55, 0)],
             [("trident_bevel", "wrap") * 4], ("wrap", "wrap"))
plate("Heel collar", 22, 2, 26, 3.5, 4.1, "brass")
plate("Grip collar", 21.75, 9.8, 26.25, 11.15, 4.25, "copper")
plate("Grip shoulder", 21.35, 10.35, 26.65, 11.15, 5.45, "brass")
plate("Heel cap", 22, .75, 26, 2.2, 4.4, "gunmetal")
plate("Heel indicator", 23.4, 1, 24.6, 1.9, 4.45, "cyan")

# One continuous fork yoke with squared elbows, leaving two open slots at the head.
flat("Fork yoke", [(13.85, 33.75), (13.85, 29.9), (17.1, 26.75), (30.9, 26.75),
                   (34.15, 29.9), (34.15, 33.75), (31.4, 33.75), (31.4, 31),
                   (29.65, 29.7), (18.35, 29.7), (16.6, 31), (16.6, 33.75)], 4.1, "gunmetal")
plate("Yoke sleeve", 21.4, 24.8, 26.6, 27.4, 5.25, "copper")
plate("Yoke collar", 21.2, 26.05, 26.8, 27.4, 5.5, "brass")
plate("Central socket", 21.15, 27.2, 26.85, 34.15, 5.7, "carbon")
plate("Central bezel", 21.6, 27.65, 26.4, 31.15, 6.25, "trident_bevel")
plate("Central inset", 22, 28, 26, 31, 7, "trident_stone")
plate("Central light", 22.9, 28.8, 25.1, 30, 8, "cyan")
for side in (-1, 1):
    flat("Yoke bevel", [(24+side*x,y) for x,y in ((3,28),(6.5,28),(9,30.5),(9,32),(8,32),(8,31),(6,29),(3,29))],
         5, "trident_bevel")

for name, x, y, w, h, slant in (("Left", 15.2, 33.5, 2.3, 10.4, -1.35),
                                ("Center", 24, 35.3, 2.9, 12.1, 0),
                                ("Right", 32.8, 33.5, 2.3, 10.4, 1.35)):
    plate(f"{name} shard socket", x - w * .73, y - 1.75, x + w * .73, y + .35, w * 1.6, "carbon")
    tine(f"{name} Infinity Crystal", x, y, w, h, slant)
    # A diagonal cut through each broad face catches the sky. Keeping its
    # planes one texel apart preserves the two colours after voxelization.
    flat(f"{name} ice bevel", [(x-.2,y+h*.65),(x+w*.98,y+h*.48),
         (x+w*.83,y+h*.67),(x+slant,y+h*.95)],w*1.11,"trident_crystal_ice")
    flat(f"{name} amethyst foot", [(x-w*.69,y+.9),(x+.05,y+.9),
         (x+w*.61,y+h*.48),(x-w*.66,y+h*.34)],w*1.52,"trident_crystal_violet")
    plate(f"{name} collar", x - w * .79, y - .22, x + w * .79, y + .85, w * 1.62, "brass")
    plate(f"{name} seat", x - w * .86, y - .73, x + w * .86, y + .04, w * 1.79, "copper")
    plate(f"{name} indicator", x - .63, y - 1.75, x + .63, y - .69, w * 1.88, "cyan")


def write_textures():
    for key, (r, g, b, alpha) in STONES.items():
        def texel(x, y):
            # Coarse mineral patches retain the value of the near-black base.
            offset = ((x // 2 * 7 + y // 2 * 11 + (x // 2) * (y // 2)) % 9) - 4
            return (*(min(255, max(0, v + offset)) for v in (r, g, b)), alpha)

        png(ASSETS / "textures/item/infinitum" / (key + ".png"), 48, 48, texel)


def extend_shaft(y):
    # Add 15 texels between the grip collar and fork sleeve. Each end keeps its proportions.
    along_shaft = min(1, max(0, (y - 11.15) / (24.8 - 11.15)))
    return y + 15 * (along_shaft - .5)


def source_meshes():
    materials = {}
    for key, color in (PALETTE | {name: color[:3] for name, color in STONES.items()}).items():
        material = bpy.data.materials.new(key)
        material.diffuse_color = display_color(color)
        materials[key] = material

    source = []
    for name, (verts, faces) in zip(PART_NAMES, parts, strict=True):
        mesh = bpy.data.meshes.new(name)
        mesh.from_pydata([(x - 24, -z, extend_shaft(y)) for x, y, z in verts], [], [ids for ids, _ in faces])
        for key in dict.fromkeys(key for _, key in faces):
            mesh.materials.append(materials[key])
        for polygon, (_, key) in zip(mesh.polygons, faces, strict=True):
            polygon.material_index = list(mesh.materials.keys()).index(key)

        bm = bmesh.new()
        bm.from_mesh(mesh)
        bmesh.ops.recalc_face_normals(bm, faces=list(bm.faces))
        assert all(edge.is_manifold for edge in bm.edges), name
        assert bm.calc_volume(signed=True) > 0, name
        bm.to_mesh(mesh)
        bm.free()
        assert not mesh.validate(verbose=True), name

        obj = bpy.data.objects.new(name, mesh)
        bpy.context.scene.collection.objects.link(obj)
        source.append(([(v.co.x + 24, v.co.z, -v.co.y + 24) for v in mesh.vertices],
                       [(list(p.vertices), mesh.materials[p.material_index].name) for p in mesh.polygons]))
    return source


def output(facets):
    keys = sorted({name for name, _ in facets})
    facets = [[key, [[round(n / 3, 5) for n in p] for p in face]] for key, face in facets]
    display = {
        "firstperson_righthand": {"rotation": [0, -75, 22], "translation": [1.5, 4, .5], "scale": [.95] * 3},
        "firstperson_lefthand": {"rotation": [0, 75, -22], "translation": [1.5, 4, .5], "scale": [.95] * 3},
        "thirdperson_righthand": {"rotation": [72, 0, 0], "translation": [0, 1.5, 2], "scale": [1.65] * 3},
        "thirdperson_lefthand": {"rotation": [72, 0, 0], "translation": [0, 1.5, 2], "scale": [1.65] * 3},
        "ground": {"translation": [0, 3, 0], "scale": [.65] * 3},
        "fixed": {"rotation": [0, 180, -25], "scale": [.9] * 3},
    }
    model = {"fabric:type": "hexagens:machined", "ambientocclusion": False, "display": display,
             "textures": {**{key: "hexagens:item/infinitum/" + key for key in keys},
                          "particle": "hexagens:item/infinitum/trident_stone"}, "facets": facets}
    write_json(ASSETS / "models/item/infinity_trident.json", model)

    throw_display = {**display}
    for hand in ("righthand", "lefthand"):
        throw_display["thirdperson_" + hand] = {"rotation": [-90, 0, 0], "translation": [0, 2, -1], "scale": [1.65] * 3}
    write_json(ASSETS / "models/item/infinity_trident_throwing.json", {**model, "display": throw_display})


if __name__ == "__main__":
    bpy.ops.wm.read_factory_settings(use_empty=True)
    write_textures()
    source = source_meshes()
    facets = bake(source, step=1)
    assert 80 < len(facets) < 1500
    assert all(0 <= x <= 48 and -8 <= y <= 56 and 0 <= z <= 48 for _, face in facets for x, y, z in face)
    output(facets)
    for screen in bpy.data.screens:
        for area in screen.areas:
            if area.type == "VIEW_3D":
                area.spaces.active.shading.color_type = "MATERIAL"
                area.spaces.active.region_3d.view_location = (0, 0, 24)
                area.spaces.active.region_3d.view_distance = 75
    bpy.context.preferences.filepaths.save_version = 0
    bpy.ops.wm.save_as_mainfile(filepath=str(ART / "infinity_trident.blend"), compress=True)
    print(f"Infinity Trident: {len(source)} closed components, {len(facets)} exposed faces.")
