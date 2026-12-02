"""Build the Void workshop hand tools on the 48-texel grid with Blender's mesh baker.

Run Blender in background mode with --python hexagens/art/infinity.py from the repository.
Coordinates below are in face texels, with the shaft vertical and the cutting edge above it.
"""
import json
import math
import struct
import sys
import zlib
from pathlib import Path

import bpy

ART = Path(__file__).resolve().parent
sys.path.insert(0, str(ART))
from pixelgrid import bake, indexed

ASSETS = ART.parent / "resources/assets/hexagens"
PALETTE = {
    "carbon": (36,32,46), "wrap": (61,54,67), "gunmetal": (67,67,88),
    "steel": (103,101,133), "blade": (72,60,105), "ground": (138,125,173),
    "edge": (192,181,212), "copper": (162,90,55), "brass": (207,148,62),
    "gold": (247,195,106), "blue": (59,78,171), "violet": (138,75,221),
    "borer_azure": (67,155,244), "cyan": (88,232,244), "borer_ice": (168,237,255),
}
parts=[]


def write_json(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj,separators=(",",":"))+"\n")


def png(path, w, h, pixel):
    def chunk(name, data):
        return struct.pack(">I",len(data))+name+data+struct.pack(">I",zlib.crc32(name+data))
    path.parent.mkdir(parents=True,exist_ok=True)
    rows=b"".join(b"\0"+bytes(c for x in range(w) for c in pixel(x,y)) for y in range(h))
    path.write_bytes(b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">2I5B",w,h,8,6,0,0,0))+
                     chunk(b"IDAT",zlib.compress(rows,9))+chunk(b"IEND",b""))


def prism(points, width, finish):
    # All pieces are closed around the shared center plane. The baker discards internal faces.
    count=len(points)
    vertices=[(x,y,z) for z in (-width/2,width/2) for x,y in points]
    faces=[(list(range(count))[::-1],finish),(list(range(count,2*count)),finish)]
    for i in range(count):
        j=(i+1)%count
        faces.append(([i,j,count+j,count+i],finish))
    parts.append((vertices,faces))


def box(x1,y1,x2,y2,width,finish):
    prism([(x1,y1),(x2,y1),(x2,y2),(x1,y2)],width,finish)


def gem(x,y,w,h):
    prism([(x-w,y),(x-w/2,y+h*.55),(x,y+h),(x+w,y+.5),(x+w/2,y-h*.65),(x,y-h)],7,"blue")
    prism([(x-w+.5,y),(x,y+h),(x+.5,y+.2),(x,y-h)],8,"violet")
    prism([(x,y+h),(x+w,y+.5),(x+.5,y+.2)],8,"borer_azure")


def grip(lo, hi):
    box(22.4,lo,25.6,hi,3.3,"carbon")
    for y in range(math.ceil(lo+1),int(hi-1),3):
        prism([(22.3,y),(25.6,y+.6),(25.6,y+2),(22.3,y+1.5)],3.9,"wrap")
    for y in [lo,hi-2]:
        box(21.7,y,26.3,y+2,4.8,"copper")
        box(21.7,y+1.3,26.3,y+2,5,"brass")


def head(y):
    prism([(19,y-2),(20,y-4),(27,y-4),(29,y-1),(28,y+3),(26,y+4),(21,y+4),(19,y+2)],6,"gunmetal")
    box(21,y-2,27,y+1,7,"carbon")
    box(22,y-1,26,y,8,"cyan")
    gem(24,y+4,1.7,2.2)


def ordinary(kind):
    grip(3,32)
    box(21,2,27,5,5.5,"steel")
    gem(24,3.7,1.2,1.5)
    if kind=="pickaxe":
        for sign in (-1,1):
            def half(points,width,material):
                prism([(24+sign*x,y) for x,y in points],width,material)
            half([(0,39),(6,40),(13,38),(18,34),(21,25),(17,29),(11,32),(5,34),(0,33)],4,"blade")
            half([(3,38),(7,40),(13,38),(18,34),(20,28),(16,33),(11,36)],4.5,"ground")
            half([(5,39),(7,40),(13,38),(17,35),(12,37)],5,"edge")
            half([(4,35),(10,35),(16,32),(19,28),(15,30),(9,33),(4,33)],5,"blue")
        head(35)
    elif kind=="axe":
        prism([(23,38),(19,40),(13,45),(9,41),(5,34),(5,27),(9,21),(12,23),(12,26),(18,28),(22,32)],5,"ground")
        prism([(22,37),(18,38),(13,42),(10,37),(8,31),(10,25),(14,28),(19,30),(22,33)],6,"blade")
        prism([(13,45),(9,41),(5,34),(5,27),(9,21),(7,28),(8,35),(11,41)],5.5,"edge")
        box(27,31,32,36,4,"steel")
        head(34)
    elif kind=="shovel":
        prism([(24,47),(29,43),(33,38),(34,30),(31,27),(17,27),(14,30),(15,38),(20,43)],4,"ground")
        prism([(24,45),(30,39),(31,37),(31,30),(17,30),(17,37)],5,"blade")
        prism([(24,45),(24,31),(19,30),(18,36)],5.6,"steel")
        prism([(24,47),(29,43),(33,38),(29,41),(24,45),(17,38)],5,"edge")
        head(27)
    elif kind=="hoe":
        prism([(24,40),(13,40),(7,36),(7,28),(10,30),(11,34),(16,35),(24,35)],4,"ground")
        prism([(23,38),(14,38),(9,35),(9,30),(11,34),(16,35),(24,35)],5,"blade")
        prism([(7,28),(7,36),(13,40),(16,40),(9,35)],5,"edge")
        head(36)


def counter(mode):
    # Every cartridge seats in the same upper socket. The grip and phase cell stay put.
    grip(4,30)
    prism([(20,6),(21,2),(27,2),(28,6),(26,8),(22,8)],6,"gunmetal")
    box(21,3,27,5,7,"brass")
    prism([(20,19),(20,24),(22,27),(26,27),(28,24),(28,19),(26,17),(22,17)],7,"copper")
    box(21,19,27,25,8,"carbon")
    gem(24,22,2,3)
    box(22,18,26,19,8,"cyan")
    if mode=="pickaxe":
        prism([(3,28),(6,35),(13,41),(22,43),(31,42),(40,37),(45,29),(36,34),(29,36),(19,37),(11,34)],5,"ground")
        prism([(5,31),(12,38),(21,41),(30,40),(39,36),(43,31),(33,35),(23,37),(14,36)],6,"blade")
        prism([(4,29),(9,36),(15,39),(21,40),(16,37),(10,35)],7,"borer_azure")
    elif mode=="axe":
        prism([(6,36),(11,42),(18,46),(16,40),(21,37),(29,35),(32,33),(28,30),(21,32),(16,30),(14,25),(10,23),(6,26),(4,31)],5,"edge")
        prism([(7,35),(12,40),(16,42),(14,38),(22,35),(27,34),(25,32),(18,33),(14,30),(12,26),(9,26),(7,30)],6,"blade")
        prism([(8,36),(13,39),(12,36),(10,33),(11,29),(9,28),(8,31)],7,"borer_azure")
    elif mode=="shovel":
        prism([(24,47),(31,43),(35,38),(35,33),(31,29),(17,29),(13,33),(13,38),(17,43)],5,"edge")
        prism([(24,45),(30,41),(33,37),(33,34),(30,32),(18,32),(15,34),(15,37),(18,41)],6,"blade")
        prism([(24,45),(25,42),(25,33),(22,33),(23,40)],7,"borer_azure")
    else:
        # Two exposed tines leave a clear gap, even in a hotbar slot.
        prism([(7,26),(7,38),(11,42),(20,42),(26,39),(26,34),(21,34),(18,37),(11,37)],5,"ground")
        prism([(14,29),(14,38),(17,40),(22,39),(22,36),(17,36)],4,"edge")
        prism([(8,31),(8,38),(12,40),(19,40),(21,38),(12,38)],6,"borer_azure")
    prism([(19,29),(20,34),(23,38),(26,38),(29,34),(29,30),(27,28),(21,28)],7,"gunmetal")
    box(20,29,28,31,8,"brass")
    box(22,32,26,35,8,"carbon")
    box(23,33,25,35,9,"cyan")


def sword(lit):
    grip(3,16)
    box(21.5,2,26.5,5,5,"brass")
    gem(24,3,1.4,1.6)
    prism([(20,16),(19,25),(20,29),(19,31),(20,39),(24,47),(28,39),(29,31),(28,28),(29,24),(28,16)],4,"ground")
    prism([(21,17),(21,25),(22,29),(21,32),(22,39),(24,45),(26,39),(27,32),(26,28),(27,24),(27,17)],5,"blade")
    prism([(23.4,18),(23,28),(24,30),(23.7,38),(24.3,43),(25,34),(25,29),(24.5,27),(25,18)],5.6,"violet" if lit else "blue")
    prism([(20,39),(24,47),(28,39),(24,44)],5,"borer_ice" if lit else "edge")
    prism([(15,16),(17,17),(22,16),(24,18),(26,16),(31,17),(33,15),(32,13),(26,14),(24,13),(20,14),(16,13)],5.6,"copper")
    for x in (15,30): box(x,13,x+3,17,6,"brass")
    box(21.5,14,26.5,18,7,"brass")
    gem(24,16,1.5,2)
    box(22,18,26,19,6,"cyan")


def bow(draw):
    flex=draw*.85
    for s in (-1,1):
        def limb(points,width,material):
            prism([(x+(abs(y)*flex/20),24+s*y) for x,y in points],width,material)
        limb([(15,3),(11,5),(11,11),(15,12),(16,16),(19,17),(23,21),(29,23),(26,19),(22,17),(20,13),(17,12),(16,8),(14,7),(18,5)],4.5,"ground")
        limb([(15,4),(12,6),(12,10),(16,11),(18,15),(20,15),(24,20),(28,22),(25,19),(22,17),(20,13),(17,12),(16,8),(14,7),(17,5)],5,"blade")
        # Laminated spring and copper bus meet at the insulated nock.
        limb([(10,6),(9,9),(11,14),(15,16),(19,19),(24,22),(26,22),(21,18),(17,14),(13,12),(12,8)],4,"carbon")
        limb([(11,7),(10,9),(12,13),(16,15),(18,16),(15,13),(13,12)],5,"copper")
        limb([(20,17),(22,18),(26,21),(28,21),(28,22),(25,22)],5,"edge")
        limb([(26,20),(30,20),(32,22),(30,24),(27,24),(25,22)],6,"brass")
        limb([(27,21),(30,21),(30,23),(27,23)],7,"blue" if not draw else "borer_ice")
        limb([(29,22),(30,22),(30+draw*3-flex,0),(29+draw*3-flex,0)],1,"blue" if not draw else "cyan")
        if draw:
            limb([(15,9),(16,11),(18,12),(18,14),(16,13),(15,12)],6,"borer_azure" if draw<3 else "cyan")
        if draw>=2:
            limb([(19,15),(21,16),(22,18),(25,19),(26,21),(22,19),(20,17)],6,"borer_ice")
    box(14,19,17,29,5,"wrap")
    for y in (19,27):box(13.5,y,18,y+1.5,5,"copper")
    gem(16,24,1.5,2.8)


def battery():
    prism([(6,16),(9,13),(38,13),(42,17),(42,31),(39,35),(10,35),(6,31)],12,"steel")
    prism([(9,17),(12,15),(37,15),(39,17),(39,31),(36,33),(12,33),(9,30)],13,"gunmetal")
    for x in (11,32):
        box(x,13,x+3,16,15,"copper")
        box(x,32,x+3,35,15,"brass")
    box(13,32,31,34,12,"copper")
    box(11,19,36,29,14,"carbon")
    prism([(13,21),(15,20),(24,20),(27,23),(25,27),(16,27),(13,25)],15,"blue")
    prism([(13,21),(22,21),(26,24),(24,26),(16,25),(13,24)],16,"violet")
    prism([(22,21),(26,24),(24,26),(21,25)],17,"borer_azure")
    for x in (29,31,33,35):box(x,22,x+1,26,15,"cyan")


def export(name, angle=0):
    theta=math.radians(angle)
    rotated=[([(24+(x-24)*math.cos(theta)+(y-24)*math.sin(theta),
                24-(x-24)*math.sin(theta)+(y-24)*math.cos(theta),24+z) for x,y,z in verts],faces) for verts,faces in parts]
    facets=bake(rotated,step=1)
    assert facets and all(0<=v<=48 for _,f in facets for p in f for v in p),name
    used=sorted({c for c,_ in facets})
    facets=[[c,[[round(a/3,5) for a in p] for p in f]] for c,f in facets]
    transforms={"gui":{"rotation":[12,-14,0],"scale":[1.02,1.02,1.02]},
                "ground":{"scale":[.5,.5,.5],"translation":[0,2,0]},
                "fixed":{"rotation":[0,180,0],"scale":[.9,.9,.9]}}
    if name.startswith("infinity_bow"):
        transforms.update({"thirdperson_righthand":{"rotation":[-80,260,-40],"translation":[-1,-2,2.5],"scale":[.9,.9,.9]},
                           "thirdperson_lefthand":{"rotation":[-80,-280,40],"translation":[-1,-2,2.5],"scale":[.9,.9,.9]},
                           "firstperson_righthand":{"rotation":[0,-90,25],"translation":[1.13,3.2,1.13],"scale":[.8,.8,.8]},
                           "firstperson_lefthand":{"rotation":[0,90,-25],"translation":[1.13,3.2,1.13],"scale":[.8,.8,.8]}})
    model={"parent":"minecraft:item/handheld","fabric:type":"hexagens:machined","ambientocclusion":False,
           "textures":{**{c:"hexagens:item/infinitum/"+c for c in used},"particle":"hexagens:item/infinitum/steel"},
           "display":transforms,"facets":facets}
    write_json(ASSETS/"models/item"/(name+".json"),model)
    if name=="infinity_battery":
        # The face socket lies at x=8 on the north apron. The fitted cell projects toward the viewer.
        def socket(v):
            x,y,z=v
            return [round(8+(x-8)*.24,5),round(1.15+(y-8)*.23,5),round(.15+(z-8)*.4,5)]
        finishes={"carbon":"pad_socket","gunmetal":"pad_cast","steel":"pad_edge","brass":"pad_brass","copper":"pad_copper",
                  "blue":"borer_azure","violet":"borer_crystal","borer_azure":"borer_azure","cyan":"pad_lamp"}
        write_json(ASSETS/"models/block/docked_battery.json",
                   {**model,"parent":"minecraft:block/block","display":{},
                    "textures":{**{k:"hexagens:block/"+finishes[k] for k in used},"particle":"hexagens:block/pad_cast"},
                    "facets":[[c,[socket(v) for v in face]] for c,face in facets]})
    # Keep the Blender master readable as individual selectable assemblies.
    verts,faces=indexed(facets)
    mesh=bpy.data.meshes.new(name)
    mesh.from_pydata(verts,[],[ids for c,ids in faces])
    for c in used:mesh.materials.append(bpy.data.materials[c])
    for poly,(c,_) in zip(mesh.polygons,faces):poly.material_index=used.index(c)
    obj=bpy.data.objects.new(name,mesh)
    bpy.context.scene.collection.objects.link(obj)
    obj.location=(len(bpy.data.objects)%5*19,len(bpy.data.objects)//5*19,0)
    parts.clear()


if __name__=="__main__":
    bpy.ops.wm.read_factory_settings(use_empty=True)
    for name,color in PALETTE.items():
        mat=bpy.data.materials.new(name)
        mat.diffuse_color=(*[v/255 for v in color],1)
        def finish(x,y):
            delta=((x*13+y*7+x*y*3)%11)-5
            return (*[min(255,max(0,c+delta)) for c in color],255)
        png(ASSETS/"textures/item/infinitum"/(name+".png"),48,48,finish)
    for kind in ("pickaxe","axe","shovel","hoe"):
        ordinary(kind)
        export("infinity_"+kind,20)
        counter(kind)
        export("counterweight"+("" if kind=="pickaxe" else "_"+kind),20)
    for lit in (False,True):
        sword(lit)
        export("infinity_sword"+("_lit" if lit else ""),27)
    for draw in range(4):
        bow(draw)
        export("infinity_bow"+("_pulling_"+str(draw-1) if draw else ""))
    battery()
    export("infinity_battery")
    bpy.context.preferences.filepaths.save_version=0
    bpy.ops.wm.save_as_mainfile(filepath=str(ART/"infinity.blend"),compress=True)
