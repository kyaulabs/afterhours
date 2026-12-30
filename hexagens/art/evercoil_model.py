"""Evercoil's faceted shell and eight joint-driven tentacles."""
from math import cos, pi, radians, sin
from mathutils import Vector
import bpy

PALETTE = {
    "coil_shell": "28283f", "coil_plate": "414160", "coil_edge": "59577c",
    "coil_shadow": "1a192f", "coil_recess": "101020", "coil_underside": "786e91",
    "coil_cup": "aa9ec8", "coil_cup_edge": "d2bedf", "coil_cup_wall": "534665",
    "coil_blue": "3878ed", "coil_ice": "78e5ff", "coil_violet": "803be1",
    "coil_iris": "372677", "coil_pupil": "090a1b", "coil_glint": "dbfbff",
    "coil_lavender": "bf80ff", "coil_blue_shadow": "3057cf",
}
EMISSIVE = {"coil_blue", "coil_ice", "coil_violet", "coil_glint", "coil_lavender"}
UP = Vector((0, 0, 1))
CHAMFER = [(-.78, -1), (.78, -1), (1, -.77), (1, .77),
           (.78, 1), (-.78, 1), (-1, .77), (-1, -.77)]
# Opposite arms wind in different planes. Angle, curl radius and inclination.
TIP_PROFILES = (
    ((227, .52, 35), (206, .51, 42)),
    ((197, .51, 35), (224, .55, 26)),
    ((224, .51, 41), (191, .47, 33)),
    ((230, .55, 68), (214, .54, 54)),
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
        (-3.32, 1.56, .15, .055), (-2.68, 1.64, .59, .37),
        (-2.12, 1.54, .87, .68), (-1.46, 1.48, 1.19, .85),
        (-.79, 1.46, 1.38, .92), (-.22, 1.43, 1.40, .87),
        (.28, 1.34, 1.28, .78), (.73, 1.16, 1.04, .61),
        (1.12, 1.00, .62, .42), (1.43, .87, .29, .23),
    ]
    rings = [[(x * w, y - abs(x) * .12, z + height * v) for x, v in profile]
             for y, z, w, height in sections]
    bands = []
    for row in range(len(rings) - 1):
        bands.append(["coil_shadow", "coil_shadow", "coil_underside", "coil_shell",
                      "coil_plate", "coil_shell" if row % 3 == 1 else "coil_plate",
                      "coil_plate", "coil_plate", "coil_shell", "coil_underside", "coil_shadow"])
    skin(c, "tapered mantle shell", "body", rings, "coil_shell", bands, materials)

    # Swept, overlapping shields follow the taper of the shell on both sides.
    # Each brow returns beneath the upper rim to give the eye a deep, shaded socket.
    for side in (-1, 1):
        path = [(.34, -1.88, 2.02, .12), (.79, -1.46, 2.09, .24),
                (1.22, -.79, 1.98, .34), (1.39, -.16, 1.85, .33),
                (1.28, .51, 1.77, .31), (1.04, .94, 1.68, .28),
                (.57, 1.29, 1.54, .26), (.19, 1.53, 1.38, .20)]
        lips = [[(side * (x + u * w), y + u * (.10 if y > .3 else -.10),
                  z + v * (.075 + w * .26) + .038 * u)
                 for u, v in CHAMFER] for x, y, z, w in path]
        skin(c, "overhanging orbital shield", "body", lips, "coil_shadow",
             [["coil_recess", "coil_shadow", "coil_shell", "coil_edge",
               "coil_plate", "coil_edge", "coil_plate", "coil_shadow"]] * 7, materials)
        for x, y, z, length, width in ((.41,-2.92,1.70,.76,.17),
                                       (.75,-2.54,1.72,.93,.22),
                                       (1.01,-2.03,1.73,1.04,.255),
                                       (1.25,-1.49,1.75,1.10,.295),
                                       (1.39,-.89,1.68,1.03,.285)):
            skirt = []
            for t, offset, height, thickness in ((0,-.135,.03,.34),(.25,.05,.18,.85),
                                                 (.75,.16,.025,1), (1,.13,-.17,.78)):
                skirt.append([(side * (x + offset + u * width * thickness), y + t * length + v*.14,
                               z + height + v * thickness * .44 - u * .125) for u, v in CHAMFER])
            skin(c, "lapped mantle scute", "body", skirt, "coil_shadow", [
                ["coil_shadow", "coil_recess", "coil_shell", "coil_plate", "coil_plate",
                 "coil_shell", "coil_shadow", "coil_shadow"],
                ["coil_recess", "coil_shadow", "coil_shell", "coil_edge", "coil_plate",
                 "coil_shadow", "coil_shadow", "coil_recess"],
                ["coil_recess", "coil_shadow", "coil_shadow", "coil_plate", "coil_shell",
                 "coil_shadow", "coil_recess", "coil_recess"],
            ], materials)
        # Splayed folds connect the forehead keel to the radial arm crown.
        for i in range(3):
            pleat = []
            for x,y,z,w,h in ((.10,.92,1.41,.10,.105),(.13,1.17,1.19,.16,.16),
                              (.19,1.33,.92,.21,.14),(.235,1.39,.66,.18,.068)):
                pleat.append([(side*(x*(1+i*1.76)+u*w), y-i*.20+v*.05, z-i*.07+v*h)
                              for u,v in CHAMFER])
            skin(c, "pleated arm collar", "body", pleat, "coil_shadow",
                 [["coil_shadow", "coil_shadow", "coil_shell", "coil_plate",
                   "coil_plate", "coil_edge", "coil_shell", "coil_shadow"]] * 3, materials)
        c.link("retracted beak", "body", (side * .17, .54, .67),
               (side * .045, 1.18, .51), (.29, .21), (.08, .11), "coil_recess")

    # The spiral inlay sits in a chamfered plate on the sloping dorsal crest.
    center = Vector((0, -.88, 2.46))
    cross = Vector((1, 0, 0))
    along = Vector((0, 1, -.125)).normalized()
    normal = cross.cross(along)
    corners = [Vector((cos(i * pi / 4 + pi / 8), sin(i * pi / 4 + pi / 8))) for i in range(8)]
    rings = [[center + cross * x * w + along * y * length + normal * lift for x, y in corners]
             for w, length, lift in ((.77, 1.14, -.35), (.92, 1.07, -.04), (.83, .95, .030))]
    skin(c, "dorsal inlay shield", "body", rings, "coil_shadow",
         [["coil_shell"] * 8, ["coil_plate"] * 8], materials)

    ridge = [[(u*w, y, z+v*h) for u,v in CHAMFER]
             for w,y,z,h in ((.39,-.19,2.30,.11),(.36,.32,2.10,.13),
                             (.25,.99,1.71,.125),(.155,1.41,1.40,.115))]
    skin(c, "forehead keel", "body", ridge, "coil_shadow",
         [["coil_recess","coil_shadow","coil_shell","coil_edge",
           "coil_plate","coil_edge","coil_shell","coil_shadow"]] * 3, materials)

    rings = []
    for i in range(37):
        angle = i * pi / 10
        radius = .70 - .0167 * i
        base = center + cross * (cos(angle) * radius * .945) + along * (sin(angle) * radius * 1.12)
        side = (cross * cos(angle) + along * sin(angle)).normalized()
        rings.append([base + side * (u * .044) + normal * v for u, v in
                      ((-1, .018), (1, .018), (1, .054), (-1, .054))])
    bands = []
    for i in range(len(rings) - 1):
        shade = "coil_ice" if i in (5, 6, 7, 24, 25) else "coil_blue" if i % 19 in range(3, 13) else "coil_violet"
        bands.append(["coil_iris", "coil_blue_shadow", shade, "coil_iris"])
    skin(c, "blue and violet spiral inlay", "body", rings, "coil_iris", bands, materials)


def eye(c, side, materials):
    center = Vector((side * 1.025, .73, 1.19))
    outward = Vector((side * .65, .76, 0)).normalized()
    across = Vector((.76, -side * .65, 0)).normalized() * side
    perimeter = [(-1, -.26), (-.77, -.79), (-.28, -1), (.39, -.97), (.90, -.58),
                 (1, .04), (.76, .65), (.31, 1), (-.27, .94), (-.87, .56)]
    # Recess the colored iris behind a separate upper lid. The dark pupil and
    # two fixed highlights remain readable when only a few pixels are visible.
    rings = [[center + across * (x * w) + UP * (y * h + x * slope) + outward * depth
              for x, y in perimeter]
             for w,h,depth,slope in ((.48,.42,-.18,.064),(.425,.35,.13,.062),
                                     (.355,.30,.23,.049),(.326,.279,.18,.030),
                                     (.243,.253,.211,.008),(.203,.219,.229,0),
                                     (.134,.145,.255,0))]
    outer = ["coil_blue_shadow","coil_violet","coil_violet","coil_lavender","coil_blue",
             "coil_blue","coil_violet","coil_iris","coil_blue_shadow","coil_blue"]
    iris = ["coil_ice","coil_blue","coil_lavender","coil_violet","coil_violet",
            "coil_violet","coil_blue_shadow","coil_blue","coil_ice","coil_blue"]
    skin(c, "abyssal iris", "body", rings, "coil_pupil",
         [["coil_shadow"] * 10, ["coil_plate"] * 5+["coil_shadow"] * 5,
          ["coil_recess"] * 10, ["coil_pupil"] * 10, outer, iris], materials)
    for x,z,size,color in ((-.095,.093,.092,"coil_glint"),(-.013,.043,.041,"coil_ice")):
        base = center + across*x + UP*z + outward*.252
        c.link("catchlight", "body", base-outward*.038, base+outward*.019,
               (size,size), (size,size), color, .05)
    for above in (True,False):
        path = [(-.39,.026,.03),(-.27,.12,.063),(.06,.214,.081),(.29,.241,.066),(.45,.157,.025)]
        if not above:
            path = [(-.36,-.16,.029),(-.22,-.28,.046),(.06,-.326,.055),(.31,-.25,.033),(.39,-.17,.018)]
        lid = [[center+across*x+UP*(z+v*h)+outward*(.235+u*.065-.47*x*x)
                for u,v in CHAMFER] for x,z,h in path]
        skin(c, "upper eye ridge" if above else "lower eye ridge", "body", lid, "coil_shadow",
             [["coil_recess","coil_recess","coil_shell","coil_plate","coil_plate",
               "coil_shadow","coil_shadow","coil_recess"]] * 4, materials)


def sucker(c, joint, center, along, outward, size, materials):
    across = along.cross(outward).normalized()
    rings = [[center + along * (u * w * size) + across * (v * h * size) + outward * (d * size)
              for u, v in ((-1,-1),(1,-1),(1,1),(-1,1))]
             for w, h, d in ((.50, .51, -.25), (.51, .55, .015), (.445, .48, .093),
                             (.205, .22, .093), (.163, .178, -.082))]
    return skin(c, "recessed square sucker", joint, rings, "coil_cup_wall",
         [["coil_cup_wall"] * 4, ["coil_cup"] * 4, ["coil_cup_edge"] * 4, ["coil_recess"] * 4], materials)


def tentacle(c, side, arm, materials):
    name = f"arm{arm}_{side}"
    # The proximal bends describe an S-curve. A tilted curl continues along
    # the outgoing tangent instead of turning back through the last knuckle.
    x,y,z = ((1.42,4.19,.07),(3.18,2.65,.22),(4.02,.39,.98),(3.34,-1.59,1.22))[arm]
    shoulder = ((.57,1.44,.71),(1.34,.98,.55),(1.65,.34,.49),(1.56,-.48,.60))[arm]
    wrist = ((.82,2.92,.66),(2.21,1.94,.78),(2.77,.38,.89),(2.25,-.95,.59))[arm]
    points = [Vector(((.32+arm*.16)*side, .77-arm*.31, .96)),
              Vector((shoulder[0]*side, *shoulder[1:])),
              Vector((wrist[0]*side, *wrist[1:])), Vector((side*x,y,z))]
    base=points[-1]
    stem = (base-points[-2]).normalized()
    cross = stem.cross(UP).normalized() * side
    end, radius, roll = TIP_PROFILES[arm][side > 0]
    lateral = cross * (1 if arm in (0,1,3) else -1)
    curl = lateral*cos(radians(roll)) + lateral.cross(stem).normalized() * (side*sin(radians(roll)))
    for section in range(1,8):
        angle = radians(end * section / 7)
        points.append(base + radius*(stem*sin(angle) + curl*(1-cos(angle))))
    widths = [.76, .71, .61, .47, .38, .32, .255, .20, .151, .11, .068]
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
        # Parallel transport retains the ventral stripe when a tip turns vertical.
        axis_u = prev_axis.rotation_difference(axis) @ axis_u if i else UP.cross(axis).normalized()
        prev_axis = axis
        axis_v = axis.cross(axis_u)
        rings.append([center + width * (axis_u * u * .53 + axis_v * v * .48) for u, v in CHAMFER])
        controls.append(joints[i])
        if i:
            crown = "coil_plate" if (i + arm) % 3 != 1 else "coil_edge"
            band = ["coil_underside", "coil_underside", "coil_shell", "coil_edge",
                    crown, "coil_plate", "coil_shadow", "coil_shell"]
            if side < 0:
                band[1:] = reversed(band[1:])
            bands.append(band)
    # Each band has a low, overhanging dorsal lip. Both rows attach to the
    # same joint so the cross-section stays closed through the downstroke.
    base_rings = rings[:]
    for i in range(6, 0, -1):
        lip = [p + (points[i+1]-points[i])*.09 + (p-points[i])*(.13 if 3<=j<=6 else .03)
               for j,p in enumerate(rings[i])]
        rings.insert(i+1,lip)
        controls.insert(i+1,joints[i])
        bands.insert(i, ["coil_cup_wall","coil_shadow","coil_shadow","coil_shell",
                         "coil_shell","coil_shadow","coil_shadow","coil_cup_wall"])
    obj = skin(c, f"continuous tentacle {arm + 1} {side}", "body", rings, "coil_shadow", bands, materials)
    bpy.context.view_layer.update()
    for joint in joints:
        group = obj.vertex_groups.new(name=joint)
        indices = [i for row, owner in enumerate(controls) if owner == joint
                   for i in range(row * len(CHAMFER), (row + 1) * len(CHAMFER))]
        group.add(indices, 1.0, 'REPLACE')
        hook = obj.modifiers.new(joint, 'HOOK')
        hook.object = c.bones[joint]
        hook.vertex_group = group.name
        hook.matrix_inverse = c.bones[joint].matrix_world.inverted() @ obj.matrix_world

    for i in range(1,9):
        segment = points[i+1] - points[i]
        along = segment.normalized()
        u = (base_rings[i][2]-base_rings[i][7]).normalized()
        facing = along.cross(u).normalized()
        outward = (facing.cross(along)*side*.93 - facing*.37).normalized()
        for t in ((.23,.68) if segment.length>.85 else (.42,)):
            width = widths[i]*(1-t)+widths[i+1]*t
            center = outward*width*.535
            size = min(width*.78,segment.length*(.38 if segment.length>.85 else .79))
            cup = sucker(c, joints[i], center, along, outward, size, materials)
            # The downstroke shortens the arm. Track the same point along
            # each shortening segment, retaining the parent's roll.
            slide = cup.constraints.new("COPY_LOCATION")
            slide.target = c.bones[joints[i+1]]
            slide.influence = t


def model(Creature, materials):
    creature = Creature("evercoil")
    carapace(creature, materials)
    for side in (-1, 1):
        eye(creature, side, materials)
        for arm in range(4):
            tentacle(creature, side, arm, materials)
    return creature
