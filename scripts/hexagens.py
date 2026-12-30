"""Assemble the Fabric mod and its generated vanilla resources."""
import io
import json
from zipfile import ZipFile, ZipInfo

from crucible_model import crucible_models
from phase_models import DEVICES, PIPES, models as phase_models
from phase_textures import textures as phase_textures
from epoch_runtime import compile_runtime


HEXES = "threat surveyor assay lowlight aegis repulsor bore tether impulse brace hauler cruise anchor brake recall quiet_step vector life_support".split()
ARMOR = "parallax_visor arc_mantle fulcrum_greaves lodestone_treads".split()
PARTS = "infinity_shard hex_cell regulator high_capacity_cell high_output_regulator silk_lining vein_follower bore_collar survey_sight crossing_rig".split()
PARTS += ["infinity_dust", "infinitum_ingot", "angler_lure", "infinitum_cart", "phase_pattern"]
PARTS += "fault_hammer tine_whistle seam_bait wyrm_caller hollow_scute forked_tine infinity_pearl wyrm_heart".split()
TOOLS = ["pickaxe", "axe", "shovel", "hoe"]
INFINITY = ["infinity_" + kind for kind in [*TOOLS, "sword", "bow", "trident", "battery"]] + ["counterweight"]
BLOCKS = ["hex_workbench", "infinity_ore", "voidstone", "refined_voidstone", "charging_rack", "hex_charging_station", "bedrock_borer", "bore_portal", "wyrmheart_crucible", "gap_rail", *DEVICES, *PIPES]


def build_hexagens(root):
    source = root / "hexagens"
    extras = json.loads((source / "compiler-libraries.json").read_text())
    entries = compile_runtime(source, root / "epochs/compiler-libraries.json", extras,
                              compile_only=[root / "epochs/java/EpochGates.java"])
    entries.pop("net/kyaulabs/afterhours/EpochGates.class")
    entries["LICENSE"] = (root / "LICENSE").read_bytes().replace(b"\r\n", b"\n")
    for path in (source / "resources").rglob("*"):
        if path.is_file():
            data = path.read_bytes()
            entries[path.relative_to(source / "resources").as_posix()] = data.replace(b"\r\n", b"\n") if path.suffix in {".json", ".mcmeta", ".fsh"} else data

    def resource(name, data):
        entries[name + ".json"] = json.dumps(data, separators=(",", ":")).encode()

    def inventory_view(name, world_model):
        sprite = "item/gui/" + name
        resource("assets/hexagens/models/" + sprite, {"parent": "minecraft:item/generated",
                 "textures": {"layer0": "hexagens:" + sprite}})
        return {"type": "minecraft:select", "property": "minecraft:display_context",
                "cases": [{"when": "gui", "model": {"type": "minecraft:model", "model": "hexagens:" + sprite}}],
                "fallback": {"type": "minecraft:model", "model": "hexagens:" + world_model}}

    names = {"entity.hexagens.void_angler": "Void Angler"}
    for boss in ("old_flint", "rift_hart", "evercoil", "void_wyrm"):
        names["entity.hexagens."+boss] = boss.replace("_"," ").title()
    for name in [*ARMOR, *PARTS, *(key + "_hex" for key in HEXES), *BLOCKS]:
        block = name in BLOCKS
        names[("block" if block else "item") + ".hexagens." + name] = name.replace("_", " ").title()
        if name == "bore_portal":
            continue
        model = ("block/hex_workbench_inventory" if name == "hex_workbench" else
                 "block/borer_deploy/folded" if name == "bedrock_borer" else
                 ("block/" if block else "item/") + name)
        resource("assets/hexagens/items/" + name, {"model": {"type": "minecraft:model", "model": "hexagens:" + model}})
        if not block and name not in ARMOR:
            sprite = "hexagens:item/" + name
            layer = {"sprite": sprite, "force_translucent": True} if name == "infinity_shard" else sprite
            resource("assets/hexagens/models/item/" + name, {"parent": "minecraft:item/generated",
                     "textures": {"layer0": layer}})
    names["item.hexagens.infinitum_cart"] = names["entity.hexagens.infinitum_cart"] = "Infinitum Transfer Cart"
    names["item.hexagens.bedrock_borer"] = "Bedrock Borer"
    names["block.hexagens.deploying_borer"] = "Bedrock Borer"
    resource("assets/hexagens/models/block/borer_deploy/empty", {"parent":"minecraft:block/block",
             "textures":{"particle":"hexagens:block/borer_plate"}})
    resource("assets/hexagens/blockstates/deploying_borer", {"variants":{"":{"model":"hexagens:block/borer_deploy/empty"}}})
    names["subtitles.hexagens.bedrock_borer.motor"] = "Bedrock Borer rumbles"
    names["subtitles.hexagens.void_countdown"] = "Air timer ticks"
    names["death.attack.hexagens.asphyxiation"] = "%1$s ran out of air in The Void"
    names["death.attack.hexagens.asphyxiation.player"] = "%1$s ran out of air in The Void while escaping %2$s"
    resource("data/hexagens/damage_type/asphyxiation", {"message_id":"hexagens.asphyxiation", "scaling":"never", "exhaustion":0.0})
    for tag in ("bypasses_armor", "bypasses_shield", "no_impact", "no_knockback"):
        resource("data/minecraft/tags/damage_type/" + tag, {"values":["hexagens:asphyxiation"]})
    names["item.hexagens.infinity_shard"] = "Infinity Crystal"
    for name in INFINITY:
        names["item.hexagens."+name] = name.replace("_"," ").title()
    def item_model(name):
        return inventory_view(name, "item/" + name)
    for name in [*INFINITY, "infinity_sword_lit", *("counterweight_"+kind for kind in TOOLS[1:])]:
        resource("assets/hexagens/items/"+name, {"model":item_model(name)})
    resource("assets/hexagens/items/infinity_bow", {"model":{"type":"minecraft:condition","property":"minecraft:using_item",
             "on_false":item_model("infinity_bow"),"on_true":{"type":"minecraft:range_dispatch","property":"minecraft:use_duration",
             "scale":.05,"fallback":item_model("infinity_bow_pulling_0"),"entries":[{"threshold":t,"model":item_model("infinity_bow_pulling_"+str(i))}
             for i,t in enumerate((.65,.9),1)]}}})
    resource("assets/hexagens/items/infinity_trident", {"model":{
             "type":"minecraft:condition","property":"minecraft:using_item",
             "on_false":item_model("infinity_trident"),
             "on_true":{"type":"minecraft:model","model":"hexagens:item/infinity_trident_throwing"}}})
    names.update({"menu.hexagens.phase_rack":"Phase Rack", "menu.hexagens.phase_crafter":"Slab Autocrafter",
                  "menu.hexagens.phase_encoder":"Pattern Encoder", "block.hexagens.phase_autocrafter":"Slab Autocrafter",
                  "item.hexagens.written_pattern":"Pattern · %s"})
    names.update({"mode.hexagens."+kind:kind.title() for kind in TOOLS})
    names.update({"item.hexagens.counterweight":"Phase Cutter",
                  "item.hexagens.infinity_sword":"Echoes of the Infinite",
                  "item.hexagens.infinity_bow":"Arc of the Infinite",
                  "lore.hexagens.counterweight":"Even deepslate has a grain.",
                  "lore.hexagens.infinity_sword":"Below the last layer, the strike rings out again.",
                  "lore.hexagens.infinity_bow":"The arrow lands. A heartbeat later, thunder.",
                  "lore.hexagens.infinity_trident":"Three points of light below the last layer.",
                  "key.hexagens.counterweight":"Phase Cutter wheel / energize sword",
                  "tooltip.hexagens.counterweight.mode":"%s mode",
                  "tooltip.hexagens.charge":"Charge  %s  (%s)",
                  "tooltip.hexagens.infinity_pickaxe":"Follows a vein · %s per extra ore",
                  "tooltip.hexagens.infinity_axe":"Fells connected logs · %s per extra log",
                  "tooltip.hexagens.infinity_shovel":"Cuts three across · %s per extra block",
                  "tooltip.hexagens.infinity_hoe":"Tills three in a row · %s per extra block",
                  "tooltip.hexagens.infinity_sword":"%s · Energize for 1.5× damage · %s",
                  "tooltip.hexagens.infinity_bow":"Arrow · %s   Arc shot · %s",
                  "tooltip.hexagens.infinity_trident":"Throw or Riptide · %s",
                  "tooltip.hexagens.reserve_ready":"Reserve ready · Hexagens, Infinity tools and weapons",
                  "tooltip.hexagens.reserve_fill":"Fill at a charging station to arm the reserve"})
    names.update({"key.hexagens.wheel": "Hold Hex Wheel", "key.hexagens.burst": "Fire active Hexes", "key.hexagens.recall": "Recall to bound rack"})
    resource("assets/hexagens/lang/en_us", names)
    crucible = "assets/hexagens/models/block/wyrmheart_crucible"
    for suffix, model in crucible_models(json.loads(entries[crucible + ".json"])):
        resource(crucible + suffix,model)
    resource("assets/hexagens/items/wyrm_heart", {"model": {
        "type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": "gui", "model": {"type": "minecraft:model", "model": "hexagens:item/wyrm_heart"}}],
        "fallback": {"type": "minecraft:model", "model": "hexagens:item/wyrm_heart_held"}}})
    phase_textures(entries)
    phase_models(resource)
    for block in BLOCKS:
        if block in DEVICES or block in PIPES:
            continue
        if block == "gap_rail":
            resource("assets/hexagens/blockstates/gap_rail", {"variants": {
                f"facing={f},part={i}": {"model":f"hexagens:block/gap_rail_{i}", "y":angle}
                for f,angle in zip(("north","east","south","west"), (0,90,180,270)) for i in range(7)}})
            continue
        if block == "wyrmheart_crucible":
            resource("assets/hexagens/blockstates/"+block, {"variants": {
                f"active={str(active).lower()},upper={str(upper).lower()}": {
                    "model":"hexagens:block/wyrmheart_crucible_" + ("upper" if upper else "lower") + ("_lit" if active else "")}
                for upper in (False,True) for active in (False,True)}})
            continue
        if block == "hex_charging_station":
            resource("assets/hexagens/blockstates/"+block, {"multipart":[{"apply":{"model":"hexagens:block/"+block}},
                     {"when":{"docked":"true"},"apply":{"model":"hexagens:block/docked_battery"}}]})
            continue
        if block == "bedrock_borer":
            parts = [{"apply": {"model": "hexagens:block/borer_frame"}}]
            for turn in range(8):
                steps = "|".join(str(step) for step in range(turn,160,8))
                parts.append({"when": {"step": steps},
                              "apply": {"model": "hexagens:block/borer_auger"+("_45" if turn%2 else ""), "y": (turn//2)*90}})
            resource("assets/hexagens/blockstates/bedrock_borer", {"multipart": parts})
            continue
        if block == "hex_workbench":
            variants = {f"extension={str(half).lower()},facing={facing}":
                        {"model": "hexagens:block/hex_workbench_" + ("extension" if half else "primary"), "y": angle}
                        for facing, angle in zip(("north","east","south","west"), (0,90,180,270)) for half in (False, True)}
        else:
            variants = {"": {"model": "hexagens:block/" + block}}
        resource("assets/hexagens/blockstates/" + block, {"variants": variants})
    resource("data/hexagens/loot_table/blocks/infinity_ore", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:alternatives", "children": [
            {"type": "minecraft:item", "condition": "minecraft:tool/can_silk_touch", "name": "hexagens:infinity_ore"},
            {"type": "minecraft:item", "name": "hexagens:infinity_shard", "modifier": {"type": "minecraft:explosion_decay"}}
        ]}]}]
    })
    for name in ("voidstone", "refined_voidstone", "charging_rack", "hex_charging_station", "hex_workbench", "wyrmheart_crucible", "gap_rail", *DEVICES, *PIPES):
        if name=="phase_autocrafter":
            resource("data/hexagens/loot_table/blocks/"+name,{"type":"minecraft:block","pools":[{"rolls":1,"entries":[{
                "type":"minecraft:item","name":"hexagens:"+name,"modifier":[
                    {"type":"minecraft:set_count","count":2,"condition":{"type":"minecraft:match_block",
                     "blocks":"hexagens:"+name,"state":{"upper":"true"}}},{"type":"minecraft:explosion_decay"}]}]}]})
            continue
        resource("data/hexagens/loot_table/blocks/" + name, {"type":"minecraft:block","pools":[{"rolls":1,"entries":[
                 {"type":"minecraft:item","name":"hexagens:"+name}],"conditions":[{"condition":"minecraft:survives_explosion"}]}]})
    stone = ["infinity_ore", "voidstone", "refined_voidstone"]
    for tag,values in {"mineable/pickaxe": [*stone, *DEVICES, *PIPES, "gap_rail", "wyrmheart_crucible", "charging_rack","hex_charging_station","hex_workbench"], "needs_diamond_tool": stone}.items():
        resource("data/minecraft/tags/block/"+tag, {"replace": False, "values":["hexagens:"+v for v in values]})

    resource("data/hexagens/recipe/refined_voidstone", {"type":"minecraft:smelting","category":"blocks",
             "ingredient":"hexagens:voidstone","result":{"id":"hexagens:refined_voidstone"},
             "cookingtime":200,"experience":0.1})
    resource("assets/minecraft/atlases/blocks", {"sources":[{
        "type":"minecraft:paletted_permutations", "textures":["minecraft:block/stone","minecraft:block/smooth_stone"],
        "palette_key":"hexagens:stone_values", "permutations":{"hexagens_dark":"hexagens:voidstone"}
    }]})
    for block, base in (("voidstone","stone"),("refined_voidstone","smooth_stone")):
        resource("assets/hexagens/models/block/"+block, {"parent":"minecraft:block/cube_all",
                 "textures":{"all":"minecraft:block/"+base+"_hexagens_dark"}})

    iron = "energizedpower:iron_plate"
    circuit = "techreborn:electronic_circuit"
    copper = "energizedpower:copper_plate"
    brass = "redcraft:brass_ingot"
    shard = "hexagens:infinity_shard"
    dust = "hexagens:infinity_dust"
    alloy = "hexagens:infinitum_ingot"
    for name,process,ingredients,count,power,time in [
            ("infinity_dust","grinder",[shard],2,16,160),
            ("infinitum_ingot","alloy_smelter",[dust,"techreborn:tungstensteel_ingot"],1,32,480)]:
        resource("data/hexagens/recipe/"+name,{"type":"techreborn:"+process,
                 "ingredients":[{"ingredient":item} for item in ingredients],"outputs":[{"id":"hexagens:"+name,"count":count}],
                 "power":power,"time":time})
    resource("data/c/tags/block/ores",{"replace":False,"values":["hexagens:infinity_ore"]})
    for tag,tool in [("swords","sword"),("enchantable/bow","bow"),("enchantable/trident","trident"),("axes","axe"),("hoes","hoe"),("pickaxes","pickaxe"),("shovels","shovel")]:
        resource("data/minecraft/tags/item/"+tag,{"replace":False,"values":["hexagens:infinity_"+tool]})
    reg = "hexagens:regulator"
    cell = "hexagens:hex_cell"
    recipes = {
        "gap_rail": (["IRI","PCP","A A"],dict(I=alloy,R=reg,P="deepresonance:resonating_plate",C=circuit,A="copperrails:copper_rail")),
        "infinitum_cart": (["I I","CMC"," P "],dict(I=alloy,C=copper,M="minecraft:minecart",P=cell)),
        "hex_workbench": (["PWP","BCB","I I"], dict(P=iron,W="minecraft:crafting_table",B=brass,C=circuit,I="minecraft:iron_bars")),
        "charging_rack": (["C C","PRP","III"],dict(C=copper,P=iron,R=reg,I="minecraft:iron_bars")),
        "hex_charging_station": (["C C","PRP"," I "],dict(C=copper,P=iron,R="hexagens:charging_rack",I=circuit)),
        "hex_cell": ([" C ","ARA"," C "],dict(C=copper,A="minecraft:amethyst_shard",R="minecraft:redstone_block")),
        "regulator": ([" B ","PCP"," B "],dict(B=brass,P=copper,C=circuit)),
        "high_capacity_cell": ([" H ","CSC"," H "],dict(H=cell,C=copper,S=shard)),
        "high_output_regulator": ([" C ","RSR"," C "],dict(C=circuit,R=reg,S=shard)),
        "silk_lining": (["SSS","PBP"],dict(S="minecraft:string",P=copper,B="minecraft:honeycomb")),
        "vein_follower": ([" S ","PCP"],dict(S=shard,P=iron,C=circuit)),
        "bore_collar": (["SPS","P P","SPS"],dict(S="alaindustrial:shielding_alloy_plate",P="deepresonance:resonating_plate")),
        "bedrock_borer": (["CRC","PHP"," D "],dict(C="hexagens:bore_collar",R="alaindustrial:reactor_circuit",
                         P="deepresonance:resonating_plate",H=reg,D="minecraft:netherite_pickaxe")),
        "survey_sight": ([" AC","PB "],dict(A="minecraft:amethyst_shard",C="minecraft:spyglass",P=copper,B=brass)),
        "crossing_rig": (["CIC","PBP"," F "],dict(C=copper,I=cell,P=iron,B="minecraft:piston",F="minecraft:firework_rocket")),
    }
    for name, vanilla in zip(ARMOR, ("helmet","chestplate","leggings","boots")):
        recipes[name] = (["PCP","IAI"," R "],dict(P=iron,C=cell,I=brass,A="minecraft:diamond_"+vanilla,R=reg))
    for tool in [*TOOLS, "sword","bow"]:
        base="minecraft:"+("bow" if tool=="bow" else "netherite_"+tool)
        recipes["infinity_"+tool]=([" I ","SBS"," C "],dict(I=alloy,S=shard,B=base,C=cell))
    recipes["infinity_trident"] = (["SSS", "ITI", "VCV"], dict(S=shard, I=alloy, T="minecraft:trident",
                                        V="hexagens:refined_voidstone", C=cell))
    recipes["infinity_battery"]=(["IPI","CSC","IPI"],dict(I=alloy,P=copper,C="hexagens:high_capacity_cell",S=shard))
    recipes["counterweight"]=(["PA ","ICI"," SH"],dict(P="hexagens:infinity_pickaxe",A="hexagens:infinity_axe",
                             I=alloy,C="hexagens:high_output_regulator",S="hexagens:infinity_shovel",H="hexagens:infinity_hoe"))
    recipes.update({
        "phase_rack": (["IGI","CXC","IEI"],dict(I=alloy,G="minecraft:tinted_glass",C=shard,X="xnet:controller",E=reg)),
        "phase_autocrafter": (["IPI","BCB"],dict(I=alloy,P="minecraft:crafter",B=brass,C=circuit)),
        "pattern_encoder": ([" G ","ICI"," T "],dict(G="minecraft:glass",I=alloy,C=circuit,T="minecraft:crafting_table")),
        "phase_pattern": (["IG","PC"],dict(I=alloy,G="minecraft:glass_pane",P="minecraft:paper",C="minecraft:copper_ingot")),
        "item_pipe": (["IGI"," T "],dict(I=alloy,G="minecraft:glass",T="redcraft:pneumatic_tube")),
        "liquid_pipe": (["IGI"," B "],dict(I=alloy,G="minecraft:glass",B="minecraft:bucket")),
        "energy_pipe": (["IGI"," C "],dict(I=alloy,G="minecraft:glass",C="energizedpower:copper_cable")),
        "interface_pipe": ([" P ","ISI"," C "],dict(P="hexagens:item_pipe",I=alloy,S=shard,C=circuit))
    })
    for name,(pattern,key) in recipes.items():
        resource("data/hexagens/recipe/"+name,{"type":"minecraft:crafting_shaped","category":"equipment","pattern":pattern,
                 "key":key,"result":{"id":"hexagens:"+name,"count":8 if name in PIPES else 1}})
    resource("data/hexagens/advancement/entered_void",{"criteria":{"crossed":{"trigger":"minecraft:changed_dimension",
             "conditions":{"to":"hexagens:void"}}}})
    resource("data/hexagens/dimension/void",{"type":"hexagens:void","generator":{"type":"hexagens:archipelago",
             "settings":{"biome":"hexagens:starfield","layers":[{"block":"minecraft:air","height":1}],"features":False,"lakes":False,"structure_overrides":[]}}})
    resource("assets/hexagens/equipment/hexagen",{"layers":{key:[{"texture":"hexagens:hexagen"}] for key in ("humanoid","humanoid_leggings")}})
    output=io.BytesIO()
    with ZipFile(output,"w") as archive:
        for path,data in sorted(entries.items()):
            member=ZipInfo(path)
            member.create_system=3
            member.external_attr=0o100644 << 16
            archive.writestr(member,data)
    return output.getvalue()
