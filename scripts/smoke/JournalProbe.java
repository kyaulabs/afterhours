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
    private JsonArray chapters;
    private int visited;
    private boolean closed, inspected, captured;

    boolean visit(Minecraft game) {
        var screen = game.gui.screen();
        if (chapters == null) {
            if (screen != null) return false;
            var key = Arrays.stream(game.options.keyMappings)
                    .filter(k -> k.getName().equals("key.afterhours_epochs.journal")).findFirst().orElseThrow();
            if (!key.saveString().equals("key.keyboard.j")) throw new IllegalStateException("Journal key conflict or missing J");
            long bindings = Arrays.stream(game.options.keyMappings).filter(k -> k.saveString().equals(key.saveString())).count();
            if (bindings != 1) throw new IllegalStateException("J has " + bindings + " active bindings");
            try (var in = new InputStreamReader(getClass().getResourceAsStream("/afterhours_journal.json"), StandardCharsets.UTF_8)) {
                chapters = JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("chapters");
            } catch (java.io.IOException e) { throw new IllegalStateException(e); }
            KeyMapping.click(InputConstants.getKey("key.keyboard.j"));
            return false;
        }
        if (screen == null || !screen.getTitle().getString().equals("Epoch journal")) return false;
        if (!closed && visited > 0) {
            String prior = chapters.get(visited - 1).getAsJsonObject().get("id").getAsString();
            if (prior.equals("wood") || prior.equals("iron") || prior.equals("charcoal")) capture(game, prior);
        }
        if (visited < chapters.size()) {
            var c = chapters.get(visited++).getAsJsonObject();
            String title = c.get("title").getAsString();
            if (visited == 1 && !screen.getNarrationMessage().getString().contains("Wood Age"))
                throw new IllegalStateException("Fresh journal opened on the wrong tab");
            click(screen, title + (c.get("track").getAsString().equals("side") ? " (optional)" : ""));
            for (var entry : c.getAsJsonArray("quests")) {
                var quest = entry.getAsJsonObject();
                click(screen, quest.get("title").getAsString());
                String story = quest.get("story").getAsString();
                // The journal has two 224-pixel lines above the material and reward labels.
                if (screen.getFont().split(net.minecraft.network.chat.Component.literal(story), 224).size() > 2)
                    throw new IllegalStateException("Flavor text overlaps the materials row: " + story);
                String detail = screen.getNarrationMessage().getString();
                for (String part : new String[]{title, story, quest.get("description").getAsString(),
                        quest.get("id").getAsString().equals("bench") ? "Available" : "Locked"}) {
                    if (!detail.contains(part)) throw new IllegalStateException("Missing " + part + " in " + detail);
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
            }
            click(screen, c.getAsJsonArray("quests").get(0).getAsJsonObject().get("title").getAsString());
        } else if (!closed) {
            click(screen, "Line an alloy furnace");
            click(screen, "Stamp an iron gear");
            if (!screen.getNarrationMessage().getString().contains("Machine Age. Stamp an iron gear"))
                throw new IllegalStateException("The prerequisite did not open its quest in the Machine Age");
            screen.keyPressed(new KeyEvent(InputConstants.KEY_J, 0, 0));
            if (game.gui.screen() != null) throw new IllegalStateException("J did not close the journal");
            closed = true;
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
                return true;
            }
        }
        return false;
    }

    private void capture(Minecraft game, String chapter) {
        Screenshot.grab(game.gameDirectory, "journal-" + chapter + ".png", game.gameRenderer.mainRenderTarget(), 1,
                result -> System.out.println("Journal screenshot " + chapter + " " + result.getString()));
    }

    private void click(Screen screen, String label) {
        var widget = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.getMessage().getString().equals(label)).findFirst().orElseThrow();
        var event = new MouseButtonEvent(widget.getX() + widget.getWidth() / 2.0, widget.getY() + widget.getHeight() / 2.0,
                new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        if (!screen.mouseClicked(event, false)) throw new IllegalStateException("Could not click " + label);
        screen.mouseReleased(event);
    }
}
