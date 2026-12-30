"""Bake the Echoes optics in Blender. Pass -- --models-only to preserve the inventory artwork."""
import json
import math
import sys
from pathlib import Path

import bmesh
import bpy
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "resources/assets/afterhours_relics/textures/item"
OUT.mkdir(parents=True, exist_ok=True)
scene = bpy.data.scenes.new("Echoes inventory studio")
bpy.context.window.scene = scene
scene.render.engine = "BLENDER_WORKBENCH"
scene.render.film_transparent = True
scene.display.shading.light = "STUDIO"
scene.display.shading.color_type = "MATERIAL"
scene.display.shading.show_shadows = True
scene.display.shading.show_specular_highlight = True
scene.display.shading.show_cavity = False
scene.display.shading.show_object_outline = False
scene.view_settings.view_transform = "Standard"
scene.view_settings.exposure = .65
scene.render.image_settings.color_mode = "RGBA"
scene.display.render_aa = "OFF"
scene.render.resolution_percentage = 100


def mat(name, rgb, metal=0):
    m = bpy.data.materials.new(name)
    m.diffuse_color = (*rgb, 1)
    m.metallic = metal
    m.roughness = .35
    return m


brass = mat("Hammered brass", (.83,.45,.13), .35)
brass_light = mat("Worn brass rim", (1.0,.73,.26), .22)
leather = mat("Wrapped grip", (.17,.075,.031))
glass = mat("Smoked turquoise glass", (.065,.46,.54), .15)
edge = mat("Glass edge", (.015,.17,.22))
glint = mat("Polished facet", (.54,.95,.93))
trace = mat("Etched redstone", (.91,.16,.07))


def mesh(name, verts, faces, material, group):
    data = bpy.data.meshes.new(name)
    data.from_pydata(verts, [], faces)
    data.update()
    bm = bmesh.new()
    bm.from_mesh(data)
    bmesh.ops.recalc_face_normals(bm, faces=list(bm.faces))
    if not all(e.is_manifold for e in bm.edges) or any(f.calc_area() < 1e-8 for f in bm.faces):
        raise ValueError("Invalid solid: "+name)
    bm.to_mesh(data)
    bm.free()
    obj = bpy.data.objects.new(name,data)
    group.objects.link(obj)
    obj.data.materials.append(material)
    return obj


def rings(name, profiles, sides, material, group, close_profile=False):
    verts, faces = [], []
    for radius,z in profiles:
        for i in range(sides):
            a = (i+.5)*2*math.pi/sides
            verts.append((math.cos(a)*radius, math.sin(a)*radius, z))
    levels=len(profiles)
    for row in range(levels if close_profile else levels-1):
        dest=(row+1)%levels
        for i in range(sides):
            j=(i+1)%sides
            faces.append((row*sides+i,row*sides+j,dest*sides+j,dest*sides+i))
    if not close_profile:
        faces.extend([tuple(reversed(range(sides))),tuple((levels-1)*sides+i for i in range(sides))])
    return mesh(name,verts,faces,material,group)


def box(name, size, loc, material, group, angle=0):
    x,y,z=(v/2 for v in size)
    vs=[(-x,-y,-z),(x,-y,-z),(x,y,-z),(-x,y,-z),(-x,-y,z),(x,-y,z),(x,y,z),(-x,y,z)]
    fs=[(0,1,2,3),(4,5,6,7),(0,4,5,1),(1,5,6,2),(2,6,7,3),(3,7,4,0)]
    obj=mesh(name,vs,fs,material,group)
    obj.location=loc
    obj.rotation_euler.z=angle
    return obj


def group(name):
    collection=bpy.data.collections.new(name)
    scene.collection.children.link(collection)
    return collection


lens=group("Witness lens")
rings("Octagonal brass bezel",[(.75,-.12),(.98,-.12),(1.02,-.07),(1.02,.08),(.96,.14),(.77,.14),(.75,.1)],8,brass,lens,True)
rings("Fitted lens",[(.745,-.08),(.756,.05),(.68,.11),(.41,.15)],8,glass,lens)
box("Wrapped handle",(.31,1.09,.20),(-.96,-.96,-.015),leather,lens,-math.pi/4)
box("Ferrule",(.38,.29,.23),(-.64,-.64,0),brass_light,lens,-math.pi/4)
box("End cap",(.36,.17,.23),(-1.32,-1.32,-.015),brass,lens,-math.pi/4)
box("Lens catchlight",(.33,.12,.035),(-.27,.40,.16),glint,lens,.38)
plate=group("Glass plate")
box("Plate edge",(2.05,1.5,.14),(0,0,0),edge,plate)
box("Ground glass",(1.95,1.40,.045),(0,0,.085),glass,plate)
for x in (-.87,.87):
    for y in (-.60,.60):
        box("Brass corner",(.30,.24,.08),(x,y,.10),brass_light,plate)
etched=group("Etched circuit")
for x,y,w,h in [(-.32,0,.78,.11),(.015,.22,.11,.54),(.34,.44,.76,.11),(.63,-.13,.12,1.10)]:
    box("Return trace",(w,h,.024),(x,y,.121),trace,etched)
for x,y in [(-.70,0),(.63,-.6)]:
    box("Contact",(.22,.22,.04),(x,y,.132),brass_light,etched)

# Share the workshop's offline surface baker. Echoes still runs independently:
# each visible rectangle becomes a single vanilla element with one textured face.
sys.path.insert(0, str(ROOT.parent / "hexagens/art"))
from pixelgrid import bake
from infinity import png

finishes = [brass, brass_light, leather, glass, edge, glint, trace]
palette = ["bf762e","ffd578","4e2c1c","2caaba","195062","c1fff3","ec4926"]
png(OUT/"optics.png",16,16,lambda x,y: (*bytes.fromhex(palette[min(x//2,6)]),255))


def held(name, groups, scale, center):
    assets = OUT.parents[1]
    parts = []
    for collection in groups:
        for part in collection.objects:
            points = [tuple((part.matrix_world @ v.co - Vector(center))*scale + Vector((8,8,8)))
                      for v in part.data.vertices]
            finish = finishes.index(part.data.materials[0])
            parts.append((points, [(list(poly.vertices),finish) for poly in part.data.polygons]))
    elements = []
    for tint,corners in bake(parts,step=.5):
        a,b,c,_ = map(Vector,corners)
        normal = (b-a).cross(c-a)
        axis = max(range(3),key=lambda i:abs(normal[i]))
        side = (("west","east"),("down","up"),("north","south"))[axis][normal[axis]>0]
        face = {"texture":"#optics","uv":[2*tint+.25,1,2*tint+1.75,15]}
        elements.append({"from":list(map(min,zip(*corners))),"to":list(map(max,zip(*corners))),
                         "faces":{side:face}})
    model = {"parent":"minecraft:item/handheld","textures":{"optics":"afterhours_relics:item/optics",
             "particle":"afterhours_relics:item/"+name},"elements":elements}
    item = {"model":{"type":"minecraft:select","property":"minecraft:display_context",
            "cases":[{"when":"gui","model":{"type":"minecraft:model","model":"afterhours_relics:item/"+name}}],
            "fallback":{"type":"minecraft:model","model":"afterhours_relics:item/"+name+"_held"}}}
    (assets/"models/item"/(name+"_held.json")).write_text(json.dumps(model,separators=(",",":"))+"\n",newline="\n")
    (assets/"items"/(name+".json")).write_text(json.dumps(item,indent=2)+"\n",newline="\n")
    print("ECHOES_HANDHELD",name,len(elements))


bpy.context.view_layer.update()
held("witness_lens",[lens],5.8,(-.22,-.22,0))
held("blank_plate",[plate],6.5,(0,0,0))
held("sequence_plate",[plate,etched],6.5,(0,0,0))
cam=bpy.data.cameras.new("Inventory orthographic")
obj=bpy.data.objects.new("Inventory camera",cam)
scene.collection.objects.link(obj)
scene.camera=obj
cam.type="ORTHO"
for name,scale,at,eye in [
    ("witness_lens",2.94,(-.20,-.20,0),(0,-1.4,7)),
    ("blank_plate",2.64,(0,0,0),(-2,-3,5)),
    ("sequence_plate",2.64,(0,0,0),(-2,-3,5)),
]:
    if "--models-only" in sys.argv:
        break
    lens.hide_render=name!="witness_lens"
    plate.hide_render=name=="witness_lens"
    etched.hide_render=name!="sequence_plate"
    scene.render.resolution_x = scene.render.resolution_y = 24 if name=="witness_lens" else 16
    cam.ortho_scale=scale
    obj.location=Vector(at)+Vector(eye)
    obj.rotation_euler=(Vector(at)-obj.location).to_track_quat("-Z","Y").to_euler()
    scene.render.filepath=str(OUT/(name+".png"))
    bpy.ops.render.render(write_still=True, scene=scene.name)
    print("ECHOES_SPRITE",name)
