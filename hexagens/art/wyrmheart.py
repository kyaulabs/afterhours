"""Author and bake the Wyrmheart Crucible. Run with Blender in background factory-startup."""
import json
import math
import struct
import zlib
from pathlib import Path

import bmesh
import bpy
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "hexagens/resources/assets/hexagens"
ART = ROOT / "hexagens/art"
OUT = ROOT / "dist/crucible-facets"
OUT.mkdir(parents=True, exist_ok=True)

# A texel is one Minecraft pixel. Small, connected flecks leave the large cut faces legible.
PIGMENTS = {
    "heart_shadow": ("wyrmheart_shadow", (76, 31, 143)),
    "heart_royal": ("wyrmheart_royal", (120, 52, 195)),
    "heart_violet": ("wyrmheart_facet", (163, 78, 240)),
    "heart_glint": ("wyrmheart_glint", (213, 152, 255)),
    "cyan": ("wyrmheart_fissure", (57, 218, 255)),
    "heart_cleft": ("wyrmheart_cleft", (80, 111, 230)),
    "horn": ("wyrmheart_horn", (75, 65, 87)),
}
METALS = {"pad_gasket": "211f27", "pad_lower": "292a34", "pad_cast": "41414b",
          "pad_edge": "67646d", "pad_socket": "191921", "pad_brass": "c39149",
          "pad_copper": "ae6944", "pad_highlight": "e5bc77", "pad_lamp": "46f0f4"}

def save_sprite(name, frames):
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))
    rows = b"".join(b"\0" + bytes(value for pixel in row for value in pixel)
                    for frame in frames for row in frame)
    size = len(frames[0])
    hdr = struct.pack(">IIBBBBB", size, len(frames)*size, 8, 6, 0, 0, 0)
    (ASSETS / f"textures/block/{name}.png").write_bytes(
        b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", hdr) + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))

def swatch(rgb, pulse=0):
    frames = []
    for y in range(32):
        row = []
        for x in range(32):
            # Broken stair-step reflections on the cleavage planes, in 32 texels per block.
            band = (x + y//2 + 2*((x//5 + y//7)%3)) % 11
            fleck = (22 if band < 2 else -20 if band in (5,6) else 0) + (6 if (x//3+y//4)%3==0 else 0)
            row.append(tuple(min(255, max(0, c + fleck + pulse)) for c in rgb) + (255,))
        frames.append(row)
    return frames

for filename, rgb in PIGMENTS.values():
    save_sprite(filename, [swatch(rgb)])
save_sprite("wyrmheart_pulse", [swatch(PIGMENTS["heart_violet"][1], n) for n in (0, 5, 13, 24, 33, 24, 13, 5)])
# A few stepped reflections at opposing corners of the pane. The rest is clear.
pane = [[(0, 0, 0, 0)]*16 for _ in range(16)]
for x, y in ((1,4),(2,3),(3,2),(13,14),(14,13)):
    pane[y][x] = (117, 151, 166, 255)
save_sprite("crucible_glass", [pane])

scene = bpy.context.scene
for obj in list(scene.objects):
    bpy.data.objects.remove(obj, do_unlink=True)
bpy.context.preferences.filepaths.save_version = 0
materials = {}
textures = {}
for key, (filename, rgb) in {**PIGMENTS, **{k: (k, bytes.fromhex(c)) for k,c in METALS.items()}}.items():
    mat = bpy.data.materials.new(key)
    # Blender stores linear RGB; pigments are authored in sRGB.
    mat.diffuse_color = tuple(((c/255+.055)/1.055)**2.4 for c in rgb) + (1,)
    materials[key] = mat
    textures[key] = "hexagens:block/" + filename

groups = {}
for name in ("Wyrm Heart", "Pedestal and lid", "Window hardware", "Power sockets", "Glazing"):
    groups[name] = bpy.data.collections.new(name)
    scene.collection.children.link(groups[name])

def piece(group, name, faces):
    """Weld each closed manufactured piece, orient its faces, and check the exported mesh."""
    coords, lookup, indices, paints = [], {}, [], []
    for material, points in faces:
        ids = []
        for x,y,z in points:
            v = tuple(round(c/16, 7) for c in (x-8, 8-z, y))
            if v not in lookup:
                lookup[v] = len(coords)
                coords.append(v)
            ids.append(lookup[v])
        if len(set(ids)) < 3:
            continue
        indices.append(ids)
        paints.append(material)
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata(coords, [], indices)
    keys = list(dict.fromkeys(paints))
    for key in keys:
        mesh.materials.append(materials[key])
    for face,key in zip(mesh.polygons,paints):
        face.material_index = keys.index(key)
    bm = bmesh.new()
    bm.from_mesh(mesh)
    # Weld coincident corners from adjoining cuts.
    bmesh.ops.remove_doubles(bm, verts=list(bm.verts), dist=2e-6)
    assert all(e.is_manifold for e in bm.edges), name
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bmesh.ops.triangulate(bm, faces=[f for f in bm.faces if len(f.verts)>4])
    assert abs(bm.calc_volume(signed=True)) > 1e-9 and all(f.calc_area()>1e-11 for f in bm.faces), name
    bm.to_mesh(mesh)
    bm.free()
    assert not mesh.validate(), name
    obj = bpy.data.objects.new(name, mesh)
    groups[group].objects.link(obj)
    return obj

def loft(group, name, rings, skins, ends=None, loop=False):
    faces = []
    count = len(rings[0])
    for i, material in enumerate(skins):
        a,b = rings[i], rings[(i+1)%len(rings)]
        for j in range(count):
            k = (j+1)%count
            faces.append((material, [a[j], a[k], b[k], b[j]]))
    if not loop:
        bottom,top = ends or (skins[0], skins[-1])
        faces.extend(((bottom, rings[0]), (top, rings[-1])))
    return piece(group, name, faces)

def octagon(cx, cz, rx, rz, cut):
    return [(cx+x, cz+z) for x,z in ((-rx+cut,-rz),(rx-cut,-rz),(rx,-rz+cut),(rx,rz-cut),
            (rx-cut,rz),(-rx+cut,rz),(-rx,rz-cut),(-rx,-rz+cut))]

def casting(group, name, cx, cz, layers, skins, ends=None):
    rings = [[(x,y,z) for x,z in octagon(cx,cz,rx,rz,cut)] for y,rx,rz,cut in layers]
    return loft(group,name,rings,skins,ends)

def box(group,name,center,width,depth,bottom,top,cut,material):
    cx,cz = center
    return casting(group,name,cx,cz,[(y,width/2,depth/2,cut) for y in (bottom,top)],[material])

P = "Pedestal and lid"
W = "Window hardware"
S = "Power sockets"
casting(P,"Deep cast footing",8,8,[(0,7.25,7.25,1),(.45,7.8,7.8,1.25),(1,7.8,7.8,1.25),
    (1.35,7.2,7.2,1),(1.5,6.8,6.8,1),(2.9,6.8,6.8,1),(3.35,7.4,7.4,1.25),
    (3.9,7.4,7.4,1.25),(4.25,6.85,6.85,1.25)],
    ["pad_cast","pad_gasket","pad_edge","pad_socket","pad_lower","pad_cast","pad_lower","pad_edge"],
    ("pad_gasket","pad_lower"))
casting(P,"Mantled crown",8,8,[(12.9,6.55,6.55,1.1),(13.2,7.4,7.4,1.35),
    (13.9,7.4,7.4,1.35),(14.25,7,7,1.25),(14.4,6.25,6.25,1.1),
    (14.75,6.25,6.25,1.1),(15.25,5.5,5.5,1.4)],
    ["pad_cast","pad_lower","pad_edge","pad_socket","pad_gasket","pad_cast"],("pad_lower","pad_lower"))

def quarter(point, side):
    x,y,z = point
    for _ in range(side):
        x,z = 16-z,x
    return (x,y,z)

# Port drawn in cross section from backplate around the lip, then back down into the socket.
for side in range(4):
    def port_ring(y, depth, rx, ry, chamfer):
        return [quarter((u,v,depth),side) for u,v in octagon(8,y,rx,ry,chamfer)]
    rings = [port_ring(2.25,d,rx,ry,c) for d,rx,ry,c in (
        (14.6,2.0,1.15,.36),(15.5,2.05,1.17,.36),(15.93,1.78,1.03,.32),
        (15.93,1.38,.77,.25),(15.72,1.22,.65,.22),(15.18,1.22,.65,.22))]
    loft(S,"Sunken coupler %d"%side,rings,["pad_gasket","pad_cast","pad_brass","pad_highlight","pad_socket"],
         ("pad_lower","pad_gasket"))
    # The bottom cap of the recess sits inside the ring. Contacts sit forward of it.
    for name,rx,ry,z0,z1,paint in (("Insulator",.66,.52,15.18,15.29,"pad_cast"),
                                    ("Live pin",.36,.34,15.29,15.4,"pad_lamp")):
        rings = [[quarter((a,b,d),side) for a,b in octagon(8,2.25,rx,ry,.12)] for d in (z0,z1)]
        loft(S,f"{name} {side}",rings,[paint])
    for u in (3.5,4.65,11.35,12.5):
        rings = [[quarter((a,b,d),side) for a,b in octagon(u,2.22,.32,.68,.12)] for d in (14.74,15.11)]
        loft(S,"Heat sink %d %.2f"%(side,u),rings,["pad_cast"],("pad_gasket","pad_edge"))
    # Raised rim and recessed service slot on the lintel above each pane.
    lid = [port_ring(13.56,d,rx,ry,c) for d,rx,ry,c in (
        (15.38,2.35,.47,.19),(15.69,2.17,.43,.17),(15.69,1.68,.24,.1),(15.45,1.68,.24,.1))]
    loft(W,"Lintel access pocket %d"%side,lid,["pad_cast","pad_edge","pad_socket"],("pad_lower","pad_gasket"))
    for u in (4.25,11.75):
        rings = [[quarter((a,b,d),side) for a,b in octagon(u,13.63,.85,.34,.17)] for d in (15.27,15.57)]
        loft(W,"Crown latch %d %.2f"%(side,u),rings,["pad_copper"],("pad_lower","pad_brass"))

for cx in (2.45,13.55):
    for cz in (2.45,13.55):
        key = f"{cx:g} {cz:g}"
        casting(P,"Corner impact shoe "+key,cx,cz,[(.7,1.4,1.4,.45),(1.05,1.6,1.6,.55),
            (2.55,1.4,1.4,.4),(2.92,1.12,1.12,.32)],["pad_cast","pad_lower","pad_cast"])
        casting(W,"Window upright "+key,cx,cz,[(4.25,.9,.9,.28),(5.0,1,1,.32),
            (5.65,.57,.57,.2),(11.65,.57,.57,.2),(12.5,.9,.9,.3),(13.05,.9,.9,.3)],
            ["pad_cast","pad_brass","pad_cast","pad_lower","pad_edge"])
        # A separate copper tie rod sits on the outside corner of the load-bearing post.
        tx = cx + (-.6 if cx < 8 else .6)
        tz = cz + (-.6 if cz < 8 else .6)
        box(W,"Exposed tie rod "+key,(tx,tz),.5,.5,5.02,12.55,.1,"pad_copper")
        for y in (5.15,12.06):
            box(W,"Tie rod retaining nut "+key,(tx,tz),.95,.95,y,y+.35,.18,"pad_brass")
            box(W,"Rod seal "+key,(tx,tz),.74,.74,y+.35,y+.48,.14,"pad_gasket")
        box(P,"Copper crown shoe "+key,(cx,cz),1.3,1.3,14.11,14.53,.25,"pad_brass")
        box(P,"Crown fastener "+key,(cx,cz),.64,.64,14.52,14.8,.12,"pad_gasket")

casting(P,"Lower induction bed",8,8,[(4.24,3.65,3.35,1),(4.5,3.65,3.35,1),
    (4.72,3.28,3,.85)],["pad_gasket","pad_copper"],("pad_lower","pad_cast"))
for x in (5.55,10.45):
    for z in (6.45,9.55):
        casting(P,f"Emitter jaw {x} {z}",x,z,[(4.69,.69,.64,.2),(5.03,.69,.64,.2),
                (5.12,.43,.43,.14),(5.62,.43,.43,.14)],["pad_copper","pad_brass","pad_copper"])
        box(P,"Ceramic emitter seat",(x,z),.92,.92,5.60,5.78,.16,"pad_socket")
        box(P,"Induction contact",(x,z),.58,.58,5.78,5.86,.12,"heart_cleft")
# Keep the upper electrode shallow so the curled horn tips clear it from every viewpoint.
casting(P,"Upper induction plate",8,8,[(12.68,2.1,1.95,.52),(12.87,2.45,2.25,.6),
    (13.03,2.45,2.25,.6)],["pad_cast","pad_gasket"])
# Ridge outlines form a recessed top grille. Cut each bar short as the octagonal cover narrows.
for i,x in enumerate((4.4,5.6,6.8,8,9.2,10.4,11.6)):
    length = 7.2 - abs(i-3)*.75
    box(P,"Crown cooling vane %d"%i,(x,8),.67,length,15.24,15.8,.19,"pad_cast" if i!=3 else "pad_copper")

# Half-pixel carving grid (32 cells per block). Each course is read from crown to
# tip. The digits give the depth on either side of the waist and the amethyst
# shade on the broad face. The gaps cut the cleft between the two lobes.
courses = (
    (2, "121....121",     "121....121"),
    (1, "12332..233321",  "11221..122211"),
    (0, "12344323454421", "01233101233210"),
    (0, "23455434566532", "01223210123321"),
    (0, "34566545677643", "10012101123210"),
    (0, "34566666776643", "01220110122101"),
    (0, "23456677766532", "01232101111010"),
    (1, "2345666666542",  "0112011122100"),
    (2, "234556665432",   "001001122110"),
    (3, "2345555432",     "0100112210"),
    (4, "12344432",       "00101221"),
    (5, "123321",         "011221"),
    (6, "122",            "121"),
    (7, "1",              "2"),
)
palette = ("heart_shadow", "heart_royal", "heart_violet", "heart_glint")
crystal = {}
for row,(start,depths,shades) in enumerate(courses):
    assert len(depths)==len(shades), (depths,shades)
    y = len(courses)-1-row
    for x,(depth,shade) in enumerate(zip(depths,shades),start):
        if depth==".":
            continue
        front = int(depth)
        # The deeper crown ridge changes shoulders on the reverse face.
        back = max(1, front + (1 if x<6 and y>6 else -1 if x>8 and y>6 else 0))
        for z in range(-back,front):
            crystal[x,y,z] = int(shade)

# Trace the break through the entire solid. Thus the cyan cells on each side
# meet the same fracture at the rim, including the short vertical jog halfway up.
crack = (3,3,4,5,5,5,7,7,8,8,8,9,9,10)
def mineral(x,y,z,normal,shade):
    seam = crack[x] - int(z < -2) + int(z >= 4 and x >= 10)
    if y==seam or (x==6 and y==seam-1):
        return "cyan"
    if ((x in (3,7,11) and y==seam-1) or (x==9 and y==seam+1)):
        return "heart_cleft"
    if y==seam+1 and x in (4,6,8,11):
        return "heart_glint"
    if normal[1]<0 or (normal[0]>0 and z<3):
        shade = max(0,shade-1)
    return palette[shade]

# Skin the union once. Sharing the relaxed corners gives the ridges little
# bevels while leaving the color boundaries cut on whole square pixels.
directions = (
    ((0,0,1), ((0,0,1),(1,0,1),(1,1,1),(0,1,1))),
    ((0,0,-1),((1,0,0),(0,0,0),(0,1,0),(1,1,0))),
    ((1,0,0), ((1,0,1),(1,0,0),(1,1,0),(1,1,1))),
    ((-1,0,0),((0,0,0),(0,0,1),(0,1,1),(0,1,0))),
    ((0,1,0), ((0,1,1),(1,1,1),(1,1,0),(0,1,0))),
    ((0,-1,0),((0,0,0),(1,0,0),(1,0,1),(0,0,1))),
)
patches = []
neighbors = {}
for (x,y,z),shade in crystal.items():
    for normal,corners in directions:
        dx,dy,dz = normal
        if (x+dx,y+dy,z+dz) in crystal:
            continue
        ring = [(x+i,y+j,z+k) for i,j,k in corners]
        for a,b in zip(ring,ring[1:]+ring[:1]):
            neighbors.setdefault(a,set()).add(b)
            neighbors.setdefault(b,set()).add(a)
        patches.append((mineral(x,y,z,normal,shade),ring,normal))

positions = {}
for grid,adjacent in neighbors.items():
    point = Vector(grid)
    center = sum((Vector(v) for v in sorted(adjacent)),Vector((0,0,0))) / len(adjacent)
    x,y,z = point.lerp(center,.50)
    # Scale the grid to fit the existing horn roots, jaws, and suspended tip.
    positions[grid] = (4.5+.5*x, 5.04+.415*y, 8+.48*z)

heart_faces = []
for paint,ring,normal in patches:
    corners = [positions[v] for v in ring]
    x,y,z = ring[0]
    if normal[2] and paint in palette[1:] and (2*x+y+z)%5==0:
        # A broken corner catches a second tone within a few of the crystal pixels.
        if (x//3+y//3)%2:
            corners = corners[1:]+corners[:1]
        a,b,c,d = corners
        heart_faces.extend(((paint,[a,b,c]),(palette[palette.index(paint)-1],[a,c,d])))
    else:
        heart_faces.append((paint,corners))
piece("Wyrm Heart","Cleft amethyst core",heart_faces)

for side in (-1,1):
    # A broad root and three overlapping growth ridges curl into an inward-pointing tip.
    path = [(2.42,9.02,8.58,.7),(2.94,9.61,8.67,1.00),(3.05,9.94,8.55,.73),
        (3.24,10.2,8.4,.86),(3.18,10.55,8.16,.65),(3.16,10.87,7.96,.74),
        (2.92,11.18,7.71,.50),(2.68,11.45,7.51,.54),(2.28,11.76,7.33,.34),
        (1.83,12.10,7.24,.19),(1.48,12.34,7.26,.065)]
    centers = [Vector((8+side*x,y,z+.14*side)) for x,y,z,r in path]
    rings = []
    for i,(c,(_,_,_,r)) in enumerate(zip(centers,path)):
        tangent = (centers[min(i+1,len(path)-1)]-centers[max(0,i-1)]).normalized()
        lateral = tangent.cross(Vector((0,0,1))).normalized()
        fore = lateral.cross(tangent).normalized()
        rings.append([c + lateral*(math.cos(a*math.tau/6)*r) + fore*(math.sin(a*math.tau/6)*r*.92) for a in range(6)])
    loft("Wyrm Heart","Ridged scale "+str(side),rings,["horn","pad_edge","horn","pad_lower","horn",
         "pad_edge","horn","pad_cast","horn","pad_edge"],("horn","pad_edge"))

# Store thin glazing in the editable scene; bake each pane as one vanilla cutout face.
glass = bpy.data.materials.new("Low-iron glass")
glass.diffuse_color = (.34,.55,.63,.08)
elements = []
for face,start,end in (
    ("south",[3.12,4.45,13.55],[12.88,12.72,13.55]),("north",[3.12,4.45,2.45],[12.88,12.72,2.45]),
    ("east",[13.55,4.45,3.12],[13.55,12.72,12.88]),("west",[2.45,4.45,3.12],[2.45,12.72,12.88])):
    elements.append({"from":start,"to":end,"faces":{face:{"texture":"#glass","uv":[0,0,16,16]}}})
    x,y,z = start
    X,Y,Z = end
    points = [(x,y,z),(X,y,Z),(X,Y,Z),(x,Y,z)]
    mesh = bpy.data.meshes.new(face+" pane")
    mesh.from_pydata([((a-8)/16,(8-c)/16,b/16) for a,b,c in points],[],[[0,1,2,3]])
    obj = bpy.data.objects.new(mesh.name,mesh)
    obj.display_type = "WIRE"  # Let artists inspect the suspended Heart in solid view.
    groups["Glazing"].objects.link(obj)
    mesh.materials.append(glass)

def collect(names):
    facets = []
    for name in names:
        for obj in groups[name].objects:
            mesh = obj.data
            for face in mesh.polygons:
                coords = []
                for idx in face.vertices:
                    x,y,z = mesh.vertices[idx].co
                    coords.append([round(8+x*16,4),round(z*16,4),round(8-y*16,4)])
                facets.append([mesh.materials[face.material_index].name,coords])
    return facets

def bake(path,facets,extra):
    model = {"parent":"minecraft:block/block","fabric:type":"hexagens:machined",
             "textures":{k:v for k,v in textures.items() if any(f[0]==k for f in facets)},
             "facets":facets,**extra}
    model["textures"]["particle"] = textures["heart_royal"] if not extra else textures["pad_gasket"]
    if "elements" in extra:
        model["textures"]["glass"] = "hexagens:block/crucible_glass"
    path.write_text(json.dumps(model,separators=(",",":"))+"\n",encoding="utf-8")

heart = collect(["Wyrm Heart"])
for _,poly in heart:
    for v in poly:
        v[:] = [round(8+1.75*(num-mid),4) for num,mid in zip(v,(8,8.8,8))]
bake(ASSETS/"models/item/wyrm_heart_held.json",heart,{})
# The separate trophy keeps its hand scale. Fit the chamber specimen between the
# induction jaws and the crown, with square crystal pixels seen through the glass.
def housing_height(y):
    if y<=4.25:
        return y*7.75/4.25
    if y<=12.9:
        return 7.75+(y-4.25)*(26.6-7.75)/(12.9-4.25)
    return 26.6+(y-12.9)*(32-26.6)/(15.8-12.9)

for group in groups.values():
    for obj in group.objects:
        for v in obj.data.vertices:
            if group==groups["Wyrm Heart"]:
                v.co.x *= 1.25
                v.co.y *= 1.25
                v.co.z = (16.75+(16*v.co.z-8.8)*1.5)/16
            else:
                v.co.z = housing_height(v.co.z*16)/16
        obj.data.update()
for pane in elements:
    for key in ("from","to"):
        pane[key][1] = round(housing_height(pane[key][1]),4)
housing = collect(["Wyrm Heart",P,W,S])
assert all(0<=x<=16 and 0<=y<=32 and 0<=z<=16 for _,poly in housing for x,y,z in poly)
assert max(y for _,poly in housing for x,y,z in poly)==32
bake(ASSETS/"models/block/wyrmheart_crucible.json",housing,{"elements":elements})
for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type=="VIEW_3D":
            area.spaces.active.shading.color_type="MATERIAL"
            area.spaces.active.region_3d.view_distance=3.8
            area.spaces.active.region_3d.view_location=(0,0,1)
bpy.ops.wm.save_as_mainfile(filepath=str(ART/"wyrmheart_crucible.blend"),compress=True)
print(f"Verified {len(housing)} housing and Heart faces, {len(heart)} trophy faces, four panes")
