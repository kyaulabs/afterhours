"""Assemble the Fabric mod and its generated vanilla resources."""
import io
import json
from zipfile import ZipFile, ZipInfo

from epoch_runtime import compile_runtime


HEXES = "threat surveyor assay lowlight aegis repulsor bore tether impulse brace hauler cruise anchor brake recall quiet_step vector".split()
ARMOR = "parallax_visor arc_mantle fulcrum_greaves lodestone_treads".split()
PARTS = "infinity_shard hex_cell regulator high_capacity_cell high_output_regulator silk_lining vein_follower bore_collar survey_sight crossing_rig".split()
BLOCKS = ["hex_workbench", "infinity_ore", "voidstone", "refined_voidstone", "charging_rack", "hex_charging_station", "bedrock_borer", "bore_portal"]


def build_hexagens(root):
    source = root / "hexagens"
    extras = json.loads((source / "compiler-libraries.json").read_text())
    entries = compile_runtime(source, root / "epochs/compiler-libraries.json", extras)
    entries["LICENSE"] = (root / "LICENSE").read_bytes().replace(b"\r\n", b"\n")
    for path in (source / "resources").rglob("*"):
        if path.is_file():
            data = path.read_bytes()
            entries[path.relative_to(source / "resources").as_posix()] = data.replace(b"\r\n", b"\n") if path.suffix in {".json", ".fsh"} else data

    def resource(name, data):
        entries[name + ".json"] = json.dumps(data, separators=(",", ":")).encode()

    names = {}
    for name in [*ARMOR, *PARTS, *(key + "_hex" for key in HEXES), *BLOCKS]:
        block = name in BLOCKS
        names[("block" if block else "item") + ".hexagens." + name] = name.replace("_", " ").title()
        if name == "bore_portal":
            continue
        model = ("block/hex_workbench_inventory" if name == "hex_workbench" else
                 ("block/" if block else "item/") + name)
        resource("assets/hexagens/items/" + name, {"model": {"type": "minecraft:model", "model": "hexagens:" + model}})
        if not block and name not in ARMOR:
            sprite = "hexagens:item/" + name
            layer = {"sprite": sprite, "force_translucent": True} if name == "infinity_shard" else sprite
            resource("assets/hexagens/models/item/" + name, {"parent": "minecraft:item/generated",
                     "textures": {"layer0": layer}})
    names["item.hexagens.bedrock_borer"] = "Bedrock Borer"
    names["item.hexagens.infinity_shard"] = "Infinity Crystal"
    names.update({"key.hexagens.wheel": "Hold Hex Wheel", "key.hexagens.burst": "Fire active Hexes", "key.hexagens.recall": "Recall to bound rack"})
    resource("assets/hexagens/lang/en_us", names)
    for block in BLOCKS:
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
    for name in ("voidstone", "refined_voidstone", "charging_rack", "hex_charging_station", "hex_workbench"):
        resource("data/hexagens/loot_table/blocks/" + name, {"type":"minecraft:block","pools":[{"rolls":1,"entries":[
                 {"type":"minecraft:item","name":"hexagens:"+name}],"conditions":[{"condition":"minecraft:survives_explosion"}]}]})
    stone = ["infinity_ore", "voidstone", "refined_voidstone"]
    for tag,values in {"mineable/pickaxe": [*stone, "charging_rack","hex_charging_station","hex_workbench"], "needs_diamond_tool": stone}.items():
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
    reg = "hexagens:regulator"
    cell = "hexagens:hex_cell"
    recipes = {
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
    for name,(pattern,key) in recipes.items():
        resource("data/hexagens/recipe/"+name,{"type":"minecraft:crafting_shaped","category":"equipment","pattern":pattern,
                 "key":key,"result":{"id":"hexagens:"+name}})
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
