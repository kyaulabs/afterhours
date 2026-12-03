"""Render inventory icons from the authored armor pieces in workshop.blend.

blender --background hexagens/art/workshop.blend --python hexagens/art/wardrobe.py
"""
from pathlib import Path
import sys
import bpy
from mathutils import Vector

root=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(root/"art"))
from suit import ITEMS

scene=bpy.context.scene
bpy.ops.object.camera_add()
camera=bpy.context.object
camera.data.type="ORTHO"
scene.camera=camera
scene.render.engine="BLENDER_WORKBENCH"
scene.display.shading.light="STUDIO"
scene.display.shading.color_type="TEXTURE"
scene.display.shading.show_cavity=True
scene.display.shading.cavity_type="WORLD"
scene.display.shading.cavity_ridge_factor=1.1
scene.display.shading.cavity_valley_factor=1.0
scene.render.film_transparent=True
scene.render.resolution_percentage=100
scene.render.image_settings.color_mode="RGBA"
scene.view_settings.view_transform="Standard"

def photograph(slots,out,w,h,direction):
    visible=[]
    for obj in scene.objects:
        if obj.type!="MESH":continue
        obj.hide_render=not any(coll.name in slots for coll in obj.users_collection)
        if not obj.hide_render:visible.extend(obj.matrix_world@Vector(point) for point in obj.bound_box)
    center=Vector([(min(v[i] for v in visible)+max(v[i] for v in visible))/2 for i in range(3)])
    camera.location=center+Vector(direction).normalized()*5
    camera.rotation_euler=(center-camera.location).to_track_quat("-Z","Y").to_euler()
    rot=camera.rotation_euler.to_matrix().transposed()
    space=[rot@(v-center) for v in visible]
    projected=[max(v[i] for v in space)-min(v[i] for v in space) for i in (0,1)]
    camera.data.ortho_scale=max(projected[0]*max(1,h/w),projected[1]*max(1,w/h))*1.08
    scene.render.resolution_x=w;scene.render.resolution_y=h
    scene.render.filepath=str(out)
    bpy.ops.render.render(write_still=True)

preview_aa=scene.display.render_aa
scene.display.render_aa="OFF"
for slot,item in ITEMS.items():
    photograph({slot}, root/("resources/assets/hexagens/textures/item/"+item+".png"),24,24,(.27,1,.29))
scene.display.render_aa=preview_aa
if "--" in sys.argv:
    output=Path(sys.argv[sys.argv.index("--")+1]).resolve()
    photograph(set(ITEMS),output,720,900,(2.3,7,1.6))
