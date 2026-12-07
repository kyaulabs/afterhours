"""Evercoil's faceted shell and eight joint-driven tentacles."""
from math import cos, pi, radians, sin
from mathutils import Vector
import bpy

PALETTE = {
    "coil_shell": "292941", "coil_plate": "383854", "coil_edge": "474966",
    "coil_shadow": "1c1b30", "coil_recess": "141425", "coil_underside": "504961",
    "coil_cup": "777189", "coil_cup_edge": "948ca4", "coil_cup_wall": "564e69",
    "coil_blue": "3878ed", "coil_ice": "78e5ff", "coil_violet": "803be1",
    "coil_iris": "26326a", "coil_pupil": "111323",
}
EMISSIVE = {"coil_blue", "coil_ice", "coil_violet"}
UP = Vector((0, 0, 1))
CHAMFER = [(-.71, -1), (.71, -1), (1, -.64), (1, .61),
           (.73, 1), (-.73, 1), (-1, .61), (-1, -.64)]
# End angle and rise of each tip. Opposite arms keep a similar reach with different silhouettes.
TIP_PROFILES = (
    ((161, -.15), (193, .23)),
    ((209, .36), (147, -.21)),
    ((175, -.11), (192, .14)),
    ((152, .45), (207, .25)),
)


def skin(creature, name, bone, rings, color, bands, materials):
    """Cap a strip of matching sections, assigning each band a palette of face colors."""
    width = len(rings[0])
    points = [point for ring in rings for point in ring]
    faces = [tuple(reversed(range(width)))]
    shades = [color]
    for row, band in enumerate(bands):
        for i, shade in enumerate(band):
            a, b = row * width + i, row * width + (i + 1) % width
            faces.append((a, b, b + width, a + width))
            shades.append(shade)
    faces.append(tuple(range(len(points) - width, len(points))))
    shades.append(color)
    obj = creature.mesh(name, bone, points, faces, color)
    slots = {color: 0}
    for polygon, shade in zip(obj.data.polygons, shades):
        if shade not in slots:
            slots[shade] = len(obj.data.materials)
            obj.data.materials.append(materials[shade])
        polygon.material_index = slots[shade]
    return obj


def carapace(c, materials):
    profile = [(-.56, -1), (.56, -1), (1, -.46), (1, .14), (.82, .62),
               (.43, .95), (0, 1), (-.43, .95), (-.82, .62), (-1, .14), (-1, -.46)]
    sections = [
        (-2.72, 1.59, .12, .10), (-2.48, 1.64, .45, .29),
        (-1.92, 1.55, .86, .58), (-1.36, 1.48, 1.19, .85),
        (-.79, 1.46, 1.38, .92), (-.22, 1.43, 1.40, .87),
        (.28, 1.34, 1.28, .78), (.73, 1.16, .97, .61),
        (1.02, .96, .52, .39),
    ]
    rings = [[(x * w, y - abs(x) * .12, z + height * v) for x, v in profile]
             for y, z, w, height in sections]
    bands = []
    for row in range(len(rings) - 1):
        bands.append(["coil_shadow", "coil_shadow", "coil_underside", "coil_shell",
                      "coil_plate", "coil_shell" if row % 3 == 1 else "coil_plate",
                      "coil_plate", "coil_plate", "coil_shell", "coil_underside", "coil_shadow"])
    skin(c, "tapered mantle shell", "body", rings, "coil_shell", bands, materials)

    # Overlapping shell edges shelter the eyes and taper into the forehead.
    for side in (-1, 1):
        path = [(.29, -1.79, 2.03, .09), (.76, -1.37, 2.09, .22),
                (1.19, -.72, 1.98, .32), (1.35, -.02, 1.70, .30),
                (1.18, .60, 1.54, .27), (.86, .97, 1.48, .23),
                (.48, 1.15, 1.41, .19), (.19, 1.23, 1.29, .12)]
        lips = [[(side * (x + u * w), y - abs(u) * .05, z + v * (.07 + w * .25))
                 for u, v in CHAMFER] for x, y, z, w in path]
        skin(c, "continuous overhanging brow", "body", lips, "coil_shadow",
             [["coil_shadow", "coil_shadow", "coil_shell", "coil_edge",
               "coil_plate", "coil_edge", "coil_plate", "coil_shadow"]] * 7, materials)
        for index in range(3):
            y = -1.95 + index * .51
            x = side * (.67 + index * .20)
            c.link("overlapping mantle skirt", "body", (x, y, 1.80 + index * .02),
                   (x + side * .21, y + .52, 1.25 - index * .04),
                   (.38, .23), (.46, .12), "coil_shell")
        c.link("retracted beak", "body", (side * .17, .54, .67),
               (side * .045, 1.18, .51), (.29, .21), (.08, .11), "coil_recess")

    # The spiral inlay sits in a chamfered plate on the sloping dorsal crest.
    center = Vector((0, -.79, 2.37))
    cross = Vector((1, 0, 0))
    along = Vector((0, 1, -.19)).normalized()
    normal = cross.cross(along)
    corners = [Vector((cos(i * pi / 4 + pi / 8), sin(i * pi / 4 + pi / 8))) for i in range(8)]
    rings = [[center + cross * x * w + along * y * length + normal * lift for x, y in corners]
             for w, length, lift in ((.72, 1.03, -.25), (.76, .98, -.018), (.63, .86, .028))]
    skin(c, "dorsal inlay shield", "body", rings, "coil_shadow",
         [["coil_shell"] * 8, ["coil_plate"] * 8], materials)

    rings = []
    for i in range(37):
        angle = i * pi / 10
        radius = .70 - .0167 * i
        base = center + cross * (cos(angle) * radius * .79) + along * (sin(angle) * radius * 1.11)
        side = (cross * cos(angle) + along * sin(angle)).normalized()
        rings.append([base + side * (u * .029) + normal * v for u, v in
                      ((-1, .025), (1, .025), (1, .043), (-1, .043))])
    bands = []
    for i in range(len(rings) - 1):
        shade = "coil_ice" if i in (5, 6, 7, 24, 25) else "coil_blue" if i % 19 in range(3, 13) else "coil_violet"
        bands.append(["coil_iris", "coil_iris", shade, "coil_iris"])
    skin(c, "blue and violet spiral inlay", "body", rings, "coil_iris", bands, materials)


def eye(c, side, materials):
    center = Vector((side * 1.015, .645, 1.155))
    outward = Vector((side * .55, .835, 0))
    across = Vector((.835, -side * .55, 0))
    perimeter = [(-.88, -.34), (-.68, -.75), (-.22, -1), (.50, -.92), (1, -.48),
                 (.94, .18), (.54, .74), (.04, 1), (-.49, .83), (-1, .28)]
    # Surround and eyelids stand proud of the inner socket. Color occupies only the exposed iris.
    rings = [[center + across * (x * w) + UP * (y * h + x * side * .065) + outward * depth
              for x, y in perimeter]
             for w, h, depth in ((.44, .39, -.03), (.37, .32, .15), (.275, .229, .26),
                                 (.220, .187, .171), (.192, .174, .178), (.103, .117, .192))]
    iris = ["coil_blue", "coil_blue", "coil_violet", "coil_violet", "coil_blue",
            "coil_ice", "coil_ice", "coil_blue", "coil_violet", "coil_iris"]
    skin(c, "recessed blue-violet eye", "body", rings, "coil_pupil",
         [["coil_shadow"] * 10, ["coil_underside"] * 5 + ["coil_shadow"] * 5,
          ["coil_recess"] * 10, ["coil_iris"] * 10, iris], materials)


def sucker(c, joint, center, along, outward, size, materials):
    across = along.cross(outward).normalized()
    rings = [[center + along * (u * w * size) + across * (v * h * size) + outward * (d * size)
              for u, v in CHAMFER]
             for w, h, d in ((.48, .52, -.28), (.51, .55, -.02), (.42, .46, .12),
                             (.225, .25, .117), (.17, .19, -.13))]
    skin(c, "recessed square sucker", joint, rings, "coil_cup_wall",
         [["coil_shadow"] * 8, ["coil_cup"] * 8, ["coil_cup_edge"] * 8, ["coil_recess"] * 8], materials)


def tentacle(c, side, arm, materials):
    name = f"arm{arm}_{side}"
    tip = (4.65, 2.75, .55, -1.76)[arm]
    reach = (1.85, 3.70, 4.0, 3.05)[arm] * side
    stem = Vector((reach, tip, 0)).normalized()
    cross = Vector((stem.y, -stem.x, 0)) * side
    base = Vector((reach * .79, tip * .77, .64 + .13 * (arm % 2)))
    radius = .51 + .08 * (arm % 3)
    y = .48 - arm * .20
    points = [Vector(((.42 + arm * .12) * side, y, .96)),
              Vector((side * (1 + arm * .12), y + .46, .55)),
              Vector((reach * .60, tip * .52, .49)), base]
    sucker_segments = 8
    end, rise = TIP_PROFILES[arm][side > 0]
    for section in range(7):
        angle = radians(-55 + (end + 55) * section / 6)
        along = 1 + sin(angle)
        across = 1 - cos(angle)
        lift = .13 + (.19 + arm * .028) * along + rise * radius * across
        points.append(base + radius * (stem * along + cross * across) + UP * lift)
    widths = [.81, .74, .63, .41, .32, .32, .25, .19, .136, .091, .047]
    joints = []
    for i, start in enumerate(points):
        parent = joints[-1] if i else "body"
        joints.append(c.joint(name + str(i), parent, start - points[i - 1] if i else start))

    # A continuous polygonal tube across the existing joints. One mitered section at
    # each pivot lets the inside of a tight curl turn without folding onto itself.
    rings, controls, bands = [], [], []
    last = len(points) - 1
    for i, (center, width) in enumerate(zip(points, widths)):
        before = center - points[i - 1] if i else points[1] - center
        after = points[i + 1] - center if i < last else before
        axis = (before.normalized() + after.normalized()).normalized()
        axis_u = UP.cross(axis).normalized()
        axis_v = axis.cross(axis_u)
        rings.append([center + width * (axis_u * u * .52 + axis_v * v * .44) for u, v in CHAMFER])
        controls.append(joints[i])
        if i:
            crown = "coil_plate" if (i + arm) % 3 != 1 else "coil_edge"
            bands.append(["coil_underside", "coil_shadow", "coil_shell", crown,
                          "coil_plate", crown, "coil_shell", "coil_underside"])
    obj = skin(c, f"continuous tentacle {arm + 1} {side}", "body", rings, "coil_shadow", bands, materials)
    bpy.context.view_layer.update()
    for joint in joints:
        group = obj.vertex_groups.new(name=joint)
        indices = [i * 8 + corner for i, control in enumerate(controls) if control == joint for corner in range(8)]
        group.add(indices, 1.0, 'REPLACE')
        hook = obj.modifiers.new(joint, 'HOOK')
        hook.object = c.bones[joint]
        hook.vertex_group = group.name
        hook.matrix_inverse = c.bones[joint].matrix_world.inverted() @ obj.matrix_world

    for i in range(1, sucker_segments):
        segment = points[i + 1] - points[i]
        along = segment.normalized()
        across = UP.cross(along).normalized() * side
        underside = across.cross(along) * side
        outward = (across * .84 + underside * .54).normalized()
        for t in (.27, .73) if segment.length > .88 else (.49,):
            width = widths[i] * (1 - t) + widths[i + 1] * t
            center = segment * t + (across * .40 + underside * .29) * width
            size = min(width * .78, segment.length * .39 if segment.length > .88 else segment.length * .68)
            sucker(c, joints[i], center, along, outward, size, materials)


def model(Creature, materials):
    creature = Creature("evercoil")
    carapace(creature, materials)
    for side in (-1, 1):
        eye(creature, side, materials)
        for arm in range(4):
            tentacle(creature, side, arm, materials)
    return creature
