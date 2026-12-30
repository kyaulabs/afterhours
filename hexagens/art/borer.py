"""Build the Borer in model pixels. The drive and chuck share a vertical shaft at (8, 8)."""
import math


def build(part):
    """Emit each fitting to Blender and to the matching Minecraft cuboid model."""
    def solid(name, x, y, z, w, h, d, material, axis=None, angle=0, pivot=None):
        bounds = ([round(x-w/2, 4), round(y, 4), round(z-d/2, 4)],
                  [round(x+w/2, 4), round(y+h, 4), round(z+d/2, 4)])
        pivot = list(pivot or (x, y, z))
        rotation = {"axis": axis, "angle": round(angle, 4), "origin": pivot} if angle else None
        part(name, *bounds, material, rotation)

    # An octagonal casting, sliced at the corners; every strip has its own footprint.
    def casting(name, x, y, z, width, height, depth, cut, mat):
        solid(name, x, y, z, width-2*cut, height, depth, mat)
        for sign in (-1, 1):
            for step in range(4):
                band = cut/4
                inset = (step+.5)*band
                solid(name, x+sign*(width/2-cut+inset), y, z, band, height, depth-2*inset, mat)

    for side in (-1,1):
        for fore in (-1,1):
            # The front pair is wider. The rear pair leaves a sight line to the screw.
            z = 8 + fore*4.4
            hip = 8 + side*(7.9 if fore==-1 else 6.9)
            foot = hip + side*3.05
            casting("Brass toe",foot,0,z,5.6,.9,4.6,.8,"borer_brass")
            casting("Cast foot",foot,.9,z,5.15,1.45,4.3,.85,"borer_plate")
            casting("Ankle socket",foot,2.35,z,3.85,1.0,3.3,.45,"borer_rim")
            # Positive Z rotation leans the top to the left on the right-hand leg.
            pivot=(foot,2.5,z)
            def leg(name, y, w, h, d, finish, dz=0):
                solid(name,foot,y,z+dz,w,h,d,finish,"z",side*15,pivot)
            leg("Splayed support",2.5,2.45,11.55,2.85,"borer_plate")
            leg("Lower copper shoe",2.85,2.52,2.6,2.92,"copper")
            leg("Retaining strap",5.45,2.68,.48,3.02,"borer_brass")
            leg("Inset runner",5.96,1.38,6.32,.48,"shadow",fore*1.37)
            leg("Inset runner",6.25,.56,5.62,.51,"borer_rim",fore*1.48)
            leg("Lower copper shoe",3.32,.58,1.52,.41,"borer_bronze",fore*1.47)
            solid("Trunnion housing",hip,12.45,z,3.55,2.95,3.5,"borer_plate","z",side*8)
            solid("Brass hinge pin",hip,13.05,z+fore*1.85,1.35,1.35,.48,"borer_brass","z",45,
                  (hip,13.725,z+fore*1.85))
            # Separate hydraulic guides run on either side of the screw.
            gx=8+side*4.3
            # The inner stabilizers finish retracted into the sleeves for cutting.
            solid("Guide rod",gx,8.8,z,.9,6.2,.9,"borer_silver")
            solid("Rod stop",gx,8.45,z,1.5,.8,1.5,"borer_brass")
            solid("Hydraulic sleeve",gx,8.7,z,1.65,4.35,1.65,"copper")
            for yy in (8.7,11.95):
                solid("Sleeve band",gx,yy,z,1.83,.45,1.83,"borer_bronze")
    casting("Bell housing",8,12.7,8,13,.8,10.2,1.7,"borer_bronze")
    casting("Motor housing",8,13.5,8,15.4,3,12.0,2.4,"borer_plate")
    casting("Top cover",8,16.5,8,12.75,.85,10.1,2,"borer_rim")
    for fore in (-1,1):
        for side in (-1,1):
            x=8+side*4.6
            solid("Lamp bezel",x,13.9,8+fore*5.94,3.36,2.34,.88,"shadow")
            for dy,finish in ((0,"violet"),(1,"cyan")):
                solid("Split indicator",x,14.05+dy,8+fore*6.31,2.50,.43,.28,finish)
            # The two copper feeds on the concept continue down the drive face.
            solid("Bus bend",8+side*2.45,16.36,8+fore*4.42,.69,1.19,3.55,"copper")
            solid("Bus strap",8+side*2.45,13.85,8+fore*6.12,.69,3.36,.70,"copper")
            solid("Bus lug",8+side*2.45,13.65,8+fore*6.22,1.08,.67,.84,"borer_bronze")
        solid("Bolted drive plate",8,13.45,8+fore*6.10,2.6,3.4,.55,"borer_brass")
        for dx in (-.77,.77):
            for yy in (13.9,16.05):
                solid("Plate stud",8+dx,yy,8+fore*6.43,.32,.32,.15,"borer_bronze")
    casting("Turret flange",8,17.35,8,8.9,1.0,8,1.6,"borer_plate")
    casting("Crystal seat",8,18.35,8,6.7,.55,5.7,1,"borer_brass")
    for side in (-1,1):
        x=8+side*3.2
        solid("Crystal guard post",x,18.65,8,1.0,3.28,1.5,"borer_bronze")
        solid("Shouldered guard",x,21.88,8,1.12,1.3,1.6,"borer_brass","z",side*22)
        solid("Copper return riser",8+side*5.95,16.75,8,.65,1.85,.72,"copper")
        solid("Copper return elbow",8+side*5.2,18.15,8,1.65,.57,.72,"copper")
    casting("Guard crown",8,23.18,8,6.85,.46,2.8,.8,"borer_plate")
    casting("Guard cap",8,23.64,8,3.1,.36,2.25,.55,"borer_rim")
    for side in (-1,1):
        solid("Side cooling recess",8+side*7.54,14.0,8,.60,2.0,4.5,"shadow")
        for z in (6.5,8,9.5):
            solid("Cooling fin",8+side*7.78,14.0,z,.44,2.0,.54,"borer_rim")


def crystal(emit):
    def shard(name, x, z, radius, shoulder, tip, lean, phase):
        vertices=[]
        # Seat the foot inside the socket and leave one full grid cell for its bevel.
        # Otherwise both rings round to the same plane and the base loses a triangle.
        for height,r,offset in ((18.5,.65*radius,0),(19,radius,0),(shoulder,.91*radius,.6*lean)):
            for i in range(6):
                theta=phase+math.tau*i/6
                vertices.append((x+offset+r*math.cos(theta), height, z+r*math.sin(theta)))
        vertices.append((x+lean,tip,z-.18))
        faces=[(tuple(reversed(range(6))),"borer_crystal")]
        glass=("borer_glass","borer_crystal","borer_azure","borer_glass","borer_crystal","borer_azure")
        crown=("borer_ice","borer_glass","borer_crystal","borer_ice","borer_glass","borer_azure")
        for i in range(6):
            j=(i+1)%6
            for a,b in ((0,6),(6,12)):
                faces.append(((a+i,a+j,b+j,b+i),glass[i]))
            faces.append(((12+i,12+j,18),crown[i]))
        emit(name,vertices,faces)
    shard("Blue seed crystal",8.14,8.12,1.33,21.12,22.96,.13,.26)
    shard("Daughter crystal",6.76,7.45,.72,20.14,21.47,-.27,.64)
    shard("Daughter crystal",9.54,7.68,.70,20.4,21.66,.29,.13)


def auger(emit):
    def ring(radius,y,i,n):
        return (8+radius*math.cos(math.tau*i/n),y,8+radius*math.sin(math.tau*i/n))
    profile=((.12,.05),(.69,1.36),(.90,2.82),(.90,11.64),(1.32,12.14),(1.32,13.32))
    sides=10
    verts=[ring(rad,y,i,sides) for rad,y in profile for i in range(sides)]
    faces=[(tuple(range(sides)),"borer_rim")]
    for row in range(len(profile)-1):
        for i in range(sides):
            a=row*sides+i
            b=row*sides+(i+1)%sides
            faces.append(((a,b,b+sides,a+sides),"borer_rim"))
    faces.append((tuple(range(len(verts)-sides,len(verts))),"borer_rim"))
    emit("Turned arbor and pilot",verts,faces)
    # A continuous, bevel-ground ribbon. All sections share vertices across turns.
    verts=[]
    faces=[]
    segments=48
    for i in range(segments+1):
        t=i/segments
        angle=math.tau*2.78*t+.48
        y=.48+12.08*t
        radius=min(3.10,.42+t*10.3)
        root=min(.83,radius*.52)
        # A two-cell flight keeps both faces visible at either rotation of the cutter.
        for r,dy in ((root,-.45),(radius-.17,-.45),(radius,.02),(radius-.15,.45),(root,.45)):
            # A sixteenth of a model pixel softens the perfectly machined silhouette
            # without breaking the shared edges between successive sections.
            verts.append(tuple(round(n*16)/16 for n in (8+r*math.cos(angle),y+dy,8+r*math.sin(angle))))
        if i:
            for edge,mat in enumerate(("borer_rim","borer_silver","borer_edge","borer_silver","borer_rim")):
                a=(i-1)*5+edge
                b=(i-1)*5+(edge+1)%5
                faces.append(((a,b,b+5,a+5),mat))
    faces.append((tuple(range(5)),"borer_silver"))
    faces.append((tuple(range(len(verts)-5,len(verts))),"borer_silver"))
    emit("Ground helical flight",verts,faces)
