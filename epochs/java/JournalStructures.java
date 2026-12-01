package net.kyaulabs.afterhours.client;

import com.google.gson.Gson;
import dev.alaindustrial.client.blueprint.BlueprintDef;
import dev.alaindustrial.client.blueprint.BlueprintScreen;
import dev.alaindustrial.client.blueprint.ReactorBlueprints;
import dev.alaindustrial.client.blueprint.ReactorBuildBlueprints;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import net.minecraft.client.gui.screens.Screen;

record JournalStructures(Map<String, BlueprintDef> plans) {
    private static final JournalStructures BOOK = load();

    private static JournalStructures load() {
        var resource = Objects.requireNonNull(JournalStructures.class.getResourceAsStream("/afterhours_structures.json"));
        try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, JournalStructures.class);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read workshop structures", e);
        }
    }

    static Screen open(String id, Screen parent) {
        var plan = switch (id) {
            case "reactor_shell" -> ReactorBuildBlueprints.REACTOR_SHELL;
            case "reactor_room" -> ReactorBlueprints.REACTOR_ROOM;
            default -> Objects.requireNonNull(BOOK.plans().get(id), id);
        };
        return new BlueprintScreen(plan, parent);
    }
}
