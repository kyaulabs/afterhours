package net.kyaulabs.afterhours.client;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

record JournalBook(List<Chapter> chapters) {
    record Chapter(String id, String title, String track, String requires, Map<String, String> materialSources, List<Quest> quests) {
        String source(String item) { return materialSources == null ? null : materialSources.get(item); }
    }
    record Quest(String id, String title, String description, String story, String icon, String summon, Map<String, Integer> materials,
                 Reward reward, String structure, List<String> after, boolean optional) {}
    record Reward(String item, int count, int experience) {}

    static final JournalBook BOOK = load();
    private static final Map<String, ItemStack> ICONS = new HashMap<>();

    private static JournalBook load() {
        var stream = Objects.requireNonNull(JournalBook.class.getResourceAsStream("/afterhours_journal.json"));
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, JournalBook.class);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the epoch journal", e);
        }
    }

    static ItemStack item(String id) {
        return ICONS.computeIfAbsent(id, name -> {
            var stack = new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.parse(name))
                    .orElseThrow(() -> new IllegalStateException("Unknown journal icon " + name)));
            // Journal previews are local. The grave compass normally gets its model in a Polymer packet.
            if (name.equals("universal_graves:grave_compass"))
                stack.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("compass"));
            return stack;
        });
    }
}
