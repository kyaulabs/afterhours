package net.kyaulabs.afterhours;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.scores.ScoreHolder;

public final class EpochGates {
    private static final Map<String, Integer> ITEMS = new HashMap<>();
    private static final Map<String, Integer> NAMESPACES = new HashMap<>();
    private static final ScoreHolder WORKSHOP = ScoreHolder.forNameOnly("#workshop");
    private static final Identifier PRESS = Identifier.parse("energizedpower:metal_press");
    private static final Identifier ALLOY = Identifier.parse("redcraft:alloying");

    static {
        var stream = Objects.requireNonNull(EpochGates.class.getResourceAsStream("/gates.json"));
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            int rank = 0;
            for (var checkpoint : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
                rank++;
                for (var element : checkpoint.getValue().getAsJsonArray()) {
                    String id = element.getAsString();
                    if (id.endsWith(":*")) NAMESPACES.put(id.substring(0, id.length() - 2), rank);
                    else ITEMS.put(id, rank);
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read AfterHours recipe gates", e);
        }
    }

    private static boolean allowed(ServerLevel level, ScoreHolder owner, ItemStack stack) {
        var id = stack.getItem().builtInRegistryHolder().key().identifier();
        int required = ITEMS.getOrDefault(id.toString(), NAMESPACES.getOrDefault(id.getNamespace(), 0));
        return required == 0 || rank(level, owner) >= required;
    }

    private static int rank(ServerLevel level, ScoreHolder owner) {
        var board = level.getScoreboard();
        var stage = board.getObjective("ah_stage");
        var score = stage == null ? null : board.getPlayerScoreInfo(owner, stage);
        return score == null ? 0 : score.value();
    }

    public static int workshopRank(ServerLevel level) {
        return rank(level, WORKSHOP);
    }

    public static boolean workshopAllows(ServerLevel level, ItemStack output) {
        return allowed(level, WORKSHOP, output);
    }

    public static ItemStack personalResult(Player player, ItemStack result) {
        return player.level() instanceof ServerLevel level && !allowed(level, player, result)
                ? ItemStack.EMPTY : result;
    }

    public static <I extends RecipeInput> boolean available(Recipe<I> recipe, I input, Level level) {
        if (!(level instanceof ServerLevel server)) return true;
        RecipeType<?> type = recipe.getType();
        if (type != RecipeType.CRAFTING && type != RecipeType.SMELTING && type != RecipeType.BLASTING
                && type != RecipeType.SMOKING && type != RecipeType.CAMPFIRE_COOKING
                && type != RecipeType.STONECUTTING && type != RecipeType.SMITHING) {
            var id = BuiltInRegistries.RECIPE_TYPE.getKey(type);
            if (!PRESS.equals(id) && !ALLOY.equals(id) && !id.getNamespace().equals("alaindustrial")
                    && !id.getNamespace().equals("bclib") && !id.getNamespace().equals("betterend")) return true;
        }
        return workshopAllows(server, recipe.assemble(input));
    }

    private EpochGates() {}
}
