"""Old Flint and the Rift Hart. Local axes are +Y muzzle, +Z up, units in blocks."""
from math import cos, pi, sin
import random
import struct
import zlib

from mathutils import Vector


PALETTE = {
    'basalt': '39343f', 'slate': '615968', 'flint': '746b79', 'ash': '938797',
    'chip': 'aba0a1', 'fossil': 'bbaea1', 'split': '25202d', 'crease': '18141e',
    'stag': '453949', 'winter': '625465', 'char': '302635', 'pitch': '211925',
    'fallow': '837080', 'bib': 'ac9098', 'velvet': '66506a', 'antler': 'd2b9ad',
    'ivory_tip': 'ffe7d4', 'burr': '998080', 'hoofwall': 'c9ac9e',
    'geode': '391952', 'ore': '5521aa', 'rift': '9e31ff', 'iris': 'eb58ff',
    'vein': 'cd81ff', 'ultra': '5535ed', 'azurite': '448fff', 'glint': '8aeaff',
    'ember': 'ff950b', 'hot': 'ffdb53', 'spark': 'fffada', 'socket': '8a400e',
}
EMISSIVE = {'ember','hot','spark','rift','vein','iris','ultra','azurite','glint'}
ROCK = {'basalt','slate','flint','ash','chip','fossil','split','crease'}
BONE = {'antler','ivory_tip','burr','hoofwall'}


def write_skin(path):
    """Four pixel textures. Keep stone faces broken and coat markings broad and quiet."""
    rng = random.Random(7101)
    pixels = [[211 for x in range(128)] for y in range(128)]
    for tile, count, sizes, values in (
            (0, 880, (1, 2, 2, 3, 4), (143, 164, 177, 196, 214, 222, 241, 254)),
            (1, 392, (2, 2, 3, 4), (180, 188, 199, 203, 208, 220, 226, 231)),
            (2, 295, (1, 2, 3), (190, 200, 213, 222, 232, 242, 250)),
            (3, 440, (1, 2, 3), (204, 217, 230, 241, 249, 255))):
        dx, dy = 64*(tile%2), 64*(tile//2)
        for _ in range(count):
            x,y = rng.randrange(64), rng.randrange(64)
            w,h = rng.choice(sizes), rng.choice(sizes)
            if tile == 1:
                h += 2
            value = rng.choice(values)
            for j in range(h):
                for i in range(w):
                    pixels[dy+(y+j)%64][dx+(x+i)%64] = value
    def chunk(tag, data):
        return struct.pack('>I',len(data))+tag+data+struct.pack('>I',zlib.crc32(tag+data))
    raw = b''.join(b'\0'+bytes(row) for row in pixels)
    path.write_bytes(b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',128,128,8,0,0,0,0))
                     +chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b''))


def beam(c, name, bone, a, b, size, color, end=None, *, axis=(1,0,0), overlap=.008):
    """Square-cut beam with a fixed plane for the joint. Preserve the pixel silhouette."""
    a,b = Vector(a),Vector(b)
    d = (b-a).normalized()
    u = Vector(axis)
    if abs(d.dot(u)) > .95:
        u = Vector((0,1,0))
    v = d.cross(u).normalized()
    u = v.cross(d)
    points = [p + u*(x*w*.5) + v*(y*h*.5)
              for p,(w,h) in ((a-d*overlap,size),(b+d*overlap,end or size))
              for x,y in ((-1,-1),(1,-1),(1,1),(-1,1))]
    faces = [(3,2,1,0),(4,5,6,7)]+[(i,(i+1)%4,4+(i+1)%4,4+i) for i in range(4)]
    return c.mesh(name,bone,points,faces,color)


def box(c,name,bone,center,size,mat):
    x,y,z = center
    w,d,h = size
    return beam(c,name,bone,(x,y-d/2,z),(x,y+d/2,z),(w,h),mat,overlap=0)


def flint_legs(c):
    for row,(x,y,rake) in enumerate(((1.00,1.14,.17),(1.16,.02,-.07),(.98,-1.20,-.38))):
        for s in (-1,1):
            leg = f'leg{row}_{s}'
            hip = Vector((s*x,y,1.07))
            knee = Vector((s*(x+.41),y-.30+rake,.575))
            foot = Vector((s*(x+.52),y+rake,.12))
            thigh = knee-hip
            shin = foot-knee
            c.joint(leg+'0','body',hip)
            c.joint(leg+'1',leg+'0',thigh)
            c.joint(leg+'pad',leg+'1',shin)
            beam(c,'Basalt shoulder',leg+'0',(0,0,.035),thigh,(.49,.49),'basalt',(.42,.39),axis=(0,1,0))
            beam(c,'Knapped guard',leg+'0',(.12*s,.01,-.02),thigh+Vector((.11*s,0,.025)),
                 (.43,.22),'slate',(.39,.16),axis=(0,1,0))
            box(c,'Knuckle',leg+'1',(0,0,0),(.355,.365,.296),'split')
            beam(c,'Chisel shank',leg+'1',shin*.10,shin,(.37,.39),'basalt',(.32,.31))
            beam(c,'Shin cap',leg+'1',shin*.19+Vector((.08*s,.09,.0)),shin+Vector((.08*s,.07,.0)),
                 (.32,.25),'slate',(.33,.24))
            box(c,'Flat stone pad',leg+'pad',(0,.045,-.010),(.408,.47,.220),'slate')
            for digit in (-1,0,1):
                x0 = .139*digit
                reach = .36-.03*abs(digit)
                beam(c,'Chipped nail',leg+'pad',(x0,.148,.018),(x0,reach,-.023),
                     (.135,.156),'ash' if digit else 'chip',(.123,.128),overlap=0)


def flint(Creature):
    c=Creature('old_flint')
    # A low, dark body is visible under stepped cantilevered rows of bedding planes.
    c.shell('Recessed plastron','body',[
        (0,-2.02,.936,.67,.20),(0,-1.47,.97,1.16,.35),
        (0,-.36,1.01,1.305,.40),(0,.90,1.02,1.23,.40),(0,1.69,.92,.87,.25)
    ],'split','basalt')
    for i in range(5):
        box(c,'Ventral scute','body',(0,-1.42+i*.61,.68),(1.76,.556,.19),'basalt')
    flint_legs(c)
    def shelf(name,x,y,z,w,d,h,slope,tilt,mat,shift=0):
        def pos(f):
            return (x+f*shift,y+f*d,z+f*slope)
        obj=beam(c,name,'body',pos(-.5),pos(.5),(w,h),mat,(w*.955,h*.90))
        for v in obj.data.vertices:
            v.co.z += tilt*(v.co.x-x)
        obj.data.update()
    # The lower row casts a continuous shadow across the leg sockets.
    for i,(y,width,level,rise) in enumerate(((-1.79,2.39,1.10,.31),(-.98,2.99,1.24,.23),
            (-.12,3.15,1.32,.08),(.76,3.09,1.28,-.08),(1.41,2.44,1.23,-.29))):
        shelf('Bedrock',0,y,level,width,1.04,.36,rise,0,'basalt')
        for s in (-1,1):
            shelf('Broken lower ledge',s*width*.382,y+s*.072,level+.054,
                  width*.265,1.11,.25,rise,-s*.18,'slate' if (i+s)%2 else 'basalt',.09*s)
    for i,(y,width,z,rise) in enumerate(((-1.864,2.20,1.29,.36),(-1.09,3.18,1.518,.29),
            (-.16,3.394,1.59,.128),(.695,3.13,1.573,-.107),(1.337,2.354,1.473,-.275))):
        shelf('Mantle',.028,y,z,width*.71,1.10,.32,rise,-.017,'slate')
        for s in (-1,1):
            offset=(.091 if i%2 else -.062)*s
            shelf('Folded eave',s*width*.374,y+offset,z-.048,width*.33,
                  1.14,.223,rise*.92,-s*.217,'flint' if (i+s)%2 else 'slate',s*.075)
            if (i==2 or i==3 and s==1 or i==1 and s==-1):
                shelf('Cleft slab corner',s*width*.423,y+offset-.18,z+.049,
                      .53,.546,.13,rise*.46,-s*.201,'ash',s*.052)
    for x,y,z,w,d,h,rise,tilt,mat in (
        (-.42,-1.03,1.704,1.42,1.325,.184,.31,.162,'slate'),
        (.646,-.728,1.738,1.15,1.61,.204,.314,-.189,'flint'),
        (-.86,.20,1.774,.955,1.184,.181,.117,.20,'flint'),
        (.16,.02,1.822,1.221,1.582,.215,.076,-.085,'flint'),
        (.87,.594,1.739,.810,1.208,.182,-.259,-.192,'slate'),
        (-.263,.928,1.779,1.31,.882,.197,-.213,.033,'flint'),
        (-.18,-.076,1.965,.71,1.07,.16,.147,.11,'ash'),
        (.384,.218,1.947,.571,.83,.157,-.119,-.10,'flint'),
        (-.85,-.011,1.886,.49,.71,.107,.074,.174,'ash')):
        shelf('Split summit',x,y,z,w,d,h,rise,tilt,mat)
    # Two tiny fires burn inside a slit, visible from both the front and sides.
    c.joint('skull','body',(0,1.354,1.066))
    box(c,'Recessed skull','skull',(0,.63,-.158),(1.24,1.12,.47),'crease')
    beam(c,'Lower mandible','skull',(0,.41,-.397),(0,1.237,-.45),(1.54,.315),'basalt',(1.297,.257))
    box(c,'Chin facet','skull',(0,1.221,-.453),(1.216,.096,.253),'slate')
    beam(c,'Visor shadow','skull',(0,.17,.201),(0,1.355,-.072),(1.91,.25),'split',(1.511,.095))
    beam(c,'Cleaved shield','skull',(0,.043,.395),(0,1.517,.005),(1.915,.343),'flint',(1.58,.175))
    beam(c,'Brow ridge','skull',(0,.235,.535),(0,1.427,.102),(1.28,.184),'ash',(.951,.083))
    for s in (-1,1):
        beam(c,'Temple overhang','skull',(s*.931,.044,.355),(s*.787,1.186,.034),
             (.501,.32),'slate',(.284,.162))
        box(c,'Eye well','skull',(s*.539,1.137,-.211),(.223,.21,.131),'socket')
        box(c,'Amber eye','skull',(s*.589,1.184,-.206),(.152,.159,.105),'ember')
        box(c,'Citrine','skull',(s*.633,1.226,-.199),(.088,.091,.086),'hot')
        box(c,'Spark','skull',(s*.66,1.259,-.187),(.043,.043,.048),'spark')
        beam(c,'Ochre seam','skull',(s*.719,.71,-.341),(s*.60,1.244,-.408),
             (.052,.143),'flint',(.047,.183))
        beam(c,'Corner flake','skull',(s*.657,.979,.254),(s*.562,1.405,.11),
             (.262,.081),'ash',(.195,.054))
    return c


def hart_legs(c):
    for row in (0,1):
        for s in (-1,1):
            leg=f'leg{row}_{s}'
            hip=Vector((s*.313,-.742 if row else .59,1.89))
            knee=Vector((s*.365,-.976 if row else .626,1.035 if row else 1.081))
            heel=Vector((s*.398,-1.11 if row else .607,.183))
            thigh=knee-hip
            shin=heel-knee
            c.joint(leg+'0','body',hip)
            c.joint(leg+'1',leg+'0',thigh)
            c.joint(leg+'pad',leg+'1',shin)
            a,b=leg+'0',leg+'1'
            if row:
                stifle=Vector((s*.041,.179,-.472))
                beam(c,'Haunch',a,(0,-.065,.269),stifle,(.397,.571),'stag',(.364,.44))
                beam(c,'Flank blaze',a,(s*.154,-.273,.122),stifle+Vector((s*.111,-.154,.034)),
                     (.129,.242),'winter',(.122,.29))
                beam(c,'Hind thigh',a,stifle+Vector((0,.05,.07)),thigh,(.315,.319),'char',(.22,.222))
                beam(c,'Hock',b,(0,0,.10),shin*.195,(.27,.303),'winter',(.228,.235))
            else:
                beam(c,'Shoulder',a,(0,-.028,.219),thigh,(.379,.458),'stag',(.226,.25))
                beam(c,'Foreleg',a,(s*.055,.067,.09),thigh*.753,(.313,.365),'char',(.27,.282))
                box(c,'Carpus',b,(0,0,.014),(.257,.265,.264),'winter')
            beam(c,'Cannon',b,(0,0,0),shin,(.162,.184),'char',(.143,.15))
            beam(c,'Lower stocking',b,shin*.632,shin,(.157,.165),'winter',(.166,.178))
            box(c,'Fetlock',leg+'pad',(0,-.022,.088),(.207,.203,.176),'stag')
            for digit in (-1,1):
                x=.054*digit
                beam(c,'Cloven hoof',leg+'pad',(x,.014,.02),(x,.014,-.183),
                     (.099,.214),'hoofwall',(.105,.259),overlap=0)


def crystal(c, bone, a, b, radius):
    """Seven prism faces with a stepped root, a skew tip and a cold rim."""
    a,b=Vector(a),Vector(b)
    d=(b-a).normalized()
    u=d.cross(Vector((0,1,0))).normalized()
    v=d.cross(u)
    points=[]
    for t,r in ((0,.73),(.38,1),(.79,.84)):
        for i in range(7):
            angle=i*2*pi/7
            points.append(a.lerp(b,t)+radius*r*(cos(angle)*u+sin(angle)*v))
    points.append(b+radius*(u*.21+v*.14))
    faces=[tuple(reversed(range(7)))]
    colors=['geode']
    for k,band in enumerate((('ore','rift','ore','ultra','rift','ore','vein'),
                             ('ultra','ore','ultra','azurite','ore','rift','ultra'))):
        for i,mat in enumerate(band):
            p,q=k*7+i,k*7+(i+1)%7
            faces.extend(((p,q,p+7),(p+7,q,q+7)))
            colors.extend((mat, ('rift','ultra','azurite','glint','ultra','ore','azurite')[i] if k else band[(i+1)%7]))
    for i in range(7):
        faces.append((14+i,14+(i+1)%7,21))
    colors.extend(('azurite','ultra','azurite','glint','azurite','ultra','glint'))
    obj=c.mesh('Infinity prism',bone,points,faces,colors[0])
    for name in dict.fromkeys(colors[1:]):
        if name!=colors[0]:
            obj.data.materials.append(c.stone_materials[name])
    for face,mat in zip(obj.data.polygons,colors):
        face.material_index=obj.data.materials.find(mat)


def vein(c,bone,points,width):
    for i,(a,b) in enumerate(zip(points,points[1:])):
        radius=width*(1.17-i/len(points)*.61)
        beam(c,'Violet fracture',bone,a,b,(radius,radius),'vein' if i%4==1 else 'rift',
             (radius*.79,radius*.79),overlap=.003)


def stance(c, move, t):
    """Seat each leg inside its shoulder. Keep the loaded feet flat during a stride."""
    bones=c.bones
    root=bones['body']
    flint=c.name=='old_flint'
    if flint and move=='arrive':
        return  # The leg pairs intentionally fold under the submerged shell.
    if flint and move=='roll':
        # The roll pivots on the edge of the shield, then on its folded legs.
        # Follow the convex support point through the turn, on either side.
        from mathutils import Matrix
        transforms={'body':root.rotation_euler.to_matrix().to_4x4()}
        for key,obj in bones.items():
            if key=='body':
                continue
            parent=obj.parent.name.rsplit('.',1)[-1]
            transforms[key]=transforms[parent] @ Matrix.LocRotScale(obj.location,obj.rotation_euler,None)
        root.location.z=-min((transforms[obj.parent.name.rsplit('.',1)[-1]] @ v.co).z
                             for obj in c.meshes for v in obj.data.vertices)
        return
    body=root.rotation_euler.to_matrix()
    for row in range(3 if flint else 2):
        for s in (-1,1):
            leg=f'leg{row}_{s}'
            thigh,shin,pad=(bones[leg+k] for k in ('0','1','pad'))
            upper=body @ thigh.rotation_euler.to_matrix()
            lower=upper @ shin.rotation_euler.to_matrix()
            anchor=root.location+body @ thigh.location+upper @ shin.location+lower @ pad.location
            lift=0
            if move=='walk':
                swing=sin(2*pi*t+(row+(s>0))*pi)
                lift=(.118 if flint else .172)*max(0,swing)
            elif not flint and move=='charge' and row==0 and s==-1:
                lift=max(0,anchor.z-.183)
            dz=(.120 if flint else .183)+lift-anchor.z
            # Allow some shoulder travel. Carry the rest into the ankle instead
            # of detaching the top of the leg when pitching forward.
            shoulder=min(.17,max(-.17,dz))
            thigh.location += body.transposed() @ Vector((0,0,shoulder))
            shin.location += upper.transposed() @ Vector((0,0,dz-shoulder))
            pad.rotation_euler=lower.transposed().to_euler()


def crown(c):
    # One clean branching beam and a shorter crooked side eaten away by ore.
    paths=[
        [(0.15,0,.163),(.36,-.019,.525),(.876,-.093,.702),(.886,-.155,1.115),(.705,-.114,1.588)],
        [(.88,-.152,1.119),(1.252,-.152,1.386),(1.236,-.11,1.577)],
        [(-.165,.017,.167),(-.376,-.005,.486),(-.992,-.107,.665),(-.983,-.093,1.002),
         (-.712,-.095,1.149),(-.69,-.099,1.407)],
        [(-.551,-.041,.535),(-.553,.021,.835)]
    ]
    for i,path in enumerate(paths):
        for j,(a,b) in enumerate(zip(path,path[1:])):
            size=(.15 if i in (0,2) else .113)-.009*j
            color='ivory_tip' if j==len(path)-2 else 'antler'
            if i==2 and j<4:
                color=['velvet','velvet','geode','burr'][j]
            if i==3:color='antler'
            beam(c,'Crooked tine','skull',a,b,(size,size),color,(size-.01,size-.008),
                 axis=(0,1,0),overlap=.033 if j<len(path)-2 else .015)
    vein(c,'skull',[(-.183,.09,.143),(-.23,.086,.312),(-.323,.077,.375),
                    (-.41,.072,.496),(-.553,.032,.492),(-.651,.022,.587),
                    (-.77,.002,.568),(-.869,-.021,.67),(-1.011,-.033,.683),
                    (-.963,-.015,.802),(-.99,-.025,.976),(-.861,-.023,1.019),
                    (-.807,-.019,1.119),(-.72,-.019,1.112)],.035)
    for a,b,r in (((-.562,-.027,.559),(-.664,-.12,.695),.061),
                  ((-.805,-.091,.628),(-.86,-.109,.77),.052),
                  ((-.968,-.088,.707),(-1.092,.036,.725),.061),
                  ((-.963,-.076,.895),(-.855,.025,.985),.066),
                  ((-.867,-.088,1.068),(-.825,-.001,1.209),.054)):
        crystal(c,'skull',a,b,r)


def hart(Creature,materials):
    c=Creature('rift_hart')
    c.stone_materials=materials
    beam(c,'Winter coat','body',(0,-.97,1.858),(0,.723,1.895),(.756,.703),'char',(.776,.826))
    beam(c,'Rib cage','body',(0,-.525,1.869),(0,.635,1.879),(.777,.587),'stag',(.865,.844))
    beam(c,'Croup','body',(0,-1.079,1.905),(0,-.613,1.839),(.687,.583),'stag',(.861,.702))
    beam(c,'Stag tail','body',(0,-.962,2.012),(0,-1.229,2.322),(.243,.263),'winter',(.224,.237))
    beam(c,'Pale flag','body',(0,-1.167,2.192),(0,-1.246,2.33),(.251,.26),'bib')
    box(c,'Brisket','body',(0,.692,1.953),(.551,.42,.752),'winter')
    hart_legs(c)
    c.joint('neck0','body',(0,.536,2.01))
    c.joint('neck1','neck0',(0,.254,.739))
    c.joint('skull','neck1',(0,.136,.419))
    beam(c,'Nape','neck0',(0,-.081,-.078),(0,.269,.829),(.713,.698),'stag',(.459,.489))
    beam(c,'Throat','neck1',(0,-.037,-.07),(0,.122,.457),(.472,.52),'char',(.428,.458))
    beam(c,'Dewlap','neck0',(0,.263,-.339),(0,.452,.74),(.358,.241),'winter',(.275,.151))
    beam(c,'Chest blaze','neck0',(0,.361,-.248),(0,.433,.378),(.268,.11),'fallow',(.348,.152))
    box(c,'Gorget','neck0',(0,.391,-.038),(.372,.115,.235),'bib')
    beam(c,'Throat blaze','neck1',(0,.176,-.037),(0,.32,.334),(.236,.112),'winter',(.169,.075))
    for i in range(4):
        beam(c,'Raised hackles','neck0',(0,-.119+i*.098,.095+i*.158),
             (0,-.382+i*.121,.036+i*.172),(.504-i*.051,.228),'char',(.389-i*.035,.122))
    box(c,'Poll','skull',(0,.042,.012),(.526,.503,.445),'stag')
    box(c,'Forehead','skull',(0,.241,.094),(.487,.227,.225),'char')
    beam(c,'Square muzzle','skull',(0,.214,-.025),(0,.733,-.112),(.355,.274),'winter',(.302,.216))
    box(c,'Chin','skull',(0,.433,-.173),(.307,.553,.109),'fallow')
    box(c,'Nose','skull',(0,.729,-.082),(.327,.151,.154),'pitch')
    box(c,'Lip','skull',(0,.735,-.185),(.286,.094,.055),'char')
    for s in (-1,1):
        box(c,'Jowl','skull',(s*.21,.151,-.078),(.138,.293,.251),'char')
        ear=c.joint('ear'+str(s),'skull',(s*.189,-.105,.058))
        beam(c,'Ear',ear,(0,0,0),(s*.367,-.09,.26),
             (.165,.213),'pitch',(.108,.19),axis=(0,1,0))
        beam(c,'Ear velvet',ear,(s*.087,.062,.066),(s*.341,-.008,.254),
             (.065,.117),'velvet',(.039,.096),axis=(0,1,0))
        box(c,'Socket','skull',(s*.191,.287,.039),(.173,.174,.139),'geode')
        box(c,'Awakened eye','skull',(s*.223,.326,.046),(.137,.126,.091),'rift')
        box(c,'Burning iris','skull',(s*.253,.35,.047),(.083,.084,.067),'iris')
        box(c,'Corneal flare','skull',(s*.275,.37,.06),(.047,.05,.04),'vein')
        beam(c,'Brow','skull',(s*.123,.359,.114),(s*.283,.322,.151),
             (.111,.065),'stag',(.123,.086),axis=(0,1,0))
    crown(c)
    # Fracture follows the muzzle, neck, and shoulder on distinct moving bones.
    vein(c,'skull',[(-.271,.262,.03),(-.288,.208,-.058),(-.282,.111,-.086),(-.276,.081,-.159),
                    (-.264,-.025,-.182),(-.21,-.101,-.227)],.024)
    vein(c,'skull',[(-.285,.16,-.075),(-.289,.182,-.148),(-.27,.215,-.196)],.017)
    vein(c,'neck1',[(-.209,.087,.321),(-.213,.006,.218),(-.225,.031,.159),
                    (-.234,-.121,.043),(-.236,-.132,-.059)],.024)
    seam=[(-.23,.139,.748),(-.262,.049,.611),(-.275,.064,.525),
          (-.302,-.078,.424),(-.309,-.12,.294),(-.334,-.246,.218),(-.353,-.259,.136)]
    vein(c,'neck0',seam,.034)
    vein(c,'neck0',[seam[3],(-.295,.052,.339),(-.32,.071,.241)],.021)
    # The broken ribs around the geode create a recessed dark border around its light.
    box(c,'Broken geode','body',(-.414,.157,2.114),(.223,.696,.426),'geode')
    for i,(y,z,dy,dz) in enumerate(((-.27,2.22,.276,-.077),(-.239,1.929,.19,.119),
            (-.088,1.788,.139,.177),(.106,1.861,.259,.065),(.361,1.881,.13,.209),
            (.378,2.111,.158,.15),(.41,2.239,.109,.115))):
        beam(c,'Fractured pelt','body',(-.449,y,z),(-.52,y+dy,z+dz),(.149,.13),
             'char' if i%2 else 'stag',(.147,.087))
    for a,b,r in (((-.413,.31,2.154),(-.798,-.072,2.697),.132),
                  ((-.364,.405,2.232),(-.569,.19,2.64),.109),
                  ((-.443,.107,2.137),(-.818,-.153,2.454),.116),
                  ((-.48,.296,2.034),(-.679,.27,2.355),.108),
                  ((-.479,.001,2.03),(-.665,-.228,2.264),.078),
                  ((-.397,-.037,2.163),(-.541,-.333,2.366),.062),
                  ((-.35,.17,2.219),(-.488,-.069,2.47),.079),
                  ((-.48,.067,2.036),(-.711,.028,2.118),.074)):
        crystal(c,'body',a,b,r)
    vein(c,'body',[(-.427,-.493,2.113),(-.411,-.321,2.133),(-.501,-.223,2.061),
                   (-.539,-.127,2.111),(-.541,.062,2.003),(-.54,.208,2.135),
                   (-.521,.361,2.122),(-.393,.449,2.287),(-.32,.488,2.301)],.039)
    vein(c,'body',[(-.514,.133,2.09),(-.543,.061,1.972),(-.502,.133,1.873),
                   (-.421,.04,1.794),(-.414,.061,1.699)],.03)
    return c
