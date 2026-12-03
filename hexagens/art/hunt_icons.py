"""Pixel artwork for the four calls, four trophies and the End Game journal tab."""
from pathlib import Path
import random
from PIL import Image, ImageDraw, ImageOps
ROOT=Path(__file__).resolve().parents[2]
assets=ROOT/'hexagens/resources/assets/hexagens/textures'
ink='#22202c';steel='#666674';edge='#a7a3ad';bone='#d1c1a2';brass='#b68348'
purple='#7c45cb';blue='#718df9';light='#89deff'
def icon(name):
    im=Image.new('RGBA',(16,16))
    draw=ImageDraw.Draw(im)
    def shape(points,color):
        draw.polygon(points,fill=color,outline=ink)
    def line(points,color,width=1):
        draw.line(points,fill=color,width=width)
    if name=='fault_hammer':
        shape([(1,13),(8,5),(11,7),(3,15),(1,15)],brass)
        line([(2,13),(7,8)],'#d09b62')
        shape([(5,1),(8,0),(15,5),(15,8),(12,11),(4,5)],steel)
        line([(6,2),(8,1),(14,5)],edge)
        line([(6,4),(11,7)],'#82768f')
    elif name in ('tine_whistle','forked_tine'):
        shape([(1,13),(4,8),(7,6),(6,2),(8,1),(9,5),(11,4),(12,0),(14,0),(14,5),(10,8),(8,11),(5,12),(3,15),(1,15)],bone)
        line([(5,10),(8,7),(9,6)],purple)
        if name=='tine_whistle':
            shape([(1,12),(5,9),(7,11),(3,15),(1,15)],brass)
            draw.point((7,8),ink)
    elif name=='angler_lure':
        line([(3,1),(6,1),(9,4),(9,7),(7,9)],ink,3)
        line([(3,1),(6,1),(8,3),(9,5),(8,7)],steel)
        shape([(6,7),(9,7),(11,10),(10,13),(8,15),(5,14),(4,12),(4,10)],'#14788b')
        line([(6,9),(8,8),(9,10),(8,12),(6,13),(5,11)],'#45d8e7',2)
        line([(6,10),(7,9),(8,9)],'#d1ffff')
    elif name=='seam_bait':
        line([(1,3),(4,1),(8,1),(11,4)],steel)
        shape([(2,6),(6,3),(10,3),(13,6),(12,10),(8,12),(4,11),(2,9)],purple)
        line([(4,7),(7,4),(9,4)],light)
        line([(6,9),(9,6),(11,6)],blue)
        line([(10,11),(11,14),(13,14),(14,12)],brass,2)
        line([(13,9),(14,10),(14,12)],'#2c9aa9',2)
        draw.point((14,10),'#bcffff')
    elif name in ('hollow_scute','wyrm_caller'):
        shape([(0,8),(3,5),(11,4),(15,7),(14,10),(11,13),(5,14),(2,12)],steel)
        shape([(2,8),(5,6),(11,5),(13,7),(10,9),(4,10)],ink)
        line([(2,10),(5,11),(10,11),(13,9)],edge)
        if name=='wyrm_caller':
            line([(3,8),(4,3),(7,1),(11,1),(13,5)],brass,2)
            line([(8,2),(8,4)],bone)
            shape([(6,6),(8,4),(10,5),(10,7),(8,9),(6,8)],purple)
            draw.point((8,5),light)
    elif name=='infinity_pearl':
        shape([(4,1),(10,1),(14,4),(15,9),(11,14),(6,15),(2,12),(0,7),(1,4)],purple)
        line([(3,9),(3,5),(6,3),(10,3),(12,6),(11,10),(8,12),(5,10),(5,7),(7,5),(9,6),(9,8),(7,8)],light)
    elif name=='wyrm_heart':
        shape([(1,4),(2,2),(5,0),(4,3),(4,5),(6,4),(8,6),(10,4),(12,4),(11,1),
               (14,2),(15,5),(14,8),(12,11),(8,15),(6,14),(2,10),(0,7)],'#33263e')
        line([(1,6),(2,3),(4,2)],'#968495')
        line([(12,2),(14,4),(14,6)],'#786776')
        shape([(2,7),(5,5),(8,7),(11,5),(13,7),(12,10),(8,14),(4,12)],'#60247e')
        draw.polygon([(2,7),(5,5),(7,7),(4,10)],fill='#aa54dc')
        draw.polygon([(5,10),(8,7),(10,9),(8,13)],fill='#8c3fc3')
        draw.polygon([(9,7),(11,5),(12,7),(10,9)],fill='#d390f1')
        line([(3,7),(5,6)],'#dfaaef')
        line([(4,11),(5,10),(7,10),(7,9),(8,8),(10,8),(11,7)],'#4ccff3')
        draw.point((7,9),'#a3f2ff')
        draw.point((6,11),'#597cde')
    elif name=='end_game':
        shape([(1,1),(4,2),(6,6),(10,6),(14,1),(15,2),(14,7),(11,9),(11,12),(8,15),(4,13),(3,9),(1,6)],steel)
        shape([(4,8),(7,6),(11,8),(10,11),(7,13),(5,11)],purple)
        line([(5,8),(7,7),(9,8)],light)
        line([(2,2),(4,5)],bone);line([(12,5),(14,2)],bone)
    return im
for name in 'angler_lure fault_hammer tine_whistle seam_bait wyrm_caller hollow_scute forked_tine infinity_pearl wyrm_heart'.split():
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
