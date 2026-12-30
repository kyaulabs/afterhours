"""Recessed Voidstone fractures and translucent Infinity crystals, in 32 texels per face."""
import json
import math
import random
from collections import defaultdict

SIZE=32
# Center, direction in the face plane, length, half-width. Crystals sit entirely inside their sockets.
SEAMS=((8,9,2,3,8,1.8),(17,16,3,4,13,2.1),(22,16,-1,3,7,1.5),
       (25,25,3,2,6,1.5),(7,24,2,-1,5,1.1))
GLASS={"ore_amethyst":(144,81,235,181),"ore_azure":(74,119,243,164),
       "ore_cyan":(83,223,249,196),"ore_ice":(178,243,255,218)}


def rectangles(cells):
    while cells:
        x,y=min(cells)
        w=h=1
        while (x+w,y) in cells:w+=1
        while all((x+i,y+h) in cells for i in range(w)):h+=1
        cells.difference_update((x+i,y+j) for i in range(w) for j in range(h))
        yield x,y,w,h


def face_point(side,u,v,d):
    # Outward winding on every face; a positive depth cuts into the block.
    xyz={"south":(u,v,32-d),"north":(32-u,v,d),"up":(u,32-d,32-v),
         "down":(u,d,v),"east":(32-d,v,32-u),"west":(d,v,u)}[side]
    return [round(a/2,4) for a in xyz]


def build_face(side,turn):
    result=[]
    def emit(material,points):
        verts=[]
        for u,v,d in points:
            for _ in range(turn):u,v=32-v,u
            verts.append(face_point(side,u,v,d))
        result.append([material,verts,side])

    # Cut the stone in two-texel steps. Small crystalline facets carry the finer detail.
    grid=SIZE//2
    depth=[[0]*grid for _ in range(grid)]
    for cx,cy,ax,ay,length,width in SEAMS:
        norm=math.hypot(ax,ay)
        ux,uy=ax/norm,ay/norm
        for y in range(grid):
            for x in range(grid):
                dx,dy=2*x+1-cx,2*y+1-cy
                along=abs(dx*ux+dy*uy)
                across=abs(-dx*uy+dy*ux)
                edge=across + max(0,along-length*.31)*.85
                if along<=length*.5+2 and edge<=width+1.7:
                    depth[y][x]=3

    planes=defaultdict(set)
    walls=defaultdict(set)
    for y,row in enumerate(depth):
        for x,d in enumerate(row):
            planes[d].add((x,y))
            for dx,dy in ((-1,0),(1,0),(0,-1),(0,1)):
                nx,ny=x+dx,y+dy
                if 0<=nx<grid and 0<=ny<grid and d>depth[ny][nx]:
                    coord=x+(dx>0) if dx else y+(dy>0)
                    walls[dx,dy,coord,depth[ny][nx],d].add(y if dx else x)
    for d,cells in planes.items():
        for x,y,w,h in rectangles(cells):
            x,y,w,h=2*x,2*y,2*w,2*h
            emit("ore_host" if d==0 else "ore_matrix",
                 [(x,y,d),(x+w,y,d),(x+w,y+h,d),(x,y+h,d)])
    for (dx,dy,coord,lo,hi),runs in walls.items():
        while runs:
            a=min(runs);b=a
            while b in runs:runs.remove(b);b+=1
            line=2*coord
            a,b=2*a,2*b
            quad=([(line,a,hi),(line,b,hi),(line,b,lo),(line,a,lo)] if dx
                  else [(a,line,lo),(b,line,lo),(b,line,hi),(a,line,hi)])
            emit("ore_wall",quad if dx<0 or dy<0 else quad[::-1])

    for i,(cx,cy,ax,ay,length,width) in enumerate(SEAMS):
        norm=math.hypot(ax,ay)
        def point(t,w,d):
            return (cx+(ax*t*length-ay*w*width)/norm,cy+(ay*t*length+ax*w*width)/norm,d)
        outline=[point(-.48,0,2.4),point(-.29,-.82,2),point(.19,-1,1.55),point(.5,0,.82),
                 point(.18,.8,1.35),point(-.26,1,2.1)]
        back=point(-.24,0,.88)
        ridge=point(.02,.07,.38)
        nose=point(.27,-.13,.12)
        tip,left,shoulder,front,right,heel=outline
        main="ore_amethyst" if i in (0,1,4) else "ore_azure"
        edge="ore_azure" if main=="ore_amethyst" else "ore_cyan"
        for material,polygon in [(main,[tip,left,back]),(main,[left,shoulder,ridge,back]),
                (edge,[ridge,shoulder,nose]),
                (edge,[shoulder,front,nose]),("ore_ice" if i in (0,3) else "ore_cyan",[front,right,nose]),
                ("ore_cyan" if i==1 else main,[right,heel,ridge]),
                (edge,[heel,back,ridge]),("ore_ice" if i==2 else edge,[right,ridge,nose]),
                (main,[heel,tip,back])]:
            emit(material,polygon)
    return result


def bake(assets,texture):
    materials={"ore_host":"infinity_ore","ore_matrix":"infinity_ore_matrix","ore_wall":"infinity_ore_wall",
               **{key:"infinity_"+key for key in GLASS}}
    rng=random.Random(29971)
    grains=[[rng.randrange(-4,5) for _ in range(32)] for _ in range(32)]
    def mineral(x,y):
        lamina=math.sin(x*.22+y*.65+math.sin(x*.45)) + .6*math.cos(y*.33-x*.41)
        shelf=round(3*lamina)+grains[y][x]
        return (24+shelf,25+shelf,28+shelf,255)
    for name,path in materials.items():
        def pixel(x,y):
            if name in GLASS:
                *rgb,alpha=GLASS[name]
                gleam=grains[y][x]+(5 if (x+2*y)%15<2 else 0)
                return tuple(min(255,c+gleam) for c in rgb)+(alpha,)
            r,g,b,_=mineral(x,y)
            if name=="ore_wall":return (r+5,g+3,b+6,255)
            if name=="ore_matrix":return (r//2+11,g//2+5,b//2+16,255)
            return r,g,b,255
        texture(assets/("textures/block/"+path+".png"),32,32,pixel)
    facets=[f for n,side in enumerate(("north","east","south","west","up","down")) for f in build_face(side,(n*3)%4)]
    model={"parent":"minecraft:block/block","fabric:type":"hexagens:machined","textures":{
           **{k:"hexagens:block/"+v for k,v in materials.items()},"particle":"hexagens:block/infinity_ore"},"facets":facets}
    (assets/"models/block/infinity_ore.json").write_text(json.dumps(model,separators=(",",":"))+"\n")
