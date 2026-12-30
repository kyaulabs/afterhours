"""The two-block Hex Workbench. Coordinates read left to right from its operating face."""
import math
from mathutils import Vector


def build(emit, primary):
    offset=0 if primary else 16
    def mesh(name,verts,faces):
        # Minecraft's positive X points left when the player faces the north side.
        emit(name,[(16-(x-offset),y,z) for x,y,z in verts],faces)

    def body(name,x,z,w,d,y,h,mat="pad_cast",rim="pad_edge",clip=.15,bevel=.08):
        def corners(inset):
            a,b=x-w/2+inset,z-d/2+inset
            W,D=w-2*inset,d-2*inset
            c=max(.015,min(clip-inset*.6,W*.40,D*.40))
            return [(a+c,b),(a+W-c,b),(a+W,b+c),(a+W,b+D-c),(a+W-c,b+D),(a+c,b+D),(a,b+D-c),(a,b+c)]
        bevel=min(bevel,h*.40,w*.20,d*.20)
        rings=[(y,corners(0)),(y+h-bevel,corners(0)),(y+h,corners(bevel))]
        verts=[(vx,vy,vz) for vy,ring in rings for vx,vz in ring]
        faces=[(tuple(range(8)),mat),(tuple(range(16,24)),mat)]
        for row,finish in enumerate((mat,rim)):
            for i in range(8):
                a=row*8+i;b=row*8+(i+1)%8
                faces.append(((a,b,b+8,a+8),finish))
        mesh(name,verts,faces)

    def tube(name,start,end,r,finish,sides=8,endr=None):
        a,b=Vector(start),Vector(end)
        axis=(b-a).normalized()
        e=axis.cross(Vector((0,1,0)) if abs(axis.y)<.85 else Vector((1,0,0))).normalized()
        f=axis.cross(e)
        verts=[tuple(p+radius*(e*math.cos(i*math.tau/sides)+f*math.sin(i*math.tau/sides)))
               for p,radius in ((a,r),(b,r if endr is None else endr)) for i in range(sides)]
        faces=[(tuple(range(sides)),finish),(tuple(range(sides,2*sides)),finish)]
        for i in range(sides):
            j=(i+1)%sides
            faces.append(((i,j,j+sides,i+sides),finish))
        mesh(name,verts,faces)

    def bolt(x,y,z,r=.22):
        tube("Hex bolt",(x,y,z),(x,y+.16,z),r,"pad_brass",6)
    start,end=offset,offset+16
    cx=(start+end)/2
    outer=1 if primary else 31
    body("Load frame",cx,8,15.97,15.2,10.53,1.16,"pad_lower","pad_edge",.3)
    body("Steel deck",cx,8,15.96,15.38,11.68,.64,"pad_cast","pad_edge",.29,.15)
    for z in (1.4,14.6):
        body("Square leg",outer,z,1.2,1.5,.54,10.5)
        body("Brass foot",outer,z,1.77,1.98,0,.92,"pad_brass","pad_highlight",.2)
        body("Corner guard",outer,z,1.88,2.55,10.7,1.94,"pad_cast","pad_edge",.43,.22)
        tube("Corner stud",(outer,11.43,z-1.32),(outer,11.43,z-1.2),.245,"pad_brass",6)
        tube("Diagonal stay",(outer,8.02,z),(outer,10.4,4.8 if z<8 else 11.2),.42,"pad_cast",4)
    for z in (1.5,14.55):
        body("Lower shelf rail",cx,z,15.96,.68,1.34,.67)
    for x in (start+2.2,start+5.5,start+9.0,start+12.5):
        body("Slatted rack",x,8,1.04,12.6,1.43,.40,"pad_cast","pad_edge",.1)
    # Reserve a full face texel for each graduation. Sub-pixel marks used to
    # overwrite the entire brass strip when both snapped to the same row.
    body("Brass rule",cx,.25,12.5,.5,10.5,1.5,"pad_brass","pad_highlight",.15,.08)
    for index in range(1,12):
        x=cx-6+index
        height=1 if index%3==0 else .5
        body("Rule graduation",x+.25,.14,.48,.28,12-height,height,"pad_copper","pad_copper",.05,.035)
    lampx=2.18 if primary else 29.82
    body("Pilot light bezel",lampx,.20,1.72,.38,11,.74,"pad_gasket","pad_edge",.09)
    body("Cyan front pilot",lampx,.08,1.20,.15,11.0,.50,"pad_lamp","pad_lamp",.04,.025)
    # The central leg carries the joint between the vise and electronics bays.
    if primary:
        body("Center upright",15.5,1.5,1,1.25,1.86,8.7,"pad_cast","pad_edge",.12)
        body("Center gusset",15.5,1.5,1,1.5,9.24,1.29,"pad_edge","pad_cast",.12)
    body("Rear pilot",outer,13.8,1.14,.49,12.63,.06,"pad_lamp","pad_glass",.07,.02)
    if primary:
        body("Vise tooling plate",6.5,8.3,8.22,10.95,12.32,.45,"pad_edge","borer_silver",.58,.14)
        for x in (3.1,9.85):
            for z in (3.71,12.85):bolt(x,12.77,z,.27)
        body("Vise slide",6.6,8.5,6.7,5.75,12.77,.84,"pad_copper","pad_copper_edge",.34,.17)
        for x in (4.7,8.5):
            body("Jaw casting",x,8.5,1.74,5.8,13.45,2.28,"pad_copper","pad_copper_edge",.34,.22)
            body("Hardened vise jaw",x+(.38 if x<6 else -.38),8.5,.98,5.74,15.53,.45,"borer_silver","borer_edge",.2,.14)
        tube("Traverse screw",(2.45,14.32,7.97),(9.9,14.32,7.97),.31,"borer_rim",10)
        for i in range(10):
            ax=5.44+i*.253
            tube("Screw thread flank",(ax,14.32,7.97),(ax+.09,14.32,7.97),.32,"borer_silver",10,.43)
            tube("Screw thread lead",(ax+.09,14.32,7.97),(ax+.21,14.32,7.97),.43,"borer_rim",10,.32)
        tube("Screw hub",(2.22,14.32,7.97),(3.37,14.32,7.97),.53,"pad_brass")
        tube("Sliding T-handle",(2.32,14.32,6.04),(2.32,14.32,9.94),.145,"pad_brass")
        for z in (6.0,9.8):tube("Handle stop",(2.32,14.32,z),(2.32,14.32,z+.31),.26,"pad_highlight")
        body("Parts tray",13.36,7.4,3.5,4.5,12.32,.24,"pad_gasket","pad_brass",.18)
        for x in (11.71,13.36,15.01):body("Tray divider",x,7.4,.14,4.45,12.54,.74,"pad_brass","pad_highlight",.03)
        for z in (5.24,7.45,9.55):body("Tray side",13.36,z,3.4,.14,12.54,.74,"pad_brass","pad_highlight",.03)
        for x,z,mat in ((12.4,6.3,"borer_silver"),(14.24,8.55,"pad_copper"),(12.6,8.45,"borer_rim"),(14.1,6.55,"pad_brass")):
            body("Loose fitting",x,z,.67,.67,12.55,.46,mat,mat,.14)
        return

    body("Drawer carcass",23.65,5.4,14.1,8.5,8.65,1.88,"pad_lower","pad_edge",.19)
    for x in (20.25,27.12):
        body("Shallow drawer",x,1.2,6.68,.55,8.76,1.57,"pad_cast","pad_edge",.16)
        body("Drawer pull",x,.80,2.68,.41,9.22,.43,"pad_brass","pad_highlight",.07)
        for dx in (-2.89,2.89):
            tube("Drawer rivet",(x+dx,9.1,.90),(x+dx,9.1,.97),.15,"pad_brass",6)
    body("Socket plate",22.48,8,10.4,11.45,12.32,.36,"pad_edge","borer_silver",.53,.14)
    for x in (17.87,27.05):
        for z in (3.1,12.91): bolt(x,12.68,z,.25)
    cx,cz=22.45,8
    def polygon_ring(name,inner,outer,y,h,finish):
        verts=[(cx+r*math.cos(i*math.tau/6),yy,cz+r*math.sin(i*math.tau/6))
               for r,yy in ((outer,y),(outer,y+h),(inner,y+h),(inner,y)) for i in range(6)]
        faces=[]
        for row in range(4):
            for i in range(6):
                j=(i+1)%6
                faces.append(((6*row+i,6*row+j,6*((row+1)%4)+j,6*((row+1)%4)+i),finish))
        mesh(name,verts,faces)
    polygon_ring("Hex socket casting",3.95,4.62,12.68,.66,"pad_cast")
    polygon_ring("Conductive ring",3.35,3.86,12.68,.85,"pad_brass")
    for i in range(6):
        a=i*math.tau/6
        x=cx+3.7*math.cos(a);z=cz+3.7*math.sin(a)
        body("Clamping lug",x,z,.94,1.03,12.84,1.0,"pad_brass","pad_highlight",.13)
        tube("Copper contact finger",(x,13.27,z),(cx+2.89*math.cos(a),13.27,cz+2.89*math.sin(a)),.28,"pad_copper",6)
    tube("Hex carrier",(cx,12.68,cz),(cx,13.03,cz),2.02,"pad_cast",6)
    tube("Illuminated circuit edge",(cx,13.03,cz),(cx,13.19,cz),2.04,"pad_lamp",6)
    tube("Fitted module",(cx,13.19,cz),(cx,13.53,cz),2.04,"violet",6)
    body("Controller die",cx,cz,.98,.98,13.53,.14,"pad_lamp","pad_glass",.09)
    for i in range(6):
        a=i*math.tau/6
        tube("Etched trace",(cx+.76*math.cos(a),13.55,cz+.76*math.sin(a)),(cx+1.43*math.cos(a),13.55,cz+1.43*math.sin(a)),.047,"pad_lamp",4)
    body("Probe recess",29.25,8,2.27,10.45,12.32,.32,"pad_socket","pad_edge",.32)
    for z in (5.15,10.8): body("Probe saddle",29.25,z,1.69,.46,12.64,.36,"pad_brass","pad_highlight",.07)
    def probe(name,z1,z2,r1,r2,mat):
        tube(name,(29.25,13.27,z1),(29.25,13.27,z2),r1,mat,10,r2)
    probe("Copper probe grip",6.48,11.44,.49,.55,"pad_copper")
    probe("Rear ferrule",10.94,11.52,.57,.54,"pad_brass")
    probe("Brass ferrule",6.27,6.91,.56,.54,"pad_brass")
    probe("Probe glow ring",6.52,6.63,.58,.58,"pad_lamp")
    probe("Probe needle",4.0,6.27,.06,.28,"borer_silver")
    body("Bench power unit",27.58,7.7,5.22,4.0,1.88,2.92,"pad_cast","pad_edge",.27,.16)
    body("Power grille",27.58,5.66,3.8,.17,2.53,1.56,"pad_socket","pad_edge",.15)
    for i in range(4):body("Supply light",26.43+i*.76,5.53,.24,.12,2.75,1.04,"pad_lamp","pad_glass",.037)
    path=[(19.5,8.65,6.8),(19.5,6.1,6.8),(19.8,5.14,6.8),(20.6,4.25,6.8),(21.65,3.8,6.8),(24.97,3.8,6.8)]
    # Sweep one closed sleeve through the elbow so the bend has a continuous wall.
    rings=[]
    for i,p in enumerate(path):
        tangent=Vector(path[min(i+1,len(path)-1)])-Vector(path[max(i-1,0)])
        across=Vector((-tangent.y,tangent.x,0)).normalized()
        rings.append([Vector(p)+.46*(across*math.cos(a)+Vector((0,0,math.sin(a))))
                      for a in (j*math.tau/8 for j in range(8))])
    faces=[(tuple(range(8)),"pad_lower"),(tuple(range(len(path)*8-8,len(path)*8)),"pad_lower")]
    for row in range(len(path)-1):
        for i in range(8):
            a=row*8+i
            b=row*8+(i+1)%8
            faces.append(((a,b,b+8,a+8),"pad_lower"))
    mesh("Power conduit",[point for ring in rings for point in ring],faces)
    for x in (22.2,22.7,23.2,23.7,24.55):
        tube("Conduit ferrule",(x,3.8,6.8),(x+.22,3.8,6.8),.40,"pad_edge" if x<24.5 else "pad_copper")
