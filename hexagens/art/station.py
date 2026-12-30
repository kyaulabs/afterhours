"""A walk-on induction pad. Deck height and the highest contact are in model pixels."""
import math

FINISHES={"pad_cast":"373843","pad_edge":"62616a","pad_lower":"262934","pad_gasket":"1d1e24",
          "pad_copper":"ae6944","pad_copper_edge":"cf8052","pad_brass":"c5934b","pad_highlight":"e5bc77",
          "pad_socket":"191b22","pad_lamp":"46f0f4","pad_glass":"207e8a"}


def build(emit):
    def outline(cx,cz,w,d,clip):
        x,z=cx-w/2,cz-d/2
        return [(x+clip,z),(x+w-clip,z),(x+w,z+clip),(x+w,z+d-clip),
                (x+w-clip,z+d),(x+clip,z+d),(x,z+d-clip),(x,z+clip)]

    def loft(name,rings,materials,bottom,top):
        n=len(rings[0][1])
        vertices=[(x,y,z) for y,rim in rings for x,z in rim]
        faces=[(tuple(range(n)),bottom)]
        for row,mat in enumerate(materials):
            for i in range(n):
                a=row*n+i
                b=row*n+(i+1)%n
                faces.append(((a,b,b+n,a+n),mat))
        faces.append((tuple(range(len(vertices)-n,len(vertices))),top))
        emit(name,vertices,faces)

    def casting(name,cx,cz,w,d,clip,y,h,bevel,side,edge,top):
        border=outline(cx,cz,w,d,clip)
        inset=outline(cx,cz,w-2*bevel,d-2*bevel,max(.02,clip-bevel*.55))
        loft(name,[(y,border),(y+h-bevel,border),(y+h,inset)],[side,edge],side,top)

    casting("Ground pan",8,8.4,15.74,14.94,.83,0,1.96,.14,"pad_lower","pad_edge","pad_cast")
    # The shaded socket is cut into an outer skirt: the back wall sits behind the opening.
    for x in (3.63,12.37):
        casting("Split socket fascia",x,.43,6.68,.66,.23,.15,1.85,.08,"pad_cast","pad_edge","pad_cast")
    casting("Rear rail",8,15.59,14.5,.60,.22,.15,1.86,.10,"pad_cast","pad_edge","pad_cast")
    for x in (.43,15.57):
        casting("Side rail",x,8,.62,14.1,.24,.15,1.86,.09,"pad_cast","pad_edge","pad_cast")
    casting("Deck insulator",8,8,15.68,15.66,.8,1.96,.20,.08,"pad_gasket","pad_cast","pad_cast")

    # Recess lips are hollow rings with real inward-sloping faces.
    def rim(name,outer,inner,y,h,lip,finish):
        n=len(outer)
        verts=[(x,height,z) for height,ring in ((y,outer),(y+h,outer),(y+h,inner),(y+lip,inner)) for x,z in ring]
        faces=[]
        for row,mat in enumerate((finish,"pad_copper_edge",finish,finish)):
            for i in range(n):
                a=row*n+i; b=row*n+(i+1)%n
                faces.append(((a,b,((row+1)%4)*n+(i+1)%n,((row+1)%4)*n+i),mat))
        emit(name,verts,faces)
    for x in (4.22,11.78):
        well=outline(x,8,5.94,12.1,.76)
        inner=outline(x,8,4.95,11.12,.48)
        rim("Rolled copper tread bezel",well,inner,2.16,.37,.08,"pad_copper")
        casting("Inset copper footwell",x,8,4.98,11.14,.47,2.16,.18,.06,"pad_copper","pad_copper_edge","pad_copper")
        for z in (3.65,6.54,9.46,12.35):
            casting("Brass contact cleat",x,z,4.42,.86,.17,2.34,.57,.12,"pad_brass","pad_highlight","pad_brass")
        # Dark return groove separates each copper pan from the centre insulator.
        casting("Return channel",x-(2.25 if x<8 else -2.25),8,.43,9.95,.12,2.16,.21,.05,
                "pad_gasket","pad_gasket","pad_gasket")
    for x in (1.32,14.68):
        for z in (1.32,14.68):
            casting("Corner bumper",x,z,2.63,2.63,.56,.05,2.36,.11,"pad_cast","pad_edge","pad_cast")
            casting("Corner brass insert",x,z,2.67,2.67,.57,.60,.28,.04,"pad_brass","pad_brass","pad_brass")
            casting("Chamfered corner cap",x,z,2.72,2.72,.60,2.38,.62,.16,"pad_cast","pad_edge","pad_cast")
    for x in (4.23,11.77):
        for z in (.99,15.01):
            casting("Indicator gasket",x,z,2.36,.69,.11,2.16,.17,.06,"pad_gasket","pad_edge","pad_gasket")
            casting("Tinted lamp surround",x,z,2.06,.44,.07,2.32,.06,.025,"pad_glass","pad_glass","pad_glass")
            casting("Cyan indicator",x,z,1.79,.32,.05,2.38,.045,.015,"pad_lamp","pad_lamp","pad_lamp")
    # Hollow hexagonal brass inlay over an inset copper center.
    def hexagon(radius):
        return [(8+radius*math.cos(i*math.tau/6),8+radius*math.sin(i*math.tau/6)) for i in range(6)]
    rim("Hex collar",hexagon(1.26),hexagon(.71),2.16,.53,.08,"pad_brass")
    loft("Copper assay mark",[(2.16,hexagon(.71)),(2.48,hexagon(.71))],["pad_copper"],"pad_copper","pad_copper")
    for x in (2.0,14.0):
        casting("Front bumper stripe",x,.21,3.5,.39,.12,.54,.45,.06,"pad_brass","pad_brass","pad_copper")
    # A copper-lined horizontal feedthrough. The recess has four inner walls and a deep back.
    def port_frame():
        outer=[(7,.26),(9,.26),(9,1.99),(7,1.99)]
        inner=[(7.27,.51),(8.73,.51),(8.73,1.74),(7.27,1.74)]
        rings=[(.03,outer),(.03,inner),(.55,inner),(.55,outer)]
        verts=[(x,y,z) for z,ring in rings for x,y in ring]
        faces=[]
        for row,mat in enumerate(("pad_copper_edge","pad_copper","pad_lower","pad_copper")):
            for i in range(4):
                a=row*4+i;b=row*4+(i+1)%4
                faces.append(((a,b,((row+1)%4)*4+(i+1)%4,((row+1)%4)*4+i),mat))
        emit("Recessed feed socket",verts,faces)
    port_frame()
    casting("Socket back",8,.70,1.99,.22,.04,.26,1.72,.04,"pad_socket","pad_socket","pad_socket")
