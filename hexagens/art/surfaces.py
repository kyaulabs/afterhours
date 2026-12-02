"""Pixel surfaces, circuit inlays and survey sky used by the Blender exports."""
import json
import math
import random
import struct
import zlib
from pathlib import Path
from suit import FINISHES
import station
import portal

ROOT = Path(__file__).resolve().parents[1]
ART = ROOT/"resources/assets/hexagens"
PALETTE = {"steel":"344455", "edge":"687888", "shadow":"192430", "copper":"ad643b",
           "gold":"e4aa4e", "amber":"ffca5b", "cyan":"66e3e9", "violet":"a188eb", "wood":"694631"}
rng=random.Random(4322)


def png(path,w,h,rows):
    def chunk(name,data):
        return struct.pack(">I",len(data))+name+data+struct.pack(">I",zlib.crc32(name+data))
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">2I5B",w,h,8,6,0,0,0))+
                     chunk(b"IDAT",zlib.compress(b"".join(b"\0"+bytes(row) for row in rows),9))+chunk(b"IEND",b""))


def color(key,noise=0):
    rgb=bytes.fromhex(PALETTE.get(key,key))
    return tuple(max(0,min(255,v+noise)) for v in rgb)+(255,)


def texture(path,w,h,fn):
    png(path,w,h,([c for x in range(w) for c in fn(x,y)] for y in range(h)))


for key in PALETTE:
    texture(ART/f"textures/block/{key}.png",16,16,
            lambda x,y:color(key,rng.randrange(-5,6)+(3 if y%7==1 else 0)))

for key,base in {"plate":"38394b","brass":"d7a752","rim":"666475","silver":"aaa7b4","edge":"d4d2da",
                 "bronze":"86603c","crystal":"267ee7","azure":"2850af","glass":"48baff","ice":"acffff"}.items():
    grain=random.Random(key)
    opacity={"crystal":220,"azure":218,"glass":222,"ice":237}.get(key,255)
    toolmarks=[[grain.randrange(-9,10) for _ in range(8)] for _ in range(8)]
    texture(ART/f"textures/block/borer_{key}.png",16,16,
            lambda x,y:(*color(base,grain.randrange(-3,4)+
                (toolmarks[y//2][x//2] if opacity==255 else round(3*math.sin(.7*y+.13*x))))[:3],opacity))
def armor_metal(x,y):
    tile=x//64+(y//64)*4
    key=list(FINISHES)[tile]
    u,v=x%64,y%64
    wave=math.sin(u*.20+math.sin(v*.17))*math.cos(v*.26-u*.11)
    if tile>=12:
        return color(FINISHES[key],round(9*wave)+(6 if (u+v)%19<3 else 0))
    grain=rng.randrange(-5,6)*.24
    if key in ("blued","plate","rim","copper") and wave>.70 and rng.random()<.54:
        grain+=rng.randrange(-8,6)*.17
    # A few fine rubs on exposed edges. Broad plates retain their satin finish.
    if key in ("rim","brass","steel") and (3*u+v)%103==17 and (u+v)%21<3:grain+=4
    if key=="leather" and (u+v)%8==0:grain+=2
    return color(FINISHES[key],round(grain+wave*1.8))

for key,base in station.FINISHES.items():
    grain=random.Random(key)
    patches=[[grain.choice((-9,-5,0,4,8)) for _ in range(8)] for _ in range(8)]
    def casting_pixel(x,y):
        return color(base,patches[y//2][x//2]+grain.choice((-3,0,3)))
    texture(ART/f"textures/block/{key}.png",16,16,casting_pixel)

master=[[armor_metal(x,y) for x in range(256)] for y in range(256)]
alloy=random.Random(765)
def armor_texel(x,y):
    shade=alloy.choice((-5,-3,0,0,2,4))
    return (*[max(0,min(255,c+shade)) for c in master[2*y][2*x][:3]],255)
texture(ART/"textures/entity/equipment/humanoid/hexagen.png",128,128,armor_texel)
(ART/"textures/entity/equipment/humanoid_leggings/hexagen.png").write_bytes(
    (ART/"textures/entity/equipment/humanoid/hexagen.png").read_bytes())
texture(ART/"textures/palettes/stone_values.png",256,1,lambda x,y:(x,x,x,255))
def voidstone_tone(gray):
    dark = max(5, round(gray * .51 - 32))
    return dark, dark+1, dark+2, 255
texture(ART/"textures/palettes/voidstone.png",256,1,lambda x,y:voidstone_tone(x))

def ore(x,y):
    v=math.sin(x*.71+y*.4+math.cos(y*.9))
    if v>.84 and (y+x//3)%7<4:
        return color("violet" if x%3 else "cyan",rng.randrange(-14,15))
    return voidstone_tone((126 if (y//3+x//6)%3 else 113)+rng.randrange(-13,14))
texture(ART/"textures/block/infinity_ore.png",16,16,ore)
models=ART/"models/block"
models.mkdir(exist_ok=True,parents=True)
(models/"infinity_ore.json").write_text(json.dumps({"parent":"minecraft:block/cube_all","textures":{"all":"hexagens:block/infinity_ore"}})+"\n")

size=512
sky=[[color("000000") for _ in range(size)] for _ in range(size)]
for i in range(750):
    x,y=rng.randrange(size),rng.randrange(size)
    c=rng.choice(["a8ecff","bd9bff","ffd781","ffffff"])
    sky[y][x]=color(c,-rng.randrange(0,64))
    if i%15==0:
        for dx,dy in ((1,0),(-1,0),(0,-1),(0,1)):
            sky[(y+dy)%size][(x+dx)%size]=tuple(int(v*.42) for v in sky[y][x][:3])+(255,)
png(ART/"textures/environment/starfield.png",size,size,([c for p in row for c in p] for row in sky))
# A different 5x5 etched glyph for every circuit. Keep transparent space around the socket.
glyphs=["0111010001101011000101110","0010010101011100010000100","0000100010001000100010000","0011001100111000111000111",
        "1111110001100010101000100","1000101010001000101010001","0010011111001000111000100","0001100010001000100011000",
        "0010001110110110010000100","1000110001111111000110001","0010011111011100010000100","0100010100010100010100010",
        "0010001110001001010101110","1000101010001000010000100","0010001000111110100000100","0010001110011100101010001","0010001110111110101000100"]
hexes="threat surveyor assay lowlight aegis repulsor bore tether impulse brace hauler cruise anchor brake recall quiet_step vector".split()
parts="infinity_shard hex_cell regulator high_capacity_cell high_output_regulator silk_lining vein_follower bore_collar survey_sight crossing_rig".split()
def icon(key,index,module):
    glyph=glyphs[index%len(glyphs)]
    light=["cyan","violet","amber","gold"][index//4%4] if module else ["violet","cyan","copper","cyan","amber","edge","violet","steel","cyan","copper"][index]
    def pixel(x,y):
        dx,dy=abs(x-7.5),abs(y-7.5)
        if module:
            if portal.hex_radius(x,y)>1:return (0,0,0,0)
            if any(portal.hex_radius(x+sx,y+sy)>1 for sx,sy in ((-1,0),(1,0),(0,-1),(0,1))):
                return color("copper",16-y*2)
            if 5<=x<10 and 5<=y<10 and glyph[(y-5)*5+x-5]=="1":return color(light,10)
            return color("steel",3-y)
        ring=max(dx/6.5,(dx+dy*.65)/8,dy/6.5)
        if index in (0,8):
            ring=max(abs(x-8+(y-7)*.33)/3.5,dy/7)
        if ring>1:return (0,0,0,0)
        if ring>.85:return color("shadow")
        if ring>.65:return color(light,12-y*2)
        if 5<=x<10 and 5<=y<10 and glyph[(y-5)*5+x-5]=="1":return color(light,10)
        return color("steel",2-y)
    texture(ART/f"textures/item/{key}.png",16,16,pixel)
for i,k in enumerate(hexes):icon(k+"_hex",i,True)
for i,k in enumerate(parts):
    if k!="infinity_shard":icon(k,i,False)
# One long blue prism and a violet side crystal growing from its base.
crystal_cut=(
    "..........h.....",
    ".........hlb....",
    "........hlbv....",
    "........lbbp....",
    ".......hlbtv....",
    "...t...lbbpv....",
    "...lpt.lbtpv....",
    "...bpptlbtpv....",
    "...vbptbbpvv....",
    "....vpbbtpv..t..",
    "....vptbtpv.tpv.",
    ".....vbtpvvppv..",
    ".....btppvppv...",
    ".....dppvvvd....",
    "......vvvd......",
    ".......d........",
)
crystal_facets={".":(0,0,0,0),"h":(209,238,255,245),"l":(110,191,255,200),"b":(57,115,232,169),
                "t":(158,151,255,139),"p":(147,90,218,181),"v":(78,61,158,205),"d":(42,39,89,226)}
assert len(crystal_cut)==16 and all(len(row)==16 for row in crystal_cut)
texture(ART/"textures/item/infinity_shard.png",16,16,lambda x,y:crystal_facets[crystal_cut[y][x]])
chapters=ROOT.parent/"epochs/assets/afterhours_epochs/textures/gui/sprites/chapters"
for name in ("hexcraft","starfield"):
    def badge(x,y):
        if name=="hexcraft":
            r=max(abs(x-8),abs(y-8)*.8+abs(x-8)*.55)
            if r>7 or abs(y-8)>6:return (0,0,0,0)
            return color("gold" if r>5 else "cyan" if r<2.7 else "steel")
        return portal.badge(x,y)
    texture(chapters/(name+".png"),16,16,badge)
    def gray(x,y):
        r,g,b,a=badge(x,y);v=round(.3*r+.59*g+.11*b);return v,v,v,a
    texture(chapters/"locked"/(name+".png"),16,16,gray)
portal.bake(ART,png)
