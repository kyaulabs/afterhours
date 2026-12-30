"""Loft the closed Parallax pressure helmet around the vanilla head joint (model pixels)."""
from math import cos, sin, radians
from mathutils import Vector
from pixelgrid import indexed


# Height, half-width, half-depth, rearward offset, fraction of the front occupied
# by the smoked shield, and the drop at its temple. Repeated heights form real steps.
PROFILE = (
    (-9.00, 4.00, 4.33,  .00, .72, .00),
    (-8.67, 4.00, 4.33,  .00, .72, .00),
    (-8.67, 4.67, 4.67,  .00, .74, .00),
    (-7.67, 4.67, 4.67,  .00, .74, .33),
    (-7.33, 4.67, 5.00, -.17, .74, .33),
    (-7.00, 4.67, 5.00, -.17, .74, .33),
    (-6.33, 4.67, 5.00, -.17, .74, .33),
    (-5.67, 4.67, 5.00, -.17, .74, .33),
    (-5.00, 4.67, 5.00, -.17, .74, .33),
    (-4.33, 4.67, 5.00, -.17, .74, .33),
    (-3.67, 4.67, 5.00, -.17, .67, .00),
    (-2.67, 4.67, 5.00, -.17, .54, .00),
    (-1.67, 4.67, 4.67, -.34, .42, .00),
    (-1.00, 4.67, 4.67, -.34, .42, .00),
    ( -.67, 4.67, 4.67, -.34, .42, .00),
    ( -.67, 4.00, 4.00, -.34, .42, .00),
    (  .33, 4.00, 4.00, -.34, .42, .00),
)
HALF = 14
COUNT = HALF * 2
JOINT = 13


def section(row):
    y, width, depth, offset, aperture, drop = row
    edge = width*aperture
    # From the face center to the back: flat glass, one clipped corner, a
    # flat temple, then a clipped nape. Only the panel division moves inwards.
    half = [(edge*f, -depth, h*drop) for f,h in
            ((0,0),(.22,0),(.45,0),(.68,0),(.85,0),(1,1))]
    half.extend(((width-.66,-depth,drop), (width,-depth+.67,drop),
                 (width,-depth+1.67,drop), (width,-depth+2.67,drop),
                 (width,0,drop), (width,depth-.67,drop), (width-.67,depth,drop),
                 (width/2,depth,drop), (0,depth,drop)))
    points = half + [(-x,z,h) for x,z,h in half[-2:0:-1]]
    return [Vector((x,y+h,z+offset)) for x,z,h in points]


def finish(row, column, side):
    if row <= 2:
        return "plate" if column < 4 or column >= 12 else "blued"
    if row == 3:
        return "bronze" if 3 <= column <= 8 else "blued"
    if row == 4:
        return "gasket"
    if column < 5:
        if row == 7 and column in (1, 2, 3):
            return "violet" if side > 0 else "cyan"
        if row == 5 or column == 4 and row < 10:
            return "dark"
        if row >= 14 and column < 3:
            return "plate"
        return "smoked_glass" if row < JOINT else "carbon"
    if column in (5, 6) and row >= 9:
        return "steel" if row < 13 else "rim"
    if column == 7 and row >= 9:
        return "bronze"
    if row == 13:
        return "gasket"
    if row >= 14:
        return "blued" if column < 10 else "carbon"
    if column >= 11 and row in (6,8,10):
        return "gasket"
    return "blued" if column in (7, 8, 9) else "plate"


def build(colors):
    rings = [section(row) for row in PROFILE]
    # Each ear cup occupies a patch of the flat side wall, centered front-to-back.
    def ear_cover(c, side, emit):
        top, middle, bottom = 7, 9, 12
        across = Vector((0,0,side))
        normal = Vector((side,0,0))
        down = Vector((0,1,0))
        center = rings[top][c+1].lerp(rings[bottom][c+1], .5)
        radius = (rings[bottom][c+1].y - rings[top][c+1].y) * .46
        def octagon(size, rise):
            return [center + normal*rise + radius*size*(across*cos(radians(a)) + down*sin(radians(a)))
                    for a in (225,180,135,90,45,0,-45,-90)]
        last = octagon(1,0)
        # Preserve the side wall's existing edge vertices around the octagonal seat.
        perimeter = ([(r,c) for r in range(top,middle+1)],
                     [(r,c) for r in range(middle,bottom+1)],
                     [(bottom,c),(bottom,c+1)], [(bottom,c+1),(bottom,c+2)],
                     [(r,c+2) for r in range(bottom,middle-1,-1)],
                     [(r,c+2) for r in range(middle,top-1,-1)],
                     [(top,c+2),(top,c+1)], [(top,c+1),(top,c)])
        for i, edge in enumerate(perimeter):
            points = [rings[r][k] for r,k in edge]
            for a,b in zip(points,points[1:]):
                emit("blued",(last[i],a,b))
            emit("blued",(last[i],points[-1],last[(i+1)%8]))
        for size, rise, material in ((1.00,.34,"dark"), (.88,.67,"bronze"),
                                     (.70,.67,"blued"), (.59,.67,"violet" if side > 0 else "cyan"),
                                     (.53,.40,"dark"), (.38,.40,"plate"), (.32,.58,"rim")):
            ring = octagon(size,rise)
            for i in range(8):
                emit(material, (last[i], last[(i+1)%8], ring[(i+1)%8], ring[i]))
            last = ring
        emit("carbon", last)

    def shell(first, end):
        faces = []
        def emit(material, points):
            faces.append((colors.index(material), [tuple(p) for p in points]))

        for row in range(first, end):
            for i in range(COUNT):
                j = (i+1) % COUNT
                column = min(i, COUNT-1-i)
                side = 1 if i < HALF else -1
                face = (rings[row][i], rings[row+1][i], rings[row+1][j], rings[row][j])
                if 7 <= row < 12 and column in (9,10):
                    if row == 7 and i in (9, COUNT-11):
                        ear_cover(i,side,emit)
                    continue
                if (row == 6 and column in (7,8,9)) or (row in (10,12) and column == 6):
                    # Recessed temple vents with a copper leading edge catch side light.
                    a,b,c,d = face
                    outward = (b-a).cross(d-a).normalized()
                    inner = (a.lerp(d,.23), b.lerp(c,.23), b.lerp(c,.74), a.lerp(d,.74))
                    inner = tuple(p-outward*.37 for p in inner)
                    for k,material in enumerate(("bronze","gasket","blued","plate")):
                        emit(material,(face[k],face[(k+1)%4],inner[(k+1)%4],inner[k]))
                    emit("carbon",inner)
                else:
                    emit(finish(row,column,side),face)

        # Close the shell and chin separately. Their seam seats on the same head joint.
        for row, reverse in ((first,False),(end,True)):
            ring = rings[row]
            middle = sum(ring, Vector()) / COUNT
            if row == JOINT:
                middle.y += .33 if first == JOINT else -.33
            for i in range(COUNT):
                pair = (ring[i],ring[(i+1)%COUNT])
                emit("gasket" if row == JOINT or row == len(rings)-1 else "plate",
                     (middle, *(reversed(pair) if reverse else pair)))
        vertices, polygons = indexed(faces)
        if first == JOINT:
            # Allow a hairline of travel at the joint so its two end faces never coincide.
            vertices = [(x,y+.012,z) for x,y,z in vertices]
        return vertices, polygons

    return {"life_support_shell": shell(0,JOINT), "life_support_jaw": shell(JOINT,len(rings)-1)}
