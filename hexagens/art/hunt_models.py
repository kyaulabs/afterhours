"""Build four articulated Void creatures and bake their Blender poses for the game renderer.
Run in a clean background Blender process. One scene unit is one block; +Y faces forward.
"""
import bpy
from pathlib import Path
from mathutils import Vector
import sys
sys.path.insert(0, str(Path(__file__).resolve().parent))
import evercoil_model
import wyrm_model
import stone_hunts

ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/'resources/assets/hexagens'
MOVES='rest walk arrive roll shove charge hook undertow haul breath wing tail'.split()
PALETTE={'hide':'504a58','deep':'322f39','rim':'716876','stone':'726e79','shade':'524b59',
         'bone':'ad9d8c','hoof':'272731','gold':'ec910d','amber':'fff29b','violet':'a153ff','blue':'638aff',
         'shale':'918991','chalk':'99929a','loam':'4a4149','fur':'6a626c','silver':'91909b',
         'quill':'493762','mantle':'61586f','belly':'8b7998','scale':'66606e','ridge':'817782',
         'ivory':'cfbfaa','amethyst':'884ee6','facet':'c2aeff','ice':'86e7ff','pearl':'acabb9','glass':'67419b','membrane':'312a3c'}
EMIT={'gold','amber','violet','blue','ice','amethyst','facet'}
PALETTE.update(wyrm_model.PALETTE)
EMIT.update(wyrm_model.EMISSIVE)
PALETTE.update(evercoil_model.PALETTE)
EMIT.update(evercoil_model.EMISSIVE)
PALETTE.update(stone_hunts.PALETTE)
EMIT.update(stone_hunts.EMISSIVE)
if bpy.data.filepath or not bpy.app.background:
    raise RuntimeError("Run in a fresh background Blender process.")
bpy.ops.wm.read_factory_settings(use_empty=True)
scene=bpy.context.scene
materials={}
swatches=bpy.data.images.load(str(ASSETS/'textures/entity/hunt_skin.png'))
swatches.pack()
wyrm_skin_path = ASSETS / 'textures/entity/wyrm_skin.png'
wyrm_model.write_skin(wyrm_skin_path)
wyrm_skin = bpy.data.images.load(str(wyrm_skin_path))
wyrm_skin.pack()
stone_path = ASSETS/'textures/entity/stone_hunts.png'
stone_hunts.write_skin(stone_path)
stone_skin = bpy.data.images.load(str(stone_path))
stone_skin.pack()
for key,col in PALETTE.items():
    rgb=tuple(int(col[i:i+2],16)/255 for i in (0,2,4))
    m=bpy.data.materials.new(key)
    m.diffuse_color=tuple((v/12.92 if v<.04045 else ((v+.055)/1.055)**2.4) for v in rgb)+(1,)
    m.use_nodes=True
    nodes=m.node_tree.nodes
    tex=nodes.new('ShaderNodeTexImage')
    tex.image=wyrm_skin if key.startswith('wyrm_') else stone_skin if key in stone_hunts.PALETTE else swatches
    tex.interpolation='Closest'
    tint=nodes.new('ShaderNodeMixRGB');tint.blend_type='MULTIPLY'
    tint.inputs[0].default_value=1;tint.inputs[2].default_value=m.diffuse_color
    links=m.node_tree.links;links.new(tex.outputs['Color'],tint.inputs[1])
    shader=nodes.get('Principled BSDF');links.new(tint.outputs[0],shader.inputs['Base Color'])
    shader.inputs['Roughness'].default_value=.88
    if key in EMIT:
        links.new(tint.outputs[0],shader.inputs['Emission Color']);shader.inputs['Emission Strength'].default_value=.5
    materials[key]=m

class Creature:
    def __init__(self,name):
        self.name=name
        self.collection=bpy.data.collections.new(name)
        scene.collection.children.link(self.collection)
        self.bones={}
        self.meshes=[]
        self.joint('body',None,(0,0,0))

    def joint(self,name,parent,loc):
        obj=bpy.data.objects.new(self.name+'.'+name,None)
        self.collection.objects.link(obj)
        obj.empty_display_size=.12
        if parent:obj.parent=self.bones[parent]
        obj.location=loc
        self.bones[name]=obj
        return name

    def mesh(self,name,bone,points,faces,color):
        mesh=bpy.data.meshes.new(name)
        mesh.from_pydata(points,[],faces)
        assert not mesh.validate(),name
        mesh.materials.append(materials[color])
        obj=bpy.data.objects.new(name,mesh)
        self.collection.objects.link(obj);obj.parent=self.bones[bone]
        self.meshes.append(obj)
        return obj

    def link(self,name,bone,a,b,wa,wb,color,cut=.20):
        # Octagonal cross sections, with distinct shoulder and taper widths.
        a,b=Vector(a),Vector(b)
        axis=(b-a).normalized()
        u=axis.cross(Vector((0,0,1)) if abs(axis.z)<.90 else Vector((0,1,0))).normalized()
        v=axis.cross(u)
        corners=[(-1,-1+cut),(-1+cut,-1),(1-cut,-1),(1,-1+cut),
                 (1,1-cut),(1-cut,1),(-1+cut,1),(-1,1-cut)]
        points=[tuple(p+u*x*w/2+v*y*h/2) for p,(w,h) in ((a,wa),(b,wb)) for x,y in corners]
        faces=[tuple(reversed(range(8))),tuple(range(8,16))]
        faces.extend((i,(i+1)%8,8+(i+1)%8,8+i) for i in range(8))
        return self.mesh(name,bone,points,faces,color)

    def shell(self, name, bone, rings, color, ridge=None, *, vertical=False):
        """Sweep chamfered sections down the spine or along an articulated piece."""
        if vertical:
            rings = [(x, z, -y, w, d) for x, y, z, w, d in rings]
        if rings[-1][1] < rings[0][1]:
            rings = list(reversed(rings))
        points = []
        for x, y, z, width, height in rings:
            for u, v in ((-.77, -1), (.77, -1), (1, -.63), (1, .63),
                         (.77, 1), (-.77, 1), (-1, .63), (-1, -.63)):
                across, depth = x + u * width, z + v * height
                points.append((across, -depth, y) if vertical else (across, y, depth))
        last = len(points) - 8
        faces = [tuple(range(8)), tuple(reversed(range(last, last + 8)))]
        for base in range(0, last, 8):
            for edge in range(8):
                a, b = base + edge, base + (edge + 1) % 8
                faces.append((a, a + 8, b + 8, b))
        obj = self.mesh(name, bone, points, faces, color)
        if ridge:
            obj.data.materials.append(materials[ridge])
            for face in obj.data.polygons[2:]:
                if (face.index - 2) % 8 in (2, 4, 6):
                    face.material_index = 1
        return obj

    def shard(self,name,bone,base,tip,width,color):
        # A square crystal with an offset cleavage face and a shorter pale facet.
        a,b=Vector(base),Vector(tip)
        along=(b-a).normalized()
        u=along.cross(Vector((0,1,0)) if abs(along.y)<.85 else Vector((1,0,0))).normalized()
        v=along.cross(u)
        corners=[u,v*.76,-u,-v*.76]
        collar=a.lerp(b,.68)
        points=[a+q*width*.66 for q in corners]+[collar+q*width for q in corners]+[b+u*width*.18]
        faces=[(3,2,1,0)]+[(i,(i+1)%4,4+(i+1)%4,4+i) for i in range(4)]+[(4+i,4+(i+1)%4,8) for i in range(4)]
        obj=self.mesh(name,bone,points,faces,color)
        obj.data.materials.append(materials['facet' if color!='glass' else 'amethyst'])
        obj.data.materials.append(materials['blue' if color != 'blue' else 'violet'])
        obj.data.polygons[6].material_index=1
        for index in (2, 5, 8):
            obj.data.polygons[index].material_index=2
        return obj

    def plate(self,name,bone,center,size,color):
        x,y,z=center;w,d,h=size
        return self.link(name,bone,(x,y-d/2,z),(x,y+d/2,z),(w,h),(w,h),color)

    def chain(self,name,parent,points,widths,color):
        for i,(a,b) in enumerate(zip(points,points[1:])):
            origin=points[i-1] if i else (0,0,0)
            ident=name+str(i)
            self.joint(ident,parent if i==0 else name+str(i-1),Vector(a)-Vector(origin))
            delta=Vector(b)-Vector(a)
            self.link(ident,ident,(0,0,0),delta,widths[i],widths[i+1],color)
        return name+str(len(points)-2)

def flint():
    return stone_hunts.flint(Creature)


def hart():
    return stone_hunts.hart(Creature, materials)

def coil():
    return evercoil_model.model(Creature, materials)


def wyrm():
    return wyrm_model.model(Creature, materials)

from hunt_motion import COIL_SWIMS, EVERCOIL_INTERVALS, WYRM_INTERVALS, animate
import bmesh
for fn in (flint,hart,coil,wyrm):
    creature=fn()
    for obj in creature.meshes:
        bm=bmesh.new();bm.from_mesh(obj.data)
        assert all(edge.is_manifold for edge in bm.edges),obj.name
        assert all(face.calc_area()>1e-8 for face in bm.faces),obj.name
        if creature.name in ('evercoil', 'void_wyrm'):
            bmesh.ops.recalc_face_normals(bm, faces=list(bm.faces))
            bm.to_mesh(obj.data)
        bm.free()
    animate(creature,MOVES,ASSETS,PALETTE,EMIT)
    # Collections open as a lineup. Packed geometry was sampled at the entity origin.
    creature.bones['body'].delta_location.x={'old_flint':-13,'rift_hart':-7,'evercoil':2,'void_wyrm':15}[creature.name]
scene.frame_set(1)
for i,name in enumerate(MOVES):
    scene.timeline_markers.new(name,frame=1+i*9)
scene.timeline_markers.new('Wyrm ledge climb', frame=1 + 2*(WYRM_INTERVALS+1))
scene.timeline_markers.new('Wyrm display wing fan', frame=1 + 15*(WYRM_INTERVALS+1))
for index, move in enumerate(COIL_SWIMS, start=15):
    scene.timeline_markers.new('Evercoil ' + move.replace('_', ' '), frame=1+index*(EVERCOIL_INTERVALS+1))
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(ROOT/'art/void_hunts.blend'),compress=True)
