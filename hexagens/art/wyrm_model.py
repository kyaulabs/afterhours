"""Void Wyrm anatomy and ore growths, in blocks before encounter scaling."""
import random
import struct
import zlib
import bpy
from mathutils import Vector


PALETTE = {
    "wyrm_rock": "4d3b61", "wyrm_shadow": "342540", "wyrm_ridge": "69537e",
    "wyrm_belly": "837379", "wyrm_horn": "b5adb7", "wyrm_bone": "ded4dd",
    "wyrm_membrane": "432c58", "wyrm_webshade": "332143",
    "wyrm_amethyst": "5130a1", "wyrm_facet": "a04df0", "wyrm_blue": "44befe",
    "wyrm_light": "9430f0", "wyrm_eye": "d64aff",
    "wyrm_slatescale": "594268", "wyrm_scute_edge": "685563", "wyrm_horn_root": "817381",
    "wyrm_crystal_core": "326cf2", "wyrm_crystal_blue": "3049c7",
    "wyrm_crystal_rim": "42c5f5", "wyrm_crystal_bleb": "6721ac",
}
EMISSIVE = {"wyrm_light", "wyrm_eye", "wyrm_blue", "wyrm_crystal_rim"}
WING_KNUCKLE = (3.81, .03, 2.18)
WING_TIP = (5.14, -.97, 1.27)


def write_skin(path):
    """Build the grayscale substrate tiles used by the color-tinted game mesh."""
    rng = random.Random(1507)
    coarse = [[rng.randrange(-13, 14) for _ in range(32)] for _ in range(32)]
    rows = []
    for y in range(128):
        row = bytearray([0])
        for x in range(128):
            tile = (x // 64) + 2 * (y // 64)
            mineral = coarse[y // 4][x // 4]
            if tile == 2:
                # Banded dark web with very low contrast across the membrane.
                value = 197 + mineral // 3 + ((x + 2 * y) // 7 % 5) * 3
            else:
                value = (208, 196, 0, 225)[tile] + int(mineral * (1.45 if tile == 0 else 1)) + rng.randrange(-3, 4)
            row.extend((value, value, value))
        rows.append(row)

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 128, 128, 8, 2, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(b"".join(rows))) + chunk(b"IEND", b""))


def model(Creature, materials):
    creature = Creature("void_wyrm")

    def shell(name, bone, rings, color, ridge=None):
        """Sweep chamfered sections down the spine or along an articulated piece."""
        if rings[-1][1] < rings[0][1]:
            rings = list(reversed(rings))
        points = []
        for x, y, z, width, height in rings:
            for u, v in ((-.77, -1), (.77, -1), (1, -.63), (1, .63),
                         (.77, 1), (-.77, 1), (-1, .63), (-1, -.63)):
                points.append((x + u * width, y, z + v * height))
        last = len(points) - 8
        faces = [tuple(range(8)), tuple(reversed(range(last, last + 8)))]
        for base in range(0, last, 8):
            for edge in range(8):
                a, b = base + edge, base + (edge + 1) % 8
                faces.append((a, a + 8, b + 8, b))
        obj = creature.mesh(name, bone, points, faces, color)
        if ridge:
            obj.data.materials.append(materials[ridge])
            for face in obj.data.polygons[2:]:
                if (face.index - 2) % 8 in (2, 4, 6):
                    face.material_index = 1
        return obj

    shell("Continuous ribcage", "body", [
        (0, -2.85, 1.38, .65, .62), (0, -2.20, 1.62, 1.20, .95),
        (0, -1.14, 1.76, 1.43, 1.02), (0, .03, 1.91, 1.53, 1.13),
        (0, 1.04, 1.98, 1.42, 1.17), (0, 1.65, 1.95, 1.03, .94),
    ], "wyrm_rock", "wyrm_shadow")
    creature.joint("neck0", "body", (0, 1.12, 2.32))
    creature.joint("neck1", "neck0", (0, .72, .74))
    creature.joint("skull", "neck1", (0, .73, .92))
    creature.joint("jaw", "skull", (0, .02, -.37))
    shell("Lower neck", "neck0", [
        (0, -.37, -.45, .83, .72), (0, .13, -.06, .82, .81),
        (0, .54, .47, .66, .70), (0, .90, .89, .51, .51),
    ], "wyrm_rock", "wyrm_shadow")
    shell("Upper neck", "neck1", [
        (0, -.28, -.32, .62, .56), (0, .17, .20, .57, .61),
        (0, .55, .67, .47, .51), (0, .85, 1.01, .38, .38),
    ], "wyrm_rock", "wyrm_shadow")
    shell("Armored skull and broad snout", "skull", [
        (0, -.55, .06, .57, .45), (0, -.16, .09, .82, .51),
        (0, .27, .10, .78, .49), (0, .53, .01, .61, .37),
        (0, 1.37, -.01, .57, .34), (0, 1.48, -.03, .51, .30),
    ], "wyrm_rock", "wyrm_ridge")
    shell("Lower jaw", "jaw", [
        (0, -.20, -.11, .67, .22), (0, .38, -.08, .62, .19),
        (0, 1.20, -.11, .53, .13), (0, 1.42, -.10, .45, .11),
    ], "wyrm_shadow", "wyrm_rock")
    for bone, rows in (
        ("body", [(1.59, 1.39, 1.32), (1.70, 1.73, 1.33), (1.81, 2.08, 1.28), (1.96, 2.41, 1.22)]),
        ("neck0", [(.98, .36, 1.17), (1.16, .67, 1.11)]),
        ("neck1", [(.69, .20, 1.02), (.84, .48, .94), (.96, .72, .85)]),
    ):
        for y, z, width in rows:
            throat_scute(creature, materials, bone, y, z, width)

    for side in (-1, 1):
        # The close-set square eye sits under a projected bony brow.
        creature.plate("Recessed orbit", "skull", (side * .75, .10, .20), (.16, .48, .29), "wyrm_shadow")
        eye = f"eye{side}"
        center = Vector((side * .795, .27, .22))
        creature.joint(eye, "skull", center)
        creature.link("Violet eye", eye, Vector((side * .836, .12, .235)) - center,
                      Vector((side * .754, .42, .211)) - center, (.058, .153), (.11, .113), "wyrm_eye")
        creature.link("Angular brow", "skull", (side * .76, -.30, .40), (side * .67, .54, .31),
                      (.37, .29), (.28, .16), "wyrm_ridge")
        creature.link("Cheek plate", "skull", (side * .70, -.30, -.06), (side * .64, .58, -.19),
                      (.36, .50), (.18, .22), "wyrm_rock")
        creature.plate("Nostril", "skull", (side * .357, 1.485, .066), (.125, .053, .133), "wyrm_shadow")
        horn = shell("Swept ivory horn", "skull", [
            (side * .57, -.25, .45, .245, .25), (side * .73, -.62, .66, .229, .20),
            (side * 1.02, -1.04, .83, .181, .17), (side * 1.23, -1.49, .97, .123, .13),
            (side * 1.32, -1.89, 1.20, .072, .088), (side * 1.34, -2.15, 1.50, .022, .035),
        ], "wyrm_horn", "wyrm_bone")
        horn.data.materials.append(materials["wyrm_horn_root"])
        for face in horn.data.polygons:
            if face.center.y > -.71:
                face.material_index = 2
        creature.link("Temporal scale", "skull", (side * .70, -.12, .41),
                      (side * .63, -.61, .15), (.35, .31), (.24, .23), "wyrm_slatescale")
        creature.link("Cheek edge", "skull", (side * .78, -.23, -.10),
                      (side * .64, .33, -.23), (.15, .18), (.14, .089), "wyrm_slatescale")
        for i, (y, height) in enumerate(((1.30, .68), (.98, .27), (.67, .22))):
            x = side * (.38 + (2 - i) * .036)
            creature.link("Upper fang", "skull", (x, y, -.22), (x - side * .026, y - .065, -.22 - height),
                          (.26 if i == 0 else .16, .22 if i == 0 else .16), (.12, .099), "wyrm_bone")
        for bone, y, z, width in (("neck0", .18, .25, .72), ("neck0", .50, .56, .64),
                                   ("neck1", .13, .40, .52), ("neck1", .41, .70, .46)):
            creature.link("Neck collar scale", bone, (side * (width - .06), y + .12, z - .13),
                          (side * (width + .11), y - .21, z + .14), (.43, .28), (.31, .17), "wyrm_ridge")

    legs(creature)
    tail(creature, shell)
    infection(creature, materials, shell)
    for side in (-1, 1):
        wing(creature, materials, side)
    articulate_spine(creature)
    return creature


def articulate_spine(creature):
    """Carry the limbs and hard scales with the two ends of a continuous ribcage."""
    body = creature.bones["body"]
    chest = creature.joint("chest", "body", (0, .67, 1.96))
    hips = creature.joint("hips", "body", (0, -1.48, 1.64))
    attachments = {chest: ["neck0", *(f"wing{s}" for s in (-1, 1)), *(f"leg0_{s}0" for s in (-1, 1))],
                   hips: ["tail0", *(f"leg1_{s}0" for s in (-1, 1))]}
    for section, names in attachments.items():
        parent = creature.bones[section]
        for name in names:
            bone = creature.bones[name]
            bone.parent = parent
            bone.location -= parent.location
    bpy.context.view_layer.update()
    for obj in creature.meshes:
        if obj.parent != body:
            continue
        for name, direction, origin, width in ((chest, 1, -.48, 1.38), (hips, -1, .56, 1.44)):
            group = obj.vertex_groups.new(name=name)
            used = False
            for vertex in obj.data.vertices:
                u = max(0, min(1, (vertex.co.y * direction - origin) / width))
                if u:
                    group.add([vertex.index], u*u*(3-2*u), 'REPLACE')
                    used = True
            if used:
                hook = obj.modifiers.new(name, 'HOOK')
                hook.object = creature.bones[name]
                hook.vertex_group = group.name
                hook.matrix_inverse = hook.object.matrix_world.inverted() @ obj.matrix_world
            else:
                obj.vertex_groups.remove(group)


def throat_scute(creature, materials, bone, y, z, width):
    # Lock each face to the front slope of the neck and tuck its lower lip into the next plate.
    border = [(-.39, -.19), (.39, -.19), (.50, -.098), (.48, .12),
              (.36, .20), (-.36, .20), (-.48, .12), (-.50, -.098)]
    rear = [(x * width, y + dz * .44 - .22, z + dz) for x, dz in border]
    front = [(x * width * .89, y + dz * .44, z + dz * .91) for x, dz in border]
    faces = [tuple(reversed(range(8))), tuple(range(8, 16))]
    for i in range(8):
        j = (i + 1) % 8
        faces.append((i, j, j + 8, i + 8))
    plate = creature.mesh("Broad overlapping throat plate", bone, rear + front, faces, "wyrm_belly")
    plate.data.materials.append(materials["wyrm_scute_edge"])
    for polygon in plate.data.polygons:
        if polygon.index != 1:
            polygon.material_index = 1


def legs(creature):
    for i, (base, knee, toe, breadth) in enumerate((
        ((1.03, 1.11, 1.83), (1.38, 1.30, .92), (1.60, 1.63, .30), 1.00),
        ((1.01, -1.64, 1.76), (1.41, -2.04, .87), (1.55, -1.71, .30), 1.12),
    )):
        for side in (-1, 1):
            points = [(side * x, y, z) for x, y, z in (base, knee, toe)]
            root = f"leg{i}_{side}"
            creature.chain(root, "body", points, [(breadth, breadth * 1.04), (.80, .89), (.58, .56)],
                           "wyrm_rock")
            creature.link("Shoulder mantle" if i == 0 else "Haunch guard", root + "0",
                          (side * .20, .18, .26), (side * .43, -.01, -.39), (.89, .84), (.61, .57),
                          "wyrm_ridge")
            creature.link("Foreleg scales", root + "1", (side * .14, .27, -.06),
                          (side * .23, .44, -.47), (.56, .39), (.49, .25), "wyrm_shadow")
            for row, (y, z, width) in enumerate(((.28, -.02, .45), (.14, -.24, .40), (.05, -.42, .30))):
                x = side * (.37 + (i == 1) * .035)
                creature.link("Shingle over the limb", root + "0", (x, y + .11, z + .10),
                              (x + side * .055, y - .17, z - .13), (width, .18), (width * .73, .13),
                              "wyrm_slatescale" if row % 2 == 0 else "wyrm_ridge")
            paw = creature.joint(root + "paw", root + "1", Vector(points[2]) - Vector(points[1]))
            creature.plate("Weight-bearing paw", paw, (0, .10, -.11), (.80, .91, .38), "wyrm_shadow")
            claws = paw
            if i == 0:
                claws = creature.joint(root + "claws", paw, (0, .38, -.05))
            for x in (-.245, 0, .245):
                start = Vector((x, 0, 0) if i == 0 else (x, .44, -.05))
                end = start + Vector((0, .31 - abs(x) * .24, -.057))
                creature.link("Square foot claw", claws, start, end, (.205, .23), (.165, .15), "wyrm_bone")


def tail(creature, shell):
    points = [(0, -2.24, 1.49), (0, -3.41, 1.20), (0, -4.54, .92),
              (0, -5.65, .70), (0, -6.73, .51), (0, -7.68, .40)]
    widths = [(1.58, 1.29), (1.33, 1.06), (1.09, .88), (.83, .72), (.65, .58), (.31, .34)]
    creature.chain("tail", "body", points, widths, "wyrm_rock")
    for i, ((a, b), (w, h)) in enumerate(zip(zip(points, points[1:]), widths)):
        delta = Vector(b) - Vector(a)
        bone = f"tail{i}"
        # The raised, stepped dorsal scute overlaps the preceding segment at the articulated seam.
        shell("Tail dorsal scute", bone, [
            (0, -.17, h * .54, w * .27, .16), (0, -.48, delta.z * .36 + h * .56, w * .30, .14),
            (0, delta.y * .83, delta.z * .83 + h * .37, w * .20, .10),
        ], "wyrm_ridge", "wyrm_rock")


def crystal(creature, materials, name, bone, start, end, width):
    a, b = Vector(start), Vector(end)
    axis = (b - a).normalized()
    u = axis.cross(Vector((0, 0, 1)) if abs(axis.z) < .86 else Vector((1, 0, 0))).normalized()
    v = axis.cross(u)
    corners = (u, u * .38 + v * .86, -u * .83 + v * .53, -u * .91 - v * .43, u * .25 - v * .79)
    # Short faces in the profile are the cyan cleavage edges between the broad blue facets.
    profile = [corner.lerp(corners[(i + step) % len(corners)], .12)
               for i, corner in enumerate(corners) for step in (-1, 1)]
    stride = len(profile)
    sections = ((0, .61), (.39, 1), (.73, .72), (.91, .32))
    points = [a.lerp(b, t) + radial * width * girth + v * width * t * .14
              for t, girth in sections for radial in profile]
    points.append(b + v * width * .19)
    faces = [tuple(reversed(range(stride)))]
    shade = [0]
    faces_by_ring = ((0, 1, 3, 0, 3), (2, 5, 2, 1, 5), (2, 2, 5, 2, 2))
    edges_by_ring = ((3, 3, 3, 3, 3), (6, 5, 6, 5, 6), (6, 6, 6, 6, 6))
    for ring, palette in enumerate(faces_by_ring):
        for edge in range(stride):
            facet = edge // 2
            i, j = ring * stride + edge, ring * stride + (edge + 1) % stride
            faces.append((i, j, j + stride, i + stride))
            shade.append(palette[facet] if edge % 2 else edges_by_ring[ring][facet])
    end_ring = (len(sections) - 1) * stride
    for edge in range(stride):
        faces.append((end_ring + edge, end_ring + (edge + 1) % stride, len(points) - 1))
        shade.append(4 if edge % 2 == 0 else 2)
    growth = creature.mesh(name, bone, points, faces, "wyrm_amethyst")
    for material in ("wyrm_facet", "wyrm_crystal_core", "wyrm_crystal_bleb",
                     "wyrm_blue", "wyrm_crystal_blue", "wyrm_crystal_rim"):
        growth.data.materials.append(materials[material])
    for polygon, material in zip(growth.data.polygons, shade):
        polygon.material_index = material
    return growth


def infection(creature, materials, shell):
    for i, (y, z, width) in enumerate(((1.04, 3.00, .38), (.43, 3.02, .40), (-.20, 3.03, .35),
                                       (-.91, 2.85, .31), (-1.67, 2.64, .25), (-2.27, 2.45, .18))):
        for side in (-1, 1):
            x = side * (.47 - i * .035)
            shell("Broken host rock", "body", [
                (x, y - .21, z - .04, width * .85, .24),
                (x, y + .03, z + .08, width * 1.19, .26),
                (x, y + .25, z, width * .79, .16),
            ], "wyrm_shadow", "wyrm_ridge")
            crystal(creature, materials, "Dorsal infinity crystal", "body", (x, y, z),
                    (x + side * width * 1.92, y - .64 - width * .28, z + width * (2.78 if i < 3 else 2.05)), width)
            if i % 2 == 0:
                crystal(creature, materials, "Lesser crystal", "body", (x + side * .12, y + .20, z),
                        (x + side * .36, y + .07, z + width * 1.24), width * .46)
    for side in (-1, 1):
        for i in range(5):
            y = 1.21 - i * .65
            width = (1.36, 1.45, 1.45, 1.41, 1.25)[i]
            z = 2.39 - max(0, -y) * .20
            creature.link("Overlapping flank scale", "body", (side * (width - .04), y + .29, z + .22),
                          (side * (width + .07), y - .29, z - .14), (.43, .68), (.42, .40), "wyrm_rock")
            creature.link("Tapered secondary flank scale", "body", (side * (width - .01), y + .12, z - .20),
                          (side * (width + .10), y - .30, z - .51), (.32, .30), (.17, .16),
                          "wyrm_slatescale")
            if i > 0:
                crystal(creature, materials, "Flank breach", "body", (side * (width - .05), y, z - .48),
                        (side * (width + .22), y - .18, z - .11), .095 + (i % 2) * .028)
        for i, width in enumerate((.70, .55, .43)):
            crystal(creature, materials, "Ore along the tail", f"tail{i}", (side * width, -.36, .12),
                    (side * (width + .14), -.58, .37), .105 - .017 * i)
            creature.link("Tail seam scale", f"tail{i}", (side * (width - .04), -.12, .31),
                          (side * (width + .015), -.53, .22), (.24, .15), (.12, .10), "wyrm_slatescale")
        # A broken seam connects the ore in the shoulder to the side of the neck.
        for bone, path in (
            ("neck0", [(side * .77, -.28, -.17), (side * .81, .07, .06),
                       (side * .72, .30, .30), (side * .63, .56, .42), (side * .59, .74, .70)]),
            ("neck1", [(side * .60, -.16, .03), (side * .55, .12, .25),
                       (side * .51, .25, .48), (side * .47, .55, .57), (side * .38, .68, .72)]),
        ):
            fissure(creature, bone, path, .095)


def fissure(creature, bone, points, width):
    for index, (a, b) in enumerate(zip(points, points[1:])):
        size = width * (.70 if index % 2 else 1)
        start, end = Vector(a), Vector(b)
        bend = start.lerp(end, .49) + Vector((size * .29, .01, -size * .18))
        creature.link("Amethyst under the fracture", bone, start, bend, (size, size * .67),
                      (size * .48, size * .52), "wyrm_facet")
        creature.link("Glowing fracture edge", bone, bend, end, (size * .51, size * .54),
                      (size * .64, size * .40), "wyrm_light" if index % 3 != 1 else "wyrm_crystal_bleb")


def wing(creature, materials, side):
    bone = f"wing{side}"
    creature.joint(bone, "body", (side * 1.04, .42, 2.75))

    def mirror(point):
        x, y, z = point
        return Vector((side * x, y, z))

    root, elbow, wrist, knuckle, outer = map(mirror, (
        (0, 0, 0), (.98, .27, 1.30), (2.25, .47, 2.35), WING_KNUCKLE, WING_TIP,
    ))
    tips = list(map(mirror, [
        (.39, -1.26, -.42), (1.41, -2.15, -1.12),
        (2.84, -2.37, -1.18), (4.28, -2.04, -.47), WING_TIP,
    ]))
    # The web trails a concave curve between each finger. Discrete steps retain the concept's pixel edge.
    edge = [root, elbow, wrist, knuckle, outer]
    for finger in range(3, -1, -1):
        a, b = tips[finger + 1], tips[finger]
        for t, inset in ((.19, .04), (.27, .125), (.43, .19), (.59, .19), (.72, .14), (.82, .055), (1, 0)):
            edge.append(a.lerp(b, t).lerp(wrist, inset))
    edge.append(mirror((.08, -.48, .05)))
    # The fan center is recessed behind the spar so every structural vertex on the edge can stay rigid.
    center = wrist.lerp(mirror((1.77, -1.10, .27)), .59)
    surface = [center, *edge]
    count = len(surface)
    underside = [p - Vector((0, 0, .065)) for p in surface]
    faces, rings = [], []
    for n in range(1, count):
        other = n + 1 if n + 1 < count else 1
        ring = (0, n, other) if side > 0 else (0, other, n)
        rings.append(ring)
        faces.append(ring)
    for a, b, c in rings:
        faces += [(a + count, c + count, b + count), (b, b + count, c + count, c)]
    membrane = creature.mesh("Scalloped wing web", bone, surface + underside, faces, "wyrm_membrane")
    membrane.data.materials.append(materials["wyrm_webshade"])
    for face in membrane.data.polygons:
        if face.index >= len(rings) or len(rings) * .45 < face.index < len(rings) * .70:
            face.material_index = 1
    for i, (a, b) in enumerate(zip((root, elbow, wrist, knuckle), (elbow, wrist, knuckle, outer))):
        width = (.42, .40, .38, .28)[i]
        creature.link("Load-bearing wing spar", bone, a, b, (width, width), (width * .60, width * .68), "wyrm_ridge")
    for i, tip in enumerate(tips[:-1]):
        root_on_spar = elbow if i == 0 else wrist
        width = .21 + i * .014
        creature.link("Wing finger", bone, root_on_spar, tip, (width, width), (.08, .095), "wyrm_rock")
        if i != 0:
            a = root_on_spar.lerp(tip, .22)
            b = root_on_spar.lerp(tip, .40)
            c = root_on_spar.lerp(tip, .59)
            a += Vector((side * .075, .09, .085))
            b += Vector((side * .025, .085, .09))
            c += Vector((side * .055, .075, .075))
            fissure(creature, bone, (a, b, c), .061)
            fork = b.lerp(center, .18) + Vector((0, .08, .04))
            fissure(creature, bone, (b, fork, fork.lerp(center, .15)), .039)
    for spot in (elbow, wrist):
        crystal(creature, materials, "Infinity in wing knuckle", bone, spot - Vector((0, 0, .11)),
                spot + Vector((side * .12, -.23, .30)), .187 if spot == wrist else .14)
    fissure(creature, bone, (root.lerp(elbow, .18) + Vector((side * .12, .20, .12)),
                            root.lerp(elbow, .52) + Vector((side * .10, .215, .19)),
                            elbow + Vector((side * .08, .18, .15)),
                            elbow.lerp(wrist, .43) + Vector((side * .07, .18, .14)),
                            elbow.lerp(wrist, .79) + Vector((side * .07, .13, .13))), .119)
