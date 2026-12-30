"""Native pixel art for the floor bore, its journal badge and the Hex cartridge silhouette."""
import json
import math

SIZE = 48
FRAMES = 16
CLEAR = (0, 0, 0, 0)


def hex_radius(x, y):
    # Flat top and bottom, with each point spanning two central pixels at 16².
    dx, dy = abs(x - 7.5), abs(y - 7.5)
    return max(dy / 6.5, (dx + .58 * dy) / 7.9)


def rgb(value):
    return (*bytes.fromhex(value), 255)


MIDNIGHT = tuple(map(rgb, ("08050e", "180b27", "2e1246", "4b226b", "754098", "a56ac4")))
BRASS = tuple(map(rgb, ("59361f", "9a612a", "d19945", "f0c86b", "ffe29a")))


def whirl(x, y, frame=0):
    u, v = x + .5 - SIZE/2, y + .5 - SIZE/2
    radius = math.hypot(u, v)
    if radius > 24:
        return CLEAR
    angle = math.atan2(v, u)
    if radius >= 21.0:
        # A burnished outer lip, a solid band and a dark inner bevel.
        sun = math.cos(angle + 2.25)
        band = 1 if radius < 22 or radius > 23.5 else 3
        # Twelve fitted sections, with a thin highlight along the leading edge.
        section = (angle / math.tau * 12) % 1
        if section < .085:
            band = 1
        elif section < .17 and radius >= 22:
            band = 4
        return BRASS[max(0, min(4, band + round(sun)))]
    if radius < 4.25:
        return rgb("040307")
    phase = 2 * angle + 6.8 * math.log(radius/20) - math.tau*frame/FRAMES + .25*math.sin(3*angle+radius*.17)
    wave = math.cos(phase)
    shade = sum(wave > edge for edge in (-.50, .05, .49, .77, .94))
    if radius < 7 or radius > 19.5 or (math.cos(angle - .65) > .15 and shade == 5):
        shade = max(0, shade - 1)
    return MIDNIGHT[shade]


def badge(x, y):
    h = hex_radius(x,y)
    if h > 1:
        return CLEAR
    if h > .85:
        return rgb("49382d" if x+y>18 else "d49e50")
    if h > .70:
        return rgb("8b6238" if x+y>18 else "efc77f")
    r = math.hypot(x-7.5,y-7.5)
    if r > 4.9:
        return rgb("282334")
    if r > 4.15:
        return BRASS[2 if x+y>15 else 4]
    # Two broad, stepped purple curls remain visible at the journal's native 16 px.
    if r < 1.7:
        return rgb("040307")
    u,v=(x-7.5)*4.8+23.5,(y-7.5)*4.8+23.5
    return whirl(u,v)


def surface_height(x, z):
    radius = math.hypot(x+.5-24,z+.5-24)
    if radius > 24:
        return None
    for edge, y in ((23.5,17.5),(22,18.5),(21,18),(16,17.5),(11,17),(7.5,16.5),(6.25,14),(5,11.5),(3.75,9),(2.5,6.5)):
        if radius >= edge:
            return y
    return 4


def surfaces():
    """Each exposed tread or riser exactly once. The deep part fits inside the bored block."""
    from collections import defaultdict
    from itertools import groupby
    walls = defaultdict(list)
    for z in range(SIZE):
        for height, group in groupby(range(SIZE), lambda x: surface_height(x,z)):
            pixels = list(group)
            if height is None:
                continue
            x,xx = pixels[0],pixels[-1]+1
            uv = [round(v/3,5) for v in (x,z,xx,z+1)]
            yield [x-16,height,z-16], [xx-16,height,z-15], "up", "whirl", uv
            for px in pixels:
                for side,dx,dz in (("north",0,-1),("south",0,1),("west",-1,0),("east",1,0)):
                    adjacent=surface_height(px+dx,z+dz)
                    low=16 if adjacent is None else adjacent
                    if low>=height:
                        continue
                    plane=(px+(dx>0)) if dx else (z+(dz>0))
                    part="rim" if adjacent is None or height>18 else "throat"
                    walls[side,plane,low,height,part].append(z if dx else px)
    for (side,plane,low,high,part), coords in walls.items():
        for _,group in groupby(enumerate(sorted(coords)), lambda pair:pair[1]-pair[0]):
            indices=[c for _,c in group]
            a,b=indices[0]-16,indices[-1]+1-16
            q=plane-16
            if side in ("north","south"):
                lo,hi=[a,low,q],[b,high,q]
            else:
                lo,hi=[q,low,a],[q,high,b]
            yield lo,hi,side,part,[0,0,min(16,b-a),high-low]


def bake(assets, png):
    textures=assets/"textures/block"
    strip=textures/"bore_wormhole.png"
    png(strip,SIZE,SIZE*FRAMES,([c for x in range(SIZE) for c in whirl(x,y,f)] for f in range(FRAMES) for y in range(SIZE)))
    strip.with_suffix(".png.mcmeta").write_text(json.dumps({"animation":{"width":SIZE,"height":SIZE,"frametime":5}})+"\n",newline="\n")
    # Handful of violet strata catch the side light as the camera moves past the shaft.
    bands=tuple(map(rgb,("4b2b64","322044","20132e","170f22")))
    png(textures/"bore_throat.png",16,16,([c for x in range(16) for c in bands[min(3,(y+int(x%7==0))//2)]] for y in range(16)))
    elements=[{"from":[0,0,0],"to":[16,16,16],"faces":{k:{"texture":"#socket","cullface":k} for k in ("north","south","east","west","down")}}]
    for lo,hi,side,part,uv in surfaces():
        elements.append({"from":lo,"to":hi,"shade":side!="up","light_emission":6 if side=="up" else 2,
                         "faces":{side:{"texture":"#"+part,"uv":uv}}})
    model={"parent":"minecraft:block/block","ambientocclusion":False,"textures":{"socket":"hexagens:block/shadow","rim":"hexagens:block/gold","throat":"hexagens:block/bore_throat","whirl":"hexagens:block/bore_wormhole","particle":"hexagens:block/gold"},"elements":elements}
    (assets/"models/block/bore_portal.json").write_text(json.dumps(model,separators=(",",":"))+"\n",newline="\n")


def blender_preview(collection, offset, image_path):
    import bpy
    verts,faces,uvs,slots=[],[],[],[]
    names=("whirl","rim","throat","socket")
    shell=[([0,0,0],[16,16,16],side,"socket",[0,0,16,16]) for side in ("down","north","south","west","east")]
    for (x,y,z),(xx,yy,zz),side,part,(u,v,uu,vv) in [*shell,*surfaces()]:
        corners={
            "up":((x,y,z),(x,y,zz),(xx,y,zz),(xx,y,z)),
            "down":((x,y,zz),(x,y,z),(xx,y,z),(xx,y,zz)),
            "north":((xx,yy,z),(xx,y,z),(x,y,z),(x,yy,z)),
            "south":((x,yy,zz),(x,y,zz),(xx,y,zz),(xx,yy,zz)),
            "west":((x,yy,z),(x,y,z),(x,y,zz),(x,yy,zz)),
            "east":((xx,yy,zz),(xx,y,zz),(xx,y,z),(xx,yy,z)),
        }[side]
        start=len(verts)
        verts.extend(((a+offset)/16,-c/16,b/16) for a,b,c in corners)
        faces.append(tuple(range(start,start+4)))
        frames=FRAMES if part=="whirl" else 1
        uvs.extend((a/16,1-b/(16*frames)) for a,b in ((u,v),(u,vv),(uu,vv),(uu,v)))
        slots.append(names.index(part))
    mesh=bpy.data.meshes.new("Recessed wormhole with stepped throat")
    mesh.from_pydata(verts,[],faces)
    obj=bpy.data.objects.new("Three-block floor portal",mesh)
    collection.objects.link(obj)
    for name,file in zip(names,("bore_wormhole.png","gold.png","bore_throat.png","shadow.png")):
        mat=bpy.data.materials.new("Bore - "+name)
        mat.use_nodes=True
        tex=mat.node_tree.nodes.new("ShaderNodeTexImage")
        tex.image=bpy.data.images.load(str(image_path.with_name(file)),check_existing=True)
        tex.image.pack()
        tex.interpolation="Closest"
        mat.node_tree.links.new(tex.outputs["Color"],mat.node_tree.nodes.get("Principled BSDF").inputs["Base Color"])
        mesh.materials.append(mat)
    for face,slot in zip(mesh.polygons,slots):
        face.material_index=slot
    layer=mesh.uv_layers.new()
    for i,uv in enumerate(uvs):
        layer.data[i].uv=uv
    if mesh.validate():
        raise ValueError("Invalid bore portal preview")
