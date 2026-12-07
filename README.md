<p><img src="epochs/assets/afterhours_epochs/textures/gui/workshop/wordmark.png" width="322" alt="AfterHours" /></p>

[https://kyaulabs.com/](https://kyaulabs.com/)

[![Contributor Covenant](https://img.shields.io/badge/contributor%20covenant-2.1-4baaaa.svg?logo=open-source-initiative&logoColor=4baaaa)](CODE_OF_CONDUCT.md) &nbsp; [![Conventional Commits](https://img.shields.io/badge/conventional%20commits-1.0.0-fe5196?style=flat&logo=conventionalcommits)](https://www.conventionalcommits.org/en/v1.0.0/) &nbsp; [![GitHub](https://img.shields.io/github/license/kyaulabs/afterhours?logo=creativecommons)](LICENSE) &nbsp; [![Gitleaks](https://img.shields.io/badge/protected%20by-gitleaks-blue?logo=git&logoColor=seagreen&color=seagreen)](https://github.com/zricethezav/gitleaks)<br>
[![Semantic Versioning](https://img.shields.io/github/v/release/kyaulabs/afterhours?include_prereleases&logo=semver&sort=semver)](https://semver.org) &nbsp; [![Discord](https://img.shields.io/discord/88713030895943680?logo=discord&color=blue&logoColor=white)](https://discord.gg/DSvUNYm)

## About

AfterHours is a Fabric modpack for Minecraft Java 26.3. Keep your wooden pick. You'll refit it with stone, copper, and iron before the village workshop can run on a generator. A Tech Reborn circuit and an Energized Power gear drive a Blue Craft timer you can watch with Redstone Multimeter. A transposer becomes part of your first XNet controller. Later ages put those networks to work growing Deep Resonance crystals, refining oil, and building Ala Industrial reactor controls. Press **J** to see what earns the next age. [Epochs and workshop recipes](docs/epochs.md)

The village grows alongside the workshop. Fit a Storage Drawers pantry, cut cabbage on a Farmer’s Delight board, and serve soup from a copper-lined pot. Once the switchboard is running, Copper Rails can carry a battery wagon to an outlying machine or bring copper back to an XNet-fed warehouse. The journal has optional quests for all three builds.

**Echoes** opens after the transposer. Take a witness lens to 25 forgotten places, from an onion kitchen to a switchback siding and a listening gallery. Crouch and use the lens for field notes and biome clues. At a ruin, hold right-click for three seconds to see what happened there. Take a paper rubbing for your wall, or repair the ore lift and bring its dispatch circuit home. Witness all 25 and a final bearing appears in your notes. [Echoes field guide](docs/epochs.md#finding-echoes)

## Play

If you die carrying gear, your grave keeps it and 75% of your XP points. Follow the compass you receive on respawn, or use `/graves` for the location. Take an item from your grave, or crouch and use it with an empty hand to recover your kit. Your first recovery earns four torches. Your wooden pick unlocks Stone Age even if you never die.

**Hexagens** opens a suit workshop after the switchboard. Place one Hex Workbench kit with a clear space to your right. Turn before placing to orient it north, east, south, or west. Either end lets you make a Hex, fit it to equipped armor, or take it back out. All four armor pieces and starter Hexes use Overworld materials. Hold **V** to toggle installed Hexes. Use a powered rack or stand on a charging station to recharge the armor you’re wearing.

After fitting the reactor controls, take a Bedrock Borer, survey sight, crossing rig and diamond pick to the bottom of the Overworld. Each Borer opens one permanent passage. Beyond it, Infinity Ore unlocks advanced Hexes, including flight for the Arc Mantle.

Bring a crystal back to the grinder and alloy its dust with tungstensteel. Forge **Echoes of the Infinite**, a blade you can energize with **Y**, or string **Arc of the Infinite**, an electrified composite bow. Combine the four harvesting tools into a double-ended **Phase Cutter** and hold **Y** to select its working edge. An Infinity Battery keeps your suit charged underground. [Infinitum forge](docs/epochs.md#infinitum-forge)

In The Void, hunt Old Flint, the Rift Hart, and Evercoil for the parts that call the Void Wyrm. Build its Heart into a Wyrmheart Crucible and supply 8.64 billion E to grow one block of Infinity Ore. For freight between islands, fit an Infinitum chassis under a wagon and send it through a pair of powered Gap Rails. [Void workshop and rail guide](docs/epochs.md#gap-rail)

1. On the GitHub Releases page, open the AfterHours prerelease you want and download `AfterHours-<version>.mrpack` under **Assets**. The adjacent `.sha256` file contains its checksum. [AfterHours releases](https://github.com/kyaulabs/afterhours/releases)
2. In Prism Launcher, choose **Add Instance → Import** and select the downloaded file. Prism asks whether you trust the mods bundled in the archive. AfterHours builds its own quest journal (`afterhours-epochs.jar`), Echoes (`afterhours-relics.jar`) and Hexagens (`afterhours-hexagens.jar`). The bundled files depend on the pack version. For an archive from the AfterHours repository, confirm the prompt to install them.
3. Use **Launch** with Java 25 while online the first time. Prism needs to resolve Minecraft’s runtime libraries, including LWJGL. Starting a fresh import with **Launch Offline** can fail before the title screen.
4. Press **J** to open the epoch journal. Pick an age tab, then a quest icon to see its materials, prerequisite, and reward. For machine placement, choose **View in 3D** to rotate the build and step through its assembly. In any version, **Quick Actions → Epoch journal** or `/trigger ah_journal` opens the journal. Each player keeps their own progress. **M** opens JourneyMap’s fullscreen map.

On first launch, Euphoria Patches builds the shader pack from Complementary Unbound. Iris selects **Ultra**. The pack draws 12 chunks at full detail, simulates 8, and uses Distant Horizons for terrain out to 128 chunks. The starting cap is 50 FPS. On the reference PC, set Prism to 2048 MiB minimum and 8192 MiB maximum memory with `-XX:+UseZGC`. Prism stores these Java settings separately from the pack archive. [Pack settings and village benchmark](docs/vanilla-plus.md#graphics-and-sound)

## Build

Run `python scripts/build.py --verify-downloads` with Python 3.11 or newer and a Java 25 JDK on `PATH` or in `JAVA_HOME`. The importable pack and its SHA-256 checksum appear in `dist/`. The manifest pins Minecraft, Fabric Loader, and each upstream download. Client settings live in `pack/client-overrides/`.

Pull requests build and check the Prism import. To publish, merge a `release/X.Y.Z` PR into `main`. For example, merging `release/0.2.0` with manifest version `0.2.0-alpha.1` tags the merge commit as `v0.2.0-alpha.1` and publishes the import and checksum as a GitHub prerelease. The bot then opens a PR from `main` back into `develop` and merges it after maintainer approval and a successful build. [Development and release instructions](CONTRIBUTING.md)

## Attribution

KYAU Labs maintains the pack and created the AfterHours artwork. The repository license covers the pack's original files. Each mod and shader retains its upstream license.
