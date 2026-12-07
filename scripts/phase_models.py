"""Block-aligned Infinitum cases, glass crystal bays and four directional conduits."""
PIPES = ("item_pipe", "liquid_pipe", "energy_pipe", "interface_pipe")
DEVICES = ("phase_rack", "pattern_encoder", "phase_autocrafter")
DIRECTIONS = {"north": {}, "east": {"y": 90}, "south": {"y": 180},
              "west": {"y": 270}, "up": {"x": 270}, "down": {"x": 90}}
MATERIALS = {"case": "pad_lower", "edge": "borer_edge", "black": "pad_socket", "copper": "pad_copper",
             "latch": "pad_brass", "cyan": "pad_lamp", "violet": "wyrmheart_facet",
             "purple": "wyrmheart_royal", "seam": "wyrmheart_cleft", "glass": "crucible_glass",
             "amber": "amber", "liquid": "borer_azure", "silver": "borer_silver"}
FINISH = {"frame":"phase_frame","lip":"phase_lip","bezel":"phase_bezel","well":"phase_recess",
          "rail":"phase_rail","band":"phase_copper","gold":"gold","bronze":"borer_bronze",
          "sight":"phase_sight","tube":"phase_tube","tube_rim":"phase_tube_rim",
          "ore_line":"phase_ore_line","card_mark":"phase_card_mark","item_mark":"phase_item_mark",
          "energy_mark":"phase_energy_mark","interface_mark":"phase_interface_mark","contact":"wyrmheart_shadow"}


def box(material, x, y, z, X, Y, Z):
    result = {"from": [x, y, z], "to": [X, Y, Z],
              "faces": {side: {"texture": "#" + material} for side in DIRECTIONS}}
    if material in ("cyan", "seam", "violet", "liquid","ore_line"):
        result["light_emission"] = 10
    return result


def marked_face(element, sides, material):
    for side in sides:
        element["faces"][side]={"texture":"#"+material,"uv":[0,0,16,16]}
    element["light_emission"]=8
    return element


def sleeve(mat, a, b, outside, inside):
    """Four rails make a square collar with a real bore along Z."""
    lo,hi=8-outside,8+outside
    cut,cap=8-inside,8+inside
    return [box(mat,lo,lo,a,hi,cut,b),box(mat,lo,cap,a,hi,hi,b),
            box(mat,lo,cut,a,cut,cap,b),box(mat,cap,cut,a,hi,cap,b)]


def conduit(pipe, length):
    result=[]
    fluid=pipe=="liquid_pipe"
    rail="tube_rim" if fluid else "rail"
    for x in (6.05,9.52):
        for y in (6.05,9.52):
            result.append(box(rail,x,y,0,x+.43,y+.43,length))
    # Each arm ends at the centre of a turn. Straight sections have no bulky central hub.
    for z in ([.75,length-1.15] if length==16 else [.75]):
        result.extend(sleeve("band",z,z+.4,2.12,1.73))
    for z in ([0,length-.32] if length==16 else [0]):
        result.extend(sleeve("band" if pipe=="interface_pipe" else rail,z,z+.32,1.99,1.58))
    if fluid:
        for z in ([4.4,11.4] if length==16 else [4.4]):
            result.extend(sleeve("silver",z,z+.34,2.03,1.79))
    elif pipe=="energy_pipe":
        for x in (7.05,8.47):
            result.append(box("band",x,7.63,0,x+.48,8.14,length))
        for z in ([3.4,6.25,9.1,11.95] if length==16 else [3.4,6.25]):
            for x in (6.16,9.51):
                result.append(box("bezel",x,6.48,z,x+.33,9.52,z+.31))
    elif pipe=="interface_pipe":
        result.append(box("ore_line",7.30,7.35,0,8.70,8.65,length))
        for i,z in enumerate([2.6,5.7,8.9,12.1] if length==16 else [2.6,5.7]):
            y=7.40+i%2*.37
            facet=box("violet",7.37,y,z,8.64,y+1.02,z+1.32)
            facet["rotation"]={"origin":[8,8,z],"axis":"z","angle":45}
            result.append(facet)
    else:
        result.append(box("well",6.44,6.15,0,9.56,6.52,length))
        z=length*.54
        result.extend([box("bronze",7.16,6.52,z-.89,8.84,6.85,z+.89),
                       box("band",7.31,6.85,z-.74,8.69,7.15,z+.74)])
    if pipe!="energy_pipe":
        window="tube" if fluid else "sight"
        for side,x in (("west",6.12),("east",9.81)):
            pane=box(window,x,6.47,.32,x+.07,9.53,length-.08)
            pane["faces"]={side:{"texture":"#"+window,"uv":[0,0,16,16]}}
            result.append(pane)
        pane=box(window,6.48,9.80,.32,9.52,9.87,length-.08)
        pane["faces"]={"up":{"texture":"#"+window,"uv":[0,0,16,16]}}
        result.append(pane)
        if fluid:
            result.append(box("tube",6.48,6.13,.32,9.52,6.18,length-.08))
    return result


def terminal(pipe):
    # The sleeve extends away from the external block, with readable plates on each exposed side.
    pieces=sleeve("band",.02,.55,2.24,1.55)
    if pipe=="liquid_pipe":
        return pieces+sleeve("frame",.55,1.02,2.08,1.72)
    pieces+=sleeve("frame",.55,3.4,2.055,1.69)
    mark=pipe.removesuffix("_pipe")+"_mark"
    for side,x in (("west",5.86),("east",10.065)):
        pieces.append(marked_face(box("lip",x,6.32,.65,x+.075,9.68,3.32),[side],mark))
    pieces.append(marked_face(box("lip",6.32,10.055,.65,9.68,10.13,3.32),["up"],mark))
    if pipe=="interface_pipe":
        pieces+=sleeve("gold",.02,.21,1.59,1.34)
    return pieces


def autocrafter():
    # Recess the whole face. The three glass windows and pull handles have separate depths.
    p=[box("frame",.22,.42,2.1,15.78,5.65,15.78),box("well",.4,1,1.66,15.6,5.35,2.10)]
    for y in (.34,5.56):
        for z in (0,15.42):
            p.append(box("gold",0,y,z,16,y+.26,z+.58))
        for x in (0,15.42):
            p.append(box("gold",x,y,.58,x+.58,y+.26,15.42))
    for x in (0,15.1):
        for z in (0,14.8):
            for y in (.25,4.92):
                p.append(box("band",x,y,z,x+.9,y+1.05,z+1.2))
    # Corner guides seat against the feet of the next tray at the half-block boundary.
    for x in (.7,13.8):
        for z in (1.15,13.35):
            p.append(box("rail",x,0,z,x+1.5,.60,z+1.5))
            p.append(box("rail",x,5.82,z,x+1.5,8,z+1.5))
        p.append(box("frame",x,6.15,2.65,x+1.5,7.80,13.35))
    p.extend([box("rail",.38,.60,.20,15.62,1.13,15.60),
              box("rail",.38,5.07,.20,15.62,5.56,15.60),
              box("bezel",.83,5.82,.95,15.17,6.05,15.05),
              box("well",2.38,6.05,2.80,13.62,6.21,13.1)])
    for x in (1.82,13.5):
        p.append(box("rail",x,6.05,2.05,x+.68,6.85,13.75))
    for z in (2.05,13.12):
        p.append(box("lip",2.5,6.05,z,13.5,6.61,z+.63))
    for z in (4,6,8,10,12):
        p.append(box("bezel",3.45,6.21,z,12.55,6.43,z+.48))
    for x in (3.10,6.57,10.04):
        # A stepped bezel, a purple glyph behind a smoked window, and a folded gold handle.
        for y in (1.3,4.47):
            p.append(box("rail",x,y,.65,x+3.29,y+.45,1.94))
        for u in (x,x+2.92):
            p.append(box("lip",u,1.75,.65,u+.37,4.47,1.94))
        p.append(marked_face(box("contact",x+.38,1.78,1.32,x+2.91,4.43,1.67),["north"],"card_mark"))
        p.append(box("sight",x+.38,1.77,.91,x+2.91,4.44,.98))
        for u in (x+.93,x+2.04):
            p.append(box("bronze",u,1.17,.06,u+.32,1.86,1.38))
        p.append(box("gold",x+.93,1.61,.04,x+2.36,1.96,.40))
    p.extend([box("lip",.9,1.95,.49,2.82,4.28,1.73),box("well",1.10,2.15,.42,2.62,4.08,.55),
              box("cyan",1.38,2.47,.39,2.35,3.75,.44)])
    for y in (2.04,3.66):
        p.extend([box("well",13.63,y,.72,14.63,y+.9,1.73),box("cyan",13.82,y+.18,.68,14.44,y+.72,.74)])
    for x in (.14,15.63):
        for z in (4,5.5,7,8.5,10):
            p.append(box("lip",x,1.72,z,x+.23,4.52,z+.37))
    # A north-facing block has positive X on the viewer's left.
    for part in p:
        part["from"][0],part["to"][0]=16-part["to"][0],16-part["from"][0]
    return p


def models(resource):
    def model(name, elements):
        textures = {key:"hexagens:block/"+file for key,file in (MATERIALS|FINISH).items()
                    if key=="case" or any(f["texture"]=="#"+key for e in elements for f in e["faces"].values())}
        for key in ("glass","sight","tube"):
            if key in textures:
                textures[key]={"sprite":textures[key],"force_translucent":True}
        resource("assets/hexagens/models/block/" + name, {"parent": "minecraft:block/block",
                 "textures": {**textures, "particle": textures["case"]}, "elements": elements})

    def ref(name, **kwargs):
        return {"model": "hexagens:block/" + name, **kwargs}

    axes=(("north","south",{}),("east","west",{"y":90}),("up","down",{"x":90}))
    turns={"OR":[{a:"true",b:"true"} for i,axis in enumerate(axes) for other in axes[i+1:]
                 for a in axis[:2] for b in other[:2]]}
    for pipe in PIPES:
        span=conduit(pipe,16)
        end=terminal(pipe)
        model(pipe,span+end)
        model(pipe+"_straight",span)
        model(pipe+"_arm",conduit(pipe,8))
        model(pipe+"_terminal",end)
        core=[box("bezel",6.02,6.02,6.02,9.98,9.98,9.98)]
        if pipe=="liquid_pipe":
            core=[box("tube",6.02,6.02,6.02,9.98,9.98,9.98)]
        model(pipe+"_hub",core)
        empty={side:"false" for side in DIRECTIONS}
        parts=[{"when":{"OR":[empty,turns]},"apply":ref(pipe+"_hub")}]
        for a,b,rotation in axes:
            other={side:"false" for side in DIRECTIONS if side not in (a,b)}
            parts.append({"when":{"AND":[other,{"OR":[{a:"true"},{b:"true"}]}]},"apply":ref(pipe+"_straight",**rotation)})
        for side,rotation in DIRECTIONS.items():
            parts.append({"when":{"AND":[turns,{side:"true"}]},"apply":ref(pipe+"_arm",**rotation)})
        resource("assets/hexagens/blockstates/"+pipe,{"multipart":parts})

    model("phase_autocrafter",autocrafter())
    upper_tray=autocrafter()
    for element in upper_tray:
        element["from"][1]+=8
        element["to"][1]+=8
    model("phase_autocrafter_double",autocrafter()+upper_tray)
    h=9
    pieces=[box("case",0,0,.25,16,h,16),box("black",.75,1,0,15.25,h-.75,.5)]
    for x in (0,14.75):
        pieces.append(box("copper",x,h-1,0,x+1.25,h,2))
    pieces.extend([box("copper",2,h,3,14,h+.5,13),box("black",2.5,h+.5,3.5,13.5,h+.75,12.5),
                   box("violet",3,h+.75,4,7,h+1,11),box("glass",2.75,h+1,3.75,7.25,h+1.25,11.25),
                   box("cyan",8,h+.75,5,12,h+1,5.5),box("latch",5,2,-.4,11,3,.5)])
    model("pattern_encoder",pieces)
    for name in DEVICES:
        variants={}
        for upper in (False,True):
            for side in ("north","east","south","west"):
                part=name+("_top" if upper else "_base") if name=="phase_rack" else name
                if name=="phase_autocrafter" and upper:
                    part=name+"_double"
                variants["facing="+side+",upper="+str(upper).lower()]=ref(part,**DIRECTIONS[side])
        resource("assets/hexagens/blockstates/"+name,{"variants":variants})
