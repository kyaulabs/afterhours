"""Bake a set of closed Blender solids to a half-model-pixel grid (32 samples per block)."""
import math
from collections import defaultdict
from mathutils import Vector
from mathutils.bvhtree import BVHTree

STEP = .5
AXES = ((1,2),(2,0),(0,1))


def cells(lo,hi):
    """Keep narrow fittings visible as a single cell; larger walls snap to the nearest seam."""
    a=math.floor(lo/STEP+.5)
    b=math.floor(hi/STEP+.5)
    if b<=a:
        a=math.floor((lo+hi)/(2*STEP))
        b=a+1
    return range(a,b)


def bake(solids):
    volume={}
    finishes=[]
    for verts,faces in solids:
        tree=BVHTree.FromPolygons(verts,[f for f,_ in faces])
        palette=[mat for _,mat in faces]
        source=len(finishes)
        finishes.append((tree,palette,None if len(set(palette))>1 else palette[0]))
        low=[min(v[i] for v in verts) for i in range(3)]
        high=[max(v[i] for v in verts) for i in range(3)]
        # Cross the thickness of a thin sheet to keep contact strips and hems.
        axis=min(range(3),key=lambda i:high[i]-low[i])
        a,b=AXES[axis]
        direction=Vector((0,0,0));direction[axis]=1
        for i in cells(low[a],high[a]):
            for j in cells(low[b],high[b]):
                ray=Vector((0,0,0))
                ray[a]=max(low[a]+.0002,min(high[a]-.0002,(i+.50013)*STEP))
                ray[b]=max(low[b]+.0002,min(high[b]-.0002,(j+.50021)*STEP))
                ray[axis]=low[axis]-.02
                near=None
                while ray[axis]<=high[axis]+.001:
                    hit,_,index,_=tree.ray_cast(ray,direction)
                    if index is None:break
                    value=hit[axis]
                    if near is None:
                        near=value
                    elif value-near>.0001:
                        for k in cells(near,value):
                            pos=[0,0,0];pos[a]=i;pos[b]=j;pos[axis]=k
                            volume[tuple(pos)]=source
                        near=None
                    ray[axis]=value+.0001

    planes=defaultdict(set)
    for pos,source in volume.items():
        tree,palette,solid_color=finishes[source]
        for axis,(a,b) in enumerate(AXES):
            for sign in (-1,1):
                neighbor=list(pos);neighbor[axis]+=sign
                if tuple(neighbor) in volume:continue
                color=solid_color
                if color is None:
                    sample=[(q+.5)*STEP for q in pos]
                    sample[axis]+=sign*STEP/2
                    _,_,index,_=tree.find_nearest(sample)
                    color=palette[index]
                plane=pos[axis]+(sign>0)
                planes[(axis,sign,plane,color)].add((pos[a],pos[b]))
    faces=[]
    for (axis,sign,plane,color),pixels in sorted(planes.items()):
        a,b=AXES[axis]
        while pixels:
            x,z=min(pixels)
            w=h=1
            while (x+w,z) in pixels:w+=1
            while all((x+i,z+h) in pixels for i in range(w)):h+=1
            for i in range(w):
                for j in range(h):pixels.remove((x+i,z+j))
            face=[]
            for u,v in ((x,z),(x+w,z),(x+w,z+h),(x,z+h)):
                p=[0,0,0];p[axis]=plane*STEP;p[a]=u*STEP;p[b]=v*STEP
                face.append(p)
            faces.append([color,face if sign>0 else face[::-1]])
    return faces


def indexed(faces):
    ids={}
    polygons=[]
    for finish,face in faces:
        polygons.append([finish,[ids.setdefault(tuple(v),len(ids)) for v in face]])
    return list(ids),polygons
