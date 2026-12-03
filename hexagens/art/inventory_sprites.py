"""Render GUI-only item sprites from the same geometry that Minecraft draws in hand.

Run with background Blender after building the pack once to cache vanilla stone textures.
"""
from tempfile import TemporaryDirectory
import json
from pathlib import Path
from zipfile import ZipFile

import bpy
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "hexagens/resources/assets/hexagens"
OUT = ASSETS / "textures/item/gui"
OUT.mkdir(parents=True, exist_ok=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.engine = "BLENDER_WORKBENCH"
scene.display.render_aa = "OFF"
scene.display.shading.light = "STUDIO"
scene.display.shading.color_type = "TEXTURE"
scene.display.shading.show_shadows = False
scene.display.shading.show_specular_highlight = False
scene.render.film_transparent = True
scene.view_settings.view_transform = "Standard"
scene.render.resolution_percentage = 100
bpy.ops.object.camera_add()
cam = bpy.context.object
cam.data.type = "ORTHO"
scene.camera = cam

def cube_faces(lo, hi):
    x,y,z = lo
    X,Y,Z = hi
    return {
        "north": [(X,y,z),(x,y,z),(x,Y,z),(X,Y,z)],
        "south": [(x,y,Z),(X,y,Z),(X,Y,Z),(x,Y,Z)],
        "west": [(x,y,z),(x,y,Z),(x,Y,Z),(x,Y,z)],
        "east": [(X,y,Z),(X,y,z),(X,Y,z),(X,Y,Z)],
        "up": [(x,Y,Z),(X,Y,Z),(X,Y,z),(x,Y,z)],
        "down": [(x,y,z),(X,y,z),(X,y,Z),(x,y,Z)],
    }

def material(texture):
    if texture in bpy.data.materials:
        return bpy.data.materials[texture]
    mat = bpy.data.materials.new(texture)
    mat.use_nodes = True
    node = mat.node_tree.nodes.new("ShaderNodeTexImage")
    node.interpolation = "Closest"
    node.image = bpy.data.images.get(texture) or bpy.data.images.load(str(ASSETS/"textures"/(texture+".png")),check_existing=True)
    mat.node_tree.nodes.active = node
    mat.node_tree.links.new(node.outputs["Color"],mat.node_tree.nodes.get("Principled BSDF").inputs["Base Color"])
    return mat

def photograph(name, model, size, direction):
    facets = list(model.get("facets", []))
    for el in model.get("elements", []):
        faces = cube_faces(el["from"], el["to"])
        facets.extend((face["texture"].lstrip("#"), faces[side]) for side, face in el["faces"].items())
    verts, polygons, keys = [], [], []
    for key, points, *_ in facets:
        polygons.append(tuple(range(len(verts), len(verts)+len(points))))
        verts.extend(points)
        keys.append(key)
    mesh = bpy.data.meshes.new(name)
    # Y-up game coordinates to Z-up Blender coordinates, preserving winding.
    mesh.from_pydata([(x,-z,y) for x,y,z in verts],[],polygons)
    obj = bpy.data.objects.new(name,mesh)
    scene.collection.objects.link(obj)
    uv = mesh.uv_layers.new(name="pixel coating")
    indices = {}
    for poly,key in zip(mesh.polygons,keys):
        if key not in indices:
            indices[key] = len(mesh.materials)
            mesh.materials.append(material(model["textures"][key].split(":")[-1]))
        poly.material_index = indices[key]
        axis = max(range(3),key=lambda a:abs(poly.normal[a]))
        a,b = (k for k in range(3) if k!=axis)
        for i in poly.loop_indices:
            v=verts[mesh.loops[i].vertex_index]
            co=(v[0],-v[2],v[1])
            uv.data[i].uv=(co[a]/16,co[b]/16)
    center=sum((Vector(corner) for corner in obj.bound_box),Vector())/8
    cam.location=center+Vector(direction).normalized()*80
    cam.rotation_euler=(center-cam.location).to_track_quat("-Z","Y").to_euler()
    rot=cam.rotation_euler.to_matrix().transposed()
    points=[rot@(v.co-center) for v in mesh.vertices]
    bounds=[(min(v[i] for v in points),max(v[i] for v in points)) for i in range(2)]
    cam.data.ortho_scale=max(hi-lo for lo,hi in bounds)*size/(size-1.6)
    cam.location += cam.rotation_euler.to_matrix()@Vector(((bounds[0][0]+bounds[0][1])/2,(bounds[1][0]+bounds[1][1])/2,0))
    scene.render.resolution_x=scene.render.resolution_y=size
    scene.render.filepath=str(OUT/(name+".png"))
    bpy.ops.render.render(write_still=True)
    bpy.data.objects.remove(obj,do_unlink=True)
    bpy.data.meshes.remove(mesh)

for path in sorted((ASSETS/"models/item").glob("*.json")):
    model=json.loads(path.read_text())
    if model.get("facets"):
        photograph(path.stem,model,16 if path.stem=="infinity_battery" else 24,(.20,-1,.17))
for item,path in {"hex_workbench":"hex_workbench_inventory","bedrock_borer":"borer_deploy/folded",
                  "hex_charging_station":"hex_charging_station","charging_rack":"charging_rack",
                  "infinity_ore":"infinity_ore"}.items():
    model=json.loads((ASSETS/"models/block"/(path+".json")).read_text())
    photograph(item,model,16,(.75,.95,.75))


# These two blocks are palette permutations of the vanilla stone textures.
def rgb_pixels(image):
    values=list(image.pixels)
    return [tuple(values[i:i+4]) for i in range(0,len(values),4)]

palette=ASSETS/"textures/palettes"
src=rgb_pixels(bpy.data.images.load(str(palette/"stone_values.png")))
dst=rgb_pixels(bpy.data.images.load(str(palette/"voidstone.png")))
with TemporaryDirectory(dir=ROOT/"dist") as folder, ZipFile(ROOT/"dist/epoch-compiler/minecraft-26.3-client.jar") as vanilla:
    for name,stone in (("voidstone","stone"),("refined_voidstone","smooth_stone")):
        path=Path(folder)/(stone+".png")
        path.write_bytes(vanilla.read("assets/minecraft/textures/block/"+stone+".png"))
        image=bpy.data.images.load(str(path))
        image.name=name
        colors=[dst[min(range(len(src)),key=lambda i:abs(src[i][0]-rgba[0]))] for rgba in rgb_pixels(image)]
        image.pixels[:]=[channel for rgba in colors for channel in rgba]
        image.update()
        model={"textures":{"all":name},"facets":[("all",v) for v in cube_faces((0,0,0),(16,16,16)).values()]}
        photograph(name,model,16,(.75,.95,.75))
