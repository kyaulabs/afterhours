"""Build the editable Phase Rack in Blender and bake its two blocks and inventory model."""
import json
import math
from pathlib import Path
import struct
import zlib

import bpy
import bmesh
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[2]
ART = ROOT / "hexagens/art"
ASSETS = ROOT / "hexagens/resources/assets/hexagens"
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.context.preferences.filepaths.save_version = 0

# Reference space is measured in Minecraft pixels, from left to right across the front.
# Height spans two blocks. Positive depth runs from the front glass toward the back.
def point(u, h, d):
    return ((8-u)/16, (8-d)/16, h/16)

def write_png(name,width,height,scan):
    def chunk(kind,data):
        return struct.pack(">I",len(data))+kind+data+struct.pack(">I",zlib.crc32(kind+data))
    contents=b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">2I5B",width,height,8,6,0,0,0))
    (ASSETS/"textures/block"/(name+".png")).write_bytes(contents+chunk(b"IDAT",zlib.compress(scan,9))+chunk(b"IEND",b""))

def tex(name, low, mid, high, alpha=255):
    colors = list(map(bytes.fromhex,(low,mid,high)))
    scan = bytearray()
    for y in range(16):
        scan.append(0)
        for x in range(16):
            grain = ((x//3)*13+(y//2)*7+(x//4)*(y//4)*3)%19
            scan.extend(colors[0 if grain<3 else 2 if grain>16 else 1])
            scan.append(alpha)
    write_png(name,16,16,scan)
    return name, mid

def mineral(name,palette,alpha=255):
    colors=[bytes.fromhex(rgb)+bytes([alpha]) for rgb in palette]
    scan=bytearray()
    for y in range(32):
        scan.append(0)
        for x in range(32):
            plane=(y//2+x//3+(x//6)%3)%9
            fleck=(x//2*19+y//2*31)%17
            index=0 if plane in (0,1) else 3 if fleck==3 and plane>4 else 2 if plane in (4,5,8) else 1
            scan.extend(colors[index])
    write_png(name,32,32,scan)
    return name,palette[1]

def pulse(phase):
    name="phase_arc_"+str(phase)
    colors=("d5ffff","67f9ff","18eaff","0db5f6","3372eb","4d34cd","424fce","199ced")
    scan=bytearray()
    for frame in range(8):
        # The wave has a blue shoulder behind a white-hot, stepped centre.
        step=(frame-phase)%8
        # Keep the broad stepped filament while supporting four atlas mip levels.
        for y in range(16):
            scan.append(0)
            for x in range(16):
                edge = int(abs(3.5-x//2) > 2) + int((x//2+y//2+phase)%13 == 0)
                scan.extend(bytes.fromhex(colors[(step+edge)%8]) + b"\xff")
    write_png(name,16,128,scan)
    (ASSETS/"textures/block"/(name+".png.mcmeta")).write_text(
        json.dumps({"animation":{"frametime":4,"interpolate":False}})+"\n",encoding="utf-8")
    return name,"43d8ee"

def glazing(name, width):
    """Keep the highlights square on the two differently proportioned panes."""
    scan=bytearray()
    for y in range(32):
        scan.append(0)
        for x in range(32):
            reflection = min((x//width)+y, ((31-x)//width)+31-y)
            color = "30436614" if reflection > 5 else "51779922"
            if reflection == 3 and 0 < y < 31:
                color = "c8e7f1ac"
            elif reflection == 4 and 1 < y < 30:
                color = "a3c9f43c"
            scan.extend(bytes.fromhex(color))
    write_png(name,32,32,scan)
    return name,"9db5c3"

slots = {
    "frame":tex("phase_frame","0b0a0f","121116","1a1921"),
    "bezel":tex("phase_bezel","15141c","201d28","292531"),
    "lip":tex("phase_lip","252331","362f40","493c55"),
    "well":tex("phase_recess","030405","060709","0b0b0e"),
    "board":tex("phase_board","183638","26514f","3b6861"),
    "copper":tex("phase_copper","a45032","cb7448","f4a463"),
    "bronze":("pad_copper","ae6944"), "rim":("wyrmheart_horn","4b4157"),
    "nickel":("borer_rim","676576"), "cyan":("pad_lamp","46f0f4"),
    "ore_amethyst":mineral("phase_crystal",("6313af","9c34f5","bc56ff","dea6ff"),235),
    "ore_azure":mineral("phase_crystal_cool",("321460","4f2ab4","7544d8","aa77ff"),231),
    "heart_royal":mineral("phase_crystal_royal",("421573","7529c5","953ddf","c46dff")),
    "heart_shadow":mineral("phase_crystal_shadow",("241137","45225e","62327e","825396")),
    "heart_glint":("wyrmheart_glint","d598ff"),"ore_ice":("wyrmheart_fissure","39daff"),
    "glass":glazing("phase_magazine_glass",4),
    "side_glass":glazing("phase_service_glass",2)
}
for phase in range(8):slots["phase_arc_"+str(phase)]=pulse(phase)
materials={}
for name,(_,color) in slots.items():
    m=bpy.data.materials.new(name)
    rgb=[((v/255+.055)/1.055)**2.4 for v in bytes.fromhex(color)]
    m.diffuse_color=(*rgb,.08 if name.endswith("glass") else 1)
    materials[name]=m

groups={}
def group(name):
    global current
    if name not in groups:
        groups[name]=bpy.data.collections.new(name)
        bpy.context.scene.collection.children.link(groups[name])
    current=groups[name]

def part(name,coords,faces,finishes):
    mesh=bpy.data.meshes.new(name)
    mesh.from_pydata([point(*p) for p in coords],[],faces)
    for mat in dict.fromkeys(finishes): mesh.materials.append(materials[mat])
    for poly,mat in zip(mesh.polygons,finishes): poly.material_index=mesh.materials.find(mat)
    bm=bmesh.new();bm.from_mesh(mesh)
    bmesh.ops.recalc_face_normals(bm,faces=list(bm.faces))
    assert all(e.is_manifold for e in bm.edges) and bm.calc_volume(signed=True)>0, name
    bmesh.ops.triangulate(bm,faces=[f for f in bm.faces if len(f.verts)>4])
    bm.to_mesh(mesh);bm.free();mesh.update()
    assert not mesh.validate(), name
    obj=bpy.data.objects.new(name,mesh);current.objects.link(obj)
    return obj

def box(name,mat,x,y,z,X,Y,Z):
    assert x<X and y<Y and z<Z, name
    return part(name,[(x,y,z),(X,y,z),(X,Y,z),(x,Y,z),(x,y,Z),(X,y,Z),(X,Y,Z),(x,Y,Z)],
                [(0,1,2,3),(4,7,6,5),(0,4,5,1),(1,5,6,2),(2,6,7,3),(3,7,4,0)],[mat]*6)

def bar(name,mat,x,y,z,length,height,depth):
    return box(name,mat,x,y,z,x+length,y+height,z+depth)

def aperture(name, bounds, rim, front, back, *, finish="bezel", bevel=.16, taper=.22, side=False):
    """One closed casting with an open, chamfered mouth and four inner walls."""
    left,bottom,right,top=bounds
    assert back-front>bevel and rim>bevel and min(right-left,top-bottom)>2*(rim+taper)
    def ring(inset, depth):
        l,b,r,t=left+inset,bottom+inset,right-inset,top-inset
        return [(16-depth,h,u) if side else (u,h,depth)
                for u,h in ((l,b),(r,b),(r,t),(l,t))]
    rings=[ring(0,front+bevel),ring(bevel,front),ring(rim,front),
           ring(rim+taper,back),ring(0,back)]
    faces=[];mats=[]
    for row,material in enumerate(("lip",finish,finish,"well","frame")):
        k=(row+1)%len(rings)
        for i in range(4):
            j=(i+1)%4
            faces.append((4*row+i,4*row+j,4*k+j,4*k+i));mats.append(material)
    return part(name,[v for loop in rings for v in loop],faces,mats)

group("Infinitum cabinet")
box("Inner partition","frame",1.1,1.4,7.3,14.5,30.85,7.9)
box("Rear wall","frame",.8,1.3,14.55,15.2,30.8,15.4)
box("Left wall","frame",.46,1.15,1.2,1.15,30.9,15)
for y,h,label in [(0,1.25,"Plinth"),(3.8,.75,"Lower fascia"),(30.75,.59,"Crown")]:
    bar(label,"frame",.15,y,.18,15.7,h,15.65)
for u in (.65,9.6,15):
    bar("Front angle","bezel",u,1,.34,.58,29.8,1.08)
for u in (.55,14.85):
    bar("Rear post","bezel",u,1.1,14.4,.68,30,1.05)
for u in (.04,14.55):
    for d in (.06,14.36):
        for y in (.18,30.3):
            bar("Copper corner shoe","copper",u,y,d,1.41,1.37,1.56)
            bar("Laminated foot","bronze",u+.04,y-.18,d+.05,1.33,.18,1.46)
            bar("Folded cap","bronze",u+.09,y+1.37,d+.11,1.23,.19,1.34)
for u in (.55,9.62):
    bar("Perforated U rail","lip",u,5.33,.20,.56,24.52,.15)
for u in (.7,9.75):
    for h in range(6,30,2):
        bar("U rail mounting hole","well",u,h,.16,.30,.62,.07)
for u in (.65,9.63):
    for h in (4.68,29.85):
        bar("Rail fastening lug","bronze",u,h,.17,.64,.67,.28)
        bar("Bolt head","lip",u+.18,h+.19,.09,.28,.28,.13)

group("Front electronics")
aperture("Lower power inlet",(5.4,1.32,8.75,3.65),.45,.32,2.4,finish="lip",taper=.24)
box("Plinth back wall","well",1.23,1.25,2.52,14.9,3.8,3.4)
box("Plinth side closure","bezel",14.77,1.25,1.39,15.42,3.8,14.52)
bar("Plinth side rib","lip",15.42,2.21,1.39,.21,.48,13.13)
for u,U in ((1.23,5.38),(8.77,9.60),(12.74,14.92)):
    box("Plinth insert","bezel",u,1.32,1.0,U,3.65,2.52)
aperture("Power inlet insert",(5.97,1.76,8.18,3.24),.21,1.57,2.16,finish="nickel",bevel=.06,taper=.07)
bar("Socket key","lip",6.82,1.89,1.53,.51,.45,.89)
bar("Bus lamp shield","bezel",10.18,1.32,.75,2.56,2.33,1.92)
for u in (10.78,11.58):bar("Bus ready lamp","cyan",u,2.18,.64,.49,.54,.13)

aperture("Hooded display",(1.32,21.4,9.55,30.17),.48,.13,.99,bevel=.23,taper=.35)
aperture("Display inner copper lip",(2.11,22.18,8.76,29.39),.17,.99,1.23,
         finish="copper",bevel=.06,taper=.06)
box("Terminal dark glass","well",2.23,22.30,1.23,8.67,29.28,1.74)
# Each of the three continuous stair paths runs from the central switch to a node.
for dx,dy in ((-1,-1),(1,-1),(1,1)):
    for step in range(4):
        u,h=5.37+dx*(.58+.30*step),25.77+dy*(.58+.30*step)
        bar("Status trace","cyan",u-.19,h-.16,1.18,.38,.32,.05)
for u,h in [(2.87,23.27),(4.88,25.28),(6.89,27.29),(6.89,23.27)]:
    aperture("Terminal node",(u,h,u+.98,h+.98),.2,1.17,1.23,finish="cyan",bevel=.012,taper=0)
for h in (27.28,27.91):
    bar("Terminal status","cyan",2.84,h,1.18,.36,.32,.05)
    bar("Terminal meter","cyan",3.39,h,1.18,.83,.32,.05)

aperture("Patch panel channel",(1.36,18.54,9.55,21.3),.31,.64,2.15,bevel=.14,taper=.16)
box("Patch panel jack bed","frame",1.66,18.89,2.65,9.26,20.98,3.18)
for i in range(5):
    u=1.95+i*1.45
    aperture("Recessed network jack",(u,19.13,u+1.2,20.73),.2,1.86,2.6,
             finish="nickel",bevel=.09,taper=.07)
    if i in (2,3):
        bar("Copper plug","copper",u+.29,19.47,.72,.62,.62,1.89)
        bar("Patch lead","well",u+.42,17.90,.78,.35,1.64,.43)
bar("Cable bridge","well",5.27,17.87,.78,1.78,.37,.43)

group("Four cartridge sleds")
for y in (5.15,8.38,11.61,14.84):
    aperture("Sled guide rails",(1.34,y,9.55,y+3.0),.27,.31,3.07,bevel=.12,taper=.10)
    box("Drive pull flange","bezel",1.7,y+.36,2.03,4.72,y+2.64,3.54)
    box("Drive light flange","bezel",7.57,y+.36,2.03,9.2,y+2.64,3.54)
    aperture("Open drive grille",(4.72,y+.36,7.57,y+2.64),.22,2.03,3.62,bevel=.10,taper=.08)
    # An actual cavity remains open between each web and the rear dust screen.
    for u in (5.68,6.53):bar("Vent web","bezel",u,y+.59,2.25,.22,1.82,.65)
    bar("Vent bridge","bezel",4.96,y+1.37,2.24,2.37,.28,.66)
    box("Rear dust screen","well",4.7,y+.37,4.48,7.58,y+2.64,4.72)
    for u in (1.96,3.95):bar("Handle return","bronze",u,y+.82,.32,.5,1.02,1.78)
    bar("Copper grip","copper",1.96,y+.79,.07,2.49,.66,.52)
    for u in (7.67,8.33):bar("Drive activity LED","cyan",u,y+1.18,1.87,.42,.55,.16)

group("Crystal magazine")
box("Cartridge backplane","well",10.18,4.55,7.03,15.08,30.63,7.35)
aperture("Magazine window frame",(10.05,4.5,15.28,30.63),.28,.28,1.33,bevel=.13,taper=.17)
# Leave the inspection side of each cartridge open behind the narrow front frame.
box("Magazine inner wall","frame",10.05,4.52,1.32,10.40,30.62,7.09)
for h in (4.52,30.29):
    bar("Magazine crossmember","bezel",10.39,h,1.31,4.66,.31,5.78)
for u in (10.40,14.79):bar("Gunmetal glazing bead","nickel",u,4.87,.35,.16,25.30,.32)
for h in (4.83,30.12):bar("Glazing cross strip","nickel",10.46,h,.35,4.45,.20,.32)
def shard(label,base,offset):
    # Seven angular faces and offset points give each capsule a legible mineral silhouette.
    axis,depth=12.54,2.94
    outline=[(-1,-.35),(-.52,-1),( .38,-.96),(1,-.42),(.85,.52),(.12,1),(-.76,.7)]
    rings=[(1.05,.35,-.34),(2.65,1.37,-.22),(6.35,1.54,0),(8.15,1.04,.29)]
    verts=[(axis-.46,base+.22,depth+.13)]
    for height,r,dx in rings:
        verts.extend((axis+dx+x*r,base+height+.44*x,depth+z*1.14*r) for x,z in outline)
    verts.append((axis+.87,base+10.2,depth+.60))
    n=len(outline);faces=[];keys=[]
    for i in range(n):
        j=(i+1)%n;faces.append((0,1+j,1+i));keys.append("heart_royal")
        for row in range(3):
            a=1+row*n+i;b=1+row*n+j
            faces.extend(((a,b,b+n),(a,b+n,a+n)))
            # Dark side facets and a narrow lit ridge give the shard a consistent section.
            ridge=(i+offset)%n
            keys.extend((("ore_azure","ore_amethyst","heart_royal","heart_shadow","heart_shadow","heart_royal","ore_azure")[ridge],
                         ("heart_royal","ore_amethyst","ore_azure","heart_shadow","heart_royal","heart_shadow","heart_royal")[ridge]))
        faces.append((1+3*n+i,1+3*n+j,len(verts)-1))
        keys.append("heart_glint" if i==1 else "heart_royal" if i<4 else "heart_shadow")
    part(label,verts,faces,keys)
    def surface(u,h,side):
        hits=[]
        for ia,ib,ic in faces:
            a,b,c=(Vector(verts[k]) for k in (ia,ib,ic))
            ax,bx,cx=(point.z if side else point.x for point in (a,b,c))
            det=(bx-ax)*(c.y-a.y)-(b.y-a.y)*(cx-ax)
            if abs(det)<1e-6:continue
            v=((u-ax)*(c.y-a.y)-(h-a.y)*(cx-ax))/det
            w=((h-a.y)*(bx-ax)-(u-ax)*(b.y-a.y))/det
            if min(v,w,1-v-w)>=-1e-5:
                hit=a+v*(b-a)+w*(c-a)
                hits.append(hit.x if side else hit.z)
        return (max(hits) if side else min(hits)) if hits else None
    seen=set()
    def chip(col,row,side,branch=False,finish=None):
        if (col,row,side) in seen:return
        seen.add((col,row,side))
        u=(depth if side else axis)+col*.26
        h=base+2.46+row*.45
        corners=[(u,h),(u+.26,h),(u+.26,h+.45),(u,h+.45)]
        heights=[surface(x,y,side) for x,y in corners]
        if any(z is None for z in heights):return
        layers=[]
        for shift in (-.024,.034):
            layers.extend((z+shift,y,x) if side else (x,y,z-shift)
                          for (x,y),z in zip(corners,heights))
        tone=finish or "phase_arc_"+str((row//2+offset*3-int(branch))%8)
        part("Cleavage step" if finish else "Forked energy seam",layers,[(0,1,2,3),(4,7,6,5),(0,4,5,1),(1,5,6,2),(2,6,7,3),(3,7,4,0)],[tone]*6)
    for side in (False,True):
        cols=(-3,-3,-2,-2,-1,-1,-1,0,0,1,1,1,2,2,2)
        if side:cols=(1,1,1,0,0,-1,-1,-1,-2,-2,-2,-1,-1,0,0)
        for row,col in enumerate(cols):
            chip(col,row,side)
            if row and col!=cols[row-1]:chip(cols[row-1],row,side)
        for row in (7,8,9,10):
            chip(cols[6]+(row-6)//2*(-1 if not side else 1),row,side,True)
        # Short stepped faces catch the light along the crystal's cleavage planes.
        for col,row,run,finish in ((-3,3,3,"ore_amethyst"),(1,2,2,"heart_royal"),
                                   (-4,7,3,"ore_azure"),(2,5,3,"ore_amethyst"),
                                   (-3,11,2,"ore_amethyst"),(0,12,3,"ore_azure"),
                                   (3,9,2,"heart_shadow")):
            for k in range(run):
                chip(col+k//2,row+k,side,finish=finish)
    for u in (10.48,14.02):
        bar("Copper cartridge jaw","copper",u,base+4.12,depth-.92,.93,1.08,1.95)
        bar("Clamp release","bronze",u+.14,base+4.33,depth-1.08,.65,.64,.16)
        box("Contact standoff","bezel",u,base+3.77,depth+.85,u+.94,base+5.52,7.07)
shard("Lower Infinity Crystal",5.13,0);shard("Upper Infinity Crystal",18.12,1)

group("Service bay")
box("Faraday divider","well",7.1,4.5,7.55,7.52,30.4,14.6)
aperture("Service door reveal",(1.03,3.88,15.06,30.50),.47,.26,1.83,
         side=True,bevel=.19,taper=.32)
for d in (1.55,14.38):box("Inspection bead","nickel",15.61,4.42,d,15.78,29.94,d+.20)
for h in (4.39,29.78):bar("Inspection sill","nickel",15.61,h,1.75,.17,.20,12.63)
for h in (14.4,22.3):
    box("Board carrier","bezel",7.52,h,7.76,13.23,h+.44,14.19)
    box("Compute board","board",7.61,h+.44,7.98,13.17,h+.76,13.98)
    box("Board edge connector","bronze",13.13,h+.43,8.00,13.34,h+.76,13.97)
    # Seat the exposed end of the board against the service window on two card guides.
    bar("Card sled","lip",13.23,h,7.76,1.29,.44,6.43)
    bar("Copper latch","copper",14.52,h+.09,8.07,.11,.23,5.75)
    bar("Status board","board",13.34,h+.44,8.07,.87,1.28,5.75)
    for d in (8.29,11.13):
        bar("Service header","bezel",14.21,h+.51,d,.33,1.04,2.35)
        for pin in range(3):
            bar("Board contact","bronze",14.54,h+.72,d+.17+pin*.47,.12,.58,.24)
        bar("Link indicator","cyan",14.54,h+.86,d+1.73,.08,.34,.33)
    for u,d in ((12.02,8.52),(10.07,10.87),(8.67,12.53)):
        box("Heatsink base","board",u-.72,h+.76,d-.67,u+.66,h+1.26,d+.67)
        for dz in (-.57,-.10,.37):
            box("Heatsink fin","lip",u-.70,h+1.26,d+dz,u+.64,h+2.48,d+dz+.22)
            bar("Exposed fin edge","rim",u-.70,h+2.48,d+dz,1.34,.13,.22)
        bar("Board status","cyan",u+.59,h+.92,d-.30,.15,.26,.49)
    box("Card guide","bezel",7.5,h+.76,14.02,12.99,h+1.24,14.33)
for d in (13.11,13.77):
    box("Cable riser","frame",9.07,8.1,d,9.55,27.18,d+.40)
    for h in (10.2,17.3,25.4):
        box("Cable retaining strap","bronze",8.95,h,d-.1,9.66,h+.42,d+.48)
for h in (10.1,17.8,25.6):
    box("Side harness elbow","frame",9.45,h,13.21,12.75,h+.43,13.65)

aperture("Fan intake shroud",(6.14,5.2,13.97,12.95),.54,1.02,2.44,side=True,finish="lip",taper=.24)
box("Fan rear cover","well",12.27,5.43,6.35,12.73,12.72,13.76)
for d in (6.43,13.66):
    box("Fan mounting rail","bezel",7.48,5.48,d-.17,14.48,12.65,d+.17)
    for h in (5.60,12.49):
        box("Fan shroud fastener","bronze",14.98,h-.16,d-.16,15.09,h+.16,d+.16)
# Four pitched blades between the front shroud and the back cover.
for i in range(4):
    a=i*math.pi/2
    profile=[(.35,-.48),(2.30,-1.28),(2.59,-.45),(1.56,.62),(.57,.59)]
    coords=[]
    for thickness in (0,.21):
        for radial,lateral in profile:
            d=10.06+radial*math.cos(a)-lateral*math.sin(a)
            h=9.06+radial*math.sin(a)+lateral*math.cos(a)
            coords.append((13.43+.38*lateral+thickness,h,d))
    n=len(profile)
    blade_faces=[tuple(range(n)),tuple(range(n,2*n))]
    blade_faces.extend((k,(k+1)%n,(k+1)%n+n,k+n) for k in range(n))
    part("Pitched fan blade",coords,blade_faces,["bezel","rim"]+["frame"]*n)
box("Fan hub","bezel",12.72,8.27,9.27,14.1,9.85,10.85)
box("Fan hub cap","nickel",14.1,8.64,9.64,14.28,9.48,10.48)

group("Roof and rear service")
box("Roof access coaming","bezel",2.23,31.32,2.19,13.75,31.72,13.78)
box("Roof inspection plate","frame",4.86,31.72,5.04,11.14,31.89,11.08)
for u in (.36,14.55):
    bar("Crown runner","lip",u,31.34,1.62,1.09,.45,12.74)
for u in (2.54,12.54):
    bar("Hatch stiffener","lip",u,31.72,3.4,.92,.24,9.2)
for d in (2.63,12.62):
    bar("Hatch crossbar","lip",3.46,31.72,d,9.08,.26,.73)
aperture_height=31.89
for x,z,w,l in [(5.64,5.9,4.72,.37),(5.64,10.03,4.72,.37),(5.64,6.27,.37,3.76),(9.99,6.27,.37,3.76)]:
    bar("Roof lamp retainer","copper",x,aperture_height,z,w,.10,l)
box("Roof pilot light","cyan",6.87,aperture_height,7.06,9.13,32,9.28)
# Lower the crown to expose the shoulder of the raised access hatch.
for d in (.68,14.63):bar("Crown lip","lip",1.42,30.57,d,13.16,.48,.58)
for h in (4.9,6.3,7.7,9.1,10.5,11.9,13.3,14.7,16.1,17.5,18.9,20.3):
    box("Rear exhaust louver","bezel",2,h,15.34,12.2,h+.54,15.77)
for d in (2,6.3,10.6):box("Left stiffener","bezel",.18,4.5,d,.63,30.2,d+.48)

glass={"glass":(10.39,4.85,.57,14.96,30.26,.67),"side_glass":(15.39,4.44,1.59,15.50,29.93,14.51)}
group("Removable glazing")
for key,bounds in glass.items():box("Smoked crystal glass",key,*bounds)

def clip(points,plane,above):
    out=[]
    for a,b in zip(points[-1:]+points[:-1],points):
        sa=a[1]>=plane if above else a[1]<=plane
        sb=b[1]>=plane if above else b[1]<=plane
        if sa!=sb:
            t=(plane-a[1])/(b[1]-a[1]);out.append(a.lerp(b,t))
        if sb:out.append(b)
    return out

facets=[]
for col in groups.values():
    if col.name=="Removable glazing":continue
    for obj in col.objects:
        for f in obj.data.polygons:
            points=[obj.data.vertices[i].co for i in f.vertices]
            coords=[Vector((8+16*p.x,16*p.z,8-16*p.y)) for p in points]
            facets.append((obj.data.materials[f.material_index].name,coords))

def bake(name,base=None):
    exposed={}
    def coords(p):
        x,y,z=p
        return [round(x,4),round(y-base,4),round(z,4)] if base is not None else [round(4+x/2,4),round(y/2,4),round(4+z/2,4)]
    for key,poly in facets:
        cut=poly if base is None else clip(clip(poly,base,True),base+16,False)
        if len(cut)<3:continue
        pieces=[cut] if len(cut)<=4 else [[cut[0],cut[i],cut[i+1]] for i in range(1,len(cut)-1)]
        for part in pieces:
            if (part[1]-part[0]).cross(part[2]-part[0]).length<=1e-6:continue
            # Closed neighboring chips share a wall. Match after clipping and rounding
            # so the inventory bake and each placed half use their own final precision.
            vertices=[coords(v) for v in part]
            footprint=tuple(sorted(map(tuple,vertices)))
            wall=exposed.pop(footprint,None)
            if wall is None:
                exposed[footprint]=[key,vertices]
            else:
                previous=wall[1]
                assert previous[previous.index(vertices[0])-1]==vertices[1], "Overlapping outward faces"
    faces=list(exposed.values())
    elements=[]
    for key,(u,y,d,U,Y,D) in glass.items():
        a=y if base is None else max(y,base);b=Y if base is None else min(Y,base+16)
        if a>=b:continue
        # Both placed blocks sample one pane. A face across the internal cut would catch the light.
        top,bottom = 16*(Y-b)/(Y-y),16*(Y-a)/(Y-y)
        sides={face:{"texture":"#"+key,"uv":[0,top,16,bottom] if face in ("north","west")
                     else [16,top,0,bottom]} for face in ("east","west","south","north")}
        if a==y:sides["down"]={"texture":"#"+key,"uv":[0,0,16,16]}
        if b==Y:sides["up"]={"texture":"#"+key,"uv":[0,0,16,16]}
        elements.append({"from":coords((16-U,a,d)),"to":coords((16-u,b,D)),"faces":sides})
    textures={k:"hexagens:block/"+v for k,(v,_) in slots.items()}
    for key in glass:textures[key]={"sprite":textures[key],"force_translucent":True}
    data={"parent":"minecraft:block/block","fabric:type":"hexagens:machined","textures":{**textures,"particle":textures["frame"]},
          "elements":elements,"facets":faces}
    assert 0<len(faces)<4500
    (ASSETS/"models/block"/(name+".json")).write_text(json.dumps(data,separators=(",",":"))+"\n",encoding="utf-8")

for name,bottom in (("phase_rack_base",0),("phase_rack_top",16),("phase_rack",None)):bake(name,bottom)
for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type=="VIEW_3D":
            area.spaces.active.shading.color_type="MATERIAL"
            area.spaces.active.region_3d.view_location=(0,0,1)
            area.spaces.active.region_3d.view_distance=4.5
bpy.ops.wm.save_as_mainfile(filepath=str(ART/"phase_rack.blend"),compress=True)
print("Phase Rack:",len(bpy.context.scene.objects),"closed parts;",len(facets),"surface facets.")
