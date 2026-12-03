"""Above-ground architecture for the field atlas. Coordinates are relative to the witness stone;
y=0 is its foundation. Each site has one complete plan and an authored break through that plan.
"""
from itertools import product


class Masonry:
    def __init__(self):
        self.blocks = {}

    def fill(self, block, x, y, z):
        def extent(value):
            return range(value[0], value[1] + 1) if isinstance(value, tuple) else (value,)
        for point in product(extent(x), extent(y), extent(z)):
            if block is None:
                self.blocks.pop(point, None)
            else:
                self.blocks[point] = block

    def posts(self, block, corners, height):
        for x, z in corners:
            self.fill(block, x, (1, height), z)

    def roof(self, wood, left, right, back, front, eaves):
        """Gable along Z; each stair rises toward the ridge."""
        for x in range(left, right + 1):
            rise = min(x-left, right-x)
            block = wood + ("_slab" if x-left == right-x else
                            "_stairs[facing=" + ("east" if x-left < right-x else "west") + "]")
            self.fill(block, x, eaves+rise, (back, front))
            # Rafters meet underneath the stair courses at each gable and across long spans.
            for z in sorted({back+1, front-1, (back+front)//2}):
                self.fill(wood+"_planks",x,(eaves-1+max(0,rise-1),eaves+rise-1),z)

    def hall(self, wood, wall, roof, left, right, back, front, height):
        """Enter through a two-high doorway in the gable. Windows open on both sides."""
        self.fill(wood+"_planks", (left,right), 0, (back,front))
        for z in (back,front):
            self.fill(wall, (left,right), (1,height), z)
            self.fill("stripped_"+wood+"_log[axis=x]", (left,right), height, z)
            for x in range(left+1,right):
                rise = min(x-left,right-x)
                self.fill(wood+"_planks", x, (height+1,height+rise), z)
        for x in (left,right):
            self.fill(wall, x, (1,height), (back,front))
            self.fill("glass_pane[north=true,south=true]", x, 2, (back+2,front-2))
        self.posts("stripped_"+wood+"_log", product((left,right),(back,front)),height)
        door=(left+right)//2
        self.fill(None, (door,door+1), (1,2), front)
        self.roof(roof,left-1,right+1,back-1,front+1,height)

    def canopy(self, wood, left, right, back, front, height):
        self.posts("stripped_"+wood+"_log",product((left,right),(back,front)),height)
        for z in (back,front):
            self.fill("stripped_"+wood+"_log[axis=x]",(left,right),height,z)
        self.roof(wood,left-1,right+1,back-1,front+1,height+1)

    def arch(self, block, x, z, height, width=2):
        self.posts(block,((x-width,z),(x+width,z)),height-2)
        for side in (-1,1):
            self.fill(block,x+side*width,height-1,z)
            self.fill(block,x+side*(width-1),(height-1,height),z)
        self.fill(block,(x-width+1,x+width-1),height,z)

    def chimney(self, x, z, height):
        self.fill("bricks",x,(1,height),z)
        self.fill("brick_wall",x,height+1,z)


def onion_kitchen(a):
    a.hall("oak","bricks","dark_oak",-4,4,-10,-5,3)
    a.chimney(-3,-8,7)
    a.fill("bricks",(-3,-1),1,-8)
    a.fill("oak_slab",(1,3),1,-8)
    a.fill("smooth_sandstone_slab",(1,3),1,-6)
    a.fill("oak_trapdoor[facing=south,open=true]",(-3,-2),2,-5)


def river_smokehouse(a):
    a.hall("spruce","spruce_planks","spruce",-3,3,-11,-5,4)
    a.chimney(2,-9,8)
    for x in (-2,0):
        a.fill("stripped_spruce_log[axis=z]",x,4,(-10,-6))
        for z in (-9,-7): a.fill("iron_chain",x,3,z)
    for x in (-5,-4): a.fill("spruce_slab",x,1,(-10,-5))
    a.posts("spruce_log",((-5,-10),(-5,-5)),1)


def weavers_dyehouse(a):
    a.hall("birch","white_terracotta","dark_oak",-5,3,-10,-5,3)
    for x,wool in ((-4,"red"),(-2,"blue"),(1,"yellow")):
        a.fill(wool+"_wool",x,2,-10)
    a.posts("oak_fence",((5,-9),(5,-4)),3)
    a.fill("stripped_oak_log[axis=z]",5,4,(-9,-4))
    for z,cloth in ((-8,"red"),(-6,"blue")): a.fill(cloth+"_wool",5,(2,3),z)


def sorting_loft(a):
    a.hall("birch","birch_planks","spruce",-4,2,-11,-5,5)
    a.fill("birch_planks",(-3,1),3,(-10,-6))
    a.fill(None,(-2,-1),3,(-8,-7))
    a.fill(None,(-2,0),(3,4),-5)  # loading door on the upper storey
    a.fill("stripped_spruce_log[axis=z]",0,5,(-7,-3))
    a.fill("iron_chain",0,(3,4),-3)
    a.fill("ladder[facing=east]",-3,(1,4),-9)
    for z in (-9,-7): a.fill("birch_slab",(3,5),1,z)


def reed_paper_mill(a):
    a.canopy("mangrove",-5,1,-9,-5,3)
    a.fill("mud_bricks",(-5,1),(1,2),-9)
    # Millwheel with a horizontal axle and an open rim on the east flank.
    for y,depths in ((1,(-8,-7)),(2,(-9,-6)),(3,(-9,-6)),(4,(-8,-7))):
        for z in depths: a.fill("mangrove_planks",3,y,z)
    a.fill("stripped_mangrove_log[axis=x]",(0,3),2,-7)
    a.fill("mangrove_slab",3,2,(-8,-6))
    a.fill("mangrove_fence",3,3,(-8,-7))
    for z in (-8,-5):
        a.posts("mangrove_fence",((4,z),(6,z)),2)
        a.fill("mangrove_slab",(4,6),3,z)


def honey_house(a):
    a.canopy("oak",-4,3,-10,-5,4)
    for z in (-10,-7):
        a.fill("yellow_terracotta",(-4,3),1,z)
        for x in (-3,0,2):
            a.fill("oak_planks",x,2,z)
            a.fill("oak_slab",x,3,z)
    a.fill("oak_fence",(-3,2),2,-10)


def seed_exchange(a):
    for left,right,cloth in ((-5,-1,"yellow"),(1,5,"green")):
        a.posts("oak_fence",product((left,right),(-8,-4)),3)
        for x in range(left,right+1):
            a.fill((cloth if (x-left)%2==0 else "white")+"_wool",x,4,(-8,-4))
        a.fill("oak_planks",(left,right),1,-5)
        a.fill("oak_slab",(left,right),2,-8)


def assay_bench(a):
    a.canopy("dark_oak",-4,3,-9,-5,3)
    a.fill("cobblestone",(-4,3),(1,2),-9)
    a.fill("calcite",(-3,2),1,-7)
    for x,sample in ((-3,"andesite"),(-1,"granite"),(1,"diorite")):
        a.fill(sample,x,2,-7)
    a.fill("polished_andesite_slab",4,1,(-8,-5))


def charcoal_clamp(a):
    for x in range(-4,5):
        for z in range(-10,-3):
            r=abs(x)+abs(z+7)
            if r<=5:a.fill("coarse_dirt",x,(1,1+(5-r)//2),z)
    a.fill(None,0,1,(-5,-4))
    a.fill("stripped_oak_log[axis=z]",(-1,1),1,-6)
    a.chimney(1,-8,4)


def ferry_slip(a):
    for x in (-4,0):
        a.posts("stripped_oak_log",((x,-10),(x,-5)),3)
        a.fill("stripped_oak_log[axis=z]",x,2,(-10,-4))
    a.fill("oak_slab",(-4,0),2,(-10,-4))
    # The overhead derrick reaches beyond the landing.
    a.posts("spruce_log",((-4,-6),(-4,-9)),5)
    a.fill("stripped_spruce_log[axis=x]",(-4,3),5,-6)
    a.fill("iron_chain",3,(2,4),-6)
    for x in (2,5): a.fill("stripped_oak_log[axis=z]",x,1,(-11,-7))


def freight_scale(a):
    for x in range(-5,4): a.fill("smooth_sandstone",x,1,(-8,-6))
    for z in (-9,-5): a.fill("cut_sandstone_slab",(-5,3),1,z)
    a.posts("chiseled_sandstone",((-4,-8),(-4,-6)),3)
    a.fill("stripped_acacia_log[axis=z]",-4,3,(-8,-6))
    a.fill("stripped_acacia_log[axis=x]",(-5,2),4,-7)
    a.fill("iron_chain",1,(2,3),-7)
    a.fill("polished_andesite",(-1,2),1,-7)
    a.canopy("acacia",3,5,-10,-6,3)


def hot_spring_laundry(a):
    for x in (-4,2): a.fill("smooth_stone",x,1,(-10,-5))
    for z in (-10,-5): a.fill("stone_brick_stairs",( -3,1),1,z)
    a.fill("polished_andesite",(-3,1),0,(-9,-6))
    a.posts("spruce_log",((-5,-9),(4,-9)),4)
    a.fill("stripped_spruce_log[axis=x]",(-5,4),4,-9)
    a.fill("spruce_slab",(3,5),1,(-8,-5))
    a.chimney(3,-7,4)


def ice_cellar(a):
    for x in (-4,4): a.fill("snow_block",x,(1,3),(-10,-5))
    a.fill("stone_bricks",(-4,4),(1,3),-10)
    for x in range(-4,5):
        height=4+(4-abs(x))//2
        a.fill("packed_ice",x,(max(4,height-1),height),(-10,-5))
    a.arch("stone_bricks",0,-5,4)
    for x in (-3,3):a.fill("spruce_slab",x,1,(-9,-6))


def kiln_court(a):
    for x in (-3,2):
        a.fill("terracotta",(x-1,x+1),(1,3),(-9,-6))
        a.fill(None,x,(1,2),(-8,-6))
        a.fill("bricks",(x-1,x+1),4,(-9,-7))
        a.chimney(x,-9,6)
    a.fill("brick_slab",(-4,3),1,-5)


def night_observatory(a):
    rim=((-2,-11),(0,-11),(2,-11),(3,-10),(4,-9),(4,-8),(3,-7),(2,-6),(1,-5),(0,-5),(-1,-5),(-2,-6),(-3,-7),(-4,-8),(-4,-9),(-3,-10),(-1,-11),(1,-11))
    for x,z in rim: a.fill("polished_blackstone_bricks",x,(1,3),z)
    a.fill(None,0,(1,2),-5)
    for z in (-10,-7): a.arch("polished_blackstone",0,z,6,3)
    a.fill("chiseled_polished_blackstone",0,1,-8)
    a.fill("dark_oak_slab",(-2,2),4,-11)


def oil_seep(a):
    a.posts("stripped_acacia_log",product((-3,1),(-9,-5)),5)
    for y in (2,4,6):
        for z in (-9,-5):a.fill("acacia_planks",(-3,1),y,z)
        for x in (-3,1):a.fill("acacia_planks",x,y,(-9,-5))
    a.fill("bricks",-1,(1,8),-7)
    a.fill("brick_wall",-1,9,-7)
    for x in (-3,-2,0,1): a.fill("acacia_slab[type=top]",x,7,-7)
    for z in (-9,-6): a.fill("cut_sandstone",(3,5),1,z)


def relay_clearing(a):
    a.posts("cobblestone_wall",product((-2,2),(-9,-5)),2)
    for x in (-2,2):
        a.fill("stripped_spruce_log[axis=z]",x,3,(-9,-5))
    a.fill("stripped_spruce_log[axis=x]",(-2,2),3,-7)
    a.fill("stripped_spruce_log",0,(4,9),-7)
    for y in (6,8): a.fill("spruce_fence",(-2,2),y,-7)
    a.fill("light_gray_wool",1,9,-7)


def resonance_gallery(a):
    for z in (-11,-8,-5): a.arch("deepslate_tiles",0,z,5,3)
    for x in (-3,3):a.fill("polished_deepslate",x,3,(-11,-5))
    a.fill("smooth_basalt",(-1,1),1,-8)
    a.fill("calcite",0,2,-8)


def snow_signal(a):
    for y in range(1,9):a.fill("snow_block" if y%3 else "polished_basalt",0,y,-7)
    a.fill("stripped_spruce_log[axis=x]",(-3,3),7,-7)
    a.fill("iron_chain",-3,6,-7)
    a.fill("iron_chain",3,6,-7)
    a.canopy("spruce",-5,-3,-11,-8,2)


def sun_table(a):
    for i in range(4):
        a.fill("cut_sandstone",(-4+i,4-i),(1,1+i),-9-i)
    a.fill("cut_sandstone",( -3,3),1,(-8,-5))
    a.fill("chiseled_sandstone",0,(2,4),-7)
    for x in (-4,4):a.fill("sandstone_slab",x,2,(-9,-6))


def switchback(a):
    for i in range(6):
        x=i-4
        a.fill("mossy_stone_bricks",x,(1,1+i//2),-8)
        a.fill("stone_bricks",x,(1,1+i//2),-9)
    a.fill("cobblestone",2,(1,4),(-9,-5))
    a.fill("stripped_spruce_log[axis=z]",2,5,(-10,-4))
    for z in (-8,-5):a.posts("spruce_log",((4,z),),3)
    a.fill("spruce_slab",(2,4),4,(-9,-5))


def tappers_walk(a):
    for x,z in ((-4,-9),(-1,-6),(2,-9),(5,-6)):
        a.fill("stripped_spruce_log",x,(1,5),z)
        a.fill("spruce_log[axis=x]",(x-1,x),5,z)
        a.fill("spruce_trapdoor[facing=south,open=true]",x,2,z+1)
    a.fill("spruce_slab",(-5,5),1,-4)
    a.canopy("spruce",3,5,-11,-8,3)


def tide_gauge(a):
    for i,x in enumerate((-4,-1,2)):
        for y in range(1,4+i):a.fill("calcite" if y%2 else "polished_basalt",x,y,-7)
    for x in (-5,4):a.posts("stripped_oak_log",((x,-9),(x,-5)),3)
    a.fill("oak_slab",(-5,4),2,-5)
    a.fill("oak_planks",(3,5),2,(-9,-6))
    a.fill("oak_fence",5,3,(-9,-6))


def windrow_press(a):
    for x in (-4,2):
        a.fill("stripped_dark_oak_log",x,(1,5),(-8,-7))
    a.fill("stripped_dark_oak_log[axis=x]",(-5,3),5,(-8,-7))
    a.fill("dark_oak_planks",(-3,1),1,(-8,-6))
    a.fill("iron_chain",-1,(3,4),-7)
    a.fill("polished_andesite_slab",(-2,0),2,-7)
    for i,x in enumerate((3,4,5)):a.fill("spruce_slab",x,3-i,(-8,-6))


# Cuts follow the building: a surviving kiln, a length of gallery, a section of wharf.
# Floors and original yard markers never contribute to the standing fraction.
DESIGNS = {
    "onion_kitchen": (onion_kitchen, None), "river_smokehouse": (river_smokehouse, None),
    "weavers_dyehouse": (weavers_dyehouse, None), "sorting_loft": (sorting_loft, None),
    "assay_bench": (assay_bench, lambda x,y,z: x<=-1 or y==1),
    "ferry_slip": (ferry_slip, lambda x,y,z: x<=-2 or z<=-8 and y<=2),
    "freight_scale": (freight_scale, lambda x,y,z: x<=-1 or y==1),
    "honey_house": (honey_house, lambda x,y,z: z<=-8 or y==1),
    "hot_spring_laundry": (hot_spring_laundry, lambda x,y,z: x<=-1 or z==-9 or y==1),
    "ice_cellar": (ice_cellar, lambda x,y,z: x<=-1 or z==-10 or y==1),
    "kiln_court": (kiln_court, lambda x,y,z: x<=-1 or y==1),
    "night_observatory": (night_observatory, lambda x,y,z: z<=-8 and x<=1 or x<=-3),
    "oil_seep": (oil_seep, lambda x,y,z: z<=-7 and (x<0 or y<=4)),
    "reed_paper_mill": (reed_paper_mill, lambda x,y,z: x>=2 or z<=-8 and x<=-3),
    "resonance_gallery": (resonance_gallery, lambda x,y,z: z<=-8 or x==-3 and y<=3),
    "seed_exchange": (seed_exchange, lambda x,y,z: x<0),
    "switchback": (switchback, lambda x,y,z: x<=1 or x==2 and y<=2),
    "tappers_walk": (tappers_walk, lambda x,y,z: x>=2 or y==1),
    "tide_gauge": (tide_gauge, lambda x,y,z: x<=-1 or y<=2),
    "windrow_press": (windrow_press, lambda x,y,z: x<=-1 or y<=1),
    "charcoal_clamp": (charcoal_clamp, lambda x,y,z: y==1 and z>=-5),
    "relay_clearing": (relay_clearing, lambda x,y,z: y<=1),
    "snow_signal": (snow_signal, lambda x,y,z: x==0 and y<=2),
    "sun_table": (sun_table, lambda x,y,z: y==1 and x<=-3),
}


def workshop(key):
    build, standing = DESIGNS[key]
    site = Masonry()
    build(site)
    return {pos: (block, standing is None or standing(*pos)) for pos,block in site.blocks.items()}
