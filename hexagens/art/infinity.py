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
    "carbon": (9,9,10), "wrap": (15,15,16), "gunmetal": (19,19,19),
    "steel": (29,29,31), "blade": (33,24,42), "ground": (87,75,102),
    "edge": (192,181,212), "copper": (162,90,55), "brass": (207,148,62),
    "gold": (247,195,106), "blue": (59,78,171), "violet": (138,75,221),
    "phase_edge": (223,204,255),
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
    for x in (19,27):
        box(x,y-2,x+2,y+2,7,"steel")
        box(x,y,x+2,y+1,8,"brass")
    box(21,y-4,27,y-3,7,"copper")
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
            half([(5,36),(11,35),(16,32),(10,34),(5,35)],6,"borer_azure")
        head(35)
    elif kind=="axe":
        prism([(23,38),(19,40),(13,45),(9,41),(5,34),(5,27),(9,21),(12,23),(12,26),(18,28),(22,32)],5,"ground")
        prism([(22,37),(18,38),(13,42),(10,37),(8,31),(10,25),(14,28),(19,30),(22,33)],6,"blade")
        prism([(13,45),(9,41),(5,34),(5,27),(9,21),(7,28),(8,35),(11,41)],5.5,"edge")
        box(27,31,32,36,4,"steel")
        box(31,31,33,36,5,"brass")
        prism([(20,36),(14,39),(11,35),(10,29),(13,34),(15,37),(20,35)],7,"blue")
        prism([(14,39),(11,35),(10,29),(12,34),(15,38)],7,"borer_azure")
        head(34)
    elif kind=="shovel":
        prism([(24,47),(29,43),(33,38),(34,30),(31,27),(17,27),(14,30),(15,38),(20,43)],4,"ground")
        prism([(24,45),(30,39),(31,37),(31,30),(17,30),(17,37)],5,"blade")
        prism([(24,45),(24,31),(19,30),(18,36)],5.6,"steel")
        prism([(24,47),(29,43),(33,38),(29,41),(24,45),(17,38)],5,"edge")
        prism([(23,29),(23,39),(24,43),(25,39),(25,29)],7,"blue")
        box(23,32,25,36,8,"borer_azure")
        head(27)
    elif kind=="hoe":
        prism([(24,40),(13,40),(7,36),(7,28),(10,30),(11,34),(16,35),(24,35)],4,"ground")
        prism([(23,38),(14,38),(9,35),(9,30),(11,34),(16,35),(24,35)],5,"blade")
        prism([(7,28),(7,36),(13,40),(16,40),(9,35)],5,"edge")
        prism([(20,38),(13,37),(10,34),(14,36),(20,37)],6,"borer_azure")
        head(36)


def counter(mode):
    grip(11,36)
    # Forged opposite jaws are retained in every arrangement.
    prism([(23,42),(15,43),(8,42),(2,39),(11,40),(17,40),(23,38)],4,"blade")
    prism([(23,42),(15,43),(8,42),(2,39),(9,41),(16,42)],4.8,"phase_edge" if mode=="pickaxe" else "ground")
    prism([(24,41),(31,39),(34,42),(39,40),(39,33),(35,26),(31,29),(32,35),(27,36)],4.6,"ground")
    prism([(26,40),(32,38),(35,40),(37,39),(37,34),(34,29),(33,30),(34,36),(28,37)],5,"blade")
    prism([(39,40),(39,33),(35,26),(32,28),(35,29),(38,34)],5.3,"phase_edge" if mode=="axe" else "ground")
    box(21,37,27,42,7,"copper")
    box(22.5,38.5,25.5,41.5,8,"brass")
    box(23,39,25,41,9,"carbon")
    # Two insulated leads follow the jaws even when their cutting edge is idle.
    prism([(9,41),(16,41),(22,39),(22,38),(16,40)],6,"cyan" if mode=="pickaxe" else "blue")
    prism([(26,39),(32,37),(35,39),(35,36),(32,36),(26,38)],6,"cyan" if mode=="axe" else "blue")
    if mode=="hoe":
        prism([(21,11),(25,12),(26,9),(32,8),(36,4),(35,2),(30,5),(24,5),(21,8)],5,"ground")
        prism([(24,9),(31,8),(35,4),(31,6),(25,6)],6,"phase_edge")
    else:
        prism([(22,15),(26,15),(30,11),(29,7),(24,1),(19,6),(18,10)],4,"ground")
        prism([(22,14),(26,14),(28,11),(27,7),(24,3),(20,7),(20,10)],5,"blade")
        prism([(24,1),(19,6),(18,10),(20,12),(20,7),(24,3),(29,8)],5.3,"phase_edge" if mode=="shovel" else "ground")
        box(22,10,26,15,6,"copper")
    for y in [21,28,34]:
        box(21,y,27,y+1.5,5.5,"brass")
    box(21,21.5,27,28,5,"copper")
    box(22,22.5,26,27.5,6,"carbon")
    gem(24,25,1.9,2.8)
    box(22,21.4,26,22.4,6,"cyan")


def sword(lit):
    grip(3,16)
    box(21.5,2,26.5,5,5,"brass")
    gem(24,3,1.4,1.6)
    # The vanilla sword spans the diagonal of its item model. Extend only the blade
    # from the guard and keep the grip, pommel and crossguard on their original grid.
    def blade(points, width, finish):
        prism([(x,16+(y-16)*1.68) for x,y in points],width,finish)
    blade([(20,16),(19,25),(20,29),(19,31),(20,39),(24,47),(28,39),(29,31),(28,28),(29,24),(28,16)],4,"ground")
    blade([(21,17),(21,25),(22,29),(21,32),(22,39),(24,45),(26,39),(27,32),(26,28),(27,24),(27,17)],5,"blade")
    blade([(22,18),(22,26),(23,29),(22,32),(24,43),(26,32),(25,29),(26,26),(26,18)],6,"carbon")
    blade([(23,18),(23,27),(24,29),(23,33),(24,43),(25,34),(25,29),(24.5,27),(25,18)],7,"violet" if lit else "blue")
    if lit:
        for y in (21,26,33,37):
            blade([(23,y),(24,y+2),(25,y+1),(24,y-1)],8,"cyan")
        for sign in (-1,1):
            blade([(24+sign*x,y) for x,y in ((4,18),(4,29),(3,38),(1,43),(2,37),(3,25),(3,18))],6,"borer_azure")
    blade([(20,39),(24,47),(28,39),(24,44)],5,"borer_ice" if lit else "edge")
    prism([(15,16),(17,17),(22,16),(24,18),(26,16),(31,17),(33,15),(32,13),(26,14),(24,13),(20,14),(16,13)],5.6,"copper")
    for x in (15,30):
        box(x,13,x+3,17,6,"brass")
        box(x+1,14,x+2,16,7,"carbon")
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
        limb([(10,8),(11,6),(14,6),(16,8),(15,11),(12,12),(10,10)],6,"steel")
        limb([(11,8),(12,7),(14,7),(15,9),(13,11),(11,10)],7,"copper")
        limb([(12,8),(14,8),(14,10),(12,10)],8,"cyan" if draw else "blue")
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
    prism([(14,22),(21,22),(24,24),(20,23),(14,23)],18,"cyan")
    for y in (17,30):
        box(13,y,35,y+1,14,"steel")
        for x in (10,36): box(x,y,x+2,y+1,15,"brass")
    for x in (29,31,33,35):box(x,22,x+1,26,15,"cyan")


def export(name, angle=0, center_y=24):
    theta=math.radians(angle)
    rotated=[([(24+(x-24)*math.cos(theta)+(y-center_y)*math.sin(theta),
                24-(x-24)*math.sin(theta)+(y-center_y)*math.cos(theta),24+z) for x,y,z in verts],faces) for verts,faces in parts]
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


def bake_finishes():
    for name,color in PALETTE.items():
        def finish(x,y):
            # Small satin variation on the black casings; the powered channels keep their contrast.
            spread=2 if name in ("carbon","wrap","gunmetal","steel") else 5
            delta=((x*13+y*7+x*y*3)%(2*spread+1))-spread
            return (*[min(255,max(0,c+delta)) for c in color],255)
        png(ASSETS/"textures/item/infinitum"/(name+".png"),48,48,finish)


def display_color(color):
    def linear(c):
        v=c/255
        return v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4
    return (*map(linear,color),1)


if __name__=="__main__":
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bake_finishes()
    for name,color in PALETTE.items():
        mat=bpy.data.materials.new(name)
        mat.diffuse_color=display_color(color)
    for kind in ("pickaxe","axe","shovel","hoe"):
        ordinary(kind)
        export("infinity_"+kind,20)
        counter(kind)
        export("counterweight"+("" if kind=="pickaxe" else "_"+kind),22)
    for lit in (False,True):
        sword(lit)
        export("infinity_sword"+("_lit" if lit else ""),45,center_y=34.5)
    for draw in range(4):
        bow(draw)
        export("infinity_bow"+("_pulling_"+str(draw-1) if draw else ""))
    battery()
    export("infinity_battery")
    bpy.context.preferences.filepaths.save_version=0
    bpy.ops.wm.save_as_mainfile(filepath=str(ART/"infinity.blend"),compress=True)
