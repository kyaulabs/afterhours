"""Small pixel art for the Void workshop; the held tools use the Blender meshes."""
from pathlib import Path
import argparse
from io import BytesIO
import math
from zipfile import ZipFile
from PIL import Image, ImageDraw, ImageOps

ROOT=Path(__file__).resolve().parents[2]
ASSETS=ROOT/"hexagens/resources/assets/hexagens/textures"
CHAPTERS=ROOT/"epochs/assets/afterhours_epochs/textures/gui/sprites/chapters"

parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("bluecraft_jar",type=Path,help="Blue Craft 3 jar pinned in the pack")
args=parser.parse_args()

dust=Image.new("RGBA",(16,16))
d=ImageDraw.Draw(dust)
d.polygon([(1,12),(4,10),(6,8),(8,6),(10,7),(11,9),(13,10),(15,12),(13,14),(3,14)],fill="#44315e")
d.polygon([(2,12),(5,10),(8,7),(10,8),(11,10),(14,12),(10,13),(4,13)],fill="#6650af")
for x,y,c in [(6,9,"#8970e4"),(8,7,"#93adfc"),(3,12,"#4f93e8"),(10,9,"#99c6ff"),(11,11,"#a78bff"),(6,12,"#a367dc"),(12,6,"#789ffe"),(3,8,"#826ac8"),(9,11,"#537dda"),(1,14,"#7564ae")]:
    d.point((x,y),fill=c)
dust.save(ASSETS/"item/infinity_dust.png")
# Blue Craft 3 ships the Project Red Blue Alloy Ingot. Keep its pixel geometry
# and value ordering, mapping the shadow, midtone and reflection to Infinitum.
with ZipFile(args.bluecraft_jar) as source:
    ingot=Image.open(BytesIO(source.read("assets/redcraft/textures/item/blue_alloy_ingot.png"))).convert("RGBA")
    notice=source.read("assets/redcraft/textures/LICENSE-ProjectRed.txt").decode().replace("\r\n","\n")
assert ingot.size==(16,16),"Expected the 16-pixel Blue Alloy Ingot"
def luminance(pixel):
    r,g,b,_=pixel
    return .2126*r+.7152*g+.0722*b
pixels=[ingot.getpixel((x,y)) for y in range(ingot.height) for x in range(ingot.width)]
values=[luminance(px) for px in pixels if px[3]]
low,high=min(values),max(values)
ramp=[(13,11,19),(31,23,42),(50,35,67),(73,48,98),(104,74,136),(147,119,173)]
def recolor(pixel):
    if not pixel[3]:return pixel
    t=(luminance(pixel)-low)/(high-low)*(len(ramp)-1)
    i=min(int(t),len(ramp)-2)
    return tuple(round(a+(b-a)*(t-i)) for a,b in zip(ramp[i],ramp[i+1]))+(pixel[3],)
ingot.putdata([recolor(px) for px in pixels])
license_path=ROOT/"hexagens/resources/META-INF/licenses/ProjectRed-ingot.txt"
license_path.parent.mkdir(parents=True,exist_ok=True)
license_path.write_text("Infinitum Ingot is a recolor of the Project Red Blue Alloy Ingot supplied by Blue Craft 3.\n\n"+notice,encoding="utf-8",newline="\n")
ingot.save(ASSETS/"item/infinitum_ingot.png")

chapter=Image.new("RGBA",(16,16))
d=ImageDraw.Draw(chapter)
d.polygon([(1,7),(9,3),(14,4),(14,7),(8,10),(10,11),(10,12),(13,13),(13,14),(3,14),(3,13),(6,11),(6,10),(2,9)],fill="#34303e")
d.polygon([(1,6),(9,2),(14,3),(14,5),(6,9),(2,8)],fill="#aa97c2")
d.line([(2,6),(6,7),(13,4)],fill="#dbd1e7")
d.rectangle((6,10,9,11),fill="#98613c")
d.polygon([(9,3),(10,1),(12,0),(13,2),(12,5),(10,6)],fill="#7654c6")
d.line([(12,1),(12,3),(10,5)],fill="#76cefb")
chapter.save(CHAPTERS/"infinitum.png")
gray=ImageOps.grayscale(chapter).point(lambda v:round(v*.7)).convert("RGBA")
gray.putalpha(chapter.getchannel("A"))
gray.save(CHAPTERS/"locked/infinitum.png")

gui=ASSETS/"gui"
gui.mkdir(exist_ok=True)
for i,key in enumerate(("pickaxe","axe","shovel","hoe")):
    sector=Image.new("RGBA",(108,108))
    pixels=sector.load()
    for y in range(108):
        for x in range(108):
            dx,dy=x-53.5,y-53.5
            radius=math.hypot(dx,dy)
            angle=(math.degrees(math.atan2(dx,-dy))-90*i+180)%360-180
            if 18<=radius<=53 and abs(angle)<43.5:
                edge=radius<19.5 or radius>50.5 or abs(angle)>41
                pixels[x,y]=(212,223,230,245) if edge else (43,50,62,226)
    sector.save(gui/("counterweight_"+key+".png"))
