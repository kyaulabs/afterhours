import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

/** Exercise the real recipe manager, per-player quest criteria, and journal in a disposable world. */
class EpochProbe {
    private final MinecraftServer server;
    private final ServerPlayer player;
    private BlockPos grinderPos;

    EpochProbe(MinecraftServer server) {
        this.server = server;
        this.player = server.getPlayerList().getPlayers().getFirst();
    }

    private boolean done(String quest) {
        var entry = server.getAdvancements().get(Identifier.parse("afterhours_epochs:" + quest));
        if (entry == null) throw new IllegalStateException("Missing quest " + quest);
        return player.getAdvancements().getOrStartProgress(entry).isDone();
    }

    private void expect(String quest, boolean value) {
        if (done(quest) != value) throw new IllegalStateException("Unexpected quest state: " + quest);
    }

    private ItemStack stack(String name) {
        if (name.isEmpty()) return ItemStack.EMPTY;
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.parse(name)).orElseThrow());
    }

    private void grid(String expected, int width, String... slots) {
        List<ItemStack> items = new ArrayList<>();
        for (String slot : slots) items.add(stack(slot));
        var input = CraftingInput.of(width, items.size() / width, items);
        var result = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, server.overworld());
        if (expected == null) {
            if (result.isPresent()) throw new IllegalStateException("Obsolete recipe still matches: " + result.get().id());
            return;
        }
        var recipe = result.orElseThrow(() -> new IllegalStateException("No recipe for " + expected));
        if (!recipe.id().identifier().equals(Identifier.parse(expected)))
            throw new IllegalStateException("Expected " + expected + ", got " + recipe.id());
        player.triggerRecipeCrafted(recipe, items);
    }

    public void run() {
        String tr = "techreborn:", recipes = tr + "crafting_table/";
        String plank = "oak_planks", cobble = "cobblestone", iron = "iron_ingot", copper = "copper_ingot";
        String battery = tr + "red_cell_battery", frame = tr + "basic_machine_frame";
        expect("journal", true);
        grid(null, 3, cobble,cobble,cobble, "", "stick","", "", "stick","");
        grid(null, 3, iron,iron,iron, iron,"",iron, iron,iron,iron);
        grid(null, 3, battery,frame,"furnace");
        grid("minecraft:furnace", 3, cobble,cobble,cobble,cobble,"",cobble,cobble,cobble,cobble);
        expect("kiln", false);
        grid("minecraft:crafting_table", 2, plank,plank,plank,plank);
        grid("minecraft:wooden_pickaxe", 3, plank,plank,plank,"","stick","","","stick","");
        grid("minecraft:stone_pickaxe", 3, cobble,cobble,cobble, "", "wooden_pickaxe","");
        expect("kiln", true);
        expect("charcoal", false);
        collect(copper);
        grid("minecraft:copper_pickaxe", 3, copper,copper,copper, "", "stone_pickaxe","");
        grid("minecraft:iron_pickaxe", 3, iron,iron,iron, "", "copper_pickaxe","");
        grid(recipes + "iron_furnace_from_furnace_and_iron_ingot", 3, "",iron,"",iron,copper,iron,iron,"furnace",iron);
        grid(recipes + "iron_furnace_from_iron_ingot", 2, "blast_furnace",copper);
        grid(recipes + "solid_fuel_generator_from_basic_machine_frame_and_furnace_and_red_cell_battery", 3,
             battery, frame, tr+"iron_furnace");
        grid(recipes + "grinder_from_basic_machine_frame_and_cobblestone_and_electronic_circuit_and_flint", 3,
             "flint","flint","flint",cobble,frame,cobble,"",tr+"electronic_circuit","");
        expect("first_batch", false);
        var level = server.overworld();
        var generatorPos = player.blockPosition().offset(2, 1, 0);
        grinderPos = generatorPos.east();
        level.setBlockAndUpdate(generatorPos, BuiltInRegistries.BLOCK.getOptional(
            Identifier.parse(tr + "solid_fuel_generator")).orElseThrow().defaultBlockState());
        level.setBlockAndUpdate(grinderPos, BuiltInRegistries.BLOCK.getOptional(
            Identifier.parse(tr + "grinder")).orElseThrow().defaultBlockState());
        ((Container)level.getBlockEntity(generatorPos)).setItem(0, stack("coal"));
        ((Container)level.getBlockEntity(grinderPos)).setItem(0, stack("coal"));
    }

    void collectWorkshopOutput() {
        var grinder = (Container)server.overworld().getBlockEntity(grinderPos);
        var output = grinder.removeItem(1, 1);
        if (output.isEmpty() || output.getItem() != stack("techreborn:coal_dust").getItem()) {
            throw new IllegalStateException("The fueled workshop produced no coal dust");
        }
        player.getInventory().add(output);
        player.inventoryMenu.broadcastChanges();
        expect("first_batch", true);
        expect("charcoal", false);
        collect("charcoal");
        expect("charcoal", true);
        System.out.println("AFTERHOURS_EPOCHS_OK");
        // Same unprivileged command as the Wood Age button in Quick Actions.
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "trigger ah_journal set 2");
    }

    private void collect(String id) {
        var item = stack(id);
        player.getInventory().add(item.copy());
        player.inventoryMenu.broadcastChanges();
    }
}
