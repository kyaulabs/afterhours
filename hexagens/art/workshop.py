"""Bake the editable Blender workshop scene to Minecraft block and joint models.

Run Blender in background with --factory-startup --python hexagens/art/workshop.py.
Coordinates used for block design are Minecraft model pixels, north toward -Z.
"""
import bpy
import json
import math
from pathlib import Path
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "resources/assets/hexagens"
SCENE = bpy.context.scene
bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete()
PALETTE = {"steel":"344455", "edge":"687888", "shadow":"192430", "copper":"ad643b",
           "gold":"e4aa4e", "amber":"ffca5b", "cyan":"66e3e9", "violet":"a188eb", "wood":"694631"}
materials = {}
for key, rgb in PALETTE.items():
    mat = bpy.data.materials.new(key)
    mat.diffuse_color = (*[int(rgb[i:i+2], 16)/255 for i in (0,2,4)],1)
    materials[key] = mat
models = {}
groups = {}
locations = {"hex_workbench_primary":(0,0,0), "hex_workbench_extension":(-16,0,0),
             "bedrock_borer":(20,0,0), "charging_rack":(40,0,0), "bore_portal":(60,0,0)}
faces = ("down","up","north","south","west","east")

def save(path,value):
    path.parent.mkdir(exist_ok=True,parents=True)
    path.write_text(json.dumps(value,separators=(",",":"))+"\n",newline="\n")

def mesh_box(name,lo,hi,color,model,offset):
    p = [(lo[0],lo[1],lo[2]),(hi[0],lo[1],lo[2]),(hi[0],hi[1],lo[2]),(lo[0],hi[1],lo[2]),
         (lo[0],lo[1],hi[2]),(hi[0],lo[1],hi[2]),(hi[0],hi[1],hi[2]),(lo[0],hi[1],hi[2])]
    verts=[((x+offset[0])/16,-(z+offset[2])/16,(y+offset[1])/16) for x,y,z in p]
    mesh=bpy.data.meshes.new(name)
    mesh.from_pydata(verts,[],[(0,3,2,1),(4,5,6,7),(0,1,5,4),(3,7,6,2),(0,4,7,3),(1,2,6,5)])
    mesh.update()
    obj=bpy.data.objects.new(name,mesh)
    if model not in groups:
        groups[model]=bpy.data.collections.new(model)
        SCENE.collection.children.link(groups[model])
    groups[model].objects.link(obj)
    obj.data.materials.append(materials[color])
    assert not mesh.validate() and all(hi[i]>lo[i] for i in range(3))
    return obj

def box(model,name,lo,hi,color):
    mesh_box(name,lo,hi,color,model,locations[model])
    models.setdefault(model,[]).append({"from":lo,"to":hi,"faces":{f:{"texture":"#"+color} for f in faces}})

for half in ("primary","extension"):
    m="hex_workbench_"+half
    box(m,"Oiled slab",(0,11,1),(16,13,15),"wood")
    box(m,"Rolled steel lip",(0,12.5,.5),(16,14,15.5),"steel")
    x0,x1=(12,15) if half=="primary" else (1,4)
    for z in (2,11):
        box(m,"Square post",(x0,.7,z),(x1,11,z+3),"steel")
        box(m,"Brass shoe",(x0-.5,0,z-.5),(x1+.5,1.5,z+3.5),"copper")
        box(m,"Corner bracket",(x0-.3,9.2,z-.35),(x1+.3,11.2,z+3.35),"edge")
    box(m,"Lower stretcher",(0,3,11),(16,5,13),"edge")
    if half=="primary":
        box(m,"Instrument case",(4.5,14,9),(14.5,16,14.5),"shadow")
        box(m,"Meter bezel",(5,14.35,8.6),(10.5,15.8,9),"edge")
        box(m,"Meter glass",(5.3,14.55,8.45),(10.2,15.6,8.6),"cyan")
        box(m,"Meter needle",(8.3,14.55,8.35),(8.65,15.35,8.45),"shadow")
        for x,col in ((11.25,"amber"),(12.8,"cyan")):
            box(m,"Pilot lamp",(x,14.65,8.6),(x+.85,15.5,9),col)
        # Stepped hexagonal rim sits above a dark well. Six copper contacts hold a test Hex.
        box(m,"Socket well",(6.8,14,3.05),(11.4,14.17,6.95),"shadow")
        for z in (2.6,6.85):
            box(m,"Socket end",(7.45,14,z),(10.75,14.55,z+.55),"copper")
        for x in (6.75,10.75):
            for z in (3.05,6.2):
                box(m,"Socket shoulder",(x,14,z),(x+.72,14.55,z+.65),"gold")
        for x in (6.1,11.47):
            box(m,"Socket flank",(x,14,3.7),(x+.65,14.55,6.2),"copper")
        box(m,"Contact pad",(8.4,14.17,4.25),(9.9,14.35,5.7),"violet")
        box(m,"Probe cradle",(1.1,14,4.3),(3.8,14.45,8.4),"shadow")
        for z in (4.7,7.5):
            box(m,"Cradle saddle",(1.35,14.45,z),(3.45,14.85,z+.5),"gold")
        box(m,"Test probe",(1.8,14.85,5),(2.95,15.5,9.25),"steel")
        box(m,"Insulated grip",(1.7,14.75,6.2),(3.05,15.6,8.5),"copper")
        box(m,"Probe tip",(2.1,14.95,2.9),(2.6,15.4,5),"edge")
        box(m,"Drawer carcass",(1,6,2),(13,11.15,12.2),"shadow")
        for y in (6.25,8.7):
            box(m,"Shallow component drawer",(1.2,y,1.55),(12.7,y+2.05,2.05),"steel")
            box(m,"Pull mounting feet",(5,y+.55,1.2),(9,y+1.2,1.55),"copper")
            box(m,"Pull bar",(4.6,y+.75,.85),(9.4,y+1.2,1.2),"gold")
        box(m,"Rack frame",(1,2.6,4),(13.7,3.2,12.1),"shadow")
        for x in (2,5,8,11):box(m,"Tool shelf slat",(x,3.2,4),(x+1.8,3.6,12),"wood")
    else:
        box(m,"Ground tooling plate",(2,14,3),(13,14.35,13.4),"edge")
        for x in (2.5,11.8):
            for z in (3.5,12.2):box(m,"Plate countersink",(x,14.35,z),(x+.7,14.5,z+.7),"shadow")
        box(m,"Vise slide",(4,14.35,3.5),(10.4,14.85,11),"shadow")
        for z in (5.1,9):
            box(m,"Vise casting",(4.3,14.85,z),(10.1,15.75,z+1.65),"copper")
            contact=z+1.35 if z<8 else z
            box(m,"Hardened jaw face",(4.1,15.4,contact),(10.3,16,contact+.4),"edge")
        box(m,"Leadscrew",(6.85,14.65,1.6),(7.55,15.35,5.1),"edge")
        for z in (2.1,2.85,3.6,4.35):
            box(m,"Screw flight",(6.65,14.52,z),(7.75,15.48,z+.32),"shadow")
        box(m,"Sliding handle",(5.15,14.75,1.3),(9.8,15.2,1.75),"gold")
        for x in (4.85,9.65):box(m,"Handle stop",(x,14.5,1.05),(x+.65,15.45,1.95),"copper")
        box(m,"Parts bin",(11.3,14.35,5),(14.8,14.65,10),"shadow")
        for x in (11.3,14.35):box(m,"Tray fold",(x,14.65,5),(x+.45,15.1,10),"steel")
        for z in (5,9.55):box(m,"Tray fold",(11.75,14.65,z),(14.35,15.1,z+.45),"steel")
        for x,z,c in ((12,5.9,"gold"),(13.1,7,"violet"),(12.15,8.2,"copper")):
            box(m,"Loose contact",(x,14.65,z),(x+.9,15.05,z+.65),c)
        box(m,"Power supply",(2,7.4,3.25),(8.5,11,11),"shadow")
        for x in (2.65,3.85,5.05,6.25,7.45):box(m,"Cooling rib",(x,7.9,3),(x+.42,10.5,3.25),"edge")
        box(m,"Cable drop",(8.5,6.15,7.3),(9.15,9.6,8),"copper")
        box(m,"Cable run",(8.5,5.55,7.3),(15.95,6.15,8),"copper")
    # The brass rule along the front lip reads across the join as one continuous instrument.
    box(m,"Graduated rule",(0,13.45,.3),(16,14.05,.55),"gold")
    for x in range(1,16,2):
        box(m,"Scale tick",(x,13.45,.22),(x+.23,13.94 if x%4==1 else 13.72,.3),"shadow")

m="bedrock_borer"
for x,z in ((1,1),(12,1),(6.5,12)):
    box(m,"Foot",(x-.5,0,z-.5),(x+3,1.4,z+3),"edge")
    box(m,"Lower ram",(x+.5,1.4,z+.5),(x+2,8,z+2),"gold")
    box(m,"Upright",(x,6,z),(x+2.5,14,z+2.5),"steel")
box(m,"Crosshead",(1,12,2),(15,14,6),"steel")
box(m,"Aft yoke",(6,12,5),(10,14,14),"steel")
box(m,"Motor case",(4.8,11.6,4.8),(11.2,15.5,11.2),"copper")
box(m,"Drive cap",(5.5,15.5,5.5),(10.5,16,10.5),"gold")
box(m,"Motor lamp",(6,12.5,4.4),(9.4,14.5,4.8),"cyan")
box(m,"Spindle",(7.1,.25,7.1),(8.9,12,8.9),"edge")
# Rasterize a two-turn helicoid into model pixels. Adjacent flights meet at the hub.
for x in range(4,12):
    for z in range(4,12):
        dx,dz=x-7.5,z-7.5
        rad=math.hypot(dx,dz)
        if rad>3.8 or rad<.9: continue
        phase=(math.atan2(dz,dx)/(2*math.pi))%1
        for turn in range(2):
            y=1.4+4.6*(turn+phase)
            box(m,"Helical cutting flight",(x,round(y,2),z),(x+1,round(y+.95,2),z+1),"edge" if rad>2.8 else "steel")

m="charging_rack"
box(m,"Transformer base",(1,0,1),(15,4,15),"steel")
box(m,"Rear housing",(2,4,10),(14,14,14),"shadow")
for x in (3,11):
    box(m,"Bus bar",(x,3,3),(x+2,15,6),"copper")
    box(m,"Contact",(x-.3,14,2.7),(x+2.3,16,6.3),"gold")
for y in (6,8,10):box(m,"Cooling fin",(2,y,8),(14,y+.8,10),"edge")
box(m,"Pilot light",(6,11,9.5),(10,12.5,10),"cyan")
m="bore_portal"
box(m,"Stone socket",(0,0,0),(16,15.45,16),"shadow")
box(m,"Event horizon",(.9,15.45,.9),(15.1,15.8,15.1),"violet")
for x,z,xx,zz in [(0,0,16,1),(0,15,16,16),(0,1,1,15),(15,1,16,15)]:
    box(m,"Bore lip",(x,15.45,z),(xx,16,zz),"steel")

textures={key:"hexagens:block/"+key for key in PALETTE}
def export_model(path,elements,particle="steel"):
    save(ASSETS/("models/"+path+".json"),{"parent":"minecraft:block/block","textures":dict(textures,particle=textures[particle]),"elements":elements})
for key,els in models.items(): export_model("block/"+key,els)
bench=[]
for half in ("primary","extension"):
    for el in models["hex_workbench_"+half]:
        def fit(v): return [(v[0]+(16 if half=="primary" else 0))/2,4+v[1]/2,4+v[2]/2]
        bench.append(dict(el,**{"from":fit(el["from"]),"to":fit(el["to"])}))
export_model("block/hex_workbench_inventory",bench)
# Boxes in the animated Minecraft bone's local frame (down is positive Y).
pieces={}
bones={"head":(0,0),"body":(0,0),"left_arm":(5,2),"right_arm":(-5,2),"left_leg":(1.9,12),"right_leg":(-1.9,12)}
def plate(slot,bone,name,x,y,z,w,h,d,color):
    bx,by=bones[bone]
    lo=(bx+x,24-(by+y+h),z);hi=(bx+x+w,24-(by+y),z+d)
    mesh_box(name,lo,hi,color,slot,(82,0,7))
    pieces.setdefault(slot,[]).append({"bone":bone,"box":[x,y,z,w,h,d],"surface":list(PALETTE).index(color)})
plate("head","head","Visor strap",-4.5,-5.7,-4.45,9,2.1,8.9,"shadow")
plate("head","head","Visor brow",-4.7,-6.3,-4.9,9.4,1.2,1.2,"steel")
plate("head","head","Sight housing",-4.55,-5.3,-5.2,5.8,2.5,1.5,"edge")
plate("head","head","Cold lens",-4,-5,-5.45,4.9,1.7,.4,"cyan")
plate("head","head","Range lens",1.8,-5.25,-5,2.45,1.9,.8,"violet")
plate("chest","body","Back power case",-3.8,.6,1.65,7.6,8.5,2.1,"steel")
plate("chest","body","Chest carrier",-4.35,.65,-2.7,8.7,8.5,5.35,"shadow")
for side in (-1,1):
    x=-4.6 if side==-1 else .5
    plate("chest","body","Pectoral shell",x,1.15,-3.25,4.1,3.35,1.2,"steel")
    arm="left_arm" if side==1 else "right_arm"
    ax=-1.6 if side==1 else -3
    plate("chest",arm,"Pauldron",ax-.35,-2.7,-2.75,5.3,3.7,5.5,"steel")
    plate("chest",arm,"Shoulder rim",ax-.48,.1,-2.82,5.55,.65,5.65,"edge")
    plate("chest",arm,"Gauntlet",ax,6,-2.4,4.6,4.25,4.8,"steel")
    plate("chest",arm,"Wrist band",ax-.08,8.6,-2.48,4.8,.75,4.95,"copper")
plate("chest","body","Socket bezel",-1.85,3.1,-3.6,3.7,3.8,1.2,"copper")
plate("chest","body","Drive crystal",-1.3,3.7,-3.95,2.6,2.55,.5,"amber")
for i in range(3):
    plate("chest","body","Lamellar waist",-3.4,7.2+i*1.1,-2.6,6.8,.85,.7,"steel")
for bone in ("left_leg","right_leg"):
    plate("legs",bone,"Thigh plate",-2.2,.5,-2.5,4.4,4.4,4.8,"steel")
    plate("legs",bone,"Knee pivot",-2.45,4.5,-2,4.9,1.8,3.5,"copper")
    plate("legs",bone,"Knee cap",-1.6,4.5,-2.8,3.2,2.5,1.3,"edge")
    x=1.35 if bone=="left_leg" else -2.15
    plate("legs",bone,"Shin ram",x,6.5,-1.8,.8,3.2,1.1,"gold")
    plate("feet",bone,"Boot collar",-2.35,8.2,-2.3,4.7,1.2,4.6,"copper")
    plate("feet",bone,"Heel cup",-2.3,9.35,-2.3,4.6,2.55,4.8,"steel")
    plate("feet",bone,"Toe plate",-2.4,10.15,-3.4,4.8,1.85,2.8,"edge")
    plate("feet",bone,"Sole",-2.5,11.65,-3.5,5,.65,6.15,"shadow")
save(ROOT/"resources/hexagen_geometry.json",pieces)
for slot,item in zip(("head","chest","legs","feet"),("parallax_visor","arc_mantle","fulcrum_greaves","lodestone_treads")):
    els=[]
    for q in pieces[slot]:
        x,y,z,w,h,d=q["box"];bx,by=bones[q["bone"]]
        a=[bx+x,-(by+y+h),z];b=[bx+x+w,-(by+y),z+d]
        els.append({"from":a,"to":b,"faces":{f:{"texture":"#"+list(PALETTE)[q["surface"]]} for f in faces}})
    lower=[min(e["from"][i] for e in els) for i in range(3)]
    upper=[max(e["to"][i] for e in els) for i in range(3)]
    scale=15/max(b-a for a,b in zip(lower,upper))
    for e in els:
        for k in ("from","to"):
            e[k]=[round(8+(v-(lower[i]+upper[i])/2)*scale,3) for i,v in enumerate(e[k])]
    export_model("item/"+item,els)
SCENE.unit_settings.system="METRIC"
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(ROOT/"art/workshop.blend"),compress=True)
print("Validated workshop bounds and exported",len(models),"block parts and",sum(map(len,pieces.values())),"armor plates.")
