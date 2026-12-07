"""Build the first-party, data-driven Fabric quest mod used by client and server."""

import io
import json
import re
from zipfile import ZipFile, ZipInfo
from epoch_runtime import compile_runtime


NS = "afterhours_epochs"
ID = re.compile(r"[a-z][a-z0-9_]*")
RESOURCE = re.compile(r"[a-z0-9_.-]+:[a-z0-9_./-]+")
GATED_OUTPUT = re.compile(r"[a-z0-9_.-]+:(?:\*|[a-z0-9_./-]+)")
ROOT = "journal"


def button(label, action, value):
    field = "command" if action == "run_command" else "dialog"
    return {"label": label, "action": {"type": "minecraft:" + action, field: value}}


def message(text, color="white"):
    return {"type": "minecraft:plain_message", "contents": {"text": text, "color": color}, "width": 320}


def selector(states):
    terms = ",".join(f"{NS}:{key}={str(value).lower()}" for key, value in states.items())
    return "@s[advancements={" + terms + "}]"


def evidence(goal):
    if len(goal) != 1:
        raise ValueError(f"Expected one quest goal: {goal}")
    kind, value = next(iter(goal.items()))
    targets = value if kind == "craft_any" else [value]
    if not isinstance(targets, list) or not targets or not all(RESOURCE.fullmatch(v) for v in targets):
        raise ValueError(f"Invalid quest goal: {goal}")
    if kind in ("hunt", "bench_assemble", "discharge", "recover_gear"):
        return {"trigger": "minecraft:impossible"}  # Server-side gameplay records this evidence.
    if kind == "obtain":
        return {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": value}]}}
    if kind == "travel":
        return {"trigger": "minecraft:changed_dimension", "conditions": {"to": value}}
    if kind in ("meter_powered", "inspect_workshop"):
        return {"trigger": f"{NS}:{kind}", "conditions": {"blocks": value}}
    if kind in ("witnessed", "bound", "opened_folio"):
        return {"trigger": f"afterhours_relics:{kind}", "conditions": {"blocks": value}}
    if kind not in ("craft", "craft_any"):
        raise ValueError(f"Unknown goal: {kind}")
    return {"trigger": "minecraft:recipe_crafted", "conditions": {"recipes": value}}


def compile_journal(chapters, gates):
    data = {}

    def emit(kind, name, value, namespace=NS):
        if kind == "function":
            content, suffix = "\n".join(value) + "\n", ".mcfunction"
        else:
            content, suffix = json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n", ".json"
        data[f"data/{namespace}/{kind}/{name}{suffix}"] = content.encode()

    emit("tags/dialog", "quick_actions", {"values": [f"{NS}:journal"]}, "minecraft")
    emit("tags/function", "load", {"values": [f"{NS}:load"]}, "minecraft")
    emit("function", "load", ["scoreboard objectives add ah_journal trigger",
                               "scoreboard objectives add ah_stage dummy",
                               f"schedule function {NS}:poll 1t replace"])
    emit("function", "poll", [f"execute as @a unless score @s ah_stage matches 0.. run function {NS}:check",
                              f"execute as @a[advancements={{{NS}:{next(reversed(gates))}=true}}] unless score @s ah_stage matches {len(gates)}.. run function {NS}:check",
                              f"execute as @a[scores={{ah_journal=1..}}] run function {NS}:open",
                              "scoreboard players enable @a ah_journal", f"schedule function {NS}:poll 5t replace"])
    emit("function", "welcome", [
        "scoreboard players enable @s ah_journal",
        'tellraw @s {"text":"AfterHours Epochs · Open your workshop journal with ","color":"gold","extra":[{"keybind":"key.afterhours_epochs.journal"}]}',
        f"function {NS}:check",
    ])
    emit("advancement", ROOT, {"criteria": {"joined": {"trigger": "minecraft:tick"}},
         "display": {"icon": {"id": "minecraft:crafting_table"}, "title": "AfterHours Epochs",
                     "description": "Take a workshop from its first wooden pick to the stars below bedrock.",
                     "background": "minecraft:gui/advancements/backgrounds/stone", "show_toast": False,
                     "announce_to_chat": False}, "rewards": {"function": f"{NS}:welcome"}})
    owners = {ROOT: "main"}
    next_age = {c["requires"]: c for c in chapters if c["track"] == "main" and c["requires"]}
    main_order = {q["id"]: i for i, q in enumerate(q for c in chapters if c["track"] == "main" for q in c["quests"])}
    item_gates = {item: checkpoint for checkpoint, items in gates.items() for item in items}

    def check_item_stage(item, stage, quest, role):
        gate = item_gates.get(item, item_gates.get(item.split(":")[0] + ":*"))
        if gate is not None and main_order[gate] > stage:
            raise ValueError(f"{quest}: {role} {item} is locked until {gate}")

    earned_stage = {ROOT: -1}
    epoch_ids = set()
    previous_main = None
    actions = []
    dispatch = [f"execute if score @s ah_journal matches 1 run dialog show @s {NS}:journal"]
    checks = []
    for number, chapter in enumerate(chapters, 2):
        cid, track, requires = (chapter[k] for k in ("id", "track", "requires"))
        quests = chapter["quests"]
        if not ID.fullmatch(cid) or cid in epoch_ids or not quests or track not in ("main", "side"):
            raise ValueError(f"Invalid chapter: {cid}")
        if requires is not None and requires not in owners:
            raise ValueError(f"{cid}: prerequisite must be an earlier quest in the journal")
        if track == "main" and requires != previous_main:
            raise ValueError(f"{cid}: main epochs must follow the preceding main epoch")
        epoch_ids.add(cid)
        prev = requires or ROOT
        for quest in quests:
            qid = quest["id"]
            if not ID.fullmatch(qid) or qid in owners or not RESOURCE.fullmatch(quest["icon"]):
                raise ValueError(f"{cid}: duplicate or invalid quest {qid}")
            parents = quest.get("after", [prev]) or [requires or ROOT]
            if any(parent not in owners for parent in parents):
                raise ValueError(f"{qid}: prerequisites must precede the quest")
            owners[qid] = track
            earned_stage[qid] = main_order.get(qid, earned_stage[prev])
            if not quest["story"].strip() or not quest["materials"] or any(
                not RESOURCE.fullmatch(item) or type(count) is not int or count < 1
                for item, count in quest["materials"].items()
            ):
                raise ValueError(f"{cid}: invalid journal details for {qid}")
            if "summon" in quest and (not RESOURCE.fullmatch(quest["summon"]) or
                    any(not chapter.get("materialSources", {}).get(item, "").strip() for item in quest["materials"])):
                raise ValueError(f"{qid}: summon ingredients require sources")
            for material in quest["materials"]:
                check_item_stage(material, earned_stage[prev], qid, "material")
            emit("advancement", "evidence/" + qid, {
                "criteria": {"task": evidence(quest["goal"])}, "rewards": {"function": f"{NS}:check"}})
            reward = quest["reward"]
            xp, item, count = reward.get("experience", 0), reward.get("item"), reward.get("count", 0)
            if (reward.keys() - {"experience", "item", "count"} or type(xp) is not int or xp < 0
                    or (not xp and not item) or type(count) is not int or (item is None and count != 0)):
                raise ValueError(f"{qid}: invalid journal reward")
            grant = {"experience": xp} if xp else {}
            if qid in next_age:
                age = next_age[qid]
                ceremony = "age_up/" + age["id"]
                emit("function", ceremony, [
                    "title @s times 8 45 12",
                    "title @s subtitle " + json.dumps({"text": age["quests"][0]["title"], "color": "yellow"}),
                    "title @s title " + json.dumps({"text": age["title"], "color": "gold"}),
                    "playsound minecraft:block.bell.use master @s ~ ~ ~ 0.65 1",
                ])
                grant["function"] = f"{NS}:{ceremony}"
            if item is not None:
                if not RESOURCE.fullmatch(item) or not 1 <= count <= 64:
                    raise ValueError(f"{qid}: invalid item reward or count")
                check_item_stage(item, earned_stage[qid], qid, "reward")
                table = "rewards/" + qid
                emit("loot_table", table, {"type": "minecraft:advancement_reward", "pools": [{
                    "rolls": 1, "entries": [{"type": "minecraft:item", "name": item,
                        "modifier": {"type": "minecraft:set_count", "count": count}}]}]})
                grant["loot"] = [f"{NS}:{table}"]
            emit("advancement", qid, {"parent": f"{NS}:{parents[0]}", "criteria": {"complete": {"trigger": "minecraft:impossible"}},
                 "display": {"icon": {"id": quest["icon"]}, "title": quest["title"], "description": quest["description"],
                             "frame": "goal" if quest is quests[-1] else "task", "announce_to_chat": False},
                 "rewards": grant})
            condition = selector({**dict.fromkeys(parents, True), "evidence/" + qid: True, qid: False})
            checks.append(f"execute if entity {condition} run advancement grant @s only {NS}:{qid}")
            prev = qid
        if track == "main":
            previous_main = prev

        title = chapter["title"] + (" (optional)" if track == "side" else "")
        actions.append(button(title, "run_command", f"trigger ah_journal set {number}"))
        dispatch.append(f"execute if score @s ah_journal matches {number} run function {NS}:show/{cid}")
        choose = []
        branched = any("after" in q for q in quests)
        for stage in range(-1 if requires else 0, (1 << len(quests)) if branched else len(quests) + 1):
            path = f"chapter/{cid}/" + ("locked" if stage == -1 else str(stage))
            if stage == -1:
                states = {requires: False}
                name = next(q["title"] for c in chapters for q in c["quests"] if q["id"] == requires)
                body = [message(f"Opens after «{name}».", "gold")]
            elif branched:
                states = {requires or ROOT: True, **{q["id"]: bool(stage & (1 << i)) for i,q in enumerate(quests)}}
                body = [message(f"{stage.bit_count()} of {len(quests)} complete", "green")]
                for i,q in enumerate(quests):
                    parents = q.get("after", [quests[i-1]["id"] if i else (requires or ROOT)]) or [requires or ROOT]
                    if states[q["id"]]:
                        body.append(message("✓ " + q["title"], "green"))
                    elif all(states[parent] for parent in parents):
                        body.extend([message("→ " + q["title"], "gold"), message(q["description"])])
                        if chapter.get("materialSources") and q["materials"].keys() <= chapter["materialSources"].keys():
                            for item, count in q["materials"].items():
                                body.append({"type": "minecraft:item", "item": {"id": item, "count": count},
                                             "description": {"contents": chapter["materialSources"][item], "width": 270}})
                    else:
                        body.append(message("· " + q["title"], "gray"))
            else:
                states = {requires or ROOT: True}
                if stage:
                    states[quests[stage-1]["id"]] = True
                if stage < len(quests):
                    states[quests[stage]["id"]] = False
                body = [message(f"{stage} of {len(quests)} complete", "green")]
            for i, q in enumerate([] if branched and stage >= 0 else quests):
                if i < stage:
                    body.append(message("✓ " + q["title"], "green"))
                elif i == stage:
                    body.extend([message("→ " + q["title"], "gold"), message(q["story"], "gray"), message(q["description"])])
                else:
                    body.append(message("· " + q["title"], "gray"))
            emit("dialog", path, {"type": "minecraft:notice", "title": title, "pause": False, "body": body,
                                  "action": button("All epochs", "show_dialog", f"{NS}:journal")})
            choose.append(f"execute if entity {selector(states)} run dialog show @s {NS}:{path}")
        emit("function", "show/" + cid, choose)
    if not previous_main:
        raise ValueError("Expected at least one main technology epoch")
    main_quests = [q["id"] for c in chapters if c["track"] == "main" for q in c["quests"]]
    if list(gates) != [q for q in main_quests if q in gates]:
        raise ValueError("Recipe gates must name main quests in progression order")
    seen = set()
    checks.append("scoreboard players set @s ah_stage 0")
    for rank, (quest, items) in enumerate(gates.items(), 1):
        for item in items:
            if item in seen or not GATED_OUTPUT.fullmatch(item):
                raise ValueError(f"Invalid or repeated gated output: {item}")
            seen.add(item)
        checks.append(f"execute if entity {selector({quest: True})} run scoreboard players set @s ah_stage {rank}")
    checks.append("scoreboard players operation #workshop ah_stage > @s ah_stage")
    emit("function", "check", checks)
    emit("function", "open", dispatch + ["scoreboard players set @s ah_journal 0"])
    # Keep existing numeric trigger targets. The screen, dialog and playtest share
    # a reading order: the main chain, then workshops in the order they unlock.
    order = sorted(range(len(chapters)), key=lambda i: (
        chapters[i]["track"] == "side", earned_stage[chapters[i]["quests"][0]["id"]]))
    data["afterhours_journal.json"] = json.dumps({"chapters": [chapters[i] for i in order]}).encode()
    emit("dialog", "journal", {"type": "minecraft:multi_action", "title": "AfterHours Epochs",
         "external_title": "Epoch journal", "pause": False, "after_action": "close", "columns": 2,
         "body": [message("Choose an epoch to see your progress. Optional chapters can be played independently once open.")],
         "actions": [actions[i] for i in order]})
    return data


def compile_structures(source, chapters):
    scenes = json.loads((source / "structures.json").read_text(encoding="utf-8"))
    used = {q["structure"] for c in chapters for q in c["quests"] if "structure" in q}
    if used != set(scenes) | {"reactor_shell", "reactor_room"}:
        raise ValueError("Journal structure links and blueprints disagree")
    plans = {}
    language = {
        "key.afterhours_epochs.journal": "Open epoch journal",
        "afterhours.menu.note.0": "Open the epoch journal with %s to see what your workshop can make next.",
        "afterhours.menu.note.1": "Keep your worn pick. The next head fits the same handle.",
        "afterhours.menu.note.2": "A sheet of paper will take a rubbing from a witness stone once you have seen its memory.",
        "afterhours.menu.note.3": "A bowl in the cooking pot’s container slot catches the first serving.",
    }
    for name, scene in scenes.items():
        plan_id = "afterhours_" + name
        key = "blueprint.alaindustrial." + plan_id
        language[key + ".title"] = scene["title"]
        steps, placed, subjects = [], {}, []
        for i, step in enumerate(scene["steps"], 1):
            language[f"{key}.step{i}.title"] = step["title"]
            language[f"{key}.step{i}.text"] = step["text"]
            for part in step["place"]:
                x, y, z = part["at"]
                item = part.get("item")
                identifier = item or part["block"]
                if not RESOURCE.fullmatch(identifier):
                    raise ValueError(f"{name}: invalid model {identifier}")
                if identifier not in subjects:
                    subjects.append(identifier)
                # Some multipart blocks only expose their geometry as a 3D item model.
                placed[x, y, z] = dict(blockId="minecraft:air" if item else identifier, x=x, y=y, z=z,
                                       props=part.get("state", {}), lateProps={}, contents=[item] if item else [])
            blocks = list(placed.values())
            focus = list(placed).index((x, y, z))
            steps.append(dict(blocks=blocks, highlight=focus, position=focus, flows=[], verdict="NONE", items=[]))
        plans[name] = dict(id=plan_id, subjects=subjects, steps=steps)
    return {"afterhours_structures.json": json.dumps({"plans": plans}).encode(),
            "assets/afterhours_epochs/lang/en_us.json": json.dumps(language).encode()}


def build_epochs(source):
    gates = json.loads((source / "gates.json").read_text(encoding="utf-8"))
    chapters = json.loads((source / "chapters.json").read_text(encoding="utf-8"))
    entries = compile_journal(chapters, gates)
    entries.update(compile_structures(source, chapters))
    for folder in ("workshop", "sprites/workshop"):
        for asset in (source / "assets" / NS / "textures/gui" / folder).glob("*.png"):
            name = asset.relative_to(source).as_posix()
            entries[name] = asset.read_bytes()
            if folder == "sprites/workshop":
                scaling = {"type": "nine_slice", "width": 20, "height": 20, "border": 1}
                entries[name + ".mcmeta"] = json.dumps({"gui": {"scaling": scaling}}).encode()
            else:
                entries[name + ".mcmeta"] = b'{"texture":{"blur":true,"clamp":true}}'
    for asset in (source / "assets" / NS / "textures/gui/workshop/loops").glob("*.zip"):
        entries[asset.relative_to(source).as_posix()] = asset.read_bytes()
    for chapter in chapters:
        for variant in ("", "locked/"):
            name = f"assets/{NS}/textures/gui/sprites/chapters/{variant}{chapter['id']}.png"
            entries[name] = (source / name).read_bytes()
    for name in ("fabric.mod.json", "afterhours_epochs.mixins.json", "gates.json"):
        entries[name] = (source / name).read_bytes().replace(b"\r\n", b"\n")
    entries.update(compile_runtime(source))
    output = io.BytesIO()
    with ZipFile(output, "w") as archive:
        for name, content in sorted(entries.items()):
            info = ZipInfo(name)
            info.create_system = 3
            info.external_attr = 0o100644 << 16
            archive.writestr(info, content)
    return output.getvalue()
