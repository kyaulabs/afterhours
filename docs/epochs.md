# AfterHours epochs

Open **Epoch journal** in Minecraft’s Quick Actions menu or type `/trigger ah_journal`. Select an age to see your completed tasks, the next objective, and the requirement for a locked chapter. The AfterHours tab on the Advancements screen shows the full dependency tree. Each completed task awards five experience points once per player.

| Epoch | Workshop milestone |
| --- | --- |
| Wood | Craft a workbench and a wooden pick. Save the pick, even if it is worn. |
| Stone | Refit the pick with a stone head and build a furnace. |
| Copper | Collect a copper ingot and use three ingots to refit the stone pick. |
| Iron | Refit the copper pick with iron. Use copper to line a furnace or blast furnace and make a Tech Reborn iron furnace. |
| Electricity | Use the iron furnace in a solid-fuel generator. Craft a grinder and collect a batch of coal dust. |

The charcoal-burning chapter opens after the Stone Age furnace. Every later main epoch is reachable with that side chapter still open. Magic and other future specializations belong on side branches.

The crafting changes apply to the whole world. Looted or traded equipment still works. Journal progress belongs to the individual player and survives reconnects. Craft objectives recognize the actual recipe used at a crafting table or in the inventory grid. Carrying someone else’s pick does not count as crafting it. The journal remembers qualifying actions performed out of order and credits them when their prerequisites are complete. In an existing world, new objectives start tracking when the mod loads.

## Author an epoch

Edit [chapters.json](../epochs/chapters.json). Chapters appear in file order. A main chapter’s `requires` names the last quest in the preceding main chapter. A side chapter may branch from any earlier quest. Each quest within a chapter follows the one above it. Keep chapter and quest IDs stable across releases because worlds save completion by ID.

For example, a later pack version could open Industrial Automation when the player collects the first batch of coal dust. This chapter template adds a rolling mill as its first objective.

```json
{
  "id": "automation",
  "title": "Industrial Automation",
  "track": "main",
  "requires": "first_batch",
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

Run `python scripts/build.py --verify-downloads`. The build compiles the journal and advancements into a first-party Fabric mod. Global Packs loads the shared workshop datapack above the original machine recipes in each world. To exercise the pack in a disposable Prism world, run `python scripts/smoke_prism.py "<Prism instances>/26.3" --download-missing --size 3440x1440`. Missing published files are hash-checked and cached under `dist/`.
