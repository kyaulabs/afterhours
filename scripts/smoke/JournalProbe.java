import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** Drive the real registered key, tab and node widgets, then the server-triggered journal. */
class JournalProbe {
    private static final String[][] STRUCTURES = {
            {"Age of Automation", "Buffer a fluid line", "switchboard"},
            {"Age of Automation", "Build an ore smelter", "smelter"},
            {"Industrial Age", "Raise a distillation column", "column"},
            {"Atomic Age", "Fit the reactor controls", "reactor_room"},
            {"Village kitchen (optional)", "Serve the noon pot", "soup_stove"},
            {"Signal workshop (optional)", "Trace a lamp pulse", "pulse"},
            {"Echoes (optional)", "Put the plate to work", "dispatch_bench"},
            {"Suit workshop (optional)", "Set the Hex Workbench", "hex_workbench"},
            {"Freight yard (optional)", "Sign for a live delivery", "power_siding"},
            {"Freight yard (optional)", "Count the copper home", "goods_shed"},
            {"Infinitum forge (optional)", "Bridge the gap", "gap_rail"},
            {"Infinitum forge (optional)", "Teach the workshop", "phase_factory"}
    };
    private int structure, angle, mapWait;
    private boolean mapSeen, mapWelcomeSeen;
    private JsonArray chapters;
    private int visited, baitPreview;
    private int lastTabX = -1;
    private boolean closed, inspected, captured, reopened, capturedFinalPage;

    boolean visit(Minecraft game) {
        var screen = game.gui.screen();
        if (!mapSeen) {
            if (screen instanceof journeymap.client.ui.fullscreen.Fullscreen) {
                screen.onClose();
                mapSeen = true;
                System.out.println("AFTERHOURS_JOURNEYMAP_OK");
                return false;
            }
            if (!mapWelcomeSeen && screen instanceof journeymap.client.ui.dialog.about.AboutScreen) {
                click(screen, net.minecraft.network.chat.Component.translatable("jm.common.close").getString());
                mapWelcomeSeen = true;
                mapWait = 0;
                return false;
            }
            if (mapWait == 0 && screen != null) return false;
            if (++mapWait > 15) throw new IllegalStateException("M did not open JourneyMap: " + screen);
            if (mapWait == 1) {
                var map = Arrays.stream(game.options.keyMappings)
                        .filter(k -> k.getName().equals("key.journeymap.map_toggle_alt")).findFirst().orElseThrow();
                if (!map.saveString().equals("key.keyboard.m"))
                    throw new IllegalStateException("Fullscreen map key: " + map.saveString());
                KeyMapping.click(InputConstants.getKey("key.keyboard.m"));
            }
            return false;
        }
        if (chapters == null) {
            if (screen != null) return false;
            var trades=jeresources.registry.VillagerRegistry.getInstance().getVillagers();
            if(trades.size()<14) throw new IllegalStateException("Missing JER professions or wandering trades: "+trades.size());
            System.out.println("AFTERHOURS_JER_TRADES_OK "+trades.size()+" entries");
            var key = Arrays.stream(game.options.keyMappings)
                    .filter(k -> k.getName().equals("key.afterhours_epochs.journal")).findFirst().orElseThrow();
            if (!key.saveString().equals("key.keyboard.j")) throw new IllegalStateException("Journal key conflict or missing J");
            long bindings = Arrays.stream(game.options.keyMappings).filter(k -> k.saveString().equals(key.saveString())).count();
            if (bindings != 1) throw new IllegalStateException("J has " + bindings + " active bindings");
            if (!redstone.multimeter.client.Keybinds.TOGGLE_METER.saveString().equals("key.keyboard.z")
                    || !redstone.multimeter.client.Keybinds.PAUSE_TIMELINE.saveString().equals("key.keyboard.pause")
                    || !redstone.multimeter.client.Keybinds.OPEN_MULTIMETER_SCREEN.saveString().equals("key.keyboard.f7"))
                throw new IllegalStateException("Incorrect multimeter hotkeys");
            try (var in = new InputStreamReader(getClass().getResourceAsStream("/afterhours_journal.json"), StandardCharsets.UTF_8)) {
                chapters = JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("chapters");
            } catch (java.io.IOException e) { throw new IllegalStateException(e); }
            KeyMapping.click(InputConstants.getKey("key.keyboard.j"));
            return false;
        }
        if (screen instanceof dev.alaindustrial.client.blueprint.BlueprintScreen preview) {
            String scene = STRUCTURES[structure][2];
            if (angle == 0) {
                capture(game, "3d-" + scene);
                var button = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
                var start = new MouseButtonEvent(screen.width / 2.0, screen.height / 3.0, button);
                var drag = new MouseButtonEvent(start.x() + 90, start.y() + 13, button);
                screen.mouseClicked(start, false);
                if (!screen.mouseDragged(drag, 90, 13)) throw new IllegalStateException("Cannot orbit " + scene);
                screen.mouseReleased(drag);
                angle++;
            } else {
                capture(game, "3d-" + scene + "-turned");
                preview.onClose();
                if (!game.gui.screen().getNarrationMessage().getString().contains(STRUCTURES[structure][1]))
                    throw new IllegalStateException("3D viewer lost its journal quest");
                structure++;
                angle = 0;
            }
            return false;
        }
        if (screen == null || !screen.getTitle().getString().equals("Epoch journal")) return false;
        if (!closed && visited > 0 && structure == 0 && baitPreview == 0) {
            String prior = chapters.get(visited - 1).getAsJsonObject().get("id").getAsString();
            if (prior.equals("pneumatics")) capture(game, "end-smelter");
            if (java.util.Set.of("wood", "iron", "charcoal", "signal_work", "automation", "industry", "atomic",
                    "pantry", "village_kitchen", "freight", "echoes", "hexcraft", "starfield", "infinitum", "end_game").contains(prior))
                capture(game, prior);
        }
        if (visited < chapters.size()) {
            var c = chapters.get(visited++).getAsJsonObject();
            String title = c.get("title").getAsString();
            if (visited == 1 && !screen.getNarrationMessage().getString().contains("Wood Age"))
                throw new IllegalStateException("Fresh journal opened on the wrong tab");
            if (visited == 1 && chapters.size() > 9 && (button(screen, "<").orElseThrow().active
                    || !button(screen, ">").orElseThrow().active))
                throw new IllegalStateException("Incorrect arrows on the first journal page");
            String tab = title + (c.get("track").getAsString().equals("side") ? " (optional)" : "");
            if (button(screen, tab).isEmpty()) {
                if (!button(screen, ">").orElseThrow().active)
                    throw new IllegalStateException("The next chapter is not to the right: " + title);
                click(screen, ">");
                lastTabX = -1;
            }
            int x = button(screen, tab).orElseThrow().getX();
            if (x <= lastTabX) throw new IllegalStateException("Chapter order moved backwards at " + title);
            lastTabX = x;
            click(screen, tab);
            checkTabRow(screen);
            if (visited == chapters.size() && button(screen, ">").filter(b -> b.active).isPresent())
                throw new IllegalStateException("The last chapter is not on the last page");
            for (var entry : c.getAsJsonArray("quests")) {
                var quest = entry.getAsJsonObject();
                click(screen, quest.get("title").getAsString());
                var items = net.minecraft.core.registries.BuiltInRegistries.ITEM;
                items.getOptional(net.minecraft.resources.Identifier.parse(quest.get("icon").getAsString())).orElseThrow();
                for (String material : quest.getAsJsonObject("materials").keySet())
                    items.getOptional(net.minecraft.resources.Identifier.parse(material)).orElseThrow();
                String story = quest.get("story").getAsString();
                // The journal has two 224-pixel lines above the material and reward labels.
                if (screen.getFont().split(net.minecraft.network.chat.Component.literal(story), 224).size() > 2)
                    throw new IllegalStateException("Flavor text overlaps the materials row: " + story);
                String detail = screen.getNarrationMessage().getString();
                for (String part : new String[]{title, story, quest.get("description").getAsString(),
                        java.util.Set.of("bench","recover_gear").contains(quest.get("id").getAsString()) ? "Available" : "Locked"}) {
                    if (!detail.contains(part)) throw new IllegalStateException("Missing " + part + " in " + detail);
                }
                if (quest.has("summon")) {
                    var hunt = Arrays.stream(net.kyaulabs.hexagens.VoidHunt.values()).filter(h ->
                            items.getKey(h.summonItem).toString().equals(quest.get("summon").getAsString())).findFirst().orElseThrow();
                    var materials = quest.getAsJsonObject("materials");
                    if (hunt.ingredients().size() != materials.size()) throw new IllegalStateException("Recipe size for " + hunt);
                    hunt.ingredients().forEach((item, count) -> {
                        String id = items.getKey(item).toString();
                        String source = c.getAsJsonObject("materialSources").get(id).getAsString();
                        if (materials.get(id).getAsInt() != count || !detail.contains(source))
                            throw new IllegalStateException("Incorrect journal recipe or missing source for " + id);
                    });
                }
                var reward = quest.getAsJsonObject("reward");
                String grant = detail.substring(detail.lastIndexOf(". Earns "));
                if (reward.has("item")) {
                    var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
                            net.minecraft.resources.Identifier.parse(reward.get("item").getAsString())).orElseThrow();
                    String amount = reward.get("count").getAsInt() + " × " + item.getDefaultInstance().getHoverName().getString();
                    if (!grant.contains(amount)) throw new IllegalStateException("Incorrect item reward " + grant);
                }
                if (reward.has("experience") != grant.contains("experience points"))
                    throw new IllegalStateException("Incorrect XP reward " + grant);
                if (quest.has("structure")) {
                    click(screen, "View in 3D");
                    var preview = (dev.alaindustrial.client.blueprint.BlueprintScreen)game.gui.screen();
                    var plan = preview.blueprint();
                    for (var step : plan.steps()) for (var part : step.blocks()) {
                        var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                                .getOptional(net.minecraft.resources.Identifier.parse(part.blockId())).orElseThrow();
                        // Ala's demonstration of an invalid reactor wall deliberately substitutes ordinary glass.
                        if (plan.id().startsWith("afterhours_")) part.props().forEach((key, value) -> {
                            var prop = block.getStateDefinition().getProperty(key);
                            if (prop == null || prop.getValue(value).isEmpty()) throw new IllegalStateException(part.toString());
                        });
                        for (String item : part.contents()) items.getOptional(net.minecraft.resources.Identifier.parse(item)).orElseThrow();
                    }
                    if (net.minecraft.network.chat.Component.translatable(plan.titleKey()).getString().equals(plan.titleKey()))
                        throw new IllegalStateException("Untranslated 3D guide " + plan.id());
                    preview.onClose();
                }
            }
            click(screen, switch (c.get("id").getAsString()) {
                case "wood" -> "Back for your gear (optional)";
                case "pneumatics" -> "Fire an End stone smelter (optional)";
                default -> c.getAsJsonArray("quests").get(0).getAsJsonObject().get("title").getAsString();
            });
        } else if (baitPreview == 0) {
            openChapter(screen, "End Game");
            click(screen, "Draw up Evercoil");
            var window = game.getWindow();
            int x = (screen.width - 252) / 2 + 130, y = (screen.height - 140) / 2 + 121;
            game.mouseHandler.onMove(window.handle(), x * window.getScreenWidth() / (double)screen.width,
                    y * window.getScreenHeight() / (double)screen.height, 0, 0);
            baitPreview++;
        } else if (baitPreview == 1) {
            capture(game, "seam-bait-source");
            baitPreview++;
        } else if (structure < STRUCTURES.length) {
            openChapter(screen, STRUCTURES[structure][0]);
            click(screen, STRUCTURES[structure][1]);
            click(screen, "View in 3D");
            var preview = (dev.alaindustrial.client.blueprint.BlueprintScreen)game.gui.screen();
            preview.holdStill(preview.blueprint().steps().size() - 1);
        } else if (!closed) {
            openChapter(screen, "Echoes (optional)");
            click(screen, "Grind the witness lens");
            click(screen, "Build a transposer");
            if (button(screen, "Pneumatic Age").isEmpty()
                    || !screen.getNarrationMessage().getString().contains("Pneumatic Age. Build a transposer"))
                throw new IllegalStateException("The prerequisite did not reveal its tab on another page");
            click(screen, "Line an alloy furnace");
            click(screen, "Stamp an iron gear");
            if (!screen.getNarrationMessage().getString().contains("Machine Age. Stamp an iron gear"))
                throw new IllegalStateException("The prerequisite did not open its quest in the Machine Age");
            screen.keyPressed(new KeyEvent(InputConstants.KEY_J, 0, 0));
            if (game.gui.screen() != null) throw new IllegalStateException("J did not close the journal");
            closed = true;
        } else if (reopened) {
            if (!capturedFinalPage) {
                String detail = screen.getNarrationMessage().getString();
                if (!detail.contains("Age of the Void") || !detail.contains("Build the Bedrock Borer") || !detail.contains("Available"))
                    throw new IllegalStateException("J did not open the next available project");
                capture(game, "starfield-unlocked");
                openChapter(screen, "Atomic Age");
                click(screen, "Fit the reactor controls");
                capture(game, "atomic-complete");
                openChapter(screen, "Wood Age");
                capturedFinalPage = true;
                return false;
            }
            capture(game, "wood-complete");
            screen.onClose();
            return true;
        } else {
            String detail = screen.getNarrationMessage().getString();
            if (!detail.contains("Pneumatic Age") || !detail.contains("Complete"))
                throw new IllegalStateException("Command did not open the completed Pneumatic Age");
            if (!inspected) {
                if (!detail.contains("Build a transposer")) throw new IllegalStateException("Incorrect completed node");
                click(screen, "Cast a batch of brass");
                inspected = true;
            } else if (!captured) {
                capture(game, "pneumatics");
                captured = true;
            } else {
                screen.onClose();
                reopened = true;
                KeyMapping.click(InputConstants.getKey("key.keyboard.j"));
            }
        }
        return false;
    }

    private void capture(Minecraft game, String chapter) {
        Screenshot.grab(game.gameDirectory, "journal-" + chapter + ".png", game.gameRenderer.mainRenderTarget(), 1,
                result -> System.out.println("Journal screenshot " + chapter + " " + result.getString()));
    }

    private java.util.Optional<Button> button(Screen screen, String label) {
        return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.getMessage().getString().equals(label)).findFirst();
    }

    private void openChapter(Screen screen, String label) {
        String reading = screen.getNarrationMessage().getString();
        for (String arrow : new String[]{">", "<"}) {
            int turns = 0;
            while (button(screen, label).isEmpty() && button(screen, arrow).filter(b -> b.active).isPresent()) {
                if (++turns > chapters.size()) throw new IllegalStateException("Journal pages loop at " + label);
                click(screen, arrow);
                if (!reading.equals(screen.getNarrationMessage().getString()))
                    throw new IllegalStateException("Paging away changed the open quest");
            }
        }
        click(screen, label);
    }

    private void checkTabRow(Screen screen) {
        var previous = button(screen, "<");
        var next = button(screen, ">");
        if (previous.isPresent() != (chapters.size() > 9) || next.isPresent() != previous.isPresent())
            throw new IllegalStateException("Journal arrows do not match the chapter count");
        int y = -1;
        for (var entry : chapters) {
            var c = entry.getAsJsonObject();
            var tab = button(screen, c.get("title").getAsString()
                    + (c.get("track").getAsString().equals("side") ? " (optional)" : ""));
            if (tab.isEmpty()) continue;
            var widget = tab.get();
            if ((y >= 0 && widget.getY() != y) || widget.getBottom() > screen.height / 2)
                throw new IllegalStateException("Chapter tab outside the top row");
            if (previous.isPresent() && (previous.get().getRight() > widget.getX()
                    || next.orElseThrow().getX() < widget.getRight()))
                throw new IllegalStateException("Page arrow overlaps a chapter tab");
            y = widget.getY();
        }
        if (y < 0) throw new IllegalStateException("Empty journal page");
    }

    private void click(Screen screen, String label) {
        var widget = button(screen, label).orElseThrow(() -> new IllegalStateException("Missing journal control " + label));
        if (widget.getX() < 0 || widget.getY() < 0 || widget.getRight() > screen.width || widget.getBottom() > screen.height)
            throw new IllegalStateException("Journal control outside the viewport: " + label);
        var event = new MouseButtonEvent(widget.getX() + widget.getWidth() / 2.0, widget.getY() + widget.getHeight() / 2.0,
                new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        if (!screen.mouseClicked(event, false)) throw new IllegalStateException("Could not click " + label);
        screen.mouseReleased(event);
    }
}
