package net.kyaulabs.hexagens;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;

/** Samples are a recipe description. Only real crafting recipes or real machines produce items. */
public record PhasePattern(boolean processing, List<ItemStack> inputs, ItemStack output) {
    public static final Codec<PhasePattern> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("processing").forGetter(PhasePattern::processing),
            ItemStack.OPTIONAL_CODEC.listOf(9,9).fieldOf("inputs").forGetter(PhasePattern::inputs),
            ItemStack.CODEC.fieldOf("output").forGetter(PhasePattern::output)
    ).apply(i, PhasePattern::new));

    public PhasePattern {
        inputs = inputs.stream().map(ItemStack::copy).toList();
        output = output.copy();
    }

    @Override public boolean equals(Object other) {
        return other instanceof PhasePattern p && processing==p.processing
                && ItemStack.matches(output,p.output) && ItemStack.listMatches(inputs,p.inputs);
    }

    @Override public int hashCode() {
        int hash=Boolean.hashCode(processing);
        for(var stack:inputs) hash=31*hash+stackHash(stack);
        return 31*hash+stackHash(output);
    }
    private static int stackHash(ItemStack stack) {
        return stack.isEmpty()?0:31*ItemStack.hashItemAndComponents(stack)+stack.getCount();
    }

    static List<ItemStack> emptyGrid() {
        return new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
    }

    public static Optional<PhasePattern> encode(ServerLevel world, boolean processing, List<ItemStack> samples, ItemStack expected) {
        if (samples.size()!=9 || samples.stream().allMatch(ItemStack::isEmpty)) return Optional.empty();
        if (processing) return expected.isEmpty() ? Optional.empty() : Optional.of(new PhasePattern(true,samples,expected));
        var grid = samples.stream().map(s -> s.copyWithCount(1)).toList();
        var input = CraftingInput.of(3,3,grid);
        return world.recipeAccess().getRecipeFor(RecipeType.CRAFTING,input,world)
                .map(holder -> new PhasePattern(false,grid,holder.value().assemble(input)))
                .filter(pattern -> !pattern.output.isEmpty());
    }

    CraftingRecipe recipe(ServerLevel world) {
        var grid = CraftingInput.of(3,3,inputs);
        return world.recipeAccess().getRecipeFor(RecipeType.CRAFTING,grid,world).map(RecipeHolder::value)
                .filter(r -> ItemStack.matches(r.assemble(grid),output)).orElse(null);
    }

    Map<ItemVariant,Long> cost() {
        Map<ItemVariant,Long> cost = new LinkedHashMap<>();
        for (var stack : inputs) if (!stack.isEmpty()) cost.merge(ItemVariant.of(stack),(long)stack.getCount(),Long::sum);
        return cost;
    }

    ItemStack card() {
        var card = new ItemStack(PhaseHardware.PATTERN);
        card.set(PhaseHardware.DESIGN,this);
        card.set(DataComponents.ITEM_NAME,Component.translatable("item.hexagens.written_pattern", output.getHoverName()));
        return card;
    }
}
