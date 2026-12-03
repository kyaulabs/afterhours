"""Build and export the independently moving Hex attachments with the suit's 48-texel grid.
Run with Blender --background --factory-startup --python-exit-code 1 --python attachments.py.
Coordinates and pivots are in vanilla model pixels, down is +Y and rearward is +Z.
"""
import json
import math
import sys
from pathlib import Path

import bpy
from mathutils import Vector

if not bpy.app.background or bpy.data.filepath:
    raise RuntimeError("Build the fittings in a fresh background Blender process.")

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "art"))
from pixelgrid import bake, indexed
from suit import FINISHES, PIVOTS

palette = {**FINISHES, "sculk_wool":"174348"}
materials = []
for name, color in palette.items():
    mat = bpy.data.materials.new(name)
    rgb = [int(color[i:i+2], 16) / 255 for i in (0, 2, 4)]
    mat.diffuse_color = (*[((v + .055) / 1.055)**2.4 for v in rgb], 1)
    materials.append(mat)

# Rigid pieces are baked individually so sliding seams and hinges survive export.
assembly = {}
sources = []
def part(slot, bone, name, pivot=(0, 0, 0)):
    pieces = []
    sources.append((slot, bone, name, pivot, pieces))
    return pieces

def box(part, xyz, size, finish):
    x, y, z = xyz
    a, b, c = [v / 2 for v in size]
    points = [(x+i*a,y+j*b,z+k*c) for i,j,k in
              ((-1,-1,-1),(1,-1,-1),(1,1,-1),(-1,1,-1),(-1,-1,1),(1,-1,1),(1,1,1),(-1,1,1))]
    faces = [(0,3,2,1),(4,5,6,7),(0,1,5,4),(3,7,6,2),(0,4,7,3),(1,2,6,5)]
    part.append((points, [(face, list(palette).index(finish)) for face in faces]))

# These shells belong to the leggings themselves, even with empty sockets.
for side, leg in ((-1,"right_leg"),(1,"left_leg")):
    rear = part("legs",leg,"base_rear")
    box(rear,(0,.8,2.25),(3.8,1.6,.9),"plate")
    box(rear,(0,.2,2.78),(3.6,.34,.34),"brass")
    box(rear,(0,2.55,2.32),(3.65,2.05,.9),"blued")
    box(rear,(0,4.05,2.21),(3.32,1.2,.63),"plate")
    box(rear,(0,5.5,2.05),(3.25,1.6,.55),"gasket")
    for y in (5.0,5.68):
        box(rear,(0,y,2.39),(3.16,.34,.32),"dark")
    box(rear,(0,7.9,1.96),(3.35,2.75,.9),"blued")
    box(rear,(0,9.15,2.12),(2.8,.4,.6),"plate")

    # Matched staircase profiles; travel one full model pixel to close the reveal.
    lower = part("legs",leg,"brace_lower")
    upper = part("legs",leg,"brace_upper")
    for i, closed_y in enumerate((3.67, 4.0, 4.33)):
        z = -1.34 + i*1.34
        box(lower,(side*2.26,(closed_y+5.33)/2,z),(.62,5.33-closed_y,1.36),"blued")
        box(upper,(side*2.42,(1.34+closed_y-1)/2,z),(.66,closed_y-1-1.34,1.36),"plate")
        box(upper,(side*2.47,closed_y-1-.17,z),(.7,.34,1.36),"brass")

    spring = part("legs",leg,"impulse_coil",(0,1.25,3.0))
    # A continuous square-section helical spring with visible space between turns.
    for i in range(32):
        t = i*math.pi/4
        box(spring,(.82*math.cos(t),.28+i*.122,.56*math.sin(t)),(.68,.42,.68),"copper")
    anchors = part("legs",leg,"impulse_seats")
    for y in (1.28,5.34):
        box(anchors,(0,y,2.98),(2.5,.6,1.62),"bronze")
    box(anchors,(0,4.67,3),(.66,1.34,.66),"steel")
    follower=part("legs",leg,"impulse_follower")
    box(follower,(0,5.22,3),(2.20,.34,1.55),"plate")
    sole=part("feet",leg,"quiet_step_pad")
    box(sole,(0,12.4,-.60),(4.5,.66,6.3),"carbon")
    for i in range(5):
        box(sole,(0,12.75,-3.0+1.18*i),(4.08,.32,.88),"sculk_wool")
    for x in (-1.64,1.64):
        box(sole,(x,12.12,2.46),(.58,1.04,.4),"copper")

    vent=part("feet",leg,"brake_housing")
    box(vent,(0,10.96,2.55),(3.36,2.0,.88),"dark")
    for i in range(3):
        blade=part("feet",leg,"brake_louver"+str(i),(0,10.04+i*.62,3.04))
        box(blade,(0,.35,0),(3.24,.67,.38),"rim")
    jet=part("feet",leg,"brake_jet",(0,11.84,2.86))
    box(jet,(0,.52,0),(1.6,1,.66),"cyan")

pack=part("chest","body","vector_mount")
# Each folded pod flanks the existing dorsal battery. Its plume follows the same
# shoulder hinge so the cyan flame stays seated through the entire deployment.
for side,label in ((-1,"right"),(1,"left")):
    x=side*2.85
    pivot=(x,3.0,4.3)
    box(pack,(x,3.0,3.66),(2.5,1.34,2),"dark")
    box(pack,(x,2.78,4.35),(2.66,.67,.95),"brass")
    pod=part("chest","body","vector_nozzle_"+label,pivot)
    box(pod,(0,2,0),(2.33,4.33,2.2),"blued")
    box(pod,(0,2.0,1.16),(1.8,2.6,.43),"copper")
    for rim in (-1,1):
        box(pod,(rim*.91,1.97,1.35),(.34,3.02,.34),"bronze")
    box(pod,(0,4.12,.1),(2.66,.68,2.34),"bronze")
    box(pod,(0,4.5,.1),(1.8,.34,1.62),"cyan")
    for sign,edge in ((-1,"a"),(1,"b")):
        cover=part("chest","body","vector_cover_"+edge+"_"+label,pivot)
        box(cover,(sign*.5,4.84,.1),(1,.34,1.82),"plate")
    plume=part("chest","body","vector_plume_"+label,pivot)
    for y,w,d,h in ((5.25,1.65,1.25,1.33),(6.42,1.1,.96,1.1),(7.35,.66,.66,.9)):
        box(plume,(0,y,.1),(w,h,d),"cyan")

# Pressure shell wraps the visor, leaving the optical bridge and its two lenses exposed.
shell=part("head","head","life_support_shell")
box(shell,(0,-8.48,.12),(8.34,.64,8.34),"blued")
box(shell,(0,-7.91,-4.15),(8.65,.94,.67),"plate")
box(shell,(0,-6.58,-4.43),(8.66,1.68,.66),"blued")
box(shell,(0,-5.66,-4.57),(8.66,.34,.66),"brass")
# Dark backing between the optics seals the eye opening on every player skin.
box(shell,(0,-4.01,-4.25),(8.66,3.34,.34),"gasket")
box(shell,(0,-7.62,-4.52),(4.66,.34,.34),"rim")
box(shell,(0,-4.17,4.46),(8.68,8.34,.66),"blued")
for side in (-1,1):
    box(shell,(side*4.44,-4.18,.18),(.68,8.32,8.68),"plate")
    box(shell,(side*4.83,-5.71,.15),(.34,.67,6.0),"blued")
    box(shell,(side*3.18,-7.27,-4.51),(1.66,.34,.34),"plate")
    box(shell,(side*4.84,-2.27,1.64),(.34,2.0,2.66),"bronze")
    box(shell,(side*5.16,-2.27,1.64),(.34,.65,1.34),"carbon")
box(shell,(0,-.26,.34),(8.66,.66,8.3),"gasket")
# A lower face cup closes below the existing lenses. The center grille stays forward of the seal.
jaw=part("head","head","life_support_jaw",(0,-.66,-4.52))
box(jaw,(0,-.46,0),(8.66,2.34,.67),"blued")
box(jaw,(0,-.64,-.38),(5.33,2.0,.67),"plate")
box(jaw,(0,-.61,-.73),(3.34,1.34,.34),"carbon")
for y in (-.95,-.28):
    box(jaw,(0,y,-.97),(2.67,.34,.34),"steel")
for side in (-1,1):
    box(jaw,(side*3.34,-.45,-.36),(1.34,1.34,.66),"bronze")
    box(jaw,(side*3.34,-.45,-.74),(.66,.34,.34),"cyan")

mount=part("head","head","surveyor_base")
box(mount,(0,-8.0,.55),(1.34,.67,2.33),"dark")
needle=part("head","head","surveyor_vane",(0,-8.33,.55))
box(needle,(0,-.33,0),(.66,.66,3),"brass")
box(needle,(0,-.33,-.98),(1.34,.66,.68),"gold")
box(needle,(0,-.34,-1.67),(.66,.66,.66),"gold")
box(needle,(0,0,0),(.8,.66,.8),"copper")
loupe=part("head","head","assay_loupe",(-5.67,-3.75,-4.96))
box(loupe,(1.64,0,-.93),(3.35,.52,1),"bronze")
box(loupe,(3.67,0,-1.03),(2.66,2.66,.67),"brass")
box(loupe,(3.67,0,-1.42),(1.88,1.88,.34),"cyan")
hinge=part("head","head","assay_hinge")
box(hinge,(-4.86,-3.75,-4.96),(1.66,.67,1.7),"bronze")

reel=part("chest","body","tether_reel")
box(reel,(4.12,8.12,.75),(1.33,2.66,2.66),"bronze")
box(reel,(4.81,8.12,.75),(.66,2.34,2.34),"steel")
box(reel,(5.29,8.12,.75),(.34,2.66,2.66),"blued")
box(reel,(5.6,8.12,.75),(.34,.95,.95),"brass")
guide=part("chest","left_arm","tether_guide")
box(guide,(1.3,8.2,-1.92),(1.34,2.66,1.34),"brass")
box(guide,(1.3,8.9,-2.6),(1,.88,.52),"dark")
ram=part("chest","right_arm","bore_frame")
box(ram,(-2.22,7.2,-.22),(1.33,4.15,2.0),"plate")
for y in (5.42,8.98):
    box(ram,(-2.82,y,-.22),(1.33,.67,1.9),"brass")
hammer=part("chest","right_arm","bore_ram")
box(hammer,(-2.99,7.28,-.22),(1.04,2.66,1.04),"copper")
box(hammer,(-2.99,8.87,-.22),(1.33,.67,1.33),"steel")

# Each exported joint is also an independently selectable Blender mesh. Keep all project
# coordinates identical to the in-game rig. Optional pieces hang from their local bone pivots.
collection=bpy.data.collections.new("Hexagen attachments")
scene=bpy.data.scenes.new("Hexagen fittings")
scene.collection.children.link(collection)
for slot,bone,name,pivot,solids in sources:
    vertices,faces=indexed(bake(solids,step=1/3))
    assert vertices and all(len(set(ids))==4 for _,ids in faces),name
    # Editable seal meshes share every seam vertex. The runtime uses the same surface
    # with adjacent coplanar texels merged into quads for the equipment renderer.
    mesh_vertices,mesh_faces = (indexed(bake(solids,step=1/3,merge_faces=False))
                                if name.startswith("life_support_") else (vertices,faces))
    mesh=bpy.data.meshes.new(name)
    mesh.from_pydata([(-x/16,-z/16,-y/16) for x,y,z in mesh_vertices],[],[ids for _,ids in mesh_faces])
    assert not mesh.validate(),name
    obj=bpy.data.objects.new(bone+"."+name,mesh)
    collection.objects.link(obj)
    bx,by=PIVOTS[bone]
    px,py,pz=pivot
    obj.location=((82-bx-px)/16,-(7+pz)/16,(24-by-py)/16)
    for material in materials:
        mesh.materials.append(material)
    for poly,(finish,_) in zip(mesh.polygons,mesh_faces):
        poly.material_index=finish
    assembly.setdefault(slot,{}).setdefault(bone,{})[name]={
        "pivot":pivot,"p":[[round(v,4) for v in row] for row in vertices],"f":faces}
resource=ROOT/"resources/hexagen_attachments.json"
resource.write_text(json.dumps(assembly,separators=(",",":"))+"\n",newline="\n")
# Link the existing suit at its original pivots so the fittings open on the actual armor.
with bpy.data.libraries.load(str(ROOT/"art/workshop.blend"),link=True) as (_,dest):
    dest.collections=["head","chest","legs","feet"]
for group in dest.collections:
    scene.collection.children.link(group)
dest.collections[0].library.filepath="//workshop.blend"
startup=bpy.context.scene
bpy.context.window.scene=scene
bpy.data.scenes.remove(startup)
for area in bpy.context.screen.areas:
    if area.type=="VIEW_3D":
        view=area.spaces.active
        view.shading.color_type="MATERIAL"
        view.region_3d.view_location=(82/16,-7/16,.8)
        view.region_3d.view_distance=3.4
        view.region_3d.view_rotation=Vector((1.2,1.8,.45)).to_track_quat("Z","Y")
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(ROOT/"art/attachments.blend"),compress=True,relative_remap=False)
print(f"Exported {len(sources)} rigid parts to {resource}")
