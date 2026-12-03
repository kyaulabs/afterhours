"""Build the editable Void Angler and its bite action in an isolated Blender 5.3 process.

blender --background --factory-startup --python hexagens/art/void_angler.py
One Blender unit is one Minecraft block. Forward is -X and up is +Z.
"""
import math
import random
from pathlib import Path

import bmesh
import bpy
from mathutils import Vector

ART = Path(__file__).resolve().parent
OUTPUT = ART / "void_angler.blend"
if bpy.data.filepath or not bpy.app.background:
    raise RuntimeError("Run in a fresh background Blender process.")
scene = bpy.context.scene
for obj in list(scene.objects):
    bpy.data.objects.remove(obj, do_unlink=True)
scene.name = "Void Angler • attack study"
asset = bpy.data.collections.new("Void Angler")
stage = bpy.data.collections.new("Preview • Void sky")
scene.collection.children.link(asset)
scene.collection.children.link(stage)
scene.unit_settings.system = 'METRIC'
scene.render.fps = 24
scene.frame_start, scene.frame_end = 1, 96
bpy.context.preferences.filepaths.save_version = 0


def material(name, rgb, emission=0):
    mat = bpy.data.materials.new(name)
    mat.diffuse_color = (*rgb, 1)
    mat.use_nodes = True
    shader = mat.node_tree.nodes.get("Principled BSDF")
    shader.inputs["Base Color"].default_value = (*rgb, 1)
    shader.inputs["Roughness"].default_value = 0.86
    shader.inputs["Specular IOR Level"].default_value = 0.22
    if emission:
        shader.inputs["Emission Color"].default_value = (*rgb, 1)
        shader.inputs["Emission Strength"].default_value = emission
    return mat


def hide_texture():
    # Paint a small repeating tile: large charcoal clusters with occasional single scale edges.
    rng = random.Random(3791)
    n = 32
    tones = [0, 1, 2, 3, 4, 5]
    grid = [[2 for x in range(n)] for y in range(n)]
    for _ in range(260):
        x, y = rng.randrange(n), rng.randrange(n)
        w, h = rng.choice([2, 3, 4, 6]), rng.choice([1, 2, 3])
        tone = rng.choices(tones, [5, 16, 30, 29, 15, 5])[0]
        for j in range(h):
            for i in range(w):
                grid[(y+j)%n][(x+i)%n] = tone
    palette = [(35,37,46),(40,42,52),(45,47,59),(49,51,63),(54,56,69),(60,61,75)]
    image = bpy.data.images.new("Angler hide • 32 px", width=n, height=n, alpha=False)
    image.pixels.foreach_set([v for row in grid for index in row for v in
                              (*[c/255 for c in palette[index]],1)])
    image.pack()
    mat = material("Hide • graphite scales", (.083,.088,.11))
    tex = mat.node_tree.nodes.new("ShaderNodeTexImage")
    tex.image, tex.interpolation = image, 'Closest'
    mat.node_tree.links.new(tex.outputs["Color"], mat.node_tree.nodes.get("Principled BSDF").inputs["Base Color"])
    return mat


hide = hide_texture()
throat = material("Mouth • aubergine", (.029,.014,.027))
gums = material("Gum ridge", (.062,.035,.049))
tooth = material("Teeth • worn bone", (.41,.397,.345))
eye = material("Eye • pitch black", (.004,.0045,.007))
eye.node_tree.nodes.get("Principled BSDF").inputs["Roughness"].default_value = .52
stalk = material("Lure stalk • deep teal", (.017,.043,.048))
bulb = material("Lure • cyan glass", (.018,.73,.82), 1.35)

skeleton = bpy.data.armatures.new("Angler skeleton")
rig = bpy.data.objects.new("Void Angler • rig",skeleton)
asset.objects.link(rig)
bpy.context.view_layer.objects.active = rig
rig.select_set(True)
bpy.ops.object.mode_set(mode='EDIT')


def bone(name, start, end, parent=None, deform=True):
    b = skeleton.edit_bones.new(name)
    b.head, b.tail, b.use_deform = start, end, deform
    if parent:
        b.parent = skeleton.edit_bones[parent]
    return name


bone("travel",(0,0,0),(0,1,0),deform=False)
bone("body",(0,0,0),(0,1,0),"travel")
jaw_pivot = (-1.12,0,-.095)
bone("jaw",jaw_pivot,(-1.12,1,-.095),"body")
tail_joints = (.70,1.67,2.60,3.38)
for i,(x,end) in enumerate(zip(tail_joints, (*tail_joints[1:],4.40))):
    bone(f"tail.{i+1}",(x,0,.08),(end,0,.08),"body" if i==0 else f"tail.{i}")
for side,y in (("near",-1),("far",1)):
    bone("fin."+side,(-.95,y*.75,.02),(-.95,y*.75+1,.02),"body")

# The row runs across and slightly back along the jaw so all three tips read in three-quarter view.
lures = []
for label,t,hang,spread in (("outer.A",-1,.69,.16),("middle",0,1.13,0),("outer.B",1,.77,.16)):
    anchor = Vector((-2.56+.31*t,-.57*t,-.44))
    resting = anchor + Vector((-.08+.07*t,-spread*t,-hang))
    aligned = Vector((-2.54+.265*t,-.53*t,-1.025))
    elbow = anchor.lerp(resting,.5) + Vector((.135,0,0))
    top = bone(label+".upper",anchor,elbow,"jaw")
    bottom = bone(label+".lower",elbow,resting,top)
    skeleton.edit_bones[bottom].use_connect = True
    control = bone(label+".target",resting,resting+Vector((0,.24,0)),"jaw",False)
    lures.append((label,anchor,elbow,resting,aligned,top,bottom,control))
bpy.ops.object.mode_set(mode='OBJECT')
skeleton.display_type='STICK'
rig.show_in_front=False
for label,anchor,elbow,rest,aligned,top,bottom,target in lures:
    ik = rig.pose.bones[bottom].constraints.new('IK')
    ik.name, ik.target, ik.subtarget, ik.chain_count = "Follow light",rig,target,2
    ik.use_stretch=False
    rig.pose.bones[top].ik_stretch=rig.pose.bones[bottom].ik_stretch=0

meshes = []


def mesh(name, verts, faces, mat, binding, face_materials=None):
    data = bpy.data.meshes.new(name)
    data.from_pydata(verts,[],faces)
    data.update()
    bm = bmesh.new()
    bm.from_mesh(data)
    bmesh.ops.recalc_face_normals(bm,faces=bm.faces[:])
    bm.to_mesh(data)
    bm.free()
    data.update()
    obj = bpy.data.objects.new(name,data)
    asset.objects.link(obj)
    data.materials.append(mat)
    if face_materials:
        for index,extra in face_materials.items():
            if extra.name not in data.materials:
                data.materials.append(extra)
            data.polygons[index].material_index=data.materials.find(extra.name)
    uv = data.uv_layers.new(name="Hide • 12 pixels per block")
    for poly in data.polygons:
        axis=max(range(3),key=lambda n:abs(poly.normal[n]))
        a,b=((1,2),(0,2),(0,1))[axis]
        for loop in poly.loop_indices:
            co=data.vertices[data.loops[loop].vertex_index].co
            uv.data[loop].uv=(co[a]*.375,co[b]*.375)
    if isinstance(binding,str):
        weights={binding:[(i,1) for i in range(len(verts))]}
    else:
        weights=binding
    for group, entries in weights.items():
        vg=obj.vertex_groups.new(name=group)
        for i,weight in entries:
            vg.add([i],weight,'REPLACE')
    obj.parent=rig
    mod=obj.modifiers.new("Angler skeleton",'ARMATURE')
    mod.object=rig
    meshes.append(obj)
    return obj


def skin(name,rows,mat,binding):
    # Octagonal cross-sections carry the brow, cheek, back and belly through a continuous shell.
    verts=[]
    for x,w,low,high in rows:
        bevel=min(.16,(high-low)*.20,w*.28)
        for y,z in [(-w+bevel,low),(-w,low+bevel),(-w,high-bevel),(-w+bevel,high),
                    (w-bevel,high),(w,high-bevel),(w,low+bevel),(w-bevel,low)]:
            verts.append((x,y,z))
    faces=[tuple(range(8))[::-1]]
    for ring in range(len(rows)-1):
        for i in range(8):
            j=(i+1)%8
            faces.append((8*ring+i,8*ring+j,8*ring+j+8,8*ring+i+8))
    faces.append(tuple(range(len(verts)-8,len(verts))))
    return mesh(name,verts,faces,mat,binding if isinstance(binding,str) else binding(verts))


def spine_weights(verts):
    weights={}
    for idx,(x,y,z) in enumerate(verts):
        prev="body"
        for i,joint in enumerate(tail_joints):
            nxt=f"tail.{i+1}"
            if x<joint-.19:
                break
            if x<joint+.19:
                weight=(x-joint+.19)/.38
                weights.setdefault(nxt,[]).append((idx,weight))
                weights.setdefault(prev,[]).append((idx,1-weight))
                break
            prev=nxt
        else:
            weights.setdefault(prev,[]).append((idx,1))
            continue
        if x<joint-.19:
            weights.setdefault(prev,[]).append((idx,1))
    return weights


skin("Head, cheek and spine",[
    (-3.22,.61,.22,.53),(-3.04,.80,.19,.67),(-2.48,.98,.18,.90),(-2.04,1.04,.12,1.00),
    (-1.62,1.04,.035,1.035),(-1.38,.99,-.26,1.02),(-1.08,.95,-.51,.96),
    (-.52,.87,-.57,.86),(.13,.73,-.49,.70),(.70,.59,-.38,.56),(1.16,.47,-.29,.45),
    (1.67,.365,-.23,.355),(2.13,.285,-.17,.285),(2.60,.205,-.12,.21),
    (2.99,.15,-.09,.165),(3.38,.115,-.055,.135),(3.65,.07,-.025,.105)],hide,spine_weights)
skin("Mandible • hinge to chin",[
    (-3.17,.59,-.48,-.15),(-2.99,.78,-.51,-.15),(-2.53,.88,-.51,-.14),
    (-2.04,.94,-.48,-.13),(-1.65,.925,-.44,-.11),(-1.29,.89,-.36,-.09),(-1.06,.80,-.26,-.085)],hide,"jaw")
skin("Tongue and gum line",[(-3.12,.59,-.178,-.143),(-2.93,.74,-.172,-.129),
    (-2.46,.84,-.151,-.112),(-1.63,.88,-.127,-.093),(-1.29,.76,-.115,-.078)],gums,"jaw")
skin("Inner palate",[(-3.15,.57,.20,.225),(-2.96,.71,.174,.208),(-2.46,.86,.165,.202),
    (-1.66,.89,.035,.073)],throat,"body")


def box(name,center,ext,mat,group,extra=None):
    verts=[tuple(center[i]+signs[i]*ext[i]/2 for i in range(3)) for signs in
           [(-1,-1,-1),(1,-1,-1),(1,1,-1),(-1,1,-1),(-1,-1,1),(1,-1,1),(1,1,1),(-1,1,1)]]
    return mesh(name,verts,[(0,3,2,1),(4,5,6,7),(0,1,5,4),(1,2,6,5),(2,3,7,6),(3,0,4,7)],mat,group,extra)


def blade(name,outline,thickness,mat,group):
    # Each fin is one rigid, closed swept web, with an editable polygon perimeter.
    verts=[(x,y+t*thickness/2,z) for t in (-1,1) for x,y,z in outline]
    n=len(outline)
    faces=[tuple(reversed(range(n))),tuple(range(n,n*2))]
    faces.extend((i,(i+1)%n,(i+1)%n+n,i+n) for i in range(n))
    return mesh(name,verts,faces,mat,group)


def swept_fin(name,side,stations,group):
    verts=[]
    for span,lead,trail,z,thick in stations:
        verts.extend([(lead,side*span,z),(trail,side*span,z-.035),
                      (trail,side*span,z-.035-thick),(lead,side*span,z-thick)])
    rings=len(stations)
    faces=[(0,3,2,1),tuple(range((rings-1)*4,rings*4))]
    for i in range(rings-1):
        faces.extend((4*i+j,4*i+(j+1)%4,4*i+(j+1)%4+4,4*i+j+4) for j in range(4))
    return mesh(name,verts,faces,hide,group)


blade("First dorsal • sail",[(-.79,0,.78),(-.31,0,1.13),(.82,0,1.65),(.60,0,1.13),
    (.42,0,1.00),(.35,0,.62),(.58,0,.51)],.12,hide,"body")
blade("Second dorsal",[(1.33,0,.38),(1.69,0,.65),(2.12,0,.73),(1.89,0,.44),(1.92,0,.27)],.09,hide,"tail.2")
blade("Caudal fin • fork",[(3.29,0,.105),(3.60,0,.26),(4.02,0,.55),(4.45,0,.62),
    (4.20,0,.40),(4.11,0,.26),(3.94,0,.06),(4.09,0,-.16),(4.34,0,-.39),
    (4.11,0,-.36),(3.80,0,-.22),(3.48,0,-.085),(3.29,0,-.035)],.13,hide,"tail.4")
for name,s in (("near",-1),("far",1)):
    swept_fin("Pectoral • "+name,s,[(.74,-1.12,-.46,.135,.225),(1.09,-.97,-.14,.075,.175),
        (1.54,-.41,.21,-.156,.11),(1.87,.072,.54,-.38,.066),(2.05,.41,.62,-.49,.030)],"fin."+name)
    blade("Pelvic • "+name,[(.04,.51*s,-.36),(.44,.58*s,-.40),(.85,.80*s,-.78),
        (.50,.67*s,-.70),(.16,.53*s,-.53)],.085,hide,"body")
    # Flush dark eye and a short swept cheek crease.
    box("Eye • "+name,(-1.993,1.042*s,.618),(.285,.022,.246),eye,"body")
    blade("Operculum • "+name,[(-1.56,1.009*s,.80),(-1.44,.997*s,.73),(-1.32,.98*s,.26),
        (-1.41,1.006*s,.04),(-1.44,1.008*s,.29)],.036,hide,"body")
    for i,(x,y,z,h) in enumerate([(-3.02,.57,.185,.15),(-2.57,.76,.176,.20),(-2.12,.83,.135,.145)]):
        box(f"Upper tooth {name} {i+1}",(x,y*s,z-h*.46),(.13,.12,h),tooth,"body")
    for i,(x,y,h) in enumerate([(-2.83,.63,.12),(-2.35,.74,.145),(-1.95,.79,.115)]):
        box(f"Lower tooth {name} {i+1}",(x,y*s,-.129+h*.45),(.14,.115,h),tooth,"jaw")
    # The flexible corner of the mouth spans both jaws, narrowing toward the hinge.
    corners=[(-1.86,.73*s,.083),(-1.34,.69*s,.09),(-1.33,.67*s,-.14),(-1.93,.71*s,-.15)]
    verts=corners+[(x,y-.10*s,z) for x,y,z in corners]
    mesh("Mouth corner • "+name,verts,[(0,1,2,3),(7,6,5,4),(0,4,5,1),(1,5,6,2),
        (2,6,7,3),(3,7,4,0)],throat,{"body":[(i,1) for i in (0,1,4,5)],"jaw":[(i,1) for i in (2,3,6,7)]})


def feeler(label,anchor,elbow,tip,top,bottom,control):
    points=[anchor+Vector((0,0,.037)),elbow,tip]
    verts=[]
    for j,c in enumerate(points):
        r=(.041,.034,.026)[j]
        for x,y in [(-r,-r),(r,-r),(r,r),(-r,r)]:
            verts.append(c+Vector((x,y,0)))
    faces=[(0,3,2,1),(8,9,10,11)]
    for j in (0,4):
        faces.extend((j+i,j+(i+1)%4,j+4+(i+1)%4,j+4+i) for i in range(4))
    mesh("Feeler • "+label,verts,faces,stalk,{top:[(i,1) for i in range(8)],
                                              bottom:[(i,1) for i in range(8,12)]})
    # One cube per light. A 4x4 packed design gives every face a bright center and a cyan glass edge.
    light=box("Light • "+label,tip,(.182,.182,.182),bulb,control)
    return light


# Both colors belong to the same continuous bulb surface, including its far side.
lamp_image=bpy.data.images.new("Lure face • 4 px",width=4,height=4,alpha=False)
lamp_image.pixels.foreach_set([v for y in range(4) for x in range(4) for v in
                              ((.56,.98,1.,1.) if x in (1,2) and y in (1,2) else (.018,.68,.79,1.))])
lamp_image.pack()
lamp_tex=bulb.node_tree.nodes.new("ShaderNodeTexImage")
lamp_tex.image,lamp_tex.interpolation=lamp_image,'Closest'
for socket in ("Emission Color","Base Color"):
    bulb.node_tree.links.new(lamp_tex.outputs["Color"],bulb.node_tree.nodes.get("Principled BSDF").inputs[socket])
for label,anchor,elbow,rest,aligned,top,bottom,ctrl in lures:
    # IK controls also hold the bulbs rigid; these vertices must participate in the armature.
    skeleton.bones[ctrl].use_deform=True
    obj=feeler(label,anchor,elbow,rest,top,bottom,ctrl)
    uv=obj.data.uv_layers.active
    for poly in obj.data.polygons:
        for loop,co in zip(poly.loop_indices,[(0,0),(1,0),(1,1),(0,1)]):
            uv.data[loop].uv=co


for p in rig.pose.bones:
    p.rotation_mode='XYZ'
def rotation(name,frame,xyz):
    pb=rig.pose.bones[name]
    pb.rotation_euler=tuple(math.radians(a) for a in xyz)
    pb.keyframe_insert(data_path="rotation_euler",frame=frame,group=name)


# Keys use frame numbers on a 24 fps clock. The attack advances only after the lights have held the line.
for f,dx in [(1,0),(12,0),(27,.11),(38,.11),(41,.02),(46,-1.32),(51,-2.32),
             (55,-2.41),(65,-2.13),(81,-.76),(96,0)]:
    p=rig.pose.bones["travel"];p.location=(dx,0,0)
    p.keyframe_insert(data_path="location",frame=f,group="travel")
for f,angle in [(1,-2),(12,-2),(23,0),(38,0),(41,-11),(46,-35),(49,-37),
                (53,8),(56,8),(65,-4),(80,-2),(96,-2)]:
    rotation("jaw",f,(0,angle,0))
for index,(_,anchor,elbow,rest,aligned,top,bottom,ctrl) in enumerate(lures):
    for f,goal in [(1,rest),(10,rest),(28,aligned),(38,aligned),(42,aligned),
                   (49,aligned+Vector((.095,0,-.065))),(55,aligned),(69,rest),(96,rest)]:
        pb=rig.pose.bones[ctrl];pb.location=goal-rest
        pb.keyframe_insert(data_path="location",frame=f,group=ctrl)
for i in range(4):
    for f,amount in [(1,0),(11,1),(22,-.65),(35,-.8),(43,.4),(51,1.05),(62,-1.1),(76,.78),(88,-.48),(96,0)]:
        rotation(f"tail.{i+1}",f,(0,0,amount*(2.2+i*3.1)))
for name,s in (("near",-1),("far",1)):
    for f,amount in [(1,0),(14,2),(34,5),(46,19),(55,13),(72,-7),(96,0)]:
        rotation("fin."+name,f,(0,0,-s*amount))
rig.animation_data.action.name="Void Angler • constellation bite"
for f,label in [(1,"Drift"),(12,"Gather"),(28,"Lights aligned"),(38,"End warning"),(39,"Lunge"),
                (49,"Maximum gape"),(53,"Bite contact"),(65,"Release"),(96,"Drift restored")]:
    scene.timeline_markers.new(label,frame=f)
rig["Timing"]="24 fps • 28–38 aligned warning • 39 lunge • 49 open • 53 contact"
rig["Forward"]="-X; 1 Blender unit = 1 Minecraft block"

# One small stage for judging both the graphite silhouette and its emissive lure.
world=bpy.data.worlds.new("Void • near-black")
scene.world=world
world.use_nodes=True
world.node_tree.nodes.get("Background").inputs[0].default_value=(.007,.009,.016,1)
world.node_tree.nodes.get("Background").inputs[1].default_value=.28

def light(name,position,color,power,size,target):
    data=bpy.data.lights.new(name,'AREA'); data.energy=power;data.color=color;data.shape='DISK';data.size=size
    obj=bpy.data.objects.new(name,data);stage.objects.link(obj);obj.location=position
    obj.rotation_euler=(Vector(target)-obj.location).to_track_quat('-Z','Y').to_euler()

light("Cold starlight",(-3,-4,6),(.78,.83,1),570,6,(-.8,0,0))
light("Fin rim",(2.8,3.6,4.8),(.63,.57,.90),840,5,(1,0,0))
light("Jaw fill",(-5,-2,-2.3),(.52,.80,.85),98,4,(-2,0,-.2))
camera_data=bpy.data.cameras.new("Three-quarter • attack")
camera=bpy.data.objects.new("Attack camera",camera_data);stage.objects.link(camera)
scene.camera=camera
aim=Vector((-.70,0,0))
camera.location=aim+Vector((-8.3,-15.0,1.90))
camera.rotation_euler=(aim-camera.location).to_track_quat('-Z','Y').to_euler()
camera_data.type="ORTHO"; camera_data.ortho_scale=10.0
# A packed stage texture keeps tiny distant stars and the dim aurora out of the asset geometry.
bpy.context.view_layer.update()
right=camera.matrix_world.to_quaternion() @ Vector((1,0,0))
up=camera.matrix_world.to_quaternion() @ Vector((0,1,0))
depth=camera.matrix_world.to_quaternion() @ Vector((0,0,-1))
def preview_sky():
    import numpy as np
    w,h=1024,576
    u,v=np.meshgrid(np.linspace(0,1,w),np.linspace(0,1,h))
    ridge=.48+.10*np.sin(7*u+1.9)+.038*np.sin(18*u)+.016*np.sin(35*u-.4)
    height=.020+.018*(1+np.sin(15*u+.6))
    curtain=np.maximum(0,(v-ridge)/height)
    band=np.exp(-((v-ridge)/.009)**2)*.42+np.where(v>ridge,np.exp(-curtain*2.1),0)*.57
    band*=.59+.24*np.sin(19*u)+.13*np.sin(37*u)*np.cos(3*v)
    pixels=np.ones((h,w,4),dtype=np.float32)
    for i,tint in enumerate((.19,.063,.28)):
        pixels[:,:,i]=.007+band*tint
    rng=random.Random(72)
    for _ in range(410):
        x,y=rng.randrange(w-2),rng.randrange(h-2)
        size=rng.choice((1,1,1,2))
        pixels[y:y+size,x:x+size,:3]=rng.choice(((.38,.60,.68),(.46,.32,.57),(.70,.55,.28),(.63,.65,.70)))
    sky=bpy.data.images.new("Void horizon • preview",w,h,alpha=False)
    sky.pixels.foreach_set(pixels.ravel());sky.pack()
    data=bpy.data.meshes.new("Preview backdrop")
    corners=[(-1,-1),(1,-1),(1,1),(-1,1)]
    data.from_pydata([aim+depth*10+right*a*6+up*b*3.375 for a,b in corners],[],[(0,1,2,3)])
    uv=data.uv_layers.new()
    for loop,(a,b) in zip(data.polygons[0].loop_indices,corners):uv.data[loop].uv=((a+1)/2,(b+1)/2)
    obj=bpy.data.objects.new("Void horizon • preview only",data);stage.objects.link(obj)
    for flag in ("diffuse","glossy","transmission","volume_scatter","shadow"):setattr(obj,"visible_"+flag,False)
    mat=bpy.data.materials.new("Sky • aurora and stars");mat.use_nodes=True
    tex=mat.node_tree.nodes.new("ShaderNodeTexImage");tex.image=sky;tex.interpolation='Linear'
    emission=mat.node_tree.nodes.new("ShaderNodeEmission")
    mat.node_tree.links.new(tex.outputs["Color"],emission.inputs["Color"])
    mat.node_tree.links.new(emission.outputs[0],mat.node_tree.nodes.get("Material Output").inputs["Surface"])
    data.materials.append(mat)
preview_sky()

comp=bpy.data.node_groups.new("Preview • lure halation","CompositorNodeTree")
comp.interface.new_socket(name="Image",in_out='OUTPUT',socket_type='NodeSocketColor')
layers=comp.nodes.new("CompositorNodeRLayers")
glow=comp.nodes.new("CompositorNodeGlare")
glow.inputs["Type"].default_value="Fog Glow"
glow.inputs["Threshold"].default_value=.76
glow.inputs["Strength"].default_value=.42
glow.inputs["Size"].default_value=.20
out=comp.nodes.new("NodeGroupOutput")
comp.links.new(layers.outputs["Image"],glow.inputs["Image"])
comp.links.new(glow.outputs["Image"],out.inputs["Image"])
scene.compositing_node_group=comp

scene.render.engine='CYCLES';scene.cycles.samples=48
scene.cycles.max_bounces=4
scene.cycles.use_denoising=True
scene.render.resolution_x,scene.render.resolution_y,scene.render.resolution_percentage=960,540,100
scene.view_settings.view_transform='Standard'
scene.render.image_settings.file_format='PNG'
scene.frame_set(1)
for area in bpy.context.screen.areas:
    if area.type=='VIEW_3D':
        space=area.spaces.active
        space.region_3d.view_rotation=camera.rotation_euler.to_quaternion()
        space.region_3d.view_distance=10.0
        space.region_3d.view_location=aim
        space.region_3d.view_perspective='ORTHO'
        space.overlay.show_overlays=False
        space.shading.color_type='MATERIAL'
        space.shading.type='MATERIAL'
bpy.ops.wm.save_as_mainfile(filepath=str(OUTPUT),compress=True)
