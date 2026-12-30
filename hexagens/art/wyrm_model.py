"""Void Wyrm anatomy and ore growths, in blocks before encounter scaling."""
import math
import random
import struct
import zlib
import bpy
from mathutils import Vector


PALETTE = {
    "wyrm_rock": "42344e", "wyrm_shadow": "261b30", "wyrm_ridge": "5c4969",
    "wyrm_belly": "97828a", "wyrm_horn": "bba39b", "wyrm_bone": "ecd5c5",
    "wyrm_membrane": "4c305f", "wyrm_webshade": "352341",
    "wyrm_amethyst": "5130a1", "wyrm_facet": "a04df0", "wyrm_blue": "44befe",
    "wyrm_light": "9337fa", "wyrm_eye": "a825ff", "wyrm_pupil": "ed98ff",
    "wyrm_slatescale": "523f60", "wyrm_scute_edge": "65505c", "wyrm_horn_root": "8c7375",
    "wyrm_cavity": "100817", "wyrm_keel": "706074", "wyrm_marrow": "dabdaf",
    "wyrm_crystal_core": "326cf2", "wyrm_crystal_blue": "3049c7",
    "wyrm_crystal_rim": "42c5f5", "wyrm_crystal_bleb": "6721ac",
}
EMISSIVE = {"wyrm_light", "wyrm_eye", "wyrm_pupil", "wyrm_blue", "wyrm_crystal_rim"}
WING_KNUCKLE = (3.81, .03, 2.18)
WING_TIP = (5.14, -.97, 1.27)


def write_skin(path):
    """Build the grayscale substrate tiles used by the color-tinted game mesh."""
    rng = random.Random(1507)
    coarse = [[rng.randrange(-27, 24) for _ in range(64)] for _ in range(64)]
    rows = []
    for y in range(128):
        row = bytearray([0])
        for x in range(128):
            tile = (x // 64) + 2 * (y // 64)
            mineral = coarse[y // 2][x // 2]
            if tile == 0:
                # Staggered flights of 8px scales with a broken dark lower edge.
                # Keep the ridge one texel wide so the grain survives magnification.
                row_index = y // 6
                column = (x + (row_index % 2) * 4) % 8
                fall = (y + int(column in (0, 7)) + int(column in (0, 1, 6, 7))) % 6
                edge = -21 if fall == 5 and column != 7 else 13 if fall == 0 else 0
                value = 205 + mineral + edge + rng.randrange(-6, 7)
            elif tile == 2:
                # The continuous web UV puts the wrist at texel (27,123). Let
                # darker pinstripes fan out from there and brighten the free hem.
                u,v=x-27,(123-y)*.65
                rib=int(math.atan2(u,v)*14)
                value = 142 + int(math.hypot(u,v)*1.75) + mineral//3 + (rib%4)*4
            else:
                value = (196 if tile == 1 else 225) + mineral//2 + rng.randrange(-3, 4)
            value = max(0,min(255,value))
            row.extend((value, value, value))
        rows.append(row)

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 128, 128, 8, 2, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(b"".join(rows))) + chunk(b"IEND", b""))


def chisel(creature, name, bone, rings, finish, *, outline=.1):
    """Connect broad, square cut faces with a chamfer instead of smoothing a corner."""
    corners=((-1, -1+outline),(-1+outline, -1),(1-outline,-1),(1,-1+outline),
             (1,1-outline),(1-outline,1),(-1+outline,1),(-1,1-outline))
    points=[Vector((x,y,z)) for (x,y,z),_,_ in rings]
    vertices=[]
    axis=(points[-1]-points[0]).normalized()
    reference=Vector((0,1,0)) if abs(axis.z)>.90 else Vector((0,0,1))
    for i,(center,width,depth) in enumerate(rings):
        axis=(points[min(len(points)-1,i+1)]-points[max(0,i-1)]).normalized()
        u=axis.cross(reference).normalized()
        v=axis.cross(u)
        vertices.extend(points[i]+u*(a*width/2)+v*(b*depth/2) for a,b in corners)
    faces=[tuple(reversed(range(8))),tuple(range(len(vertices)-8,len(vertices)))]
    for base in range(0,len(vertices)-8,8):
        for edge in range(8):
            a,b=base+edge,base+(edge+1)%8
            faces.append((a,b,b+8,a+8))
    return creature.mesh(name,bone,vertices,faces,finish)


def model(Creature, materials):
    creature = Creature("void_wyrm")

    shell = creature.shell
    shell("Continuous ribcage", "body", [
        (0, -2.85, 1.38, .68, .61), (0, -2.20, 1.62, 1.13, .86),
        (0, -1.14, 1.76, 1.29, .89), (0, .03, 1.91, 1.37, 1.02),
        (0, 1.04, 1.98, 1.31, 1.03), (0, 1.65, 1.95, .93, .83),
    ], "wyrm_rock", "wyrm_shadow")
    creature.joint("neck0", "body", (0, 1.12, 2.32))
    creature.joint("neck1", "neck0", (0, .72, .74))
    creature.joint("skull", "neck1", (0, .73, .92))
    creature.joint("jaw", "skull", (0, .02, -.37))
    shell("Lower neck", "neck0", [
        (0, -.37, -.45, .79, .76), (0, .13, -.06, .74, .79),
        (0, .54, .47, .66, .70), (0, .90, .89, .56, .52),
    ], "wyrm_rock", "wyrm_shadow")
    shell("Upper neck", "neck1", [
        (0, -.28, -.32, .62, .56), (0, .17, .20, .57, .61),
        (0, .55, .67, .47, .51), (0, .85, 1.01, .38, .38),
    ], "wyrm_rock", "wyrm_shadow")
    shell("Cranium", "skull", [
        (0, -.61, .043, .51, .42), (0, -.36, .06, .68, .47),
        (0, .20, .07, .694, .46), (0, .59, .026, .564, .32),
    ], "wyrm_rock", "wyrm_shadow")
    shell("Stepped nasal bridge", "skull", [
        (0,-.31,.41,.49,.125), (0,.52,.365,.475,.108),
        (0,.64,.29,.41,.087), (0,1.15,.24,.35,.07),
    ], "wyrm_slatescale", "wyrm_ridge")
    # Nearly square end to the nose with dark overhangs. The palate and the
    # hinge stay anchored around the existing breath origin.
    creature.link("Square muzzle","skull",(0,.30,.016),(0,1.49,-.034),
                  (1.19,.62),(.917,.535),"wyrm_rock",cut=.07)
    creature.link("Nose pad","skull",(0,1.374,-.034),(0,1.513,-.034),
                  (.954,.557),(.932,.54),"wyrm_slatescale",cut=.075)
    shell("Lower jaw", "jaw", [
        (0, -.20, -.11, .63, .22), (0, .38, -.08, .57, .16),
        (0, 1.20, -.11, .44, .13), (0, 1.39, -.12, .385, .10),
    ], "wyrm_shadow", "wyrm_rock")
    # The two inner surfaces articulate with their own half of the bite. These
    # dark planes keep a visible gap around the charge when the jaw is open.
    shell("Palate", "skull", [
        (0, .06, -.36, .46, .07), (0, .52, -.33, .47, .057),
        (0, 1.19, -.326, .39, .048), (0, 1.42, -.294, .29, .033),
    ], "wyrm_cavity", "wyrm_shadow")
    shell("Tongue ridge", "jaw", [
        (0, .14, .07, .22, .06), (0, .53, .077, .34, .085),
        (0, 1.09, .013, .28, .052), (0, 1.31, -.01, .15, .041),
    ], "wyrm_shadow", "wyrm_cavity")
    for bone, rows in (
        ("body", [(1.57,1.26,1.12), (1.85,1.63,1.25), (2.02,2.06,1.18)]),
        ("neck0", [(1.03,.14,1.10),(1.26,.57,1.04)]),
        ("neck1", [(.78,.245,.98), (.955,.645,.87)]),
    ):
        for y, z, width in rows:
            throat_scute(creature, materials, bone, y, z, width)
    for i in range(5):
        y=1.283-.564*i
        z=(1.044,.927,.879,.862,.877)[i]
        w=(.58,.754,.823,.76,.632)[i]
        shell("Ventral scute","body",[
            (0,y+.28,z+.13,w*.79,.123),(0,y-.04,z,w,.167),
            (0,y-.32,z-.033,w*.92,.129),
        ],"wyrm_scute_edge","wyrm_shadow")

    for side in (-1, 1):
        # The close-set square eye sits under a projected bony brow.
        creature.link("Recessed orbit","skull",(side*.686,-.24,.13),(side*.584,.63,.113),
                      (.221,.292),(.14,.201),"wyrm_cavity",cut=.06)
        eye = f"eye{side}"
        center = Vector((side * .756, .266, .132))
        creature.joint(eye, "skull", center)
        creature.link("Square violet eye",eye,(side*.004,-.079,.007),(-side*.023,.077,-.01),
                      (.052,.156),(.051,.146),"wyrm_eye",cut=.06)
        creature.plate("Vertical pupil",eye,(side*.021,.012,.002),(.027,.039,.11),"wyrm_pupil")
        creature.link("Angular brow","skull",(side*.635,-.37,.371),(side*.532,.699,.284),
                      (.41,.316),(.291,.144),"wyrm_ridge",cut=.095)
        creature.link("Cheek plate","skull",(side*.632,-.37,-.123),(side*.552,.656,-.169),
                      (.323,.411),(.145,.194),"wyrm_rock",cut=.10)
        creature.link("Lateral nostril","skull",(side*.50,1.142,.069),(side*.465,1.346,.068),
                      (.052,.126),(.042,.166),"wyrm_cavity",cut=.09)
        shell("Muzzle ridge", "skull", [
            (side * .42, .39, .31, .155, .083), (side * .39, .79, .29, .102, .052),
            (side * .346, 1.16, .256, .098, .049), (side * .36, 1.465, .214, .085, .031),
        ], "wyrm_slatescale", "wyrm_ridge")
        shell("Mandibular scute", "jaw", [
            (side * .56, -.06, -.095, .17, .221), (side * .54, .34, -.124, .117, .183),
            (side * .451, .91, -.14, .074, .098), (side * .386, 1.32, -.14, .057, .066),
        ], "wyrm_rock", "wyrm_slatescale")
        # The horns leave the temples at eye level, run almost horizontally,
        # then turn sharply up at the narrow, pale ends.
        horn=chisel(creature,"Hooked horn","skull",[
            ((side*.566,-.252,.284),.426,.415), ((side*.801,-.588,.435),.365,.352),
            ((side*.975,-1.056,.559),.351,.332), ((side*1.164,-1.612,.627),.284,.31),
            ((side*1.233,-1.768,.69),.241,.262), ((side*1.343,-1.973,1.023),.078,.066)
        ],"wyrm_horn",outline=.064)
        for finish in ("wyrm_marrow","wyrm_horn_root","wyrm_bone"):
            horn.data.materials.append(materials[finish])
        for p in horn.data.polygons:
            if p.center.y>-.593:p.material_index=2
            elif p.center.y < -1.76:p.material_index=3
            elif p.normal.z>.5:p.material_index=1
        creature.link("Temple recess","skull",(side*.65,-.18,.267),(side*.793,-.494,.344),
                      (.439,.453),(.36,.392),"wyrm_rock",cut=.10)
        chisel(creature,"Inner horn","skull",[
            ((side*.243,.067,.424),.205,.186),((side*.254,-.271,.595),.206,.214),
            ((side*.282,-.711,.642),.162,.159),((side*.345,-1.013,.795),.087,.088),
            ((side*.378,-1.174,.924),.043,.041)
        ],"wyrm_marrow",outline=.135)
        # A stepped cheek frill descends into the high collar on the back of the neck.
        for row in range(3):
            creature.link("Cheek frill","skull",(side*(.647-.046*row),-.194,.022-.146*row),
                          (side*(.873-.087*row),-1.01+.09*row,-.106-.246*row),
                          (.268,.25),(.136,.097),"wyrm_slatescale" if row!=1 else "wyrm_ridge",cut=.08)
        # Two broad tusks are silhouetted below the muzzle even at rest. The inner
        # cutting teeth are visible only when the mobile jaw opens for the beam.
        x=side*.347
        chisel(creature,"Ivory tusk","skull",[
            ((x,1.354,-.235),.19,.206),((x,1.35,-.506),.177,.194),
            ((x-side*.012,1.407,-.805),.117,.125)],"wyrm_bone",outline=.072)
        for i,y in enumerate((1.044,.787,.512)):
            x=side*(.434+.035*i)
            creature.link("Cutting tooth","skull",(x*.72,y,-.252),(x*.72-side*.022,y-.024,-.382-.018*(i%2)),
                          (.091,.119),(.054,.079),"wyrm_horn_root",cut=.08)
        for bone,steps in (("neck0",[(.04,.15,.76),(.272,.414,.69),(.5,.67,.587)]),
                           ("neck1",[(.052,.23,.56),(.24,.47,.531),(.458,.695,.474)])):
            for row,(y,z,w) in enumerate(steps):
                creature.link("Mane shingle",bone,(side*(w-.085),y+.1,z+.095),
                              (side*(w+.121),y-.515,z-.295),(.362,.337),(.222,.184),
                              "wyrm_ridge" if row==1 else "wyrm_rock",cut=.12)
                creature.link("Mane ridge",bone,(side*.145,y-.32,z+.34),
                              (side*.293,y-.763,z+.173),(.391,.361),(.22,.192),
                              "wyrm_slatescale",cut=.06)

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
    border = [(-.39, -.27), (.39, -.27), (.50, -.18), (.48, .17),
              (.36, .24), (-.36, .24), (-.48, .17), (-.50, -.18)]
    rear = [(x * width, y + dz * .39 - .40, z + dz) for x, dz in border]
    front = [(x * width * .85, y + dz * .39, z + dz * .87) for x, dz in border]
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
            # Keep the original elbow and ankle origins for the ledge-grip solver.
            elbow=Vector(points[1])-Vector(points[0])
            ankle=Vector(points[2])-Vector(points[1])
            creature.joint(root+"0","body",points[0])
            creature.joint(root+"1",root+"0",elbow)
            chisel(creature,"Upper arm" if not i else "Haunch",root+"0",[
                ((0,0,.32),breadth*.94,1.0), (elbow*.37,breadth*1.12,1.03),
                (elbow*.72,breadth*.84,.87), (elbow,.778,.777)
            ],"wyrm_rock",outline=.125)
            # An angular mantle with a strong stepped lower rim over the biceps.
            # Tuck the front mantle in under the web at full forward extension.
            span=.859 if i==0 else 1
            for layer in range(2):
                z=.567-.346*layer
                creature.shell("Scapular armor",root+"0",[
                    ((.119+.095*layer)*side*span,.082,z,.358*span,.397),
                    ((.214+.098*layer)*side*span,.077,z-.186,.433*span,.474),
                    ((.316+.113*layer)*side*span,.047,z-.49,.477*span,.499),
                    ((.352+.117*layer)*side*span,.027,z-.536,.476*span,.531),
                ],"wyrm_slatescale" if not layer else "wyrm_rock","wyrm_shadow",vertical=True)
            chisel(creature,"Braced forearm",root+"1",[
                (-ankle*.26,.739,.784), (ankle*.178,.736,.804),
                (ankle*.67,.652,.761), (ankle*.95,.646,.645)
            ],"wyrm_rock",outline=.125)
            for t,width in ((.165,.39),(.515,.345)):
                pt=ankle*t
                creature.link("Wrist guard",root+"1",pt+Vector((0,.322,.107)),
                              pt+Vector((0,.432,-.117)),(2*width,.239),(1.92*width,.177),
                              "wyrm_slatescale",cut=.09)
            paw = creature.joint(root + "paw", root + "1", Vector(points[2]) - Vector(points[1]))
            creature.link("Weight-bearing paw", paw, (0,-.313,-.073), (0,.528,-.073),
                          (.867,.454),(1.023,.454),"wyrm_shadow",cut=.061)
            # The instep stays planted with the paw, closing the ankle seam as
            # the foreleg swings up to grip the lip of an island.
            creature.shell("Ankle scales", paw, [
                (0,.06,-.051,.451,.421), (0,.043,.141,.439,.378),
                (-side*.028,-.018,.288,.346,.303),
            ], "wyrm_rock", "wyrm_slatescale", vertical=True)
            claws = paw
            if i == 0:
                claws = creature.joint(root + "claws", paw, (0, .38, -.05))
            for x in (-.342, 0, .342):
                start = Vector((x,.045,-.075) if i==0 else (x,.425,-.125))
                end = start + Vector((x*.04,.334-abs(x)*.106,-.033))
                creature.link("Toe knuckle",claws,start+Vector((0,-.09,.012)),start+Vector((0,.153,.008)),
                              (.319,.352),(.293,.334),"wyrm_rock",cut=.124)
                creature.link("Grounded square claw",claws,start+Vector((0,.122,-.014)),
                              end,(.213,.293),(.182,.269),"wyrm_marrow",cut=.081)


def tail(creature, shell):
    points = [(0, -2.24, 1.49), (0, -3.41, 1.20), (0, -4.54, .92),
              (0, -5.65, .70), (0, -6.73, .51), (0, -7.68, .40)]
    widths = [(1.78, 1.42), (1.52, 1.16), (1.23, .95), (.92, .80), (.68, .66), (.365, .385)]
    creature.chain("tail", "body", points, widths, "wyrm_rock")
    for i, ((a, b), (w, h)) in enumerate(zip(zip(points, points[1:]), widths)):
        delta = Vector(b) - Vector(a)
        bone = f"tail{i}"
        # At rest each ring's forward apron closes over the previous joint. The
        # armored ridgeline narrows down to the last, blunt tail vertebra.
        for row in range(2):
            t=row*.5
            r=Vector((0,delta.y*t,delta.z*t))
            width=w+(widths[i+1][0]-w)*t
            height=h+(widths[i+1][1]-h)*t
            a=r+Vector((0,.126,.009))
            b=r+delta*.375
            creature.link("Tail ring",bone,a,b,(width*1.037,height*1.056),
                          (width*.923,height*.95),"wyrm_rock" if row else "wyrm_slatescale",cut=.32)
            for s in (-1,1):
                creature.link("Tail shingle",bone,r+Vector((s*width*.43,.065,height*.206)),
                              r+delta*.413+Vector((s*width*.403,0,.047)),(.23*width,.39*height),
                              (.18*width,.26*height),"wyrm_shadow" if row else "wyrm_rock",cut=.15)
        shell("Tail dorsal scute",bone,[
            (0,.097,h*.441,w*.29,.147), (0,-.21,delta.z*.12+h*.49,w*.328,.174),
            (0,-.48,delta.z*.36+h*.505,w*.303,.138), (0,delta.y*.936,delta.z*.852+h*.356,w*.217,.092),
        ],"wyrm_rock","wyrm_ridge")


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
    sections = ((0, .68), (.36, 1), (.782, .595), (.927, .279))
    points = [a.lerp(b, t) + radial * width * girth + v * width * t * .14
              for t, girth in sections for radial in profile]
    points.append(b + v * width * .19)
    faces = [tuple(reversed(range(stride)))]
    shade = [0]
    faces_by_ring = ((0, 1, 3, 0, 3), (0, 5, 3, 1, 5), (2, 2, 5, 2, 2))
    edges_by_ring = ((3, 3, 3, 3, 3), (6, 5, 6, 5, 6), (6, 6, 6, 6, 6))
    for ring, palette in enumerate(faces_by_ring):
        for edge in range(stride):
            facet = edge // 2
            i, j = ring * stride + edge, ring * stride + (edge + 1) % stride
            if ring==1 and edge%2:
                # Split the long prism diagonally into a deep violet face and a
                # blue plane catching light from the sharpened tip.
                faces.extend(((i,j,j+stride),(i,j+stride,i+stride)))
                shade.extend((palette[facet],(2,1,5,0,2)[facet]))
            else:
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
    # One broken, back-swept crest. Offsetting the largest crystals keeps a
    # clear gap between the horns and the tips of the nearer shoulder growths.
    for i,(y,z,width,reach,height) in enumerate((
        (1.01,2.917,.226,.44,.809),(.53,2.914,.369,1.05,.86),
        (-.262,2.843,.322,.96,.744),(-1.061,2.621,.288,.78,.608),
        (-1.818,2.475,.184,.521,.319),(-2.298,2.211,.143,.416,.258),
    )):
        x=width*(-.36 if i%2 else .29)
        crystal(creature,materials,"Dorsal ore blade","body",(x,y,z-.093),
                (x*1.24,y-reach,z+height),width)
        for side in (-1,1):
            edge=side*(.831-.069*i)
            shell("Broken host rock","body",[
                (edge,y-.34,z-.16,width*.74,.155),
                (edge,y-.03,z-.08,width*1.16,.231),
                (edge,y+.257,z-.16,width*.73,.173),
            ],"wyrm_shadow","wyrm_slatescale")
            if i in (0,1,2,4):
                crystal(creature,materials,"Shoulder blade","body",(edge,y,z-.19),
                        (edge+side*width*1.81,y-reach*1.08,z+height*.869),width*.824)
                crystal(creature,materials,"Splinter at crest","body",(edge,y+.126,z-.067),
                        (edge+side*width*1.08,y-.128,z+width*.98),width*.39)

    for side in (-1,1):
        # Each rib hangs over a second, recessed row of plates. The tears sit
        # below the scalloped wing even with the fingers pulled all the way in.
        for i,(y,x,z) in enumerate(((1.064,1.24,2.39),(.438,1.3,2.332),
                                    (-.248,1.31,2.232),(-.93,1.259,2.103),(-1.58,1.147,1.938))):
            shell("Outer ribs","body",[
                (side*(x-.104),y+.126,z+.34,.237,.315),
                (side*(x+.108),y+.022,z+.131,.217,.314),
                (side*(x+.131),y-.038,z-.274,.18,.272),
                (side*(x+.051),y-.124,z-.537,.115,.222)
            ],"wyrm_rock","wyrm_slatescale",vertical=True)
            shell("Rib guard","body",[
                (side*(x-.217),y+.175,z+.146,.283,.279),
                (side*(x-.073),y-.161,z+.057,.226,.305),
                (side*(x-.003),y-.234,z-.489,.203,.231),
                (side*(x-.153),y-.261,z-.773,.236,.221),
            ],"wyrm_shadow","wyrm_rock",vertical=True)
            if 0<i<4:
                a=(side*(x+.145),y-.179,z-.19)
                b=(side*(x+.258),y-.212,z-.503)
                tip=(side*(x+.448),y+.047,z-.76)
                chisel(creature,"Revealed amethyst","body",[
                    (a,.222,.162),(b,.248,.227),(tip,.039,.038)
                ],"wyrm_crystal_bleb",outline=.28)
                highlight=[(a[0]+side*.07,a[1],a[2]),(b[0]+side*.11,b[1]+.03,b[2]),
                           (b[0]+side*.157,b[1]+.177,b[2]-.148),tip]
                fissure(creature,"body",highlight,.044)
                creature.link("Rib shadow","body",(side*(x+.172),y-.068,z-.486),
                              (side*(x-.109),y+.026,z-.89),(.21,.293),(.14,.187),"wyrm_rock")
        for i,(w,h) in enumerate(((.83,.63),(.72,.543),(.564,.445),(.436,.348))):
            crystal(creature,materials,"Ore along the tail",f"tail{i}",(side*w*.42,-.084,h-.092),
                    (side*w*.65,-.736,h+.286-.035*i),.168-.023*i)
            if i<2:
                fissure(creature,f"tail{i}",[(side*w,-.412,.11),(side*w*1.036,-.336,-.074),
                         (side*w*1.08,-.438,-.257),(side*w*1.081,-.268,-.422)],.083)

        # Each vein moves in the local space of one vertebra, with its ends
        # overlapping the next fracture just beyond the bend in the neck.
        seams=(
            ("neck1",[(.553,.578,.604),(.617,.471,.493),(.613,.434,.343),
                      (.691,.307,.226),(.729,.299,.097),(.741,.127,-.036),(.782,.001,-.271)]),
            ("neck0",[(.771,.789,.519),(.797,.633,.356),(.842,.58,.223),
                      (.874,.42,.154),(.939,.378,.012),(1.012,.238,-.013)]),
            ("body",[(.949,1.461,2.339),(1.017,1.32,2.31),(1.131,1.161,2.279),
                     (1.248,1.018,2.391),(1.283,.928,2.618),(1.21,.681,2.785)]),
        )
        for bone,path in seams:
            vein=[Vector((side*x,y,z)) for x,y,z in path]
            for i,(a,b) in enumerate(zip(vein,vein[1:])):
                creature.link("Vein bed",bone,a.lerp(b,-.23),b.lerp(a,-.14),
                              (.2,.162),(.167,.203),"wyrm_amethyst" if i%2 else "wyrm_crystal_bleb")
            broken=[p+Vector((side*.081,.035,.015)) for p in vein]
            fissure(creature,bone,broken,.062)
            fissure(creature,bone,[broken[2],broken[2]+Vector((side*.025,-.075,.092)),
                                  broken[2]+Vector((side*.034,-.221,.137))],.043)
        fissure(creature,"body",[(side*1.052,1.394,2.296),(side*1.205,1.279,2.419),
                                 (side*1.311,1.07,2.509),(side*1.389,.939,2.603),
                                 (side*1.31,.677,2.741),(side*1.198,.532,2.818)],.056)


def fissure(creature, bone, points, width):
    # One closed tube per crack. Parallel transport keeps the flat sides of its
    # diamond section lined up through sharp turns without loose glowing slivers.
    path=list(map(Vector,points))
    tangent=(path[1]-path[0]).normalized()
    u=tangent.orthogonal().normalized()
    first=tangent
    verts=[]
    faces=[(3,2,1,0)]
    for i,p in enumerate(path):
        tangent=(path[min(len(path)-1,i+1)]-path[max(0,i-1)]).normalized()
        u=first.rotation_difference(tangent)@u
        v=tangent.cross(u)
        first=tangent
        scale=width*(.26 if i==len(path)-1 else .46 if i%2 else .66)
        verts.extend(p+scale*q for q in (u,v,-u,-v))
        if i:
            for edge in range(4):
                a,b=4*(i-1)+edge,4*(i-1)+(edge+1)%4
                faces.append((a,b,b+4,a+4))
    faces.append(tuple(range(len(verts)-4,len(verts))))
    creature.mesh("Violet fracture",bone,verts,faces,"wyrm_light")


def wing(creature, materials, side):
    """Each finger supports its own bay of the web, including the two leading spars."""
    bone = f"wing{side}"
    creature.joint(bone, "body", (side * 1.04, .42, 2.75))

    def mirror(x, y, z):
        return Vector((side * x, y, z))

    wrist = mirror(2.25, .47, 2.35)
    elbow = mirror(.98, .27, 1.30)
    knuckle = mirror(*WING_KNUCKLE)
    # The two outside endpoints stay locked to the trajectories used in the live
    # attack. The hanging tips in between descend below the scalloped web.
    tips = (mirror(0, 0, 0), mirror(.44, -1.28, -.46), mirror(1.55, -1.87, -.94),
            mirror(2.84, -2.34, -1.18), mirror(4.28, -2.04, -.47), mirror(*WING_TIP))
    bends = (elbow, mirror(1.33, -.23, 1.09), mirror(1.96,-.74,.68),
             mirror(2.73,-.85,.70), mirror(3.46,-.72,1.07), knuckle)
    front=Vector((0,.843,-.538))
    def rib(i,t):
        if t<=.51:return wrist.lerp(bends[i],t/.51)
        return bends[i].lerp(tips[i],(t-.51)/.49)

    def sail(panel,t,u):
        # A shallow belly toward the back between the load-bearing bones. The
        # cutaways at the hem are deeper than the corrugations in the skin.
        bow = 4*u*(1-u)
        scallop=(.082,.172,.184,.167,.162)[panel]
        radius=t*(1-.058*t-bow*scallop*t*t)
        return rib(panel,radius).lerp(rib(panel+1,radius),u) - front*(.095*bow*t+.018)

    for panel in range(5):
        seams=(.023,.146,.314,.495,.686,.854,.976)
        levels=(.055,.258,.515,.74,.916,1)
        vertices=[]
        faces=[]
        shading=[]
        n=len(seams)
        size=n*len(levels)
        for layer in (0,1):
            for row,t in enumerate(levels):
                for col,u in enumerate(seams):
                    vertices.append(sail(panel,t,u)-front*.046*layer)
                    if not (row and col):continue
                    k=layer*size+row*n+col
                    face=(k-n-1,k-n,k,k-1)
                    faces.append(face[::-1] if layer else face)
                    shading.append(int(layer or row==1 or col in (1,n-1) and row<4))
        boundary=[*range(n),*range(2*n-1,size,n),*range(size-2,size-n-1,-1),*range(size-2*n,0,-n)]
        for a,b in zip(boundary,boundary[1:]+boundary[:1]):
            faces.append((b,a,a+size,b+size))
            shading.append(1)
        web=creature.mesh("Fluted flight membrane",bone,vertices,faces,"wyrm_membrane")
        web.data.materials.append(materials["wyrm_webshade"])
        for p,style in zip(web.data.polygons,shading):p.material_index=style

    for i,tip in enumerate(tips):
        leading=i in (0,5)
        width=.329 if leading else .206
        radius=.42 if i==0 else .168 if i==5 else .087
        chisel(creature,"Wing spar" if leading else "Wing finger",bone,[
            (wrist,width*1.16,width),
            (rib(i,.445),width*.88,width*.82),
            (bends[i],width*.96,width*.89),
            (rib(i,.86),width*.71,width*.71),
            (tip,radius,radius*.92)
        ],"wyrm_slatescale" if leading else "wyrm_rock",outline=.117)
        if i:
            # Hardened points beyond the loose edge, like the horn tips.
            chisel(creature,"Wing spur",bone,[
                (rib(i,.862),width*.744,width*.743),
                (rib(i,.933),radius*1.28,radius*1.14),
                (tip+front*.012,radius*.93,radius*.98)
            ],"wyrm_keel",outline=.084)
        if i==1:continue
        # Irregular ore seams cross, rather than trace, their host finger. Small
        # forks follow the actual curved bay into the web instead of floating.
        fork_at=(.46,.38,.324,.575,.442,.66)[i]
        fracture=[]
        for dt,x,height in ((-.142,-.13,.86),(-.054,.21,1.0),(0,.02,1.0),(.059,-.23,.89),(.122,.04,.8)):
            t=fork_at+dt
            fracture.append(rib(i,t)+front*(width*.527*height)+mirror(x*width,0,0))
        fissure(creature,bone,fracture,.079 if leading else .041)
        panel=i-1 if i else 0
        sign=1 if i else -1
        path=[fracture[2]]
        for distance,dt in ((.09,.017),(.18,.065),(.246,.059),(.32,.141),(.47,.196)):
            u=(1 if i else 0)-sign*distance
            path.append(sail(panel,fork_at+dt,u)+front*.038)
        fissure(creature,bone,path,.024)
        fissure(creature,bone,[path[2],path[2]+mirror(-.032,.026,-.095),
                               path[2]+mirror(-.080,-.019,-.189)],.016)
    # Continue the broken seam up the leading edge, splitting it at the hinge.
    fissure(creature,bone,[rib(0,t)+front*d+mirror(x,0,.025) for t,d,x in (
        (.06,.213,.03),(.173,.207,-.057),(.207,.217,.026),(.321,.198,-.052),
        (.389,.171,-.048),(.494,.186,.04),(.567,.188,-.076),(.618,.211,-.03),
        (.657,.215,-.117),(.824,.188,.025),(.88,.184,-.039),(.973,.209,-.045)
    )],.057)
    for joint,width in ((wrist,.329),(elbow,.234)):
        creature.link("Articulated wing joint",bone,joint-front*width*.743,joint+front*width*.53,
                      (width*1.78,width*1.64),(width*1.82,width*1.56),"wyrm_ridge",cut=.24)
        chisel(creature,"Split knuckle band",bone,[
            (joint+front*(.54*width)+mirror(-.34*width,0,.70*width),width*.32,width*.46),
            (joint+front*(.63*width)+mirror(.25*width,0,.29*width),width*.51,width*.72),
            (joint+front*(.56*width)+mirror(-.14*width,0,-.47*width),width*.39,width*.42)
        ],"wyrm_crystal_bleb",outline=.23)
        fissure(creature,bone,[joint+front*width*.81+mirror(-.14,.023,.119),
                               joint+front*width*.93+mirror(-.027,.046,.154),
                               joint+front*width*.91+mirror(.063,.059,.06),
                               joint+front*width*.96+mirror(.002,.025,-.016),
                               joint+front*width*.56+mirror(.032,.011,-.147)],width*.294)
