"""Build four articulated Void creatures and bake their Blender poses for the game renderer.
Run in a clean background Blender process. One scene unit is one block; +Y faces forward.
"""
import bpy
import gzip
import math
import random
import struct
from pathlib import Path
from mathutils import Vector, Quaternion
from math import sin, cos, pi, radians

ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/'resources/assets/hexagens'
MOVES='rest walk arrive roll shove charge hook undertow haul breath wing tail'.split()
PALETTE={'hide':'504a58','deep':'322f39','rim':'716876','stone':'726e79','shade':'524b59',
         'bone':'ad9d8c','hoof':'272731','gold':'ffc767','violet':'a153ff','blue':'638aff',
         'shale':'918991','chalk':'99929a','loam':'4a4149','fur':'6a626c','silver':'91909b',
         'quill':'493762','mantle':'61586f','belly':'8b7998','scale':'66606e','ridge':'817782',
         'ivory':'cfbfaa','amethyst':'884ee6','facet':'c2aeff','ice':'86e7ff','pearl':'acabb9','glass':'67419b','membrane':'312a3c'}
EMIT={'gold','violet','blue','ice','amethyst','facet'}
bpy.ops.wm.read_factory_settings(use_empty=True)
scene=bpy.context.scene
materials={}
swatches=bpy.data.images.load(str(ASSETS/'textures/entity/hunt_skin.png'))
swatches.pack()
for key,col in PALETTE.items():
    rgb=tuple(int(col[i:i+2],16)/255 for i in (0,2,4))
    m=bpy.data.materials.new(key)
    m.diffuse_color=tuple((v/12.92 if v<.04045 else ((v+.055)/1.055)**2.4) for v in rgb)+(1,)
    m.use_nodes=True
    nodes=m.node_tree.nodes
    tex=nodes.new('ShaderNodeTexImage');tex.image=swatches;tex.interpolation='Closest'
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
        obj.data.polygons[6].material_index=1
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

def legs(c,anchors,slender=False):
    for i,(x,y,z,length,w) in enumerate(anchors):
        for s in (-1,1):
            name=f'leg{i}_{s}'
            knee=(s*(x+.12),y+(-.16 if i==0 else .18),z-length*.48)
            toe=(s*(x+.18),y-.05,.15)
            c.chain(name,'body',[(s*x,y,z),knee,toe],[(w,w*1.18),(w*.72,w*.78),(w*.51,w*.65)],'hide')
            c.plate('hoof',name+'1',Vector(toe)-Vector(knee)+Vector((0,.09,0)),(w*.75,w*1.18,.26),'hoof' if slender else 'stone')

def flint():
    c=Creature('old_flint')
    c.link('belly','body',(0,-1.9,1.04),(0,1.85,1.06),(2.2,.95),(2.65,1.12),'deep')
    for i,(y,w,h) in enumerate([(-1.35,2.9,1.53),(-.55,3.45,1.73),(.35,3.48,1.75),(1.18,3.0,1.57)]):
        c.link('ridge scute','body',(0,y-.80,h-.10),(0,y+.64,h+.06),(w*.82,.40),(w,.51),'stone' if i%2==0 else 'rim')
        c.link('weathered ridge','body',(-.13,y-.58,h+.22),(.08,y+.39,h+.34),(w*.67,.19),(w*.55,.27),'shade')
        for s in (-1,1):
            c.link('flaked edge','body',(s*w*.38,y-.35,h-.12),(s*w*.47,y+.40,h-.25),(.32,.30),(.27,.19),'rim' if i%2 else 'stone')
    c.joint('skull','body',(0,1.48,1.13))
    c.link('flint nose','skull',(0,-.15,0),(0,1.09,-.24),(2.0,.92),(1.46,.55),'stone')
    c.link('overhanging brow','skull',(0,.24,.26),(0,1.25,-.06),(2.09,.34),(1.60,.15),'rim')
    c.plate('eye socket','skull',(0,1.094,-.23),(1.12,.05,.22),'deep')
    c.plate('single eye','skull',(0,1.126,-.22),(.22,.045,.13),'gold')
    legs(c,[(1.01,1.12,1.21,1.12,.70),(1.28,-.08,1.17,1.1,.73),(1.06,-1.32,1.1,1.0,.68)])
    # Broken shale plates lap over the shoulders like a block-sized scree slope.
    for row,(y,z,w) in enumerate([(-1.45,1.82,2.3),(-.53,2.03,2.85),(.42,2.04,2.88),(1.24,1.85,2.49)]):
        for col in range(3):
            x=(col-1)*w*.29
            h=z+.14*(col==1)
            c.link('split crown slab','body',(x-.07,y-.42,h),(x+.08,y+.25,h+.12),
                   (w*.32,.24),(w*(.27 if (row+col)%2 else .33),.16),('shale','stone','ridge')[(row+col)%3])
        for s in (-1,1):
            c.link('fractured eave','body',(s*w*.38,y-.32,z-.06),(s*(w*.54+.14),y+.15,z-.38),
                   (.56,.34),(.68,.19),'shale' if row%2 else 'scale')
    for s in (-1,1):
        c.link('cheek flake','skull',(s*.70,.16,.20),(s*.54,1.0,-.22),(.43,.21),(.55,.14),'shale')
        c.link('lower jaw','skull',(s*.46,.32,-.39),(s*.43,1.14,-.45),(.79,.16),(.66,.12),'scale')
        for i in range(3):
            bone=f'leg{i}_{s}0'
            c.link('stone greave',bone,(s*.19,.08,-.10),(s*.23,-.02,-.44),(.52,.38),(.42,.31),'shale')
            c.plate('knuckle',f'leg{i}_{s}1',(s*.17,.03,-.08),(.32,.37,.30),'scale')
    for i in range(5):
        c.plate('underside scute','body',(0,-1.33+i*.59,.55),(1.49,.43,.14),'loam' if i%2 else 'fur')
    return c

def hart():
    c=Creature('rift_hart')
    c.link('rib cage','body',(0,-1.07,1.7),(0,.73,1.95),(.88,.96),(.95,1.14),'hide')
    c.link('tail','body',(0,-.94,1.95),(0,-1.36,2.18),(.38,.45),(.21,.24),'rim')
    c.chain('neck','body',[(0,.57,2.0),(0,.87,2.87),(0,.97,3.19)],[(.76,.75),(.5,.55),(.46,.5)],'hide')
    c.joint('skull','neck1',(0,.10,.32))
    c.link('long muzzle','skull',(0,-.20,0),(0,.85,-.19),(.56,.6),(.34,.31),'shade')
    for s in (-1,1):
        c.link('ear','skull',(s*.2,-.1,.16),(s*.55,-.27,.40),(.17,.25),(.10,.14),'hide')
        c.plate('purple eye','skull',(s*.269,.12,.01),(.065,.19,.12),'violet')
        for j,(a,b) in enumerate(zip([(s*.17,0,.24),(s*.54,-.04,.54),(s*.91,-.12,.76),(s*.87,-.19,1.20)],
                                      [(s*.54,-.04,.54),(s*.91,-.12,.76),(s*.87,-.19,1.20),(s*(.64 if s>0 else 1.04),-.22,1.56)])):
            c.link('crooked tine','skull',a,b,(.16,.17),(.13,.14),'glass' if s<0 and j in (1,2) else 'bone')
        c.link('fork','skull',(s*.87,-.19,1.2),(s*1.20,-.18,1.43),(.14,.13),(.07,.07),'bone')
    for s in (-1,1):
        c.link('cheek mark','skull',(s*.25,.08,-.08),(s*.23,.49,-.17),(.08,.12),(.07,.05),'rim')
    for j in range(5):
        y=.15+j*.14;z=.14+j*.18
        c.link('infected throat','neck0',(-.31,y,z),(-.32,y+.15,z+.17),(.11,.09),(.08,.06),'violet' if j%2 else 'blue')
    for i in range(6):
        y=.18+i*.115;z=2.02+i*.07
        c.link('ore emerging','body',(-.37,y,z),(-.68-(i%2)*.15,y-.32,z+.44),(.28,.30),(.045,.05),('violet','blue','glass')[i%3])
    legs(c,[(.30,.55,1.77,1.55,.32),(.30,-.74,1.65,1.50,.36)],True)
    for s in (-1,1):
        c.link('withers','body',(s*.26,.04,2.27),(s*.38,.64,2.13),(.40,.59),(.38,.69),'fur')
        c.link('rump','body',(s*.29,-1.01,1.86),(s*.35,-.56,1.71),(.42,.82),(.39,.66),'fur')
        for j in range(3):
            c.link('broken winter coat','body',(s*.46,-.81+j*.34,1.86),(s*.48,-.71+j*.34,2.04),(.16,.11),(.12,.13),'ridge' if j!=1 else 'hide')
        c.link('inner ear','skull',(s*.27,-.086,.20),(s*.49,-.22,.35),(.10,.13),(.06,.07),'belly')
        c.link('brow marking','skull',(s*.25,-.03,.18),(s*.24,.36,.065),(.11,.115),(.085,.07),'fur')
        c.plate('bright iris','skull',(s*.279,.165,.04),(.075,.11,.095),'amethyst')
        c.link('splitting antler','skull',(s*.52,-.035,.54),(s*.65,.26,.83),(.18,.18),(.115,.12),'glass' if s<0 else 'bone')
        c.link('brow tine','skull',(s*.65,.26,.83),(s*.67,.31,1.12),(.12,.13),(.065,.07),'violet' if s<0 else 'ivory')
        for i in range(2):
            c.link('ankle sock',f'leg{i}_{s}1',(s*.035,.03,-.50),(s*.06,-.025,-.70),(.17,.19),(.16,.19),'bone')
    c.plate('black nose','skull',(0,.845,-.155),(.30,.10,.15),'hoof')
    c.link('bib','neck0',(0,.26,-.03),(0,.57,.63),(.53,.29),(.29,.16),'fur')
    for j in range(4):
        c.link('staggered mane','neck0',(0,-.20+j*.09,.11+j*.18),(-.09,-.42+j*.09,.30+j*.18),(.30,.18),(.13,.10),'quill')
    for j in range(4):
        y=.38-j*.30;z=2.29-j*.08
        c.shard('crystal cluster','body',(-.30,y,z),(-.60-j*.035,y-.15,z+.43-j*.035),.14,('violet','blue','glass','amethyst')[j])
        c.link('rift in hide','body',(-.48,y,z-.11),(-.48,y-.26,z-.23),(.10,.14),(.06,.07),'amethyst')
    for j in range(3):
        c.shard('splintered antler','skull',(-.48-j*.19,-.04,.58+j*.19),(-.61-j*.20,-.10,.88+j*.19),.085,'glass')
    return c

def coil():
    c=Creature('evercoil')
    c.link('tapered mantle','body',(0,-2.25,1.48),(0,-.46,1.27),(.35,.44),(2.24,1.72),'hide')
    c.link('brow','body',(0,-.58,1.25),(0,.76,.99),(2.30,1.75),(1.65,1.08),'shade')
    c.link('dorsal shield','body',(0,-2,1.65),(0,-.72,2.03),(.43,.18),(1.82,.28),'rim')
    for s in (-1,1):
        c.link('brow ridge','body',(s*.87,-.32,1.62),(s*.73,.97,1.27),(.52,.33),(.30,.21),'rim')
        c.link('mantle skirt','body',(s*.7,-1.24,1.21),(s*.91,.12,.77),(.46,.44),(.49,.39),'shade')
    c.plate('spiral plate','body',(0,-.5,2.10),(1.60,1.58,.18),'deep')
    for i in range(28):
        a=i*pi/5; b=(i+1)*pi/5; r=.71*(1-i/32);q=.71*(1-(i+1)/32)
        c.link('infinity spiral','body',(r*cos(a),-.5+r*sin(a),2.208),(q*cos(b),-.5+q*sin(b),2.208),(.08,.08),(.08,.08),'blue' if i%6<3 else 'violet')
    for s in (-1,1):
        c.link('orbital hood','body',(s*.94,-.13,1.61),(s*.75,.91,1.29),(.57,.42),(.53,.23),'mantle')
        c.plate('recessed eye','body',(s*.83,.72,1.08),(.62,.34,.49),'deep')
        c.plate('iris border','body',(s*.83,.905,1.09),(.44,.062,.36),'violet')
        c.plate('iris','body',(s*.83,.944,1.09),(.31,.045,.25),'blue')
        c.plate('slit pupil','body',(s*.83,.975,1.09),(.14,.034,.24),'deep')
        c.plate('eye glint','body',(s*.83-.08,1.0,1.16),(.07,.035,.07),'ice')
        for j in range(3):
            c.link('mantle ridge','body',(s*(.22+j*.27),-1.91+j*.12,1.69-j*.13),
                   (s*(.45+j*.28),-.62,2.1-j*.23),(.23,.26),(.35,.21),'mantle' if j!=1 else 'scale')
        for j in range(4):
            name=f'arm{j}_{s}'
            x=(.42+j*.12)*s;y=.48-j*.20
            tip=(4.65,2.75,.55,-1.76)[j]
            side=(1.85,3.70,4.0,3.05)[j]*s
            stem=Vector((side,tip,0)).normalized()
            cross=Vector((stem.y,-stem.x,0))*s
            base=Vector((side*.79,tip*.77,.64+.13*(j%2)))
            radius=.51+.08*(j%3)
            pts=[Vector((x,y,.82)),Vector((s*(1+j*.12),y+.46,.48)),
                 Vector((side*.60,tip*.52,.49)),base]
            # A hooked silhouette with a hollow center reads from the platform above.
            for deg in (-55,5,65,125,186):
                a=radians(deg)
                pts.append(base+radius*(stem*(1+sin(a))+cross*(1-cos(a)))+Vector((0,0,.14+.30*(1+sin(a)))))
            widths=[.69,.64,.54,.44,.35,.28,.21,.15,.07]
            c.chain(name,'body',pts,[(w,w*.84) for w in widths],'mantle')
            for k in range(1,7):
                delta=Vector(pts[k+1])-Vector(pts[k]);w=widths[k]
                sleeve=name+str(k)
                for step in (.3,.75) if delta.length>.64 else (.48,):
                    mid=delta*step;mid.z-=w*.27
                    # Offset the suckers up the inner flank so a standing hunter can read them.
                    mid.x-=s*w*.32
                    c.plate('sucker rim',sleeve,mid,(w*.55,w*.59,w*.32),'belly')
                    c.plate('sucker hollow',sleeve,mid+Vector((-s*w*.125,0,w*.12)),(w*.27,w*.28,w*.17),'quill')
    for s in (-1,1):
        c.link('fold of siphon','body',(s*.44,.52,.91),(s*.26,1.06,.65),(.37,.44),(.31,.29),'quill')
        c.link('lower beak','body',(s*.12,.66,.77),(s*.07,1.1,.54),(.24,.27),(.08,.11),'bone')
    return c

def wyrm():
    c=Creature('void_wyrm')
    c.link('haunch','body',(0,-2.5,1.55),(0,-.4,2.02),(1.85,1.8),(2.5,2.25),'hide')
    c.link('chest','body',(0,-.4,2.02),(0,1.54,2.19),(2.5,2.25),(2.23,2.44),'shade')
    c.chain('neck','body',[(0,1.12,2.32),(0,2.04,2.96),(0,2.85,3.59)],[(1.65,1.64),(1.22,1.38),(.98,.99)],'hide')
    c.joint('skull','neck1',(0,.81,.63))
    c.link('brow','skull',(0,-.42,.12),(0,.84,.05),(1.42,1.03),(1.14,.73),'shade')
    c.link('muzzle','skull',(0,.62,.04),(0,1.58,-.02),(1.10,.70),(.82,.43),'hide')
    c.joint('jaw','skull',(0,.34,-.34))
    for s in (-1,1):
        c.link('split mandible','jaw',(s*.37,0,.01),(s*.23,1.16,-.05),(.32,.29),(.29,.19),'rim')
        c.link('fang','skull',(s*.37,1.28,-.15),(s*.34,1.3,-.55),(.15,.19),(.03,.04),'bone')
        c.link('horn','skull',(s*.52,-.12,.44),(s*.96,-1.25,.96),(.41,.43),(.06,.08),'bone')
        c.plate('eye','skull',(s*.65,.31,.18),(.10,.32,.16),'violet')
        for j in range(4):
            c.plate('ore between ribs','body',(s*(1.16-.07*j),.76-j*.73,2.1),(.21,.24,.61),'glass' if j%2 else 'violet')
        wing=f'wing{s}';c.joint(wing,'body',(s*.90,.44,2.76))
        pts=[(0,0,0),(s*1.2,.12,.78),(s*2.68,.35,1.96),(s*4.16,-.24,1.46),(s*5.25,-1.07,.72)]
        for j,(a,b) in enumerate(zip(pts,pts[1:])):
            c.link('wing spar',wing,a,b,(.25,.30),(.19,.23),'glass' if j in (0,2) else 'rim')
        wrist=pts[2];edges=[(s*.56,-1.68,-.24),(s*2.30,-2.0,-.19),(s*3.76,-1.85,.21),pts[-1]]
        for j in range(3):
            a,b,d=map(Vector,(wrist,edges[j],edges[j+1]))
            top=[a,b,d]; bottom=[p-Vector((0,0,.07)) for p in top]
            c.mesh('wing membrane',wing,top+bottom,[(0,1,2),(5,4,3),(0,3,4,1),(1,4,5,2),(2,5,3,0)],'membrane')
            c.link('wing finger',wing,wrist,edges[j],(.14,.17),(.06,.07),'rim')
        c.link('crystal wrist',wing,(s*2.3,.28,1.75),wrist,(.26,.24),(.16,.15),'violet')
    legs(c,[(.90,1.10,1.88,1.65,.86),(.87,-1.65,1.7,1.5,.96)])
    pts=[(0,-1.93,1.63),(0,-3.15,1.27),(0,-4.45,.91),(0,-5.64,.62),(0,-6.75,.39),(0,-7.60,.23)]
    c.chain('tail','body',pts,[(1.44,1.31),(1.21,.98),(.87,.70),(.62,.52),(.40,.34),(.10,.11)],'hide')
    for s in (-1,1):
        for j in range(5):
            y=1.42-j*.66;z=2.15-max(0,-y)*.20
            c.link('overlapping flank scale','body',(s*1.04,y-.22,z),(s*1.23,y+.28,z+.13),(.39,.68),(.47,.87),'rim' if j%3==0 else 'hide')
        for j in range(3):
            c.link('neck plate','neck0',(s*.54,j*.26,.05+j*.16),(s*.77,j*.26-.22,.14+j*.16),(.39,.34),(.21,.21),'rim')
        c.link('brow ridge','skull',(s*.49,-.12,.43),(s*.68,.53,.29),(.32,.19),(.20,.16),'rim')
        c.link('jaw ore','skull',(s*.57,.45,-.21),(s*.55,.77,-.16),(.12,.17),(.09,.11),'violet')
        for j in range(3):
            c.link('toe claw','leg0_'+str(s)+'1',(j*.17-.18,.40,-.63),(j*.17-.18,.72,-.66),(.13,.15),(.04,.06),'bone')
    for j in range(7):
        y=1.32-j*.54;z=3.15-max(0,-y)*.22
        c.link('infinitum scute','body',(0,y,z),(0,y-.39,z+.52-j*.03),(.35,.39),(.075,.095),'violet' if j%2 else 'blue')
    for j in range(3):
        c.plate('throat scute','neck0',(0,.25+j*.23,-.48+j*.13),(.92-j*.07,.31,.13),'bone')
    # The ore breaks through the spine in clusters with broad roots and dark host rock between them.
    for j in range(6):
        y=1.0-j*.62;z=3.12-.18*max(0,-y)
        for s in (-1,1):
            base=(s*.47,y,z-.05)
            c.shard('spinal ore cluster','body',base,(s*(.84+.14*(j%2)),y-.46,z+(.70-j*.07)),.23-j*.013,
                    ('amethyst','glass','blue')[(j+(s==1))%3])
    for s in (-1,1):
        c.link('horn spur','skull',(s*.79,-.73,.65),(s*1.04,-1.12,1.25),(.28,.29),(.08,.10),'ivory')
        c.link('nostril','skull',(s*.36,1.21,.19),(s*.28,1.43,.16),(.11,.09),(.13,.09),'deep')
        for j in range(3):
            c.link('teeth','skull',(s*.49,.67+j*.22,-.19),(s*.46,.71+j*.22,-.39),(.14,.15),(.06,.06),'ivory')
        for j in range(4):
            c.plate('angular rib shield','body',(s*1.08,.89-j*.61,2.50-j*.07),(.44,.51,.39),'scale')
        for i in range(2):
            bone=f'leg{i}_{s}0'
            c.link('shoulder guard',bone,(s*.14,-.04,.18),(s*.22,.11,-.49),(.77,.77),(.61,.45),'scale')
            c.plate('elbow plate',f'leg{i}_{s}1',(s*.18,0,-.04),(.45,.52,.42),'ridge')
        wing=f'wing{s}'
        c.shard('wing root infection',wing,(s*.25,.0,.22),(s*.51,-.16,1.08),.24,'glass')
        c.link('carpal plate',wing,(s*2.33,.31,1.72),(s*2.80,.29,1.95),(.37,.38),(.45,.45),'scale')
        c.link('wing thumb',wing,(s*2.70,.34,1.90),(s*2.85,.73,2.26),(.28,.25),(.08,.10),'ivory')
        for j,(ey,ez,ex) in enumerate([(-1.75,-.04,1.35),(-1.94,.04,3.0),(-1.52,.47,4.48)]):
            wrist=Vector((s*2.68,.35,1.96));end=Vector((s*ex,ey,ez))
            c.link('membrane fold',wing,wrist.lerp(end,.22),end,(.17,.14),(.08,.07),'quill')
        for j in range(4):
            w=1-j*.15;bone='tail'+str(j)
            c.plate('tail armor',bone,(s*.42*w,-.4,.22*w),(.35*w,.64,.30*w),'scale')
            c.shard('tail ore',bone,(s*.12,-.38,.30*w),(s*.35*w,-.69,.66*w),.12*w,'glass')
    for j in range(3):
        c.link('keel plate','neck0',(0,.38+j*.23,-.48+j*.13),(0,.56+j*.23,-.30+j*.13),
               (.82-j*.08,.16),(.71-j*.08,.13),'ridge' if j!=1 else 'bone')
    return c

import sys
sys.path.insert(0,str(Path(__file__).resolve().parent))
from hunt_motion import animate
import bmesh
for fn in (flint,hart,coil,wyrm):
    creature=fn()
    for obj in creature.meshes:
        bm=bmesh.new();bm.from_mesh(obj.data)
        assert all(edge.is_manifold for edge in bm.edges),obj.name
        assert all(face.calc_area()>1e-8 for face in bm.faces),obj.name
        bm.free()
    animate(creature,MOVES,ASSETS,PALETTE,EMIT)
    # Collections open as a lineup. Packed geometry was sampled at the entity origin.
    creature.bones['body'].delta_location.x={'old_flint':-13,'rift_hart':-7,'evercoil':2,'void_wyrm':15}[creature.name]
scene.frame_set(1)
for i,name in enumerate(MOVES):
    scene.timeline_markers.new(name,frame=1+i*9)
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(ROOT/'art/void_hunts.blend'),compress=True)
