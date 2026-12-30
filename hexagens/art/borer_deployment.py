"""Build the editable folding rig and the same rigid joint models used in Minecraft.

blender --background --factory-startup --python hexagens/art/borer_deployment.py
"""
import json
import math
import sys
from pathlib import Path

import bpy
from mathutils import Vector

art = Path(__file__).resolve().parent
assets = art.parent / "resources/assets/hexagens"
directory = assets / "models/block/borer_deploy"
sys.path.insert(0, str(art))
import pixelgrid

if bpy.data.filepath or not bpy.app.background:
    raise RuntimeError("Use a fresh background Blender process")
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.fps = 20
scene.frame_start, scene.frame_end = 1, 81
with bpy.data.libraries.load(str(art / "workshop.blend")) as (source, target):
    target.collections = ["Source - bedrock_borer"]
original = target.collections[0]
template = json.loads((assets / "models/block/borer_frame.json").read_text())
surfaces = {}
solids = {}
crystals = []

def key(x, z):
    return ("left" if x < 8 else "right") + ("_front" if z < 8 else "_back")

for obj in original.objects:
    mesh = obj.data
    points = [(v.co.x*16-24, v.co.z*16, -v.co.y*16) for v in mesh.vertices]
    faces = [(list(f.vertices), mesh.materials[f.material_index].name) for f in mesh.polygons]
    name = obj.name.split(".")[0]
    x, _, z = (sum(p[i] for p in points)/len(points) for i in range(3))
    if name in ("Blue seed crystal", "Daughter crystal"):
        crystals.append((points,faces))
        continue
    if name in ("Ground helical flight", "Turned arbor and pilot"):
        group = "auger"
    elif name in ("Brass toe", "Cast foot", "Ankle socket"):
        group = "foot_" + key(x,z)
    elif name in ("Splayed support","Lower copper shoe","Retaining strap","Inset runner"):
        group = "arm_" + key(x,z)
    elif name in ("Guide rod","Rod stop"):
        group = "plungers"
    elif name in ("Hydraulic sleeve","Sleeve band"):
        group = "pistons"
    elif name in ("Turret flange","Crystal seat","Crystal guard post","Shouldered guard","Guard crown","Guard cap"):
        group = "optics"
    else:
        group = "deck"
    solids.setdefault(group, []).append((points,faces))
for group, parts in solids.items():
    if group != "auger":
        surfaces[group] = pixelgrid.bake(parts)
solids["optics"].extend(crystals)
surfaces["optics"] += [f for f in template["facets"] if f[0] in ("borer_glass","borer_crystal","borer_azure","borer_ice")]
surfaces["auger"] = json.loads((assets/"models/block/borer_auger.json").read_text())["facets"]

def box(group, x0,y0,z0, x1,y1,z1, mat):
    points=[(x,y,z) for z in (z0,z1) for y in (y0,y1) for x in (min(x0,x1),max(x0,x1))]
    faces=[(0,2,3,1),(4,5,7,6),(0,1,5,4),(2,6,7,3),(0,4,6,2),(1,3,7,5)]
    solids.setdefault(group, []).append((points,[(f,mat) for f in faces]))

for side,label in ((-1,"left"),(1,"right")):
    for inner in (False,True):
        group = ("leaf_" if inner else "lid_") + label
        hinge = 8+side*(4.5 if inner else 9)
        def plate(a,b,low,high,front,back,mat):
            box(group, hinge-side*a,low,front, hinge-side*b,high,back,mat)
        plate(0,4,6,7,2,14,"borer_plate")
        plate(.5,3.5,7,7.5,2.5,13.5,"copper")
        for z in (3,6,9,12):
            plate(.5,3.5,7.5,8,z,z+.5,"borer_brass")
        if not inner:
            for z in (2,13):
                plate(.5,2,7.5,8,z,z+1,"cyan")
        surfaces[group] = pixelgrid.bake(solids[group])

def ease(t,a,b):
    u=max(0,min(1,(t-a)/(b-a)))
    return u*u*(3-2*u)

def joint(name,t):
    """Return rest hinge, moving hinge, angles around X/Z, and telescopic Y scale in model pixels."""
    spread=ease(t,4,22)
    lift=ease(t,18,54)
    lock=ease(t,69,79)
    side=-1 if "left" in name else 1
    fore=-1 if "front" in name else 1
    rise=13.25-(1-lift)*9.75+1.15*(lift-lock)
    if name.startswith(("foot_", "arm_")):
        foot=8+side*((7.9 if fore==-1 else 6.9)+3.05)
        pivot=(foot,2.5,8+fore*4.4)
        at=(foot-side*3.25*(1-spread),2.5,pivot[2])
        if name.startswith("foot_"):
            return pivot,at,0,0,1
        # The strut telescopes inside its copper shoe and unfolds about the ankle pin.
        angle=74*(1-lift)
        height=(rise-2.5)/(13.25-2.5)
        scale=height/max(.2,math.cos(math.radians(angle)))
        return pivot,at,-fore*angle,0,scale
    if name in ("pistons","plungers"):
        extension=5*lift*(1-ease(t,65,78)) if name=="plungers" else 0
        return (8,13.25,8),(8,rise-extension,8),0,0,.19+.81*lift
    if name == "auger":
        turn=ease(t,45,71)
        return (8,13.25,8),(8,rise,8+5*(1-turn)),90*(1-turn),0,1
    if name == "deck":
        return (8,13.25,8),(8,rise,8),0,0,1
    if name == "optics":
        extend=ease(t,53,74)
        return (8,18.4,8),(8,rise+5.15-3.3*(1-extend),8),0,0,.24+.76*extend
    # Each copper tread has two hinged leaves. They stack inside the original motor casting.
    open_lid=ease(t,15,40)
    stow=ease(t,44,69)
    fold=ease(t,30,59)
    outer=-side*(72*open_lid-72*stow)
    ox=8+side*(9+1.2*spread-4.9*stow)
    oy=7+7.8*stow+2*open_lid*(1-stow)
    if name.startswith("lid_"):
        return (8+side*9,7,8),(ox,oy,8),0,outer,1
    r=math.radians(outer)
    return ((8+side*4.5,7,8),(ox-side*4.5*math.cos(r),oy-side*4.5*math.sin(r)+.45*fold,8),
            0,outer-side*180*fold,1)

def to_blender(p):
    return Vector((p[0]/16,-p[2]/16,p[1]/16))

def save_json(path,data):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(data,separators=(",",":"))+"\n",newline="\n")

clips={}
folded=[]
for name, facets in sorted(surfaces.items()):
    model=dict(template,facets=facets)
    save_json(directory/(name+".json"),model)
    rest=joint(name,0)[0]
    hinge=bpy.data.objects.new(name+" hinge",None)
    hinge.empty_display_size=.055
    scene.collection.objects.link(hinge)
    vertices,polygons=pixelgrid.indexed(facets)
    mesh=bpy.data.meshes.new(name)
    mesh.from_pydata([to_blender(p)-to_blender(rest) for p in vertices],[],[face for _,face in polygons])
    finishes=list(dict.fromkeys(m for m,_ in polygons))
    for m in finishes: mesh.materials.append(bpy.data.materials[m])
    for face,(m,_) in zip(mesh.polygons,polygons): face.material_index=finishes.index(m)
    mesh.update()
    assert not mesh.validate(),name
    obj=bpy.data.objects.new(name,mesh)
    scene.collection.objects.link(obj)
    obj.parent=hinge
    poses=[]
    for tick in range(81):
        pivot,at,rx,rz,sy=joint(name,tick)
        hinge.location=to_blender(at)
        hinge.rotation_euler=(math.radians(rx),-math.radians(rz),0)
        hinge.scale=(1,1,sy)
        if tick%2==0:
            for prop in ("location","rotation_euler","scale"):
                hinge.keyframe_insert(data_path=prop,frame=tick+1,group=name)
        poses.append([round(c,5) for c in (*at,rx,rz,sy)])
        if tick==0:
            scene.frame_set(1)
            # Transform the original solids before snapping. Adjacent hinges overlap
            # when stowed and compressed hydraulic sleeves can be thinner than a cell.
            for points,faces in solids[name]:
                placed=[hinge.matrix_world @ (to_blender(point)-to_blender(rest)) for point in points]
                folded.append(([(v.x*16,v.z*16,-v.y*16) for v in placed],faces))
    clips[name]={"pivot":rest,"samples":poses}
save_json(assets/"borer_deployment.json",clips)
save_json(directory/"folded.json",dict(template,facets=pixelgrid.bake(folded)))
for frame,label in ((1,"Set down"),(5,"Unlock skids"),(19,"Raise chassis"),(46,"Swing auger"),(66,"Retract inner feet"),(80,"Lock"),(81,"Begin cut")):
    scene.timeline_markers.new(label,frame=frame)
scene.frame_set(1)
scene.unit_settings.system="METRIC"
bpy.context.preferences.filepaths.save_version=0
# Only the new rig belongs in the editable deployment file.
bpy.data.collections.remove(original)
bpy.ops.outliner.orphans_purge(do_recursive=True)
bpy.ops.wm.save_as_mainfile(filepath=str(art/"borer_deployment.blend"),compress=True)
print("Exported",len(clips),"moving assemblies over 80 ticks")
