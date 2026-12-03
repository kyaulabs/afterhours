"""Pose and sample the rigid Blender joints. Frame zero of each clip is its server tell."""
import gzip
import math
import struct
from pathlib import Path
import bpy
from mathutils import Vector
from math import sin,cos,pi,radians

def ease(t,a,b):
    x=max(0,min(1,(t-a)/(b-a)))
    return x*x*(3-2*x)

def pulse(t,a,b,c,d):
    return ease(t,a,b)*(1-ease(t,c,d))

def animate(c,moves,assets,palette,emissive):
    bones=c.bones
    rest={k:o.location.copy() for k,o in bones.items()}
    used={'old_flint':{'roll','shove'},'rift_hart':{'charge','hook'},'evercoil':{'undertow','haul'},
          'void_wyrm':{'breath','wing','tail'}}[c.name] | {'rest','walk','arrive'}
    clips=[(m,1) for m in moves]+[(m,-1) for m in ('roll','hook','wing')]
    for clip,(move,side) in enumerate(clips):
        for sample in range(9):
            t=sample/8; frame=1+clip*9+sample
            for k,o in bones.items():
                o.location=rest[k];o.rotation_euler=(0,0,0)
            def turn(k,x=0,y=0,z=0):
                if k in bones:bones[k].rotation_euler=tuple(map(radians,(x,y,z)))
            body=bones['body']
            cycle=sin(2*pi*t)
            body.location.z+=.035*cycle
            for i in range(3):
                for s in (-1,1):
                    gait=sin(2*pi*t+(i+(s>0))*pi) if move=='walk' else 0
                    turn(f'leg{i}_{s}0',20*gait)
                    turn(f'leg{i}_{s}1',-23*max(0,gait))
            if c.name=='old_flint':
                if move=='arrive':
                    fold=1-ease(t,.30,.88)
                    body.location.z-=.76*fold
                    for i in range(3):
                        for s in (-1,1):
                            turn(f'leg{i}_{s}0',0,s*68*fold)
                            turn(f'leg{i}_{s}1',0,-s*105*fold)
                if move=='roll':
                    tip=pulse(t,.13,.46,.66,1)
                    turn('body',0,-side*(83*tip-9*pulse(t,0,.13,.15,.24)))
                    body.location.z+=.60*tip
                    turn('skull',-11*tip)
                if move=='shove':
                    turn('skull',18*pulse(t,0,.32,.35,.6)-23*pulse(t,.34,.55,.70,1))
                    turn('body',-8*pulse(t,.25,.48,.60,1))
            elif c.name=='rift_hart':
                if move=='charge':
                    lean=pulse(t,.30,.5,.63,.96)
                    turn('neck0',-33*lean);turn('skull',-21*lean)
                    turn('leg0_-10',38*sin(t*pi*6)*pulse(t,0,.08,.30,.45)+30*lean)
                    turn('body',10*pulse(t,.63,.76,.80,1))
                if move=='hook':
                    turn('neck0',-26*pulse(t,.10,.35,.73,1),0,side*(38*pulse(t,0,.25,.33,.55)-52*pulse(t,.33,.55,.68,1)))
            elif c.name=='evercoil':
                for j in range(4):
                    for s in (-1,1):
                        for i in range(8):
                            wave=sin(t*2*pi-j*.9-i*.52)
                            bend=wave*(4 if i<4 else 2)
                            spread=0
                            if move=='undertow':
                                if j==0:
                                    bend+=13*pulse(t,.08,.35,.45,.65)-7*pulse(t,.4,.62,.75,1)
                                    spread=s*(-11*pulse(t,.05,.35,.43,.61)+14*pulse(t,.43,.64,.77,1))
                                else:bend+=11*pulse(t,0,.3,.73,1)
                            if move=='haul':
                                bend+=13*sin(2*pi*t+j*pi*.5)*sin(pi*t)
                            turn(f'arm{j}_{s}{i}',bend,0,spread)
            else:
                for s in (-1,1):
                    deploy=.10
                    if move=='wing' and s==-side:deploy=pulse(t,0,.36,.65,.98)
                    if move=='arrive':deploy=.88*pulse(t,.12,.40,.72,1)
                    if move=='breath':deploy=.42*pulse(t,.05,.30,.65,1)
                    turn(f'wing{s}',0,-s*(48*(1-deploy)-12*deploy),-s*67*(1-deploy))
                if move=='arrive':
                    reach=pulse(t,.02,.31,.47,.77)
                    for s in (-1,1):turn(f'leg0_{s}0',57*reach)
                    turn('body',9*reach)
                if move=='breath':
                    active=pulse(t,.20,.38,.70,.97)
                    turn('jaw',-31*active)
                    turn('neck0',15*pulse(t,.02,.22,.31,.48),0,(-25+50*ease(t,.38,.70))*active)
                    turn('skull',-12*active)
                if move=='tail':
                    turn('skull',0,0,33*pulse(t,.04,.25,.55,1))
                for j in range(5):
                    lag=j*.035
                    lift=pulse(t,.02+lag,.40+lag,.44+lag,.58+lag) if move=='tail' else 0
                    turn('tail'+str(j),-14*lift,0,3*sin(2*pi*t-.4*j))
            for k,o in bones.items():
                o.keyframe_insert(data_path='rotation_euler',frame=frame)
                if k=='body':o.keyframe_insert(data_path='location',frame=frame)
    scene=bpy.context.scene
    scene.frame_end=len(clips)*9
    primitives=bytearray(); offset=0; faces=0; neck=[]
    for obj in c.meshes:
        mesh=obj.data;mesh.calc_loop_triangles()
        uv=mesh.uv_layers.new(name='Pixel coat')
        stone={'stone','shale','chalk','ridge','scale','loam'}
        soft={'hide','fur','shade','hoof','deep','rim'}
        leather={'mantle','quill','belly','membrane'}
        # One projection per polygon keeps the two triangles on each face continuous.
        for poly in mesh.polygons:
            mat=mesh.materials[poly.material_index].name
            tile=0 if mat in stone or (c.name=='old_flint' and mat in soft) else 1 if mat in soft else 2 if mat in leather else 3
            axis=max(range(3),key=lambda i:abs(poly.normal[i]))
            u,v=(i for i in range(3) if i!=axis)
            coords=[mesh.vertices[mesh.loops[k].vertex_index].co for k in poly.loop_indices]
            xmin=min(p[u] for p in coords);ymin=min(p[v] for p in coords)
            w=max(p[u] for p in coords)-xmin;h=max(p[v] for p in coords)-ymin
            density=min(12,60/max(.01,w,h))
            x=(tile%2)*64+1+(offset+poly.index*3)%max(1,int(61-w*density))
            y=(tile//2)*64+1+(offset//7+axis*5)%max(1,int(61-h*density))
            for k,p in zip(poly.loop_indices,coords):
                uv.data[k].uv=((x+(p[u]-xmin)*density)/128,1-(y+(p[v]-ymin)*density)/128)
        for tri in mesh.loop_triangles:
            mat=mesh.materials[tri.material_index].name
            primitives.extend(bytes([2 if mat in emissive else 0])+bytes.fromhex(palette[mat]))
            for loop in reversed(tri.loops):
                v=mesh.loops[loop].vertex_index
                u,t=uv.data[loop].uv
                primitives.extend(struct.pack('>Hff',offset+v,u,1-t))
            faces+=1
        if c.name=='void_wyrm' and obj.parent.name.rsplit('.',1)[-1] in ('neck0','neck1','skull','jaw'):
            neck.append((offset,offset+len(mesh.vertices)))
        offset+=len(mesh.vertices)
    if neck:
        import json
        (assets/'animations').mkdir(exist_ok=True)
        (assets/'animations/wyrm_neck.json').write_text(json.dumps(neck),encoding='utf8')
    poses=bytearray()
    for frame in range(1,len(clips)*9+1):
        scene.frame_set(frame)
        for obj in c.meshes:
            for vertex in obj.data.vertices:
                x,y,z=obj.matrix_world @ vertex.co
                poses.extend(struct.pack('>hhh',round(x*2048),round(z*2048),round(y*2048)))
    path=assets/'models/entity'/f'{c.name}.bin.gz'
    path.write_bytes(gzip.compress(struct.pack('>4sHHH',b'ANG1',offset,faces,len(clips)*9)+primitives+poses,mtime=0))
    print(f'{c.name}: {offset} vertices, {faces} triangles, {len(poses)} pose bytes, {used}')
