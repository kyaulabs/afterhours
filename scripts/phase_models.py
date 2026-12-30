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
    if material in ("cyan", "seam", "violet", "liquid", "ore_line"):
        result["light_emission"] = 15 if material == "cyan" else 13
        result["shade"] = False
    return result


def marked_face(element, sides, material):
    for side in sides:
        element["faces"][side]={"texture":"#"+material,"uv":[0,0,16,16]}
    element["light_emission"]=13
    element["shade"]=False
    return element


def sleeve(mat, a, b, outside, inside):
    """Four rails make a square collar with a real bore along Z."""
    lo,hi=8-outside,8+outside
    cut,cap=8-inside,8+inside
    return [box(mat,lo,lo,a,hi,cut,b),box(mat,lo,cap,a,hi,hi,b),
            box(mat,lo,cut,a,cut,cap,b),box(mat,cap,cut,a,hi,cap,b)]


def sight_glass(material, length, floor=False):
    """Let the glass run up to the hub; expose only the outside of each pane."""
    sides = {"west": (6.12,6.47,6.19,9.53), "east": (9.81,6.47,9.88,9.53),
             "up": (6.48,9.80,9.52,9.87)}
    if floor:
        sides["down"] = (6.48,6.13,9.52,6.18)
    for side,(x,y,X,Y) in sides.items():
        pane = box(material,x,y,.32,X,Y,length)
        pane["faces"] = {side: {"texture": "#"+material, "uv": [0,0,length,16]}}
        yield pane


def conduit(pipe, length):
    result=[]
    fluid=pipe=="liquid_pipe"
    rail="tube_rim" if fluid else "rail"
    for x in (6.05,9.52):
        for y in (6.05,9.52):
            result.append(box(rail,x,y,0,x+.43,y+.43,length))
    # Each arm ends at the centre of a turn. Straight sections have no bulky central hub.
    for z in ([.75,length-1.33] if length==16 else [.75]):
        result.extend(sleeve("band",z,z+.58,2.12,1.73))
    for z in ([0,length-.32] if length==16 else [0]):
        result.extend(sleeve("band" if pipe=="interface_pipe" else rail,z,z+.32,1.99,1.58))
    if fluid:
        # Keep the complete 6.5..9.5 bore open for the live, fluid-tinted LiquidColumn.
        for z in ([4.4,11.4] if length==16 else [4.4]):
            result.extend(sleeve("silver",z,z+.34,2.03,1.79))
    elif pipe=="energy_pipe":
        # Twin copper bus bars held in insulated saddles, open to air.
        for x in (7.02,8.36):
            result.extend([box("band",x,7.63,0,x+.62,8.25,length),
                           box("gold",x+.07,8.25,0,x+.55,8.36,length)])
        for z in ([3.4,6.25,9.1,11.95] if length==16 else [3.4,6.25]):
            result.extend([box("bezel",6.11,6.48,z,6.52,9.52,z+.35),
                           box("bezel",9.48,6.48,z,9.89,9.52,z+.35),
                           box("lip",6.52,7.22,z,9.48,7.63,z+.35)])
    elif pipe=="interface_pipe":
        fibre = box("ore_line",7.43,7.43,0,8.57,8.57,length)
        for side, rotation in (("west",0),("east",180),("up",90),("down",270)):
            fibre["faces"][side].update(uv=[0,0,length,16], rotation=rotation)
        result.append(fibre)
        for z in ([.32,length-.69] if length==16 else [.32]):
            result.extend(sleeve("contact",z,z+.37,1.61,.57))
    else:
        # A recessed drive belt with two guide rails under the copper payload.
        result.append(box("well",6.44,6.15,0,9.56,6.55,length))
        for x in (6.54,9.10):
            result.append(box("lip",x,6.55,0,x+.36,6.85,length))
        z=length*.55
        result.extend([box("bronze",7,6.55,z-1.08,9,6.82,z+1.08),
                       box("band",7.08,6.82,z-1.01,8.92,7.55,z+1.01),
                       box("copper",7.23,7.55,z-.85,8.77,7.73,z+.85)])
    if pipe!="energy_pipe":
        result.extend(sight_glass("tube" if fluid else "sight",length,pipe!="item_pipe"))
    return result


def terminal(pipe):
    # The sleeve extends away from the external block, with readable plates on each exposed side.
    pieces=sleeve("band",.02,.55,2.24,1.55)
    if pipe=="liquid_pipe":
        return pieces+sleeve("frame",.55,1.02,2.08,1.72)
    pieces+=sleeve("frame",.55,3.4,2.055,1.69)
    pieces+=sleeve("lip",3.4,3.65,2.08,1.61)
    mark=pipe.removesuffix("_pipe")+"_mark"
    for side,x in (("west",5.86),("east",10.065)):
        pieces.append(marked_face(box("lip",x,6.32,.65,x+.075,9.68,3.32),[side],mark))
    pieces.append(marked_face(box("lip",6.32,10.055,.65,9.68,10.13,3.32),["up"],mark))
    if pipe=="interface_pipe":
        pieces+=sleeve("gold",.02,.21,1.59,1.34)
    return pieces


def chassis_trim(top):
    """Brass edge extrusions and separate copper corner caps for both bench devices."""
    parts = []
    for y in (.34,top-.26):
        for z in (0,15.42):
            parts.append(box("gold",.9,y,z,15.1,y+.26,z+.58))
        for x in (0,15.42):
            parts.append(box("gold",x,y,1.2,x+.58,y+.26,14.8))
    for x in (0,15.1):
        for z in (0,14.8):
            for y in (.25,top-.90):
                parts.append(box("band",x,y,z,x+.9,y+1.05,z+1.2))
        for z in (2.4,12.6):
            parts.append(box("rail",x,.60,z,x+.9,top-.26,z+.59))
    return parts


def north_facing(parts):
    # Reference coordinates run left to right. North-facing blocks reverse that axis.
    for part in parts:
        part["from"][0],part["to"][0]=16-part["to"][0],16-part["from"][0]
    return parts


def autocrafter():
    # Recess the whole face. The three glass windows and pull handles have separate depths.
    p=[box("frame",.22,.42,2.1,15.78,5.65,15.78),box("well",.4,1,1.66,15.6,5.35,2.10)]
    p.extend(chassis_trim(5.82))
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
    for x in (2.88,12.52):
        p.append(box("band",x,6.21,3.62,x+.60,6.47,12.51))
    for z in (3.7,5.3,6.9,8.5,10.1,11.7):
        p.extend([box("bezel",3.48,6.21,z,12.52,6.82,z+.78),
                  box("lip",3.48,6.82,z+.44,12.52,6.94,z+.78)])
    for x in (3.10,6.57,10.04):
        # A stepped bezel, a purple glyph behind a smoked window, and a folded gold handle.
        for y in (1.3,4.47):
            p.append(box("rail",x,y,.65,x+3.29,y+.45,1.94))
        for u in (x,x+2.92):
            p.append(box("lip",u,1.75,.65,u+.37,4.47,1.94))
        p.append(marked_face(box("contact",x+.38,1.78,1.32,x+2.91,4.43,1.67),["north"],"card_mark"))
        p.append(marked_pane(x+.38,1.77,.91,x+2.91,4.44,.98,"north"))
        for u in (x+.93,x+2.04):
            p.append(box("bronze",u,1.17,.06,u+.32,1.86,1.38))
        p.append(box("gold",x+.93,1.61,.04,x+2.36,1.96,.40))
    p.extend([box("lip",.9,1.95,.49,2.82,4.28,1.73),box("well",1.10,2.15,.42,2.62,4.08,.55),
              box("cyan",1.38,2.47,.39,2.35,3.75,.44)])
    for y in (2.04,3.66):
        p.extend([box("well",13.63,y,.72,14.63,y+.9,1.73),box("cyan",13.82,y+.18,.68,14.44,y+.72,.74)])
    for x in (.14,15.63):
        for z in (4,5.5,7,8.5,10,11.5):
            p.append(box("lip",x,1.72,z,x+.23,4.52,z+.37))
    return north_facing(p)


def marked_pane(x,y,z,X,Y,Z,side):
    pane = box("sight",x,y,z,X,Y,Z)
    pane["faces"] = {side: {"texture": "#sight", "uv": [0,0,16,16]}}
    return pane


def pattern_encoder():
    # A nine-pixel-tall console. The card slides into the dark opening under the reader.
    p = chassis_trim(7.25)
    p.extend([box("frame",.22,.18,1.63,15.78,7,15.78),
              box("well",.48,.6,1.39,15.52,6.99,1.63),
              box("rail",.41,.6,.22,15.59,1.25,1.63),
              box("rail",.41,6.36,.22,15.59,6.99,1.63),
              box("bezel",.48,7,.72,15.52,7.45,15.16)])
    for x in (.41,9.45,14.84):
        p.append(box("bezel",x,1.25,.4,x+.75,6.36,1.39))
    for y in (1.75,4.95):
        p.append(box("lip",1.66,y,.34,8.95,y+.90,1.39))
    for x in (1.66,8.41):
        p.append(box("rail",x,2.65,.34,x+.54,4.95,1.39))
    p.extend([box("contact",2.20,2.65,1.16,8.41,4.95,1.39),
              box("band",2.2,2.65,.02,8.41,3.00,1.16),
              box("cyan",3.53,5.18,.27,7.08,5.48,.34)])
    for x in (2.59,3.8,5.01,6.22,7.43):
        p.append(box("gold",x,3,1,x+.59,3.67,1.16))
    for x in (10.73,12.1,13.47):
        p.extend([box("rail",x,4.3,.62,x+.94,5.86,1.39),
                  box("cyan",x+.16,4.61,.53,x+.78,5.55,.62)])
    for y in (1.95,2.64,3.33):
        p.append(box("lip",10.71,y,.59,14.41,y+.34,1.39))

    # Copper clamps hold a real recessed card under glass. The crossbar is the read head.
    p.extend([box("well",1.22,7.45,2.04,9.48,7.68,13.86),
              marked_face(box("contact",2.22,7.68,3.23,8.47,8.09,12.64),["up"],"card_mark"),
              marked_pane(2.22,8.16,3.23,8.47,8.23,12.64,"up")])
    for x in (1.45,8.47):
        p.append(box("rail",x,7.68,2.38,x+.77,8.59,13.53))
        for z in (2.38,12.25):
            p.append(box("band",x,8.59,z,x+.77,8.91,z+1.28))
    for z in (2.38,12.64):
        p.append(box("lip",2.22,7.68,z,8.47,8.45,z+.85))
    p.extend([box("frame",1.45,8.59,9.87,9.24,8.94,11.08),
              box("cyan",2.36,8.94,10.12,8.33,9,10.43)])
    # The control deck repeats the crafting grid, with raised keys and a separate write bar.
    p.extend([box("frame",9.84,7.45,2.04,14.84,7.85,13.86),
              box("well",10.09,7.85,4.80,14.59,8.03,10.16),
              box("lip",10.26,7.85,2.58,14.43,8.30,3.96),
              box("cyan",10.59,8.30,2.89,14.10,8.37,3.65)])
    for col in range(3):
        for row in range(3):
            x,z=10.28+1.43*col,5.13+1.65*row
            finish="violet" if col==row==1 else "rail"
            p.append(box(finish,x,8.03,z,x+1.22,8.46,z+1.36))
    for z in (10.89,11.78,12.67):
        p.append(box("lip",10.25,7.85,z,14.43,8.12,z+.38))
    for x in (.12,15.66):
        for z in (3.73,5.33,6.93,8.53,10.13,11.73):
            p.append(box("lip",x,1.9,z,x+.22,5.74,z+.43))
    return north_facing(p)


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
    model("pattern_encoder",pattern_encoder())
    for name in DEVICES:
        variants={}
        for upper in (False,True):
            for side in ("north","east","south","west"):
                part=name+("_top" if upper else "_base") if name=="phase_rack" else name
                if name=="phase_autocrafter" and upper:
                    part=name+"_double"
                variants["facing="+side+",upper="+str(upper).lower()]=ref(part,**DIRECTIONS[side])
        resource("assets/hexagens/blockstates/"+name,{"variants":variants})
