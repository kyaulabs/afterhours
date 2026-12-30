"""Bake the editable Blender workshop scene to Minecraft block and joint models.

Run Blender in background with --factory-startup --python hexagens/art/workshop.py.
Coordinates used for block design are Minecraft model pixels, north toward -Z.
"""
import bpy
import bmesh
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
    mat.diffuse_color = (*[(int(rgb[i:i+2], 16)/255)**2.2 for i in (0,2,4)],1)
    materials[key] = mat
models = {}
groups = {}
locations = {"hex_workbench_primary":(0,0,0), "hex_workbench_extension":(-16,0,0),
             "bedrock_borer":(24,0,0), "charging_rack":(48,0,0), "bore_portal":(68,0,0),
             "hex_charging_station":(88,0,0)}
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


from mathutils import Matrix
import sys
sys.path.insert(0,str(ROOT/"art"))
import borer
import station
import bench
import pixelgrid
import portal

m="bedrock_borer"
machine_finishes={"borer_plate":"38394b","borer_brass":"d7a752","borer_rim":"666475",
                  "borer_silver":"aaa7b4","borer_edge":"d4d2da","borer_bronze":"86603c",
                  "borer_crystal":"267ee7","borer_azure":"2850af","borer_glass":"48baff","borer_ice":"acffff"}
for key,rgb in (machine_finishes | station.FINISHES).items():
    mat=bpy.data.materials.new(key)
    mat.diffuse_color=(*[(int(rgb[i:i+2],16)/255)**2.2 for i in (0,2,4)],1)
    materials[key]=mat

def fitting(name,lo,hi,finish,rotation=None):
    obj=mesh_box(name,lo,hi,finish,m,locations[m])
    if rotation:
        x,y,z=rotation["origin"]
        pivot=Vector(((x+locations[m][0])/16,-z/16,y/16))
        axis={"x":(1,0,0),"y":(0,0,1),"z":(0,-1,0)}[rotation["axis"]]
        transform=Matrix.Rotation(math.radians(rotation["angle"]),4,Vector(axis))
        obj.data.transform(Matrix.Translation(pivot) @ transform @ Matrix.Translation(-pivot))

borer.build(fitting)
def machine_mesh(name,vertices,polygons):
    mesh=bpy.data.meshes.new(name)
    offset=locations[m][0]
    mesh.from_pydata([((x+offset)/16,-z/16,y/16) for x,y,z in vertices],[],[p for p,_ in polygons])
    finishes=list(dict.fromkeys(finish for _,finish in polygons))
    for finish in finishes: mesh.materials.append(materials[finish])
    for face,(_,finish) in zip(mesh.polygons,polygons): face.material_index=finishes.index(finish)
    bm=bmesh.new()
    bm.from_mesh(mesh)
    bmesh.ops.recalc_face_normals(bm,faces=list(bm.faces))
    bmesh.ops.triangulate(bm,faces=[f for f in bm.faces if len(f.verts)>4])
    assert all(e.is_manifold for e in bm.edges) and bm.calc_volume()>0
    bm.to_mesh(mesh)
    bm.free()
    mesh.update()
    assert not mesh.validate()
    obj=bpy.data.objects.new(name,mesh)
    groups[m].objects.link(obj)
    for face in mesh.polygons:
        facets.append([finishes[face.material_index],[[round(v,4) for v in vertices[i]] for i in face.vertices]])
facets=[]
borer.crystal(machine_mesh)
crystal_facets=facets
facets=[]
borer.auger(machine_mesh)
flight_facets=facets

m="charging_rack"
box(m,"Rubber foot",(1,0,1),(15,1,15),"shadow")
box(m,"Transformer base",(1,1,1),(15,3.5,15),"steel")
box(m,"Upper deck",(1.5,3.5,1.5),(14.5,4,14.5),"shadow")
box(m,"Rear housing",(2,4,10),(14,13.5,14),"shadow")
box(m,"Heat shield",(1.5,13.5,9.5),(14.5,14.5,14.5),"steel")
box(m,"Socket recess",(6,1.25,.5),(10,3.25,1),"shadow")
box(m,"Live contact",(7,1.75,.25),(9,2.75,.5),"cyan")
for x in (3,11):
    box(m,"Bus bar",(x,4,3),(x+2,14,6),"copper")
    for y in (4,12):
        box(m,"Contact sleeve",(x-.5,y,2.5),(x+2.5,y+1.5,6.5),"steel")
        box(m,"Sleeve bolt",(x+.5,y+.25,2),(x+1.5,y+1.25,2.5),"gold")
    box(m,"Bus return",(x,6,6),(x+2,7,8),"copper")
    box(m,"Contact pad",(x,15.5,3.5),(x+2,16,5.5),"edge")
    box(m,"Contact",(x-.3,14,2.7),(x+2.3,15.5,6.3),"gold")
    box(m,"Housing corner",(x,10.8,9),(x+2,13.5,10),"steel")
    box(m,"Rear standoff",(x,4,14),(x+2,13.5,14.5),"copper")
for y in (6,8,10):box(m,"Cooling fin",(2,y,8),(14,y+.8,10),"edge")
box(m,"Pilot light",(6,11,9.5),(10,12.5,10),"cyan")
m="bore_portal"
groups[m]=bpy.data.collections.new(m)
SCENE.collection.children.link(groups[m])
portal.blender_preview(groups[m],locations[m][0],ASSETS/"textures/block/bore_wormhole.png")

m="hex_charging_station"
groups[m]=bpy.data.collections.new(m)
SCENE.collection.children.link(groups[m])
facets=[]
station.build(machine_mesh)
station_facets=facets

def solids(collection,predicate=lambda obj:True):
    parts=[]
    offset=locations[collection][0]
    for obj in groups[collection].objects:
        if not predicate(obj):continue
        verts=[(v.co.x*16-offset,v.co.z*16,-v.co.y*16) for v in obj.data.vertices]
        polys=[(list(f.vertices),obj.data.materials[f.material_index].name) for f in obj.data.polygons]
        parts.append((verts,polys))
    return parts

def game_mesh(collection,parts):
    source=groups[collection]
    source.name="Source - "+collection
    source.hide_viewport=True
    source.hide_render=True
    exported=bpy.data.collections.new(collection)
    SCENE.collection.children.link(exported)
    groups[collection]=exported
    for name,surface in parts:
        verts,polys=pixelgrid.indexed(surface)
        mesh=bpy.data.meshes.new(name)
        mesh.from_pydata([((x+locations[collection][0])/16,-z/16,y/16) for x,y,z in verts],[],[ids for _,ids in polys])
        ordered=list(dict.fromkeys(k for k,_ in polys))
        for k in ordered:mesh.materials.append(materials[k])
        for f,(k,_) in zip(mesh.polygons,polys):f.material_index=ordered.index(k)
        mesh.update()
        assert not mesh.validate(),name
        exported.objects.link(bpy.data.objects.new(name,mesh))

def crystal_on_grid(facets):
    result=[]
    for finish,face in facets:
        vs=list(dict.fromkeys(tuple(round(c*2)/2 for c in p) for p in face))
        if len(vs)>=3 and (Vector(vs[1])-Vector(vs[0])).cross(Vector(vs[2])-Vector(vs[0])).length>.001:
            result.append([finish,vs])
    return result

moving=("Ground helical flight","Turned arbor and pilot")
borer_group="bedrock_borer"
station_facets=pixelgrid.bake(solids("hex_charging_station"))
frame=pixelgrid.bake(solids(borer_group,lambda obj:obj.name.split(".")[0] not in (*moving,"Blue seed crystal","Daughter crystal")))
frame+=crystal_on_grid(crystal_facets)
bit=solids(borer_group,lambda obj:obj.name in moving)
flight_facets=pixelgrid.bake(bit)
game_mesh("hex_charging_station",[("Charging deck",station_facets)])
game_mesh(borer_group,[("Borer frame and optics",frame),("Borer cutting head",flight_facets)])

textures={key:"hexagens:block/"+key for key in PALETTE}
def export_model(path,elements,particle="steel",facets=None):
    palette=dict(textures,particle=textures[particle])
    if "borer" in path:
        palette.update({k:"hexagens:block/"+k for k in machine_finishes})
    if "hex_charging_station" in path:
        palette.update({k:"hexagens:block/"+k for k in station.FINISHES})
    if "hex_workbench" in path:
        palette.update({k:"hexagens:block/"+k for k in station.FINISHES | machine_finishes})
    model={"parent":"minecraft:block/block","textures":palette,"elements":elements}
    if facets:
        assert all(c*2==round(c*2) for _,face in facets for vertex in face for c in vertex),path
        model.update({"fabric:type":"hexagens:machined","facets":facets,"ambientocclusion":False})
    save(ASSETS/("models/"+path+".json"),model)
for key,els in models.items():
    export_model("block/"+key,els)
export_model("block/bedrock_borer",[],facets=frame+flight_facets)
export_model("block/hex_charging_station",[],facets=station_facets)
export_model("block/borer_frame",[],facets=frame)
export_model("block/borer_auger",[],facets=flight_facets)
def turn_vertex(v):
    x,y,z=v
    c=math.sqrt(.5)
    return [round(8+c*(x-z),4),y,round(8+c*(x+z-16),4)]
export_model("block/borer_auger_45",[],facets=pixelgrid.bake([([turn_vertex(v) for v in verts],faces) for verts,faces in bit]))
inventory=[]
for half in ("primary","extension"):
    m="hex_workbench_"+half
    groups[m]=bpy.data.collections.new(m)
    SCENE.collection.children.link(groups[m])
    facets=[]
    bench.build(machine_mesh,half=="primary")
    parts=solids(m)
    facets=pixelgrid.bake(parts)
    game_mesh(m,[(half+" bench assembly",facets)])
    export_model("block/"+m,[],facets=facets)
    for verts,polys in parts:
        inventory.append(([[ (x+(16 if half=="primary" else 0))/2,4+y/2,4+z/2] for x,y,z in verts],polys))
export_model("block/hex_workbench_inventory",[],facets=pixelgrid.bake(inventory))
# Build the curved and chamfered armor shells separately from the block models.
import sys
sys.path.insert(0,str(ROOT/"art"))
from suit import build as build_suit, ITEMS
armor=build_suit(ROOT)
for slot,item in ITEMS.items():
    save(ASSETS/("models/item/"+item+".json"),{"parent":"minecraft:item/generated",
        "textures":{"layer0":"hexagens:item/"+item}})
SCENE.unit_settings.system="METRIC"
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(ROOT/"art/workshop.blend"),compress=True)
print("Validated and exported",len(groups),"workshop assemblies and",sum(len(c.objects) for c in armor.values()),"armor parts.")
