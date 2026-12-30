"""Bake the Gap Rail collar from its closed Blender castings into seven rail-side blocks."""
from pathlib import Path
import json
import math
import bpy
import bmesh
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "hexagens/resources/assets/hexagens"
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.context.preferences.filepaths.save_version = 0
PALETTE = dict(pad_lower="292a34", pad_cast="41414b", pad_edge="67646d", pad_socket="191921",
               pad_gasket="211f27", pad_brass="c39149", pad_copper="ae6944", pad_highlight="e5bc77", pad_lamp="46f0f4")
mats = {}
for key, color in PALETTE.items():
    mat = bpy.data.materials.new(key)
    mat.diffuse_color = tuple(((c/255+.055)/1.055)**2.4 for c in bytes.fromhex(color))+(1,)
    mats[key] = mat

facets = []
def casting(label, outline, front, back, finish, bevel=.35):
    """Chamfer the silhouette and both shoulders of a discrete casting. Coordinates are Minecraft pixels."""
    cx = sum(x for x,y in outline)/len(outline)
    cy = sum(y for x,y in outline)/len(outline)
    sx = max(x for x,y in outline)-min(x for x,y in outline)
    sy = max(y for x,y in outline)-min(y for x,y in outline)
    rings = [[(cx+(x-cx)*(1-2*inset/sx), cy+(y-cy)*(1-2*inset/sy), z)
              for x,y in outline] for inset,z in [(bevel,front),(0,front+bevel),(0,back-bevel),(bevel,back)]]
    n=len(outline)
    faces=[tuple(range(n)),tuple(range(3*n,4*n))]
    keys=[finish,finish]
    for i in range(3):
        for j in range(n):
            k=(j+1)%n
            faces.append((i*n+j,i*n+k,(i+1)*n+k,(i+1)*n+j))
            keys.append(({"pad_cast":"pad_edge","pad_lower":"pad_cast","pad_copper":"pad_brass"}.get(finish,finish)) if i!=1 else finish)
    mesh=bpy.data.meshes.new(label)
    mesh.from_pydata([((x-24)/16,(8-z)/16,y/16) for ring in rings for x,y,z in ring],[],faces)
    for key in dict.fromkeys(keys): mesh.materials.append(mats[key])
    for poly,key in zip(mesh.polygons,keys): poly.material_index=mesh.materials.find(key)
    bm=bmesh.new()
    bm.from_mesh(mesh)
    bmesh.ops.recalc_face_normals(bm,faces=list(bm.faces))
    assert all(e.is_manifold for e in bm.edges) and bm.calc_volume(signed=True)>0, label
    bmesh.ops.triangulate(bm,faces=[f for f in bm.faces if len(f.verts)>4])
    bm.to_mesh(mesh)
    bm.free()
    obj=bpy.data.objects.new(label,mesh)
    bpy.context.collection.objects.link(obj)
    for poly in mesh.polygons:
        points=[]
        for i in poly.vertices:
            x,z,y=mesh.vertices[i].co
            points.append((24+16*x,16*y,8-16*z))
        facets.append((mesh.materials[poly.material_index].name,points))

def rect(x,y,w,h):
    return [(x-w/2,y-h/2),(x+w/2,y-h/2),(x+w/2,y+h/2),(x-w/2,y+h/2)]

def girder(label,a,b,width,z0,z1,mat,bevel=.35):
    dx,dy=b[0]-a[0],b[1]-a[1]
    scale=width/(2*math.hypot(dx,dy))
    u,v=-dy*scale,dx*scale
    casting(label,[(a[0]+u,a[1]+v),(b[0]+u,b[1]+v),(b[0]-u,b[1]-v),(a[0]-u,a[1]-v)],z0,z1,mat,bevel)

for flank in (0,1):
    def pair(x,y): return (48-x if flank else x,y)
    def run(name,a,b,w,z0,z1,mat,bevel=.35): girder(name,pair(*a),pair(*b),w,z0,z1,mat,bevel)
    def slab(name,x,y,w,h,z0,z1,mat,bevel=.35): casting(name,rect(*pair(x,y),w,h),z0,z1,mat,bevel)
    slab("Cast pedestal",8,2.25,15.5,4.5,1,15,"pad_lower",.7)
    slab("Heel shoe",5.3,4.8,8.8,2,2,14,"pad_cast")
    run("Stator post",(5,4.7),(5,32.4),6.9,3,13,"pad_lower",.65)
    run("Diagonal yoke",(4.95,31.4),(16.3,42.75),7.1,3,13,"pad_lower",.75)
    run("Crown cheek",(15.2,42.4),(19.5,42.4),7.3,2.8,13.2,"pad_cast",.5)
    for y in (9,27,33):
        slab("Keeper plate",5,y,6.2,4.2,2.4,13.6,"pad_cast")
    for y in (15.0,17.5,20,22.5):
        slab("Copper coil turn",5,y,8.15,2.05,2.25,13.75,"pad_copper",.32)
    for x in (2.1,7.9):
        slab("Winding restraint",x,18.75,1.16,10.35,1.86,14.14,"pad_lower",.17)
        for y in (14.1,23.4):
            slab("Lock tab",x,y,1.55,1.12,1.55,14.45,"pad_edge",.16)
    for y in (12,25.5):
        slab("Induction window",5,y,3.15,1.1,2,14,"pad_socket",.13)
        slab("Flux line",5,y,2.42,.54,1.86,14.14,"pad_lamp",.09)
    run("Field guide",(9.1,6),(9.1,30.3),1.4,4.5,11.5,"pad_socket")
    run("Upper field guide",(9,30),(18.25,39.25),1.65,4.5,11.5,"pad_socket")
    run("Toe return",(9,6.5),(13,2.5),2,4.5,11.5,"pad_cast")
    for a,b in [((9.52,6.9),(9.52,11.8)),((9.52,13.4),(9.52,18.8)),((9.52,20.4),(9.52,26)),
                ((9.52,27.6),(9.52,30)),((10,30.4),(13,33.4)),((14,34.4),(17.5,37.9)),
                ((10,5.7),(12.6,3.1))]:
        run("Ceramic cyan emitter",a,b,1,6.5,9.5,"pad_lamp",.16)
    for x,y in [(3.8,2.2),(5,9),(5,27),(5,33),(11.2,37.6),(17,42.8)]:
        slab("Service lug",x,y,2.45,2.45,1.95,14.05,"pad_edge",.3)
        slab("Inset screw",x,y,1,1,1.7,14.3,"pad_lower",.12)
    slab("Power inlet case",11,2.25,4.5,3.25,.8,15.2,"pad_copper")
    slab("Power inlet socket",11,2.25,2.3,1.55,.55,15.45,"pad_socket",.2)
    slab("Live contact",11,2.25,1.05,.65,.37,15.63,"pad_lamp",.12)
casting("Crown mandrel",rect(24,42.5,12.4,6.1),3,13,"pad_lower")
for i in range(5): casting("Crown copper winding",rect(19.6+2.2*i,42.5,1.85,7),2.4,13.6,"pad_copper")
for x in (21,27): casting("Crown emitter",rect(x,38.75,4.9,.9),4.5,11.5,"pad_lamp",.16)

def clip(poly,axis,bound,sign):
    out=[]
    for a,b in zip(poly[-1:]+poly[:-1],poly):
        da,db=(a[axis]-bound)*sign,(b[axis]-bound)*sign
        if (da>=0)!=(db>=0):
            t=da/(da-db)
            out.append(tuple(p+(q-p)*t for p,q in zip(a,b)))
        if db>=0: out.append(b)
    return out

def emit(name,faces):
    data={"parent":"minecraft:block/block","fabric:type":"hexagens:machined","textures":{
          **{k:"hexagens:block/"+k for k in mats},"particle":"hexagens:block/pad_cast"},"facets":faces}
    (ASSETS/("models/block/"+name+".json")).write_text(json.dumps(data,separators=(",",":"))+"\n",encoding="utf-8")

for i,(col,row) in enumerate([(0,0),(2,0),(0,1),(2,1),(0,2),(1,2),(2,2)]):
    out=[]
    for key,poly in facets:
        for axis,base in [(0,16*col),(1,16*row)]:
            poly=clip(clip(poly,axis,base,1),axis,base+16,-1)
        points=[]
        for x,y,z in poly:
            p=[round(x-16*col,3),round(y-16*row,3),round(z,3)]
            if p not in points: points.append(p)
        # A clipped convex quad still fits a Minecraft quad. Only split when
        # clipping adds corners, or collapses an edge to a sliver.
        if len(points)==4:
            a,b,c,d=map(Vector,points)
            if min((b-a).cross(c-a).length,(c-a).cross(d-a).length)>1e-5:
                out.append([key,points])
                continue
        for j in range(1,len(points)-1):
            tri=[points[0],points[j],points[j+1]]
            a,b,c=map(Vector,tri)
            if (b-a).cross(c-a).length>1e-5: out.append([key,tri])
    assert out
    emit("gap_rail_"+str(i),out)
emit("gap_rail",[[k,[[round(x/3,3),round(y/3,3),round(8+(z-8)/3,3)] for x,y,z in poly]] for k,poly in facets])

# The scan renderer clips this hollow shell as it reconstructs the cart. Keep
# the centre clear for its actual cargo, including passengers and chest lids.
parts = []
def cart_part(lo, hi, metal):
    part = {"from":lo, "to":hi,
            "faces":{side:{"texture":"#"+metal} for side in ("up","down","north","south","east","west")}}
    if metal=="pad_lamp":
        part.update(light_emission=15, shade=False)
    parts.append(part)

cart_part([1,1,0],[15,2.5,16],"pad_lower")
cart_part([1,2.5,0],[15,3,16],"pad_socket")
for x in (1,13.5):
    outside = x==1
    cart_part([x,3,0],[x+1.5,7,16],"pad_cast")
    cart_part([x-.25,7,0],[x+1.75,8,16],"pad_edge")
    for z in (2,12):
        cart_part([x-.5,3.5,z],[x+2,7,z+1.5],"pad_copper")
        bolt = x-.75 if outside else x+2
        cart_part([bolt,5,z+.25],[bolt+.25,6,z+1.25],"pad_brass")
        axle = 1.5 if outside else 12.5
        cart_part([axle,0,z-.75],[axle+2,1,z+2.25],"pad_socket")
    bezel = x-.25 if outside else x+1.5
    cart_part([bezel,4,4.5],[bezel+.25,6.5,11.5],"pad_lower")
    light = bezel-.25 if outside else bezel+.25
    for z in (5.5,7.5,9.5):
        cart_part([light,4.75,z],[light+.25,5.75,z+1],"pad_lamp")
for z in (0,14.5):
    cart_part([2.5,3,z],[13.5,7,z+1.5],"pad_cast")
    cart_part([2.75,7,z],[13.25,8,z+1.5],"pad_edge")
    for x in (4,9):
        cart_part([x,4,z-.125],[x+3,5,z+1.625],"pad_lamp")
    cart_part([7.25,3.5,z-.25],[8.75,6.5,z+1.75],"pad_copper")
used = sorted({face["texture"][1:] for part in parts for face in part["faces"].values()})
shell = {"parent":"minecraft:block/block","textures":{"particle":"hexagens:block/pad_cast",
         **{k:"hexagens:block/"+k for k in used}},"elements":parts}
(ASSETS/"models/block/gap_cart_shell.json").write_text(json.dumps(shell,separators=(",",":"))+"\n",encoding="utf-8")
for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type=="VIEW_3D":
            area.spaces.active.shading.color_type="MATERIAL"
            area.spaces.active.region_3d.view_location=(0,0,1.4)
            area.spaces.active.region_3d.view_distance=5.2
bpy.ops.wm.save_as_mainfile(filepath=str(ROOT/"hexagens/art/gap_rail.blend"),compress=True)
print("Validated",len(bpy.context.scene.objects),"closed castings;",len(facets),"source facets.")
