"""Pixel artwork for the four calls, four trophies and the End Game journal tab."""
from pathlib import Path
import random
from PIL import Image, ImageDraw, ImageOps
ROOT=Path(__file__).resolve().parents[2]
assets=ROOT/'hexagens/resources/assets/hexagens/textures'
ink='#22202c';steel='#666674';edge='#a7a3ad';bone='#d1c1a2';brass='#b68348'
purple='#7c45cb';blue='#718df9';light='#89deff'
def icon(name):
    im=Image.new('RGBA',(32,32));d=ImageDraw.Draw(im)
    def shape(pts,col):d.polygon(pts,fill=col,outline=ink,width=1)
    def line(pts,col,w=1):d.line(pts,fill=col,width=w,joint='curve')
    if name=='fault_hammer':
        line([(5,28),(22,10)],ink,6);line([(5,27),(22,10)],brass,3)
        shape([(10,6),(15,2),(28,12),(24,19),(20,20),(8,11)],steel)
        line([(11,6),(22,14),(26,12)],edge,2);line([(14,10),(17,12)],purple,2)
    elif name in ('tine_whistle','forked_tine'):
        pts=[(4,28),(7,17),(12,13),(11,5),(14,3),(16,12),(21,9),(23,1),(26,2),(25,12),(17,17),(16,22),(10,24),(8,30)]
        shape(pts,bone);line([(7,25),(10,19),(15,16),(16,12)],purple,2)
        if name=='tine_whistle':
            shape([(3,26),(8,21),(12,25),(8,30)],brass);line([(10,17),(12,15)],ink,2)
    elif name=='seam_bait':
        line([(4,4),(13,2),(22,6),(24,13)],steel,2)
        shape([(7,14),(16,5),(26,10),(27,20),(18,26),(9,23)],purple)
        line([(9,15),(17,8),(23,10),(16,16),(12,21)],light,2)
        line([(22,20),(23,27),(18,30),(14,26)],brass,3)
    elif name in ('hollow_scute','wyrm_caller'):
        shape([(2,14),(7,9),(24,7),(29,13),(25,22),(19,27),(10,26),(5,21)],steel)
        shape([(4,14),(10,11),(23,9),(27,13),(21,17),(9,18)],ink)
        line([(5,16),(10,20),(19,20),(27,15)],edge,2)
        if name=='wyrm_caller':
            line([(8,16),(8,7),(13,3),(23,4),(25,13)],brass,2)
            line([(16,4),(15,13)],bone);d.ellipse((12,10,19,16),fill=purple,outline=blue)
    elif name=='infinity_pearl':
        shape([(9,4),(20,3),(27,9),(29,18),(24,25),(16,29),(7,25),(3,17),(4,10)],purple)
        line([(8,18),(8,11),(13,7),(21,8),(24,13),(23,19),(17,23),(12,20),(12,15),(16,12),(20,15),(17,17)],light,2)
    elif name in ('wyrm_heart','end_game'):
        shape([(4,4),(9,6),(13,13),(19,12),(24,7),(29,3),(28,12),(23,17),(24,22),(17,29),(10,28),(7,21),(8,15),(4,11)],steel)
        shape([(9,15),(14,11),(22,15),(21,21),(15,27),(10,21)],purple)
        line([(11,19),(14,15),(18,14)],light,2)
        if name=='end_game':line([(8,7),(11,12)],bone,2);line([(24,11),(28,6)],bone,2)
    return im
for name in 'fault_hammer tine_whistle seam_bait wyrm_caller hollow_scute forked_tine infinity_pearl wyrm_heart'.split():
    icon(name).save(assets/'item'/f'{name}.png')
tabs=ROOT/'epochs/assets/afterhours_epochs/textures/gui/sprites/chapters'
size=Image.open(tabs/'starfield.png').size
tab=icon('end_game').resize(size,Image.Resampling.NEAREST)
tab.save(tabs/'end_game.png')
mono=ImageOps.colorize(ImageOps.grayscale(tab),'#26252a','#aaaaad').convert('RGBA')
mono.putalpha(tab.getchannel('A'));mono.save(tabs/'locked/end_game.png')
rng=random.Random(8392)
# Four pixel-painted material swatches. The exporter maps at up to 12 texels per block.
skin=Image.new('RGB',(128,128))
for tile in range(4):
    patch=Image.new('L',(64,64),202)
    draw=ImageDraw.Draw(patch)
    for _ in range(240):
        x,y=rng.randrange(-6,64),rng.randrange(-6,64)
        w=rng.randint(2,8);h=rng.randint(2,5)
        if tile==0:
            # Chipped shale. Adjacent faces of each flake have different values.
            v=rng.choice([142,158,172,188,200,215,228,239])
            draw.polygon([(x,y+1),(x+2,y+1),(x+2,y),(x+w,y),(x+w,y+h-1),(x+w-2,y+h-1),(x+w-2,y+h),(x,y+h)],fill=v)
            if w>5 and h>3:draw.line((x+2,y,x+w-1,y),fill=min(249,v+20))
        elif tile==1:
            # Short, staggered tufts and scale tips.
            v=rng.choice([144,165,181,202,216,232])
            draw.rectangle((x,y,x+w//2,y+h),fill=v)
            draw.rectangle((x+1,y+h,x+w//2+1,y+h+1),fill=v)
        elif tile==2:
            # Folds in the mantle and the wing leather run in the same direction.
            v=rng.choice([163,177,190,204,217,232])
            draw.line([(x,y),(x+2,y),(x+2,y+1),(x+w,y+1)],fill=v,width=2)
        else:
            # Crisp inclusions and little flashes in horn, crystal and pearl.
            v=rng.choice([178,200,219,234,248])
            draw.line([(x,y),(x+2,y),(x+2,y-1),(x+w,y-1)],fill=v)
    if tile==0:
        for _ in range(9):
            x,y=rng.randrange(60),rng.randrange(60)
            for j in range(rng.randint(2,4)):
                w=rng.randrange(2,5);draw.line((x,y,x+w,y),fill=125)
                x+=w;y+=rng.choice([-1,1])
    skin.paste(patch.convert('RGB'),((tile%2)*64,(tile//2)*64))
skin.save(assets/'entity/hunt_skin.png')
