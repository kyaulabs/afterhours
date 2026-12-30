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
enamel = material("Teeth • enamel", (.57,.556,.491))
gill = material("Gill cleft", (.010,.010,.018))
fin_edge = material("Fin • steel blue edge", (.058,.062,.099))
fin_ray = material("Fin • indigo ray", (.025,.028,.045))
flank = material("Flank • countershade", (.019,.020,.031))
chin = material("Chin • reflected cyan", (.019,.040,.054))
lip = material("Jaw • graphite edge", (.035,.038,.061))
iris = material("Eye • reflected starlight", (.09,.12,.17))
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
        bevel=min(.115,(high-low)*.165,w*.22)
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
    (-3.29,.765,.215,.69),(-3.13,.866,.205,.76),(-2.48,1.01,.169,.94),(-2.04,1.04,.11,1.035),
    (-1.62,1.04,.035,1.055),(-1.38,.99,-.26,1.02),(-1.08,.95,-.51,.99),
    (-.52,.92,-.58,.93),(.13,.79,-.51,.79),(.70,.65,-.40,.63),(1.16,.53,-.31,.49),
    (1.67,.365,-.23,.355),(2.13,.285,-.17,.285),(2.60,.205,-.12,.21),
    (2.99,.15,-.09,.165),(3.38,.115,-.055,.135),(3.65,.07,-.025,.105)],hide,spine_weights)
skin("Mandible • hinge to chin",[
    (-3.21,.725,-.49,-.158),(-2.99,.84,-.545,-.15),(-2.53,.94,-.54,-.14),
    (-2.04,.94,-.48,-.13),(-1.65,.925,-.44,-.11),(-1.29,.89,-.36,-.09),(-1.06,.80,-.26,-.085)],hide,"jaw")
skin("Tongue and gum line",[(-3.17,.69,-.178,-.143),(-2.93,.79,-.172,-.129),
    (-2.46,.84,-.151,-.112),(-1.63,.88,-.127,-.093),(-1.29,.76,-.115,-.078)],gums,"jaw")
skin("Inner palate",[(-3.24,.715,.195,.23),(-2.96,.786,.174,.208),(-2.46,.86,.165,.202),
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
        ridge=lead+(trail-lead)*.23
        # A stiff leading ray gives way to a much thinner trailing membrane.
        verts.extend([(lead,side*span,z),(ridge,side*span,z+thick*.24),
                      (trail,side*span,z-.035),(trail,side*span,z-.035-thick*.34),
                      (ridge,side*span,z-thick),(lead,side*span,z-thick*.79)])
    rings=len(stations)
    faces=[tuple(reversed(range(6))),tuple(range((rings-1)*6,rings*6))]
    edging={}
    for i in range(rings-1):
        edging[len(faces)] = fin_edge
        faces.extend((6*i+j,6*i+(j+1)%6,6*i+(j+1)%6+6,6*i+j+6) for j in range(6))
    return mesh(name,verts,faces,hide,group,edging)


def fang(name, x, y, z, length, group):
    """The broad neck sinks into the gum, with the tip angled toward the throat."""
    profile = ((-.78,-1),(.78,-1),(1,-.64),(1,.64),(.78,1),(-.78,1),(-1,.64),(-1,-.64))
    points = [(x + u * width + shift, y + v * depth, z + t * length)
              for t, width, depth, shift in ((-.11,.078,.068,0),(.51,.071,.060,.007),
                                              (.97,.047,.042,.028))
              for u,v in profile]
    faces = [tuple(reversed(range(8))), tuple(range(16,24))]
    for row in (0,8):
        for i in range(8):
            a,b = row+i,row+(i+1)%8
            faces.append((a,b,b+8,a+8))
    return mesh(name,points,faces,tooth,group,{1:enamel, 11:enamel, 12:enamel, 16:enamel})


def rib(name, stations, group, material, highlight=None):
    # Cross sections follow the fin ray or cheek plate. Opposing faces are
    # continuous from its stout root to the tapered tip.
    verts = [(x,y+u*w,z+v*h) for x,y,z,w,h in stations
             for u,v in ((-1,-1),(1,-1),(1,1),(-1,1))]
    last = len(verts)-4
    faces = [(3,2,1,0),tuple(range(last,last+4))]
    edges = {}
    for j in range(0,last,4):
        if highlight:
            edges[len(faces)+2] = highlight
        faces.extend((j+i,j+(i+1)%4,j+(i+1)%4+4,j+i+4) for i in range(4))
    return mesh(name,verts,faces,material,group if isinstance(group,str) else group(verts),edges)


# A stepped trailing edge picks up the silhouette of the distant fins. The
# spine and flexible rays sit on the membrane, with a narrow rim to catch light.
blade("First dorsal • sail",[(-.92,0,.83),(-.44,0,1.245),(.90,0,1.64),(.85,0,1.49),
    (.72,0,1.435),(.69,0,1.24),(.58,0,1.19),(.55,0,.99),(.42,0,.93),(.38,0,.605)],.114,hide,"body")
rib("Dorsal • leading spine",[(-.86,0,.85,.09,.033),(-.44,0,1.237,.076,.044),
    (.38,0,1.482,.064,.027),(.893,0,1.636,.052,.010)],"body",lip,fin_edge)
for i,(x,z) in enumerate(((.72,1.38),(.57,1.14),(.43,.886))):
    rib("Dorsal • joined ray", [(-.57+i*.263,0,.86-i*.11,.069,.037),
        (x-.1,0,z-.03,.061,.019),(x,0,z,.055,.009)], "body",fin_ray,lip)
blade("Second dorsal",[(1.28,0,.394),(1.69,0,.65),(2.17,0,.75),(2.11,0,.64),
    (1.99,0,.603),(1.91,0,.42),(1.92,0,.27)],.094,hide,"tail.2")
rib("Second dorsal • raised spine", [(1.37,0,.416,.058,.025),(1.69,0,.65,.063,.036),
    (2.16,0,.748,.04,.009)],"tail.2",lip,fin_edge)
blade("Caudal fin • fork",[(3.29,0,.117),(3.56,0,.245),(4.07,0,.637),(4.49,0,.685),
    (4.38,0,.52),(4.25,0,.484),(4.19,0,.337),(4.09,0,.302),(3.955,0,.06),
    (4.129,0,-.14),(4.22,0,-.16),(4.39,0,-.455),(4.10,0,-.381),
    (3.76,0,-.238),(3.47,0,-.12),(3.29,0,-.055)],.127,hide,"tail.4")
rib("Caudal • leading lobe",[(3.36,0,.1,.106,.075),(3.82,0,.424,.079,.055),
    (4.07,0,.602,.071,.045),(4.47,0,.676,.038,.012)],"tail.4",lip,fin_edge)
rib("Caudal • lower lobe",[(3.36,0,.024,.095,.074),(3.83,0,-.212,.083,.063),
    (4.36,0,-.43,.048,.014)],"tail.4",fin_ray,lip)
rib("Caudal • narrow peduncle",[(2.17,0,.063,.276,.102),(2.64,0,.072,.22,.086),
    (3.15,0,.054,.155,.064),(3.42,0,.059,.128,.046),(3.82,0,.072,.07,.018)],
    spine_weights,flank,lip)

# The jaw closes on alternating rows of teeth. A ridged palate and a recessed
# tongue keep the throat dark at the open pose without bridging the hinges.
skin("Throat • soft palate",[(-2.63,.56,.157,.21),(-2.17,.67,.095,.166),
    (-1.81,.73,.061,.14),(-1.47,.74,-.067,.10),(-1.20,.56,-.14,.08)], throat,"body")
skin("Tongue • raised arch",[(-2.96,.25,-.155,-.11),(-2.54,.54,-.15,-.075),
    (-1.98,.62,-.121,-.042),(-1.37,.56,-.128,-.066)],throat,"jaw")
skin("Chin • photophore bed",[(-3.12,.64,-.506,-.47),(-2.84,.81,-.568,-.494),
    (-2.48,.86,-.569,-.506),(-2.05,.78,-.502,-.457),(-1.59,.58,-.433,-.392)],chin,"jaw")
for name,s in (("near",-1),("far",1)):
    swept_fin("Pectoral • "+name,s,[(.73,-1.10,-.42,.121,.218),(1.13,-.93,-.092,.046,.168),
        (1.62,-.39,.27,-.172,.117),(1.94,.044,.64,-.369,.074),(2.22,.48,.84,-.534,.038)],"fin."+name)
    rib("Pectoral • leading edge "+name,[(-1.06,.82*s,.031,.092,.066),(-.918,1.14*s,-.021,.076,.067),
        (-.35,1.616*s,-.222,.054,.055),(.098,1.952*s,-.414,.042,.035),
        (.504,2.204*s,-.555,.019,.017)],"fin."+name,fin_ray,fin_edge)
    rib("Pectoral • support ray "+name,[(-.679,.90*s,.112,.043,.03),(-.51,1.132*s,.059,.054,.031),
        (-.018,1.599*s,-.165,.035,.027),(.398,1.928*s,-.363,.015,.016)],"fin."+name,fin_ray,lip)
    blade("Pelvic • "+name,[(.04,.51*s,-.36),(.44,.58*s,-.40),(.85,.80*s,-.78),
        (.50,.67*s,-.70),(.16,.53*s,-.53)],.085,hide,"body")
    blade("Anal fin • "+name,[(1.45,.19*s,-.185),(1.76,.23*s,-.179),(2.255,.295*s,-.455),
        (2.09,.28*s,-.48),(1.813,.228*s,-.397)],.062,hide,"tail.2")
    # A narrow lateral line runs from the gill to the tail and follows all
    # four tail joints. Its darker basal face separates flank and belly.
    rib("Lateral line • "+name,[(-1.29,.94*s,.30,.065,.122),(-.55,.907*s,.284,.041,.096),
        (.13,.779*s,.237,.04,.094),(.69,.645*s,.211,.04,.074),
        (1.15,.52*s,.178,.035,.063),(1.68,.358*s,.142,.032,.051),
        (2.12,.278*s,.12,.031,.046),(2.59,.196*s,.104,.032,.029),
        (3.04,.144*s,.084,.017,.021)],spine_weights,flank,lip)
    # Deep orbit under a continuous brow, with one small reflected glint.
    blade("Orbital socket • "+name,[(-2.30,1.024*s,.795),(-2.106,1.041*s,.867),
        (-1.81,1.041*s,.826),(-1.716,1.041*s,.647),(-1.812,1.041*s,.372),
        (-2.15,1.034*s,.390),(-2.26,1.028*s,.504)],.086,flank,"body")
    box("Eye • "+name,(-2.021,1.094*s,.604),(.312,.057,.266),eye,"body")
    box("Eye • pin glint "+name,(-2.124,1.124*s,.683),(.04,.009,.036),iris,"body")
    rib("Brow • "+name,[(-3.205,.81*s,.60,.035,.052),(-2.789,.955*s,.70,.048,.068),
        (-2.27,1.042*s,.795,.063,.081),(-1.897,1.076*s,.858,.074,.094),
        (-1.662,1.015*s,.786,.044,.067)],"body",hide,lip)
    rib("Suborbital arch • "+name,[(-2.538,.965*s,.267,.054,.031),(-2.20,1.068*s,.368,.039,.051),
        (-1.897,1.078*s,.354,.056,.034),(-1.674,1.017*s,.227,.063,.046)],"body",hide,lip)
    rib("Snout • nostril "+name,[(-3.057,.883*s,.504,.021,.031),
        (-2.911,.943*s,.526,.024,.051),(-2.839,.947*s,.544,.015,.021)],"body",gill)
    for i in range(2):
        x=-1.67+.293*i
        y=1.053-.057*i
        blade("Gill cleft • "+name,[(x+.025,y*s,.79),(x+.266,(y-.022)*s,.67),
            (x+.30,(y-.031)*s,.25),(x+.14,(y-.021)*s,-.121),(x-.04,y*s,.126)],.064,gill,"body")
        blade("Gill shield • "+name,[(x-.121,y*s,.882),(x+.04,(y+.052)*s,.827),
            (x+.143,(y+.071)*s,.66),(x+.19,(y+.044)*s,.279),
            (x+.087,(y+.061)*s,-.155),(x-.098,(y+.024)*s,.133)],.094,hide,"body")
    rib("Mandible • "+name,[(-3.155,.746*s,-.246,.048,.094),(-2.901,.877*s,-.215,.058,.082),
        (-2.48,.926*s,-.219,.043,.068),(-1.915,.937*s,-.198,.063,.061),
        (-1.536,.892*s,-.19,.051,.05)],"jaw",lip,hide)
    for i,(x,y,z,h) in enumerate([(-3.115,.626,.224,.191),(-2.655,.793,.181,.177),
                                   (-2.273,.85,.158,.133),(-1.947,.864,.10,.102)]):
        fang(f"Upper tooth {name} {i+1}",x,y*s,z,-h,"body")
    for i,(x,y,h) in enumerate([(-2.883,.714,.161),(-2.46,.81,.143),(-2.105,.828,.115)]):
        fang(f"Lower tooth {name} {i+1}",x,y*s,-.129,h,"jaw")
    # The flexible corner of the mouth spans both jaws, narrowing toward the hinge.
    corners=[(-1.86,.73*s,.083),(-1.34,.69*s,.09),(-1.33,.67*s,-.14),(-1.93,.71*s,-.15)]
    verts=corners+[(x,y-.10*s,z) for x,y,z in corners]
    mesh("Mouth corner • "+name,verts,[(0,1,2,3),(7,6,5,4),(0,4,5,1),(1,5,6,2),
        (2,6,7,3),(3,7,4,0)],throat,{"body":[(i,1) for i in (0,1,4,5)],"jaw":[(i,1) for i in (2,3,6,7)]})


def feeler(label,anchor,elbow,tip,top,bottom,control):
    box("Light socket • "+label,(anchor.x,anchor.y,-.55),(.149,.142,.089),chin,"jaw")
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
