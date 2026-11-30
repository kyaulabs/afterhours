# AfterHours epochs

Open **Epoch journal** in Minecraft’s Quick Actions menu or type `/trigger ah_journal`. Select an age to see your completed tasks, the next objective, and the requirement for a locked chapter. The AfterHours tab on the Advancements screen shows the full dependency tree. Each completed task awards five experience points once per player.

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
      "description": "Use JEI to assemble a rolling machine and bring it to the workshop.",
      "icon": "techreborn:rolling_machine",
      "goal": { "obtain": "techreborn:rolling_machine" }
    }
  ]
}
```

For magic or another optional pursuit, set `track` to `side` and choose the workshop milestone that opens it. The build rejects any main epoch that depends on a side quest.

Use `craft` for a recipe ID, `craft_any` for a list of equivalent recipe IDs, and `obtain` for an item ID. For a machine output, write the objective to match what can be measured. The first grinder quest checks that the player crafted the machine. The coal-dust quest checks that they obtained its product.

Put recipe replacements in `pack/overrides/datapacks/afterhours_workshop/data/<upstream namespace>/recipe/` under the original recipe path. Check bulk and alternate recipes for the same output. The iron furnace has two upstream crafting recipes, so AfterHours replaces both. The generator then consumes that furnace, keeping the earlier workshop useful.

List unlocked outputs in `epochs/gates.json` under the main quest that earns them. The three tech mods open their full catalogs after the first transposer. Earlier entries unlock individual items. For example, grinding coal opens the Energized Power frame, coal engine, and mold maker. The gear mold is available there, and the rod mold opens after the transposer. When extending the main questline past that point, assign the new tier’s machines and processing outputs to their intended milestones.

Check how each new machine selects a recipe. Blue Craft 3’s alloy furnace uses Minecraft’s recipe manager. Tech Reborn’s grinder checks its output slots through Reborn Core. The Energized Power mold maker accepts a recipe ID from its menu. Test each route with the ingredients loaded before and after its milestone.

Run `python scripts/build.py --verify-downloads`. The build compiles the journal and advancements into a first-party Fabric mod. Global Packs loads the shared workshop datapack above the original machine recipes in each world. To exercise the pack in a disposable Prism world, run `python scripts/smoke_prism.py "<Prism instances>/26.3" --download-missing --size 3440x1440`. Missing published files are hash-checked and cached under `dist/`.
