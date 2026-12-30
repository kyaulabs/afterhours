"""Build the rigid Hexagen shells in the local frame of each vanilla armor joint."""
import json
import math

# Sixteen 48-pixel atlas tiles. The last four carry light through the glass.
FINISHES = {
    "blued":"101012", "plate":"131313", "rim":"222224", "gasket":"0b0b0c",
    "leather":"4d3832", "copper":"aa6748", "bronze":"846039", "brass":"c5964b",
    "gold":"e4b65d", "steel":"2b2b2e", "carbon":"09090a", "dark":"0e0e0f",
    "cyan":"56e7f1", "violet":"c775fb", "ember":"ffab21", "hot":"ffdc71",
}
PIVOTS={"head":(0,0),"body":(0,0),"left_arm":(5,2),"right_arm":(-5,2),"left_leg":(1.9,12),"right_leg":(-1.9,12)}
ITEMS={"head":"parallax_visor","chest":"arc_mantle","legs":"fulcrum_greaves","feet":"lodestone_treads"}

def build(root):
    import bpy
    import bmesh
    from mathutils import Vector
    geometry={}
    materials={}
    atlas=bpy.data.images.load(str(root/"resources/assets/hexagens/textures/entity/equipment/humanoid/hexagen.png"))
    atlas.pack()
    for key,rgb in FINISHES.items():
        mat=bpy.data.materials.new("Suit / "+key)
        linear=lambda c: ((c+.055)/1.055)**2.4 if c>.04045 else c/12.92
        mat.diffuse_color=(*[linear(int(rgb[i:i+2],16)/255) for i in (0,2,4)],1)
        mat.use_nodes=True
        bsdf=mat.node_tree.nodes.get("Principled BSDF")
        glass=key in ("cyan","violet","ember","hot")
        bsdf.inputs["Roughness"].default_value=.23 if glass else .40 if key in ("brass","gold","steel") else .64
        bsdf.inputs["Metallic"].default_value=.1 if glass or key in ("leather","gasket") else .73
        sample=mat.node_tree.nodes.new("ShaderNodeTexImage")
        sample.image=atlas
        sample.interpolation="Closest"
        sample.location=(-340,210)
        mat.node_tree.links.new(sample.outputs["Color"],bsdf.inputs["Base Color"])
        if glass:
            mat.node_tree.links.new(sample.outputs["Color"],bsdf.inputs["Emission Color"])
            bsdf.inputs["Emission Strength"].default_value=.85
        materials[key]=mat
    collections={}
    for slot in ITEMS:
        group=bpy.data.collections.new(slot)
        bpy.context.scene.collection.children.link(group)
        collections[slot]=group

    def solid(slot,bone,name,rings,finish,cap=None,bands=None):
        verts=[tuple(round(c,3) for c in v) for ring in rings for v in ring]
        n=len(rings[0])
        surfaces=[(list(range(n)),cap or finish)]
        for k in range(len(rings)-1):
            for i in range(n):
                j=(i+1)%n
                surfaces.append(([k*n+i,k*n+j,(k+1)*n+j,(k+1)*n+i],bands[k] if bands else finish))
        surfaces.append((list(range(len(verts)-n,len(verts))),cap or finish))
        # Export the same outward-facing polygons that go into Blender, in joint-local model pixels.
        center=sum(map(Vector,verts),Vector())/len(verts)
        out=[]
        for indices,material in surfaces:
            pts=[Vector(verts[i]) for i in indices]
            normal=(pts[1]-pts[0]).cross(pts[2]-pts[0])
            if normal.dot(sum(pts,Vector())/len(pts)-center)<0: indices=indices[::-1]
            out.append([list(FINISHES).index(material),indices])
        geometry.setdefault(slot,{}).setdefault(bone,[]).append({"p":verts,"f":out})
        bx,by=PIVOTS[bone]
        points=[((82-bx-x)/16,-(7+z)/16,(24-by-y)/16) for x,y,z in verts]
        mesh=bpy.data.meshes.new(name)
        mesh.from_pydata(points,[],[indices for _,indices in out])
        mesh.update()
        assert not mesh.validate(),name
        obj=bpy.data.objects.new(name,mesh)
        collections[slot].objects.link(obj)
        for mat in materials.values():mesh.materials.append(mat)
        uv=mesh.uv_layers.new(name="Joint atlas")
        for poly,(mat,ids) in zip(mesh.polygons,out):
            poly.material_index=mat
            a,b,c=[Vector(verts[i]) for i in ids[:3]]
            normal=(b-a).cross(c-a)
            axis=max(range(3),key=lambda i:abs(normal[i]))
            for loop,i in zip(poly.loop_indices,ids):
                x,y,z=verts[i]
                s=max(.5,min(47.5,24+3*(z-center.z if axis==0 else x-center.x)))
                t=max(.5,min(47.5,24+3*(z-center.z if axis==1 else y-center.y)))
                uv.data[loop].uv=((mat%4*48+s)/192,1-(mat//4*48+t)/192)
        bm=bmesh.new();bm.from_mesh(mesh)
        assert all(e.is_manifold for e in bm.edges) and bm.calc_volume(signed=True)>0,name
        bm.free()

    def outline(w,d,corner):
        a,b=w/2,d/2
        c=min(corner,a*.9,b*.9)
        return [(-a+c,-b),(a-c,-b),(a,-b+c),(a,b-c),(a-c,b),(-a+c,b),(-a,b-c),(-a,-b+c)]
    def shell(slot,bone,name,center,size,finish,corner=.25,bevel=.12,taper=0,slope=0):
        x,y,z=center;w,h,d=size
        bevel=min(bevel,h*.4,w*.2,d*.2)
        rings=[]
        for offset,shrink in ((-h/2,bevel),(-h/2+bevel,0),(h/2-bevel,0),(h/2,bevel)):
            factor=1+taper*(offset/h)
            rings.append([(x+a,y+offset+a*slope,z+b) for a,b in outline(w*factor-2*shrink,d*factor-2*shrink,corner)])
        solid(slot,bone,name,rings,finish)
    def stud(slot,bone,name,center,radius,length,finish,sides=6,axis="front",edge=None):
        x,y,z=center
        def ring(t,r):
            pts=[]
            for i in range(sides):
                ang=(i+.5)*2*math.pi/sides
                a,b=r*math.cos(ang),r*math.sin(ang)
                pts.append((x+a,y+b,z+t) if axis=="front" else (x+t,y+a,z+b))
            return pts
        cut=min(.14,length*.18,radius*.25)
        solid(slot,bone,name,[ring(-length/2,radius-cut),ring(-length/2+cut,radius),
              ring(length/2-cut,radius),ring(length/2,radius-cut)],finish,bands=[edge or finish,finish,edge or finish])

    slot=bone="head"
    # The temples are separate from the face bridge. The hairline, mouth and jaw stay visible.
    shell(slot,bone,"Rear leather strap",(0,-4.25,4.16),(8.35,1.15,.56),"leather")
    for side in (-1,1):
        shell(slot,bone,"Temple strap",(side*4.20,-4.25,0),(.62,1.15,8.65),"gasket")
        shell(slot,bone,"Strap clasp",(side*4.52,-4.25,.7),(.5,1.58,1.15),"brass")
        stud(slot,bone,"Clasp rivet",(side*4.82,-4.25,.7),.23,.17,"bronze",axis="side")
    eye_height=-3.75
    size=1.96
    shell(slot,bone,"Visor bridge",(0,eye_height,-4.44),(8.55,1.68,.9),"blued")
    for side,material in ((-1,"cyan"),(1,"violet")):
        cx,cy=side*2,eye_height
        shell(slot,bone,"Optic mounting rim",(cx,cy,-4.76),(size+.72,size+.60,.68),"bronze",.27)
        shell(slot,bone,"Optic housing",(cx,cy,-4.9),(size+.55,size+.45,1.0),"plate",.25)
        shell(slot,bone,"Optic gasket",(cx,cy,-5.41),(size+.05,size+.02,.26),"gasket")
        shell(slot,bone,"Raised glass lens",(cx,cy,-5.58),(size-.38,size-.42,.28),material,.13,.08)
        shell(slot,bone,"Lens glint",(cx+side*.32,cy-.45,-5.73),(.38,.22,.09),material,.04,.025)
        stud(slot,bone,"Bridge fastener",(side*3.7,cy,-4.94),.19,.14,"steel")

    slot="chest";b="body"
    shell(slot,b,"Flak vest",(0,5.55,0),(8.36,9.55,4.55),"gasket",.65,.2,-.07)
    shell(slot,b,"Dorsal battery",(0,5.0,2.55),(6.4,7.45,2.4),"blued",.7,.3)
    shell(slot,b,"Recessed charge well",(0,3.55,3.77),(2.65,3.0,.48),"gasket",.22)
    for row in range(3):
        shell(slot,b,"Battery louver",(0,2.65+.85*row,4.0),(2,.39,.49),"rim",.12,.06)
    shell(slot,b,"Dorsal charge window",(0,5.52,3.82),(1.98,.47,.45),"cyan",.10)
    shell(slot,b,"Backplate plinth",(0,7.03,3.76),(4.4,1.46,.45),"plate",.18)
    for s in (-1,1):
        shell(slot,b,"Armored battery spine",(s*2.48,4.96,3.66),(.65,6.35,.50),"rim",.14)
        for y in (2.07,7.43):
            stud(slot,b,"Dorsal locking pin",(s*2.48,y,3.95),.39,.4,"bronze",8)
    shell(slot,b,"Rear collar",(0,-.34,2.65),(8.8,2.1,1.4),"plate",.35,.22)
    for s in (-1,1):
        arm="right_arm" if s<0 else "left_arm"
        mid=s*1.23
        shell(slot,b,"Collar rail",(s*3.8,-.25,.2),(1.25,2.15,5.85),"plate",.36,.18,slope=-s*.34)
        shell(slot,b,"Brass collar piping",(s*3.85,-1.25,.25),(1.15,.42,5.78),"brass",.26,.07,slope=-s*.34)
        shell(slot,b,"Gorget",(s*2.95,1.25,-2.70),(2.8,1.1,1.05),"plate",.28,.16,slope=-s*.55)
        shell(slot,b,"Split breastplate",(s*2.12,3.65,-2.40),(4.04,5.25,1.25),"blued",.43,.22,slope=-s*.16)
        shell(slot,b,"Chest feed",(s*2.86,5.73,-3.05),(.58,3.16,.56),"copper",.16)
        shell(slot,b,"Feed elbow",(s*2.45,7.04,-3.05),(1.38,.6,.6),"copper",.15)
        for y in (4.68,6.32):
            shell(slot,b,"Feed compression nut",(s*2.86,y,-3.07),(.98,.42,.85),"bronze",.11,.05)
        # Pauldrons slope away from the neck. Each brass lip follows the same plane.
        shell(slot,arm,"Pauldron shell",(mid,-1.45,0),(5.64,2.95,6.45),"blued",.78,.32,.15,s*.23)
        shell(slot,arm,"Brass pauldron lip",(mid,.02,0),(5.97,.66,6.59),"brass",.74,.11,0,s*.23)
        shell(slot,arm,"Raised shoulder ridge",(mid-s*.18,-2.89,.1),(4.48,.52,5.22),"plate",.63,.13,0,s*.23)
        shell(slot,arm,"Signal recess",(mid,-1.42,-3.20),(3.74,.77,.28),"gasket",.14,.08,0,s*.23)
        for i,tone in ((-1,"violet"),(1,"cyan")):
            shell(slot,arm,"Shoulder glass",(mid+s*i,-1.43+i*.23,-3.38),(1.55,.38,.28),tone,.06,.035,0,s*.23)
        shell(slot,arm,"Pauldron end cap",(mid+s*2.66,-.86,.03),(.49,1.71,4.33),"plate",.2)
        stud(slot,arm,"Shoulder pin",(mid+s*2.92,-.79,0),.55,.36,"bronze",8,axis="side")
        shell(slot,arm,"Bicep strap",(mid,2.05,.1),(4.27,1.23,4.48),"leather",.4)
        for y in (5.05,8.60):
            shell(slot,arm,"Gauntlet strap",(mid,y,0),(4.45,.78,4.57),"gasket",.3)
        shell(slot,arm,"Vambrace",(mid,7.28,-1.64),(4.72,4.65,2.4),"blued",.54,.22,.05)
        shell(slot,arm,"Brass cuff",(mid,9.52,-1.59),(4.82,.73,2.46),"brass",.46,.12)
        shell(slot,arm,"Gauntlet indicator",(mid,7.20,-2.9),(2.02,.52,.20),"cyan",.08,.04)
        shell(slot,arm,"Outer arm rail",(mid+s*2.15,7.15,-.4),(.68,4.4,2.75),"plate",.28,.16)
        shell(slot,arm,"Outer arm signal",(mid+s*2.53,7.05,-.45),(.34,2.2,.43),"violet",.05,.03)
        for y in (5.55,8.82):
            stud(slot,arm,"Gauntlet captive pin",(mid+s*1.45,y,-2.91),.33,.37,"bronze",8)
    for z,r,d,mat in ((-3.12,2.11,.98,"plate"),(-3.68,1.88,.4,"bronze"),(-3.96,1.52,.33,"brass"),(-4.17,1.22,.37,"gasket"),(-4.42,.93,.39,"ember")):
        stud(slot,b,"Faceted drive socket",(0,3.37,z),r,d,mat,8,edge="gold" if mat=="brass" else mat)
    stud(slot,b,"Crystal core facet",(-.12,3.25,-4.71),.55,.33,"hot",8)
    shell(slot,b,"Abdominal regulator",(0,7.88,-2.85),(4.22,2.8,1.48),"plate",.46,.24)
    shell(slot,b,"Charge window",(0,7.88,-3.65),(2.42,.40,.18),"cyan",.06,.04)
    shell(slot,b,"Waist strap",(0,10.40,.05),(8.57,1.50,4.78),"leather",.48,.13)
    shell(slot,b,"Buckle",(0,10.40,-2.52),(4.1,1.6,.87),"plate",.28,.13)
    for s in (-1,1):
        shell(slot,b,"Belt keeper",(s*2.12,10.40,-2.54),(.75,1.85,.88),"brass")
        stud(slot,b,"Keeper screw",(s*2.12,10.4,-3.0),.23,.11,"dark",8)

    for s in (-1,1):
        b="left_leg" if s==1 else "right_leg"
        shell("legs",b,"Thigh wrap",(0,2.69,0),(4.20,4.70,4.38),"gasket",.40,.14)
        shell("legs",b,"Thigh armor",(s*.16,2.82,-1.92),(3.62,4.38,1.19),"blued",.41,.22,-.12)
        shell("legs",b,"Piston casing",(s*1.4,2.71,-2.08),(.83,3.42,1.16),"copper",.16,.12,0,-s*.12)
        stud("legs",b,"Hip trunnion",(s*2.2,.80,.15),1.38,.83,"bronze",8,axis="side")
        stud("legs",b,"Hip hub",(s*2.68,.80,.15),.87,.26,"plate",8,axis="side")
        stud("legs",b,"Hip bolt",(s*2.84,.80,.15),.50,.19,"gold",6,axis="side")
        shell("legs",b,"Articulated knee strap",(0,5.59,0),(4.5,.9,4.64),"leather",.40)
        for z,r,d,mat in ((-2.34,1.67,.65,"brass"),(-2.76,1.37,.41,"plate"),(-3.04,.67,.23,"gold")):
            stud("legs",b,"Knee pivot",(0,5.64,z),r,d,mat,8 if r>1 else 6)
        shell("legs",b,"Greave",(0,8.06,-1.74),(3.68,3.64,1.55),"blued",.48,.22,-.20)
        shell("legs",b,"Shin piston",(s*1.61,8.0,.02),(.78,3.51,1.36),"copper",.19)
        for y in (6.85,8.74):
            shell("legs",b,"Shin ferrule",(s*1.68,y,.02),(.98,.48,1.62),"rim",.14,.06)
        shell("legs",b,"Leg signal",(s*.42,8.02,-2.57),(.41,2.12,.16),"violet" if s==1 else "cyan",.04,.035)
        shell("feet",b,"Boot heel",(0,10.64,.18),(4.55,2.72,4.63),"blued",.43,.20)
        shell("feet",b,"Ankle cuff",(0,9.23,-.03),(4.69,.96,4.82),"plate",.5,.14)
        shell("feet",b,"Cuff edge",(0,9.64,-.03),(4.78,.39,4.98),"bronze",.49,.07)
        shell("feet",b,"Instep clasp",(0,9.94,-2.85),(2.85,.49,1.24),"brass",.27,.09)
        shell("feet",b,"Toe cap",(0,10.85,-2.12),(4.70,2.22,3.22),"plate",.52,.25,.06)
        shell("feet",b,"Tread",(0,11.8,-.6),(4.8,.65,6.36),"gasket",.48,.07)
        for x in (-1.0,1.0):stud("feet",b,"Toe impact stud",(x,11.11,-3.76),.64,.42,"brass")
        for z in (-2.42,-.48,1.26):stud("feet",b,"Side tread stud",(s*2.34,11.32,z),.48,.32,"brass",axis="side")
    import pixelgrid
    for slot,bones in geometry.items():
        source=collections[slot]
        source.name="Source - "+slot
        source.hide_render=True
        source.hide_viewport=True
        game_parts=bpy.data.collections.new(slot)
        bpy.context.scene.collection.children.link(game_parts)
        collections[slot]=game_parts
        for bone,shells in bones.items():
            solids=[(shell["p"],[(ids,material) for material,ids in shell["f"]]) for shell in shells]
            verts,faces=pixelgrid.indexed(pixelgrid.bake(solids, step=1/3))
            bones[bone]=[{"p":verts,"f":faces}]
            bx,by=PIVOTS[bone]
            mesh=bpy.data.meshes.new("Pixel plates "+bone)
            mesh.from_pydata([((82-bx-x)/16,-(7+z)/16,(24-by-y)/16) for x,y,z in verts],[],[ids for _,ids in faces])
            mesh.update()
            assert not mesh.validate()
            obj=bpy.data.objects.new(slot+" - "+bone,mesh)
            game_parts.objects.link(obj)
            for mat in materials.values():mesh.materials.append(mat)
            uv=mesh.uv_layers.new(name="Game texels")
            center=[(min(p[i] for p in verts)+max(p[i] for p in verts))/2 for i in range(3)]
            for poly,(mat,ids) in zip(mesh.polygons,faces):
                poly.material_index=mat
                a,b,c=[Vector(verts[i]) for i in ids[:3]]
                n=(b-a).cross(c-a);axis=max(range(3),key=lambda i:abs(n[i]))
                for loop,i in zip(poly.loop_indices,ids):
                    x,y,z=[p-mid for p,mid in zip(verts[i],center)]
                    u=max(.5,min(47.5,24+3*(z if axis==0 else x)))
                    v=max(.5,min(47.5,24+3*(z if axis==1 else y)))
                    uv.data[loop].uv=((mat%4*48+u)/192,1-(mat//4*48+v)/192)
    (root/"resources/hexagen_geometry.json").write_text(json.dumps(geometry,separators=(",",":"))+"\n",newline="\n")
    return collections
