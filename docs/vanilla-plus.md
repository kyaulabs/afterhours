# Vanilla++ baseline

Terralith supplies the Overworld biomes. Tectonic 3.0.32 shapes the terrain with its built-in Terralith support. Dungeons and Taverns keeps its stock spacing, and Echoes ruins can appear in matching Terralith habitats. Look for farms in open highlands and waterside workshops in river valleys and marshes.

Incendium expands the Nether. In the End, Nullscape shapes the outer islands and BetterEnd adds biomes, plants, ores and workshops. New AfterHours singleplayer worlds preselect **BetterX** so both mods generate together. The dragon fight and the return portal stay enabled. **J** opens the epoch journal and **apostrophe** opens WorldWeaver’s story journal. The AfterHours Void beyond bedrock has its own islands, ore and wildlife.

Start a fresh world to see the full terrain preset from spawn. Explored chunks keep their saved terrain. Back up an existing world before exploring farther under the new generators.

## Graphics and sound

The reference machine has a Ryzen 7 3700X, 64 GiB of RAM and an RTX 5070 with 12 GiB of VRAM driving a 3440 × 1440 display. In Prism, set Java 25 to 2048 MiB minimum and 8192 MiB maximum memory with `-XX:+UseZGC`. The pack sets a 50 FPS cap with VSync off. Minecraft renders the nearest 12 chunks at full detail and simulates 8. Distant Horizons draws the landscape beyond them.

| Mods | AfterHours setting |
| --- | --- |
| Iris, Sodium, Sodium Extra | The tested renderer uses Iris 1.11.7, Sodium 0.9.2 and Sodium Extra 0.9.5. Sodium 0.9.3 and 0.9.4-beta.2 declare a conflict with this Iris build. |
| Complementary Unbound and Euphoria Patches | On first launch, Euphoria Patches 1.11.3 builds the shader from Unbound r5.10.1. Iris selects the patched pack on Ultra, with 224-block shadows and entity shadows enabled. Reimagined and Photon are available in the shader menu. |
| Distant Horizons | Version 3.3.4 draws terrain out to 128 chunks. It generates the surface of unexplored terrain and fills in trees and other details as Minecraft loads those chunks. Three workers run at a 0.67 duty cycle. The pack disables the mod’s updater because Distant Horizons 3.4.0 declares a conflict with Iris 1.11.7. |
| C2ME, Lithium | Both use their default worker scheduling and optimizations. The Distant Horizons worker limit is set separately. |
| ImmediatelyFast, Entity Culling | ImmediatelyFast batches client rendering work. Entity Culling skips entities and block entities hidden behind solid blocks. Both use their client defaults. |
| Particle Rain | Budget 900 particles with a 1.25 storm multiplier. The mod handles rain and snow particles and defers tinting to the shader. |
| AmbientSounds, CreativeCore | Keep the built-in ambience engine and CreativeCore defaults. Start ambient audio at 65% and the weather channel at 55% to leave room for nearby mobs and blocks. |

At native 3440 × 1440, the 128-chunk horizon delivered about the same frame times as 64 chunks in the test village. Each run started from a copy of the same village and terrain cache. The camera warmed up for one minute, then made two 30-second turns in clear daylight with the frame cap lifted.

| Ultra preset | Average FPS | 1% low FPS | 99th-percentile frame time |
| --- | ---: | ---: | ---: |
| Distant Horizons off | 70.2 | 53.9 | 17.9 ms |
| 64 chunks | 53.6 | 41.4 | 23.1 ms |
| 96 chunks | 52.2 | 39.3 | 24.3 ms |
| **128 chunks** | **53.4** | **41.4** | **22.9 ms** |

The 50 FPS cap leaves a little headroom in this village. Frames can still dip into the low 40s, and generating distant terrain while exploring adds work. A separate first-load run at the stock 256-chunk horizon, with 16 full-detail chunks and eight workers, averaged 46.7 FPS with a 34.4 FPS 1% low.

## Survival, camera, and interface

| Mods | AfterHours setting |
| --- | --- |
| Dungeons and Taverns | Enable the bundled structures and loot. Judge spacing in newly generated chunks. |
| First-person Model, Not Enough Animations, 3D Skin Layers | Use the first-person body with dynamic positioning, stock animations, and fast skin rendering. The default skin detail cutoff is 14 blocks. |
| Entity Model Features, Entity Texture Features | Keep the pinned resource-pack compatibility defaults. The baseline uses vanilla entity assets. |
| Unbound Third Person, Third Person Nametags | The Survival camera starts four blocks back, keeps the front view in the camera cycle, and leaves combat lock-on off. Nametags use the mod’s defaults. |
| Jade | Show block and entity information at 85% scale. Hide duplicate mod-name lines in item tooltips. |
| JourneyMap | Press **M** to open the fullscreen map. Backslash toggles the minimap. **J** opens the epoch journal and **Z** toggles a Redstone Multimeter meter. [6.0.11](https://modrinth.com/mod/journeymap/version/IDrgcxOq) |
| BetterF3 | Press **F3** to inspect the debug overlay. [20.0.0](https://modrinth.com/mod/betterf3/version/XB7u4eSf) |
| Just Enough Items, MezzConfig | Hover over an item and press **U** to see recipes that use it. The ingredient list shows up to six columns and hides unnecessary navigation. MezzConfig uses its default client profile. |
| Just Enough Resources | Open JEI to look up mob drops and chest loot. In singleplayer, its villager pages read the trade tables loaded by your world. Multiplayer trade listings depend on the registries supplied by the server. [Fabric build](https://modrinth.com/mod/just-enough-resources-jer/version/UVP2aDOK) |
| Immersive UI | Inventory items respond when you pick them up or move them between slots. Screen shake is off so the inventory stays still as you read. [Fabric build](https://modrinth.com/mod/immersive-ui/version/DSzQfCJh) |
| Universal Graves | From your first death with gear, a private grave holds your equipment and 75% of your XP points. The grave stays until emptied. Follow the compass in the dimension where you died, or type `/graves` for the location. At the grave, crouch and use it with an empty hand to put your gear back on. The decorative gravestone recipe opens after your stone pick. [Universal Graves 3.13.0](https://modrinth.com/mod/universal-graves/version/r9hY06vQ) |
| Neruina | Neruina suspends ticking objects that throw errors and alerts operators. Automatic killing is off, so an operator can inspect the object before deciding how to recover it. [Fabric build](https://modrinth.com/mod/neruina/version/R4j8DpFN) |
| Enchantment Descriptions, PrickleMC | Hold Shift to read descriptions. Prickle reads the supplied settings. |
| Mod Menu | Exclude libraries and child modules from the displayed count and hide the update badge. |
| Fabric API, Placeholder API | Use the versions pinned in the manifest. Their dependent mods supply the player-facing behavior. |
| AppleSkin, Cloth Config API | Hold food on the hotbar to preview the hunger and saturation it restores. Cloth Config makes AppleSkin’s settings available in Mod Menu. Install AppleSkin on the server for accurate saturation in multiplayer. [AppleSkin 3.0.10](https://modrinth.com/mod/appleskin/version/PHjDtQay) · [Cloth Config 26.3.161](https://modrinth.com/mod/cloth-config/version/x10ElkQ0) |
| Mouse Tweaks | Drag stacks through the crafting grid or scroll to transfer items between a chest and inventory. [2.31](https://modrinth.com/mod/mouse-tweaks/version/LeMuMhLv) |
| Shulker Box Tooltip | Hold Shift over a shulker box in your inventory to preview its contents. [5.4.3](https://modrinth.com/mod/shulkerboxtooltip/version/60krd8u8) |
| Continuity | Select the bundled connected-texture resource pack to join the edges of adjacent glass blocks. [3.0.1](https://modrinth.com/mod/continuity/version/Jt2sCWTQ) |
| Chat Heads | See the sender’s player head beside each multiplayer chat message. [1.3.3](https://modrinth.com/mod/chat-heads/version/9O2ZSOkh) |

## Suggested addition

Presence Footsteps is the remaining candidate. Compare walking on timber, grass, and stone in clear weather and rain to hear how its footsteps mix with AmbientSounds and Particle Rain. [Fabric 1.14.1 for Minecraft 26.3](https://modrinth.com/mod/presence-footsteps/version/PV68dcBA)
