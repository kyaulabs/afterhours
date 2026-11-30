# AfterHours epochs

Press **J** in a world to open the journal at your first unfinished main age. Main ages run across the top. The charcoal tab sits below the window. Select a quest icon to read a line from the workshop and see what the quest uses. Hover over the node for instructions or an item for its name and quantity. Select the icon under **After** to jump to the prerequisite, even in another age.

Rewards arrive when you complete a quest. Your first bench gives you two sticks for the wooden pick. Fitting the copper head earns a copper helmet. Fitting the iron head earns an iron sword. The press frame gives you a piston for the metal press and five XP. The journal shows each item and its count. A bottle stands for experience points. Completed quests keep their original payout when you upgrade a world.

Press **J** again or **Esc** to close. To change the shortcut, find **Open epoch journal** under **Options → Controls → Key Binds → Gameplay**. Quick Actions and `/trigger ah_journal` also open the journal. The AfterHours tab in vanilla Advancements still shows the full dependency tree.

| Epoch | Workshop milestone |
| --- | --- |
| Wood | Craft a workbench and a wooden pick. Save the pick, even if it is worn. |
| Stone | Refit the pick with a stone head and build a furnace. |
| Copper | Collect a copper ingot and use three ingots to refit the stone pick. |
| Iron | Refit the copper pick with iron. Use copper to line a furnace or blast furnace and make a Tech Reborn iron furnace. |
| Electricity | Use the iron furnace in a solid-fuel generator. Craft a grinder and collect a batch of coal dust. |
| Machines | Build an Energized Power frame around a Tech Reborn frame. Fit an electronic circuit to the metal press, make a gear mold, and press two iron plates into an iron gear. |
| Pneumatics | Line a Blue Craft 3 alloy furnace with the pressed gear and a Tech Reborn iron furnace. Alloy copper and tin into brass, craft eight pneumatic tubes, and use one tube and another gear in a transposer. |

The charcoal-burning chapter opens after the Stone Age furnace. Every later main epoch is reachable with that side chapter still open. Magic and other future specializations belong on side branches.

Your inventory grid, crafting table, smithing table, and stonecutter check your completed quests. To craft an alloy furnace, for example, you must finish the Machine Age even if someone gives you all the ingredients. Furnaces, automatic crafters, and workshop machines use the furthest milestone anyone has earned in that world. Different recipes for the same output share its gate. JEI can show a pattern before you qualify to craft it. You can still use equipment you find or trade for.

Journal progress belongs to the individual player and survives reconnects. Craft objectives recognize the recipe used at a crafting table or in the inventory grid. The journal remembers qualifying actions performed out of order and credits them when their prerequisites are complete. Existing worlds keep their completed quests. Players who finished the first batch of coal dust can start the Machine Age when they next join.

## Author an epoch

Edit [chapters.json](../epochs/chapters.json). Chapters appear in file order. A main chapter’s `requires` names the last quest in the preceding main chapter. A side chapter may branch from any earlier quest. Each quest within a chapter follows the one above it. Keep chapter and quest IDs stable across releases because worlds save completion by ID.

For example, a later pack version could open Industrial Automation after the first transposer. This chapter template adds a rolling mill as its first objective.

```json
{
  "id": "automation",
  "title": "Industrial Automation",
  "track": "main",
  "requires": "transposer",
  "quests": [
    {
      "id": "rolling_mill",
      "title": "Build a rolling mill",
      "story": "The first strip curled like a pig's tail. It hangs over the forge.",
      "materials": { "techreborn:rolling_machine": 1 },
      "reward": { "experience": 5 },
      "description": "Use JEI to assemble a rolling machine and bring it to the workshop.",
      "icon": "techreborn:rolling_machine",
      "goal": { "obtain": "techreborn:rolling_machine" }
    }
  ]
}
```

For magic or another optional pursuit, set `track` to `side` and choose the workshop milestone that opens it. The build rejects any main epoch that depends on a side quest.

Write `story` like an item tooltip. A maker's mark, a villager's habit, or a mishap with a familiar block can give an item a past in a line or two. Let a detail turn up again in a later age. Put crafting instructions in the objective and item counts in `materials`. Show one working route when equivalent materials exist and explain alternatives in the objective. Set `reward` to an `item` and `count`, an `experience` amount, or both. The build checks item rewards against the same tier gates as recipes.

Use `craft` for a recipe ID, `craft_any` for a list of equivalent recipe IDs, and `obtain` for an item ID. For a machine output, write the objective to match what can be measured. The first grinder quest checks that the player crafted the machine. The coal-dust quest checks that they obtained its product.

Put recipe replacements in `pack/overrides/datapacks/afterhours_workshop/data/<upstream namespace>/recipe/` under the original recipe path. Check bulk and alternate recipes for the same output. The iron furnace has two upstream crafting recipes, so AfterHours replaces both. The generator then consumes that furnace, keeping the earlier workshop useful.

List unlocked outputs in `epochs/gates.json` under the main quest that earns them. The three tech mods open their full catalogs after the first transposer. Earlier entries unlock individual items. For example, grinding coal opens the Energized Power frame, coal engine, and mold maker. The gear mold is available there, and the rod mold opens after the transposer. When extending the main questline past that point, assign the new tier’s machines and processing outputs to their intended milestones.

Check how each new machine selects a recipe. Blue Craft 3’s alloy furnace uses Minecraft’s recipe manager. Tech Reborn’s grinder checks its output slots through Reborn Core. The Energized Power mold maker accepts a recipe ID from its menu. Test each route with the ingredients loaded before and after its milestone.

Run `python scripts/build.py --verify-downloads`. The build compiles the journal and advancements into a first-party Fabric mod. Global Packs loads the shared workshop datapack above the original machine recipes in each world. To exercise the pack in a disposable Prism world, run `python scripts/smoke_prism.py "<Prism instances>/26.3" --download-missing --size 3440x1440`. Missing published files are hash-checked and cached under `dist/`.
