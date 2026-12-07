import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.crafting.RecipeManager;
import org.betterx.bclib.recipes.AlloyingRecipe;
import org.betterx.bclib.recipes.AlloyingRecipeInput;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.betterx.bclib.recipes.AlloyingRecipe;
import org.betterx.bclib.recipes.AlloyingRecipeInput;
import redstone.multimeter.common.DimPos;
import redstone.multimeter.common.meter.MeterProperties;
import redstone.multimeter.interfaces.mixin.IServerLevel;

/** Exercise the real recipe manager, per-player quest criteria, and journal in a disposable world. */
class EpochProbe {
    private final RecipeManager.CachedCheck<AlloyingRecipeInput, AlloyingRecipe> endSmelter =
            RecipeManager.createCheck(AlloyingRecipe.TYPE);

    private void checkTerminite(boolean unlocked) {
        var input = new AlloyingRecipeInput(stack("iron_ingot"), stack("betterend:ender_dust"));
        var alloy = endSmelter.getRecipeFor(input, server.overworld());
        if (alloy.isPresent() != unlocked || (unlocked && !alloy.orElseThrow().value().assemble(input)
                .is(stack("betterend:terminite_ingot").getItem())))
            throw new IllegalStateException("Incorrect End stone smelter recipe, unlocked=" + unlocked);
    }

    private final MinecraftServer server;
    private final ServerPlayer player;
    final VillageProbe village;
    final EchoProbe echoes;
    private BlockPos grinderPos;
    private Slot pressOutput;
    private BlockPos kilnPos;
    private BlockPos moldMaker;
    private BlockPos timerPos;
    private volatile List<BlockPos> meterTargets = List.of();
    private int meterWait;
    private boolean finished;
    private final RecipeManager.CachedCheck<AlloyingRecipeInput, AlloyingRecipe> endSmelter =
            RecipeManager.createCheck(AlloyingRecipe.TYPE);
    private static final String EP = "energizedpower:", BC = "redcraft:";
    private static final String[] END_SMELTER = {"betterend:thallasium_ingot", "end_stone_bricks", "betterend:thallasium_ingot",
            "furnace", BC + "alloy_furnace", "furnace", "betterend:thallasium_ingot", "end_stone_bricks", "betterend:thallasium_ingot"};
    private static final String[] DEPLOYER = {"cobblestone","chest","cobblestone",
            "cobblestone","piston","cobblestone","cobblestone","redstone","cobblestone"};
    private static final String[] FRAME = {"copper_ingot","techreborn:coal_dust","copper_ingot",
            "techreborn:coal_dust","techreborn:basic_machine_frame","techreborn:coal_dust",
            "copper_ingot","techreborn:coal_dust","copper_ingot"};
    private static final String[] TIMER = {BC+"stone_wafer","techreborn:electronic_circuit",BC+"stone_wafer",
            BC+"stone_anode",BC+"stone_pointer",BC+"stone_anode",BC+"stone_wafer",EP+"iron_gear",BC+"stone_wafer"};

    EpochProbe(MinecraftServer server) {
        this.server = server;
        this.player = server.getPlayerList().getPlayers().getFirst();
        this.village = new VillageProbe(server.overworld(), player, this);
        this.echoes = new EchoProbe(this, server.overworld(), player);
    }

    private boolean done(String quest) {
        var entry = server.getAdvancements().get(Identifier.parse("afterhours_epochs:" + quest));
        if (entry == null) throw new IllegalStateException("Missing quest " + quest);
        return player.getAdvancements().getOrStartProgress(entry).isDone();
    }

    void expect(String quest, boolean value) {
        if (done(quest) != value) throw new IllegalStateException("Unexpected quest state: " + quest);
    }

    private void checkTerminite(boolean unlocked) {
        var input = new AlloyingRecipeInput(stack("iron_ingot"), stack("betterend:ender_dust"));
        var alloy = endSmelter.getRecipeFor(input, server.overworld());
        if (alloy.isPresent() != unlocked || (unlocked && !alloy.orElseThrow().value().assemble(input)
                .is(stack("betterend:terminite_ingot").getItem()))) {
            throw new IllegalStateException("Unexpected terminite recipe availability: unlocked=" + unlocked);
        }
    }

    ItemStack stack(String name) {
        if (name.isEmpty()) return ItemStack.EMPTY;
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.parse(name))
                .orElseThrow(() -> new IllegalStateException("Missing item " + name)));
    }

    void grid(String expected, int width, String... slots) {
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
        village.checkEarlyGates();
        grid(null, 3, END_SMELTER);
        if (crafterHas(END_SMELTER)) throw new IllegalStateException("Crafter bypassed the End stone smelter gate");
        checkTerminite(false);
        echoes.locked();
        try (var gates = getClass().getResourceAsStream("/gates.json");
             var reader = new java.io.InputStreamReader(gates, java.nio.charset.StandardCharsets.UTF_8)) {
            for (var group : com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
                for (var entry : group.getValue().getAsJsonArray()) {
                    var id = entry.getAsString();
                    if (!id.endsWith(":*")) stack(id);
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Could not read installed workshop gates", e);
        }
        grid(null, 3, cobble,cobble,cobble, "", "stick","", "", "stick","");
        grid(null, 3, iron,iron,iron, iron,"",iron, iron,iron,iron);
        grid(null, 3, battery,frame,"furnace");
        grid(null, 3, cobble,cobble,cobble,cobble,"",cobble,cobble,cobble,cobble);
        grid(null, 3, FRAME);
        if (crafterHas(FRAME)) throw new IllegalStateException("Crafter skipped the Electrical Age");
        expect("kiln", false);
        int startingXp = player.totalExperience;
        int sticks = owned("stick");
        grid("minecraft:crafting_table", 2, plank,plank,plank,plank);
        if (owned("stick") != sticks + 2 || player.totalExperience != startingXp)
            throw new IllegalStateException("Workbench paid " + (owned("stick") - sticks)
                    + " sticks and " + (player.totalExperience - startingXp) + " XP");
        grid("minecraft:crafting_table", 2, plank,plank,plank,plank);
        if (owned("stick") != sticks + 2) throw new IllegalStateException("Repeated item reward");
        grid("minecraft:wooden_pickaxe", 3, plank,plank,plank,"","stick","","","stick","");
        if (player.totalExperience != startingXp + 5) throw new IllegalStateException("Missing XP-only reward");
        expect("recover_gear", false);
        String[] marker = {"stone_bricks","stone_bricks","stone_bricks","stone_bricks","oak_sign","stone_bricks"};
        grid(null, 3, marker);
        grid("minecraft:stone_pickaxe", 3, cobble,cobble,cobble, "", "wooden_pickaxe","");
        expect("stone_pick", true);
        expect("recover_gear", false);
        grid("universal_graves:gravestone", 3, marker);
        int torches = owned("torch");
        grid("minecraft:chest", 3, plank,plank,plank,plank,"",plank,plank,plank,plank);
        expect("recover_gear", false);
        if (owned("torch") != torches) throw new IllegalStateException("A chest awarded recovery torches");
        grid("minecraft:furnace", 3, cobble,cobble,cobble,cobble,"",cobble,cobble,cobble,cobble);
        expect("kiln", true);
        expect("charcoal", false);
        collect(copper);
        grid("minecraft:copper_pickaxe", 3, copper,copper,copper, "", "stone_pickaxe","");
        grid("minecraft:iron_pickaxe", 3, iron,iron,iron, "", "copper_pickaxe","");
        grid(VillageProbe.CAN+"item_trash_can",3,VillageProbe.ITEM_BIN);
        grid(null,3,VillageProbe.ENERGY_BIN);
        if (owned("copper_helmet") != 1 || owned("iron_sword") != 1)
            throw new IllegalStateException("Missing equipment rewards");
        int beforeFurnace = player.totalExperience;
        grid(recipes + "iron_furnace_from_furnace_and_iron_ingot", 3, "",iron,"",iron,copper,iron,iron,"furnace",iron);
        grid(recipes + "iron_furnace_from_iron_ingot", 2, "blast_furnace",copper);
        if (owned("redstone") != 2 || player.totalExperience != beforeFurnace + 5)
            throw new IllegalStateException("Wrong or repeated mixed furnace reward");
        village.cook(player.blockPosition().atY(server.overworld().getMaxY() - 20));
        grid(recipes + "solid_fuel_generator_from_basic_machine_frame_and_furnace_and_red_cell_battery", 3,
             battery, frame, tr+"iron_furnace");
        grid(VillageProbe.CAN+"energy_trash_can",3,VillageProbe.ENERGY_BIN);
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
        checkGrinderOutput(false);
        checkReturningPlayer();
        if (!crafterHas(FRAME)) throw new IllegalStateException("Crafter retained a locked recipe after unlock");
        checkPersonalGrid();
        grid(null, 3, "copper_ingot","iron_ingot","copper_ingot","iron_ingot",EP+"silicon_block","iron_ingot",
                "copper_ingot","iron_ingot","copper_ingot");
        grid(EP+"crafting/basic_machine_frame", 3, FRAME);
        String plate = EP+"iron_plate";
        grid(EP+"crafting/coal_engine", 3, plate,EP+"silicon",plate,EP+"copper_plate",EP+"basic_machine_frame",
                EP+"copper_plate",plate,"furnace",plate);
        grid(EP+"crafting/press_mold_maker", 3, "bricks","bricks","bricks","bricks","iron_shovel","bricks",
                "smooth_stone","smooth_stone","smooth_stone");
        grid(null, 3, "bricks",EP+"iron_gear","bricks","bricks","techreborn:iron_furnace","bricks",
                "bricks","copper_ingot","bricks");
        grid(EP+"crafting/metal_press", 3, plate,"piston",plate,"iron_ingot",EP+"basic_machine_frame","iron_ingot",
                plate,"techreborn:electronic_circuit",plate);
        expect("metal_press", true);
        var engine = grinderPos.east(3);
        var press = engine.east();
        moldMaker = grinderPos.south();
        place(EP+"press_mold_maker", moldMaker);
        var moldSlots = machineSlots(moldMaker);
        moldSlots.get(0).set(new ItemStack(stack("clay_ball").getItem(), 9));
        makeMold("raw_rod_press_mold");
        if (!moldSlots.get(1).getItem().isEmpty() || moldSlots.get(0).getItem().getCount() != 9)
            throw new IllegalStateException("Locked mold consumed clay or produced a result");
        makeMold("raw_gear_press_mold");
        if (!moldSlots.get(1).getItem().is(stack(EP+"raw_gear_press_mold").getItem()))
            throw new IllegalStateException("Gear mold unavailable in the Machine Age");
        var rawMold = new net.minecraft.world.item.crafting.SingleRecipeInput(moldSlots.get(1).getItem());
        var fired = server.getRecipeManager().getRecipeFor(RecipeType.SMELTING, rawMold, server.overworld())
                .orElseThrow().value().assemble(rawMold);
        if (!fired.is(stack(EP+"gear_press_mold").getItem())) throw new IllegalStateException("Cannot fire gear mold");
        place(EP+"coal_engine", engine);
        place(EP+"metal_press", press);
        var engineSlots = machineSlots(engine);
        engineSlots.get(0).set(new ItemStack(stack("coal").getItem(), 8));
        var pressSlots = machineSlots(press);
        pressSlots.get(0).set(new ItemStack(stack(plate).getItem(), 2));
        pressSlots.get(1).set(fired);
        pressOutput = pressSlots.get(2);
        System.out.println("AFTERHOURS_PRESS_STARTED");
    }

    private boolean crafterHas(String[] shape) {
        var input = CraftingInput.of(3, 3, java.util.Arrays.stream(shape).map(this::stack).toList());
        return CrafterBlock.getPotentialResults(server.overworld(), input).isPresent();
    }

    private void makeMold(String item) {
        var machine = server.overworld().getBlockEntity(moldMaker);
        try {
            var craft = machine.getClass().getMethod("craftItem", Identifier.class);
            craft.invoke(machine, Identifier.parse(EP+"press_mold_maker/"+item));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not operate the mold maker", e);
        }
    }

    private void checkReturningPlayer() {
        var board = server.getScoreboard();
        var stage = board.getObjective("ah_stage");
        var workshop = net.minecraft.world.scores.ScoreHolder.forNameOnly("#workshop");
        int earned = board.getPlayerScoreInfo(player, stage).value();
        // Alpha 1 saves contain the advancements, but neither of these scores.
        board.resetSinglePlayerScore(player, stage);
        board.resetSinglePlayerScore(workshop, stage);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "function afterhours_epochs:poll");
        if (board.getPlayerScoreInfo(player, stage).value() != earned
                || board.getPlayerScoreInfo(workshop, stage).value() != earned)
            throw new IllegalStateException("Returning player lost workshop access");
        if (owned("copper_helmet") != 1 || owned("iron_sword") != 1 || owned("flint") != 3)
            throw new IllegalStateException("Restoring progress repeated or lost a quest reward");
    }

    private void checkGrinderOutput(boolean unlocked) {
        var grinder = server.overworld().getBlockEntity(grinderPos);
        try {
            var crafter = grinder.getClass().getMethod("getRecipeCrafter").invoke(grinder);
            var canFit = crafter.getClass().getMethod("canFitOutput", ItemStack.class, int.class);
            boolean available = (boolean)canFit.invoke(crafter, stack("techreborn:charcoal_dust"), 1);
            if (available != unlocked) throw new IllegalStateException("Unexpected grinder output gate");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not check the grinder output slot", e);
        }
    }

    private void checkPersonalGrid() {
        var level = server.overworld();
        var board = level.getScoreboard();
        var rank = board.getOrCreatePlayerScore(player, board.getObjective("ah_stage"));
        int earned = rank.get();
        try {
            rank.set(0); // A second player in an already-unlocked workshop.
            var access = ContainerLevelAccess.create(level, player.blockPosition());
            var menu = new CraftingMenu(1, player.getInventory(), access);
            var smith = new net.minecraft.world.inventory.SmithingMenu(2, player.getInventory(), access);
            smith.getSlot(0).set(stack("netherite_upgrade_smithing_template"));
            smith.getSlot(1).set(stack("diamond_pickaxe"));
            smith.getSlot(2).set(stack("netherite_ingot"));
            smith.createResult();
            if (!smith.getSlot(3).getItem().isEmpty()) throw new IllegalStateException("Personal smithing bypass");
            var cutter = new net.minecraft.world.inventory.StonecutterMenu(3, player.getInventory(), access);
            cutter.getSlot(0).set(stack("stone"));
            cutter.clickMenuButton(player, 0);
            if (cutter.getSlot(1).getItem().isEmpty()) throw new IllegalStateException("Ordinary stonecutting is locked");
            for (int i = 0; i < 9; i++) menu.getInputGridSlots().get(i).set(stack(FRAME[i]));
            menu.slotsChanged(menu.getInputGridSlots().getFirst().container);
            if (!menu.getResultSlot().getItem().isEmpty()) throw new IllegalStateException("Personal epoch bypass");
            rank.set(earned);
            smith.createResult();
            if (!smith.getSlot(3).getItem().is(stack("netherite_pickaxe").getItem()))
                throw new IllegalStateException("Unlocked smithing produced no upgrade");
            menu.slotsChanged(menu.getInputGridSlots().getFirst().container);
            if (!menu.getResultSlot().getItem().is(stack(EP+"basic_machine_frame").getItem()))
                throw new IllegalStateException("Unlocked player could not craft the frame");
        } finally {
            rank.set(earned);
        }
    }

    void place(String id, BlockPos pos) {
        server.overworld().setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.getOptional(
                Identifier.parse(id)).orElseThrow().defaultBlockState());
    }

    List<Slot> machineSlots(BlockPos pos) {
        var level = server.overworld();
        var provider = level.getBlockState(pos).getMenuProvider(level, pos);
        var menu = provider.createMenu(1, player.getInventory(), player);
        return menu.slots.stream().filter(slot -> slot.container != player.getInventory()).toList();
    }

    void advanceWorkshop() {
        if (finished || pressOutput == null) return;
        if (timerPos != null) {
            if (server.overworld().isEmptyBlock(timerPos)) {
                var level = server.overworld();
                var group = ((IServerLevel)level).getMultimeter().getSubscription(player);
                if (group.getMeterAt(new DimPos(level, timerPos.north())) == null ||
                        group.getMeterAt(new DimPos(level, timerPos.south())) == null) {
                    if (++meterWait > 20) throw new IllegalStateException("Z did not register both lamp meters");
                    return;
                }
                placeItem(BC+"timer", timerPos);
                System.out.println("AFTERHOURS_TIMER_STARTED");
            }
            if (!done("lamp_trace")) return;
            if (owned("repeater") != 2) throw new IllegalStateException("Wrong lamp trace reward");
            System.out.println("AFTERHOURS_METER_OK");
            // Keep the factory in the player's loaded chunks, above terrain, structures and mobs.
            new IndustryProbe(server, this).run(kilnPos.atY(server.overworld().getMaxY() - 12));
            System.out.println("AFTERHOURS_EPOCHS_OK");
            finished = true;
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "trigger ah_journal set 9");
            return;
        }
        if (kilnPos == null) {
            if (pressOutput.getItem().isEmpty()) return;
            take(pressOutput, EP+"iron_gear");
            expect("pressed_gear", true);
            grid(null, 3, DEPLOYER);
            grid(null, 3, "bricks","bricks","bricks","bricks","","bricks","bricks","bricks","bricks");
            grid(BC+"alloy_furnace", 3, "bricks",EP+"iron_gear","bricks","bricks","techreborn:iron_furnace","bricks",
                    "bricks","copper_ingot","bricks");
            grid("betterend:end_stone_smelter", 3, END_SMELTER);
            expect("end_stone_smelter", true);
            checkTerminite(true);
            kilnPos = grinderPos.east(6);
            place(BC+"alloy_furnace", kilnPos);
            var slots = machineSlots(kilnPos);
            // The furnace has nine ingredient slots, then fuel and output.
            slots.get(0).set(new ItemStack(stack("copper_ingot").getItem(), 3));
            slots.get(1).set(stack("techreborn:tin_ingot"));
            slots.get(9).set(stack("coal"));
            var blockedKiln = kilnPos.south();
            place(BC+"alloy_furnace", blockedKiln);
            var blocked = machineSlots(blockedKiln);
            blocked.get(0).set(stack("stone"));
            blocked.get(9).set(stack("coal"));
            System.out.println("AFTERHOURS_ALLOY_STARTED");
            return;
        }
        var output = machineSlots(kilnPos).get(10);
        if (output.getItem().isEmpty()) return;
        take(output, BC+"brass_ingot");
        var blocked = machineSlots(kilnPos.south());
        if (!blocked.get(0).getItem().is(stack("stone").getItem()) || !blocked.get(10).getItem().isEmpty())
            throw new IllegalStateException("Alloy furnace made an early stone wafer");
        expect("brass_batch", true);
        expect("end_stone_smelter", false);
        grid("betterend:end_stone_smelter", 3, END_SMELTER);
        expect("end_stone_smelter", true);
        checkTerminite(true);
        grid(null, 3, TIMER);
        if (crafterHas(TIMER)) throw new IllegalStateException("Crafter made a timer before the transposer");
        grid(BC+"pneumatic_tube", 3, BC+"brass_ingot","glass",BC+"brass_ingot");
        grid(null, 3, "cobblestone","cobblestone","cobblestone","oak_planks","piston","oak_planks",
                "cobblestone","redstone","cobblestone");
        grid(BC+"transposer", 3, "cobblestone",BC+"pneumatic_tube","cobblestone","oak_planks","piston","oak_planks",
                "cobblestone",EP+"iron_gear","cobblestone");
        expect("transposer", true);
        checkGrinderOutput(true);
        grid(BC+"deployer", 3, DEPLOYER);
        var moldSlots = machineSlots(moldMaker);
        moldSlots.get(1).set(ItemStack.EMPTY);
        moldSlots.get(0).set(new ItemStack(stack("clay_ball").getItem(), 16));
        makeMold("raw_rod_press_mold");
        if (!moldSlots.get(1).getItem().is(stack(EP+"raw_rod_press_mold").getItem()))
            throw new IllegalStateException("Rod mold stayed locked after the transposer");
        expect("charcoal", false);
        collect("charcoal");
        expect("charcoal", true);
        grid(null, 3, BC+"stone_wafer",BC+"stone_wire",BC+"stone_wafer",BC+"stone_wire",BC+"stone_pointer",
                BC+"stone_wire",BC+"stone_anode",BC+"stone_cathode",BC+"stone_anode");
        if (!crafterHas(TIMER)) throw new IllegalStateException("Crafter retained a locked timer");
        grid(BC+"timer", 3, TIMER);
        expect("signal_timer", true);
        if (owned("redstone_lamp") != 1) throw new IllegalStateException("Missing lamp for signal workshop");
        startTimer();
    }

    private void startTimer() {
        var level = server.overworld();
        var multimeter = ((IServerLevel)level).getMultimeter();
        var group = multimeter.getSubscription(player);
        if (group == null) throw new IllegalStateException("Multimeter client never subscribed");
        if (multimeter.options.meter.allow_teleports) throw new IllegalStateException("Meter teleport enabled");
        timerPos = kilnPos.above(4);
        // At forest spawns the timer's headroom can contain a trunk or leaves.
        place("stone", timerPos.below());
        level.removeBlock(timerPos, false);
        // Power an unmetered lamp and a metered non-lamp first. Neither earns the trace.
        var control = timerPos.east(4);
        place("redstone_lamp", control);
        var door = control.north();
        place("oak_trapdoor", door);
        multimeter.addMeter(player, new MeterProperties(new DimPos(level, door), null, null, null, null));
        place("redstone_block", control.east());
        place("redstone_block", door.east());
        expect("lamp_trace", false);
        var lamps = List.of(timerPos.north(), timerPos.south());
        for (var lamp : lamps) place("redstone_lamp", lamp);
        expect("lamp_trace", false);
        meterTargets = lamps;
    }

    void markLamps(net.minecraft.client.Minecraft game) {
        var targets = meterTargets;
        if (targets.isEmpty() || game.gui.screen() != null || game.level == null) return;
        if (targets.stream().anyMatch(pos -> !game.level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.REDSTONE_LAMP))) return;
        var original = game.hitResult;
        try {
            for (var lamp : targets) {
                game.hitResult = new BlockHitResult(Vec3.atCenterOf(lamp), Direction.UP, lamp, false);
                net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.z"));
                redstone.multimeter.client.MultimeterClient.INSTANCE.getInputHandler().handleKeybinds();
            }
            meterTargets = List.of();
        } finally {
            game.hitResult = original;
        }
    }

    void placeItem(String item, BlockPos pos) {
        if (server.overworld().isEmptyBlock(pos.below())) place("stone", pos.below());
        var previous = player.getMainHandItem().copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack(item));
        try {
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
            var context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
            if (!player.getMainHandItem().useOn(context).consumesAction() || server.overworld().isEmptyBlock(pos))
                throw new IllegalStateException("Could not place " + item + " at " + pos + " over "
                        + server.overworld().getBlockState(pos.below()) + ", target " + server.overworld().getBlockState(pos));
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, previous);
        }
    }

    void take(Slot slot, String item) {
        var result = slot.remove(slot.getItem().getCount());
        if (!result.is(stack(item).getItem())) throw new IllegalStateException("Expected machine output " + item);
        player.getInventory().add(result);
        player.inventoryMenu.broadcastChanges();
    }

    void collect(String id) {
        var item = stack(id);
        player.getInventory().add(item.copy());
        player.inventoryMenu.broadcastChanges();
    }

    private int owned(String id) {
        return player.getInventory().countItem(stack(id).getItem());
    }
}
