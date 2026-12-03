"""Cut the Blender assembly at the block boundary for independent chunk rendering."""
from copy import deepcopy


def half_faces(facets, upper):
    result = []
    for material, corners in facets:
        heights = [p[1] for p in corners]
        if min(heights) == max(heights) == 16:
            # A horizontal surface on the join belongs to the solid behind its normal.
            a,b,c = corners[:3]
            facing_up = (b[2]-a[2])*(c[0]-a[0]) > (b[0]-a[0])*(c[2]-a[2])
            if facing_up == upper:
                continue
        clipped = []
        for i,a in enumerate(corners):
            b = corners[(i+1)%len(corners)]
            if (a[1]>=16 if upper else a[1]<=16):
                clipped.append(a)
            if min(a[1],b[1]) < 16 < max(a[1],b[1]):
                t = (16-a[1])/(b[1]-a[1])
                clipped.append([round(a[0]+t*(b[0]-a[0]),5),16,round(a[2]+t*(b[2]-a[2]),5)])
        if len(clipped)<3:
            continue
        local = [[x,y-(16 if upper else 0),z] for x,y,z in clipped]
        if len(local)<=4:
            result.append([material,local])
        else:
            result.extend([material,[local[0],local[i],local[i+1]]] for i in range(1,len(local)-1))
    return result


def half_panes(panes, upper):
    result = deepcopy(panes)
    for pane in result:
        low,high = pane["from"][1],pane["to"][1]
        assert low < 16 < high
        # Continue each glass reflection across the joint at its original UV.
        split = 16*(high-16)/(high-low)
        face = next(iter(pane["faces"].values()))
        if upper:
            pane["from"][1],pane["to"][1] = 0,high-16
            face["uv"][3] = split
        else:
            pane["to"][1] = 16
            face["uv"][1] = split
    return result


def crucible_models(source):
    for upper,label in ((False,"lower"),(True,"upper")):
        half = dict(source, facets=half_faces(source["facets"],upper), elements=half_panes(source["elements"],upper))
        yield "_"+label,half
        yield "_"+label+"_lit",dict(half,textures={**half["textures"],"heart_violet":"hexagens:block/wyrmheart_pulse"})

    # The inventory and in-hand block model must include the complete proportional assembly.
    item = deepcopy(source)
    points = [p for _,corners in item["facets"] for p in corners]
    points.extend(pane[key] for pane in item["elements"] for key in ("from","to"))
    for p in points:
        x,y,z = p
        p[:] = [4+x/2,y/2,4+z/2]
    yield "",item
