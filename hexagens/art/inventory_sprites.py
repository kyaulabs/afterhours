"""Render GUI-only item sprites from the same geometry that Minecraft draws in hand.

Run with background Blender after exporting the Infinity gear.
"""
import json
from pathlib import Path
import sys

import bpy
from mathutils import Quaternion, Vector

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

def material(texture):
    if texture in bpy.data.materials:
        return bpy.data.materials[texture]
    mat = bpy.data.materials.new(texture)
    mat.use_nodes = True
    node = mat.node_tree.nodes.new("ShaderNodeTexImage")
    node.interpolation = "Closest"
    node.image = bpy.data.images.load(str(ASSETS/"textures"/(texture+".png")),check_existing=True)
    mat.node_tree.nodes.active = node
    mat.node_tree.links.new(node.outputs["Color"],mat.node_tree.nodes.get("Principled BSDF").inputs["Base Color"])
    return mat

def photograph(name, model, size, direction):
    verts, polygons, keys = [], [], []
    for key, points, *_ in model["facets"]:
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
    rotation=(center-cam.location).to_track_quat("-Z","Y")
    if name == "infinity_trident":
        rotation @= Quaternion((0, 0, 1), .57)
    cam.rotation_euler=rotation.to_euler()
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

selection=set(sys.argv[sys.argv.index("--")+1:]) if "--" in sys.argv else set()
for path in sorted((ASSETS/"models/item").glob("*.json")):
    if path.stem == "infinity_trident_throwing" or (selection and path.stem not in selection):
        continue
    model=json.loads(path.read_text())
    if model.get("facets"):
        photograph(path.stem,model,16 if path.stem=="infinity_battery" else 24,(.27,-1,.29))
