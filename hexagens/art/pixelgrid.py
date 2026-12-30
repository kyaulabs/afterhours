"""Bake a set of closed Blender solids to a configurable grid (32 samples per block by default)."""
import math
from collections import defaultdict, deque
from mathutils import Vector
from mathutils.bvhtree import BVHTree

AXES = ((1,2),(2,0),(0,1))


def cells(lo,hi,step):
    """Keep narrow fittings visible as a single cell; larger walls snap to the nearest seam."""
    a=math.floor(lo/step+.5)
    b=math.floor(hi/step+.5)
    if b<=a:
        a=math.floor((lo+hi)/(2*step))
        b=a+1
    return range(a,b)


def exterior(volume):
    """Flood the air around a rigid part. Sealed cavities never reach the renderer."""
    bounds = [(min(values) - 1, max(values) + 1) for values in zip(*volume)]
    start = tuple(lo for lo, _ in bounds)
    outside = {start}
    pending = deque([start])
    while pending:
        pos = pending.popleft()
        for axis, (low, high) in enumerate(bounds):
            for offset in (-1, 1):
                coord = pos[axis] + offset
                if low <= coord <= high:
                    neighbor = pos[:axis] + (coord,) + pos[axis+1:]
                    if neighbor not in volume and neighbor not in outside:
                        pending.append(neighbor)
                        outside.add(neighbor)
    return outside


def rectangles(pixels):
    """Merge coplanar texels in whichever scan direction yields fewer quads."""
    def scan(cells):
        result = []
        for x, y in sorted(cells):
            if (x, y) not in cells:
                continue
            width = height = 1
            while (x + width, y) in cells:
                width += 1
            while all((x + i, y + height) in cells for i in range(width)):
                height += 1
            cells.difference_update((x+i, y+j) for i in range(width) for j in range(height))
            result.append((x, y, width, height))
        return result

    rows = scan(pixels.copy())
    if len(rows) == 1:
        return rows
    columns = scan({(y, x) for x, y in pixels})
    if len(columns) < len(rows):
        return [(x, y, w, h) for y, x, h, w in columns]
    return rows


def bake(solids, step=.5):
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
        for i in cells(low[a],high[a],step):
            for j in cells(low[b],high[b],step):
                ray=Vector((0,0,0))
                ray[a]=max(low[a]+.0002,min(high[a]-.0002,(i+.50013)*step))
                ray[b]=max(low[b]+.0002,min(high[b]-.0002,(j+.50021)*step))
                ray[axis]=low[axis]-.02
                near=None
                while ray[axis]<=high[axis]+.001:
                    hit,_,index,_=tree.ray_cast(ray,direction)
                    if index is None:break
                    value=hit[axis]
                    if near is None:
                        near=value
                    elif value-near>.0001:
                        for k in cells(near,value,step):
                            pos=[0,0,0];pos[a]=i;pos[b]=j;pos[axis]=k
                            volume[tuple(pos)]=source
                        near=None
                    ray[axis]=value+.0001

    if not volume:
        raise ValueError("No occupied cells in rigid model")
    outside = exterior(volume)
    planes=defaultdict(set)
    for pos,source in volume.items():
        tree,palette,solid_color=finishes[source]
        for axis,(a,b) in enumerate(AXES):
            for sign in (-1,1):
                neighbor=list(pos);neighbor[axis]+=sign
                if tuple(neighbor) not in outside:continue
                color=solid_color
                if color is None:
                    sample=[(q+.5)*step for q in pos]
                    sample[axis]+=sign*step/2
                    _,_,index,_=tree.find_nearest(sample)
                    color=palette[index]
                plane=pos[axis]+(sign>0)
                planes[(axis,sign,plane,color)].add((pos[a],pos[b]))
    faces=[]
    for (axis,sign,plane,color),pixels in sorted(planes.items()):
        a,b=AXES[axis]
        for x,z,w,h in rectangles(pixels):
            face=[]
            for u,v in ((x,z),(x+w,z),(x+w,z+h),(x,z+h)):
                p=[0,0,0];p[axis]=plane*step;p[a]=u*step;p[b]=v*step
                face.append(p)
            faces.append([color,face if sign>0 else face[::-1]])
    return faces


def indexed(faces):
    ids={}
    polygons=[]
    for finish,face in faces:
        polygons.append([finish,[ids.setdefault(tuple(v),len(ids)) for v in face]])
    return list(ids),polygons
