import com.jaquadro.minecraft.storagedrawers.block.tile.BlockEntityController;
import com.jaquadro.minecraft.storagedrawers.config.CompTierRegistry;
import com.jaquadro.minecraft.storagedrawers.util.CompactingHelper;
import mcjty.rftoolsbase.api.xnet.keys.SidedConsumer;
import mcjty.rftoolsbase.api.xnet.keys.SidedPos;
import mcjty.xnet.apiimpl.items.ItemConnectorSettings;
import mcjty.xnet.modules.controller.blocks.TileEntityController;
import mcjty.xnet.multiblock.XNetBlobData;
import me.jddev0.ep.block.entity.AbstractMinecartChargerBlockEntity;
import me.jddev0.ep.block.entity.AbstractMinecartUnchargerBlockEntity;
import me.jddev0.ep.entity.MinecartBatteryBox;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import team.reborn.energy.api.EnergyStorage;
import vectorwing.farmersdelight.common.block.entity.CookingPotBlockEntity;
import vectorwing.farmersdelight.common.block.entity.CuttingBoardBlockEntity;

/** Cook with village produce and put both freight deliveries through the working machines. */
class VillageProbe {
    private static final String FD = "farmersdelight:", SD = "storagedrawers:", EP = "energizedpower:";
    private static final String DRAWER = SD+"oak_full_drawers_1", RAIL = "copperrails:copper_rail";
    private static final String[] STOVE = {"iron_ingot","iron_ingot","iron_ingot","bricks","furnace","bricks","bricks","campfire","bricks"};
    private static final String[] POT = {"brick","wooden_shovel","brick","iron_ingot","water_bucket","iron_ingot","iron_ingot","copper_ingot","iron_ingot"};
    private final ServerLevel level;
    private final ServerPlayer player;
    private final EpochProbe workshop;
    static final String CAN="trashcans:";
    static final String[] ITEM_BIN={"iron_bars","","iron_bars","iron_ingot","hopper","iron_ingot","","iron_ingot",""};
    static final String[] ENERGY_BIN={CAN+"item_trash_can","techreborn:red_cell_battery","techreborn:electronic_circuit"};
    private static final String[] DRAIN={CAN+"item_trash_can","alaindustrial:fluid_tank",EP+"copper_plate",EP+"copper_plate"};
    private static final String[] OUTLET={CAN+"item_trash_can",CAN+"liquid_trash_can",CAN+"energy_trash_can","xnet:connector_blue"};

    VillageProbe(ServerLevel level, ServerPlayer player, EpochProbe workshop) {
        this.level = level;
        this.player = player;
        this.workshop = workshop;
    }

    void checkEarlyGates() {
        workshop.grid(null,3,ITEM_BIN);
        workshop.grid(null,3,ENERGY_BIN);
        workshop.grid(null,2,DRAIN);
        workshop.grid(null,2,OUTLET);
        if (level.getServer().getRecipeManager().getRecipes().stream().anyMatch(
                r -> r.id().identifier().toString().equals("copperrails:powered_rail")))
            throw new IllegalStateException("Duplicate powered rail yield still registered");
        workshop.grid(null, 3, STOVE);
        workshop.grid(null, 3, POT);
        workshop.grid(null, 3, "copper_ingot","","copper_ingot","copper_ingot","stick","copper_ingot","copper_ingot","redstone","copper_ingot");
        checkCompaction(false);
    }

    private void checkCompaction(boolean available) {
        // Configured conversions use Drawers' tier registry outside the crafting table.
        var tiers = CompTierRegistry.INSTANCE;
        var upper = workshop.stack(SD+"controller");
        var lower = workshop.stack("poisonous_potato");
        tiers.register(upper, lower, 9);
        try {
            var result = new CompactingHelper(level).findHigherTier(lower).getStack();
            if (result.is(upper.getItem()) != available) throw new IllegalStateException("Incorrect drawer conversion at this age");
        } finally {
            tiers.unregisterUpperTarget(upper);
        }
    }

    void cook(BlockPos stove) {
        String wood = "birch_planks";
        workshop.grid(SD+"birch_full_drawers_1", 3, wood,wood,wood,"","chest","",wood,wood,wood);
        workshop.expect("pantry_drawer", true);
        workshop.grid(FD+"cutting_board", 3, "stick",wood,wood,"stick",wood,wood);
        var boardPos = stove.west(2);
        workshop.placeItem(FD+"cutting_board", boardPos);
        var board = (CuttingBoardBlockEntity)level.getBlockEntity(boardPos);
        board.addItem(workshop.stack(FD+"cabbage"));
        if (!board.processStoredItemUsingTool(workshop.stack(FD+"flint_knife"), player))
            throw new IllegalStateException("Could not cut cabbage on the board");
        var leaves = level.getEntitiesOfClass(ItemEntity.class, new AABB(boardPos).inflate(2),
                e -> e.getItem().is(workshop.stack(FD+"cabbage_leaf").getItem())).getFirst();
        player.getInventory().add(leaves.getItem().copy());
        leaves.discard();
        player.inventoryMenu.broadcastChanges();
        workshop.expect("cabbage_leaves", true);
        var oldStove = STOVE.clone();
        oldStove[4] = "";
        var oldPot = POT.clone();
        oldPot[7] = "iron_ingot";
        workshop.grid(null, 3, oldStove);
        workshop.grid(null, 3, oldPot);
        workshop.grid(FD+"stove", 3, STOVE);
        workshop.grid(FD+"cooking_pot", 3, POT);
        workshop.placeItem(FD+"stove", stove);
        var pos = stove.above();
        workshop.placeItem(FD+"cooking_pot", pos);
        var pot = (CookingPotBlockEntity)level.getBlockEntity(pos);
        var inventory = pot.getInventory();
        String[] ingredients = {"carrot","potato","beetroot",FD+"cabbage_leaf"};
        for (int i = 0; i < ingredients.length; i++) inventory.setStackInSlot(i, workshop.stack(ingredients[i]));
        inventory.setStackInSlot(CookingPotBlockEntity.CONTAINER_SLOT, workshop.stack("bowl"));
        for (int i = 0; i < 400 && inventory.getStackInSlot(CookingPotBlockEntity.OUTPUT_SLOT).isEmpty(); i++)
            CookingPotBlockEntity.cookingTick(level, pos, pot.getBlockState(), pot);
        var soup = inventory.extractItem(CookingPotBlockEntity.OUTPUT_SLOT, 1, false);
        if (!soup.is(workshop.stack(FD+"vegetable_soup").getItem())) throw new IllegalStateException("No bowl of vegetable soup");
        player.getInventory().add(soup);
        player.inventoryMenu.broadcastChanges();
        workshop.expect("village_soup", true);
    }

    void checkFreightRecipes(boolean unlocked) {
        workshop.grid(unlocked ? "copperrails:rail_crossing" : null, 3, "",RAIL,"",EP+"iron_plate","redcraft:timer",EP+"iron_plate","",RAIL,"");
        workshop.grid(unlocked ? SD+"controller" : null, 3, "","comparator","","redcraft:brass_ingot",DRAWER,"xnet:connector_blue","",EP+"iron_gear","");
    }

    void runFreight(BlockPos pos) {
        checkFreightRecipes(true);
        checkCompaction(true);
        workshop.grid(null, 3, "iron_ingot","stick","iron_ingot","stick","redstone","stick","iron_ingot","stick","iron_ingot");
        workshop.grid(null, 3, "stone","stone","stone","comparator",DRAWER,"comparator","stone","diamond","stone");
        workshop.grid("powered_rail", 3, "gold_ingot","","gold_ingot","gold_ingot","stick","gold_ingot","gold_ingot","redstone","gold_ingot");
        workshop.grid(EP+"crafting/battery_box_minecart", 2, EP+"battery_box","minecart");
        workshop.expect("battery_wagon", true);
        runPowerSiding(pos);
        workshop.expect("drawer_controller", true);
        runGoodsShed(pos.north(3));
        System.out.println("AFTERHOURS_VILLAGE_OK");
    }

    private void inspect(BlockPos pos) {
        var hand = InteractionHand.MAIN_HAND;
        var original = player.getMainHandItem();
        player.setItemInHand(hand, ItemStack.EMPTY);
        try {
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            UseBlockCallback.EVENT.invoker().interact(player, level, hand, hit);
        } finally {
            player.setItemInHand(hand, original);
        }
    }

    private void runPowerSiding(BlockPos pos) {
        var end = pos.east(4);
        workshop.place(EP+"minecart_charger", pos);
        workshop.place(EP+"minecart_uncharger", end);
        for (var depot : new BlockPos[]{pos, end})
            level.setBlockAndUpdate(depot, level.getBlockState(depot).setValue(BlockStateProperties.FACING, Direction.UP));
        for (int x = 0; x <= 4; x++) {
            var base = pos.east(x);
            if (x > 0 && x < 4) workshop.place(x == 2 ? "stone" : "redstone_block", base);
            workshop.place(x == 2 ? "copperrails:rail_crossing" : x % 2 == 1 ? RAIL : "rail", base.above());
        }
        var charger = (AbstractMinecartChargerBlockEntity)level.getBlockEntity(pos);
        var uncharger = (AbstractMinecartUnchargerBlockEntity)level.getBlockEntity(end);
        inspect(end);
        workshop.expect("power_receipt", false);
        var wagon = new MinecartBatteryBox(level, pos.getX()+.5, pos.getY()+1.1, pos.getZ()+.5);
        level.addFreshEntity(wagon);
        charger.setEnergy(5000);
        AbstractMinecartChargerBlockEntity.tick(level, pos, charger.getBlockState(), charger);
        if (wagon.getEnergy() <= 0) throw new IllegalStateException("Charger did not fill the wagon");
        wagon.setDeltaMovement(.3, 0, 0);
        for (int tick = 0; tick < 40 && uncharger.getEnergy() == 0; tick++) {
            wagon.tick();
            AbstractMinecartUnchargerBlockEntity.tick(level, end, uncharger.getBlockState(), uncharger);
        }
        if (uncharger.getEnergy() <= 0) throw new IllegalStateException("Wagon missed the uncharger at " + wagon.position() + " from " + pos);
        inspect(end);
        workshop.expect("power_receipt", true);
        wagon.discard();
    }

    private void runGoodsShed(BlockPos chest) {
        var store = chest.east(4);
        workshop.placeItem("chest", chest);
        var hopper = chest.above();
        workshop.place("hopper", hopper);
        workshop.place("rail", hopper.above());
        var cart = new MinecartChest(EntityTypes.CHEST_MINECART, level);
        cart.setPos(Vec3.atBottomCenterOf(hopper.above()));
        cart.setItem(0, workshop.stack("copper_ingot").copyWithCount(8));
        level.addFreshEntity(cart);
        var hopperTile = (HopperBlockEntity)level.getBlockEntity(hopper);
        for (int i = 0; i < 100; i++) HopperBlockEntity.pushItemsTick(level, hopper, hopperTile.getBlockState(), hopperTile);
        var receiving = (Container)level.getBlockEntity(chest);
        if (receiving.countItem(workshop.stack("copper_ingot").getItem()) != 8)
            throw new IllegalStateException("Hopper did not unload eight ingots");
        cart.discard();
        workshop.placeItem(DRAWER, store.east());
        workshop.placeItem(SD+"controller", store);
        var drawers = (BlockEntityController)level.getBlockEntity(store);
        drawers.updateCache();
        var control = chest.east(2).south(2);
        workshop.placeItem("xnet:connector_blue", chest.east());
        workshop.placeItem("xnet:netcable_blue", chest.east(2));
        workshop.placeItem("xnet:connector_blue", store.west());
        workshop.placeItem("xnet:connector_blue", control.north());
        workshop.placeItem("xnet:controller", control);
        var xnet = (TileEntityController)level.getBlockEntity(control);
        programFreightChannel(xnet, chest, store);
        var power = EnergyStorage.SIDED.find(level, control, Direction.UP);
        inspect(store);
        workshop.expect("copper_receipt", false);
        // Hold back one ingot to check the threshold at both seven and eight.
        var last = receiving.removeItem(0, 1);
        for (int load = 7; load <= 8; load++) {
            for (int i = 0; i < 800 && !receiving.isEmpty(); i++) {
                try (var tx = Transaction.openOuter()) {
                    power.insert(1000, tx);
                    tx.commit();
                }
                xnet.tickServer();
            }
            if (!receiving.isEmpty()) throw new IllegalStateException("XNet did not empty the receiving chest");
            inspect(store);
            workshop.expect("copper_receipt", load == 8);
            if (load == 7) receiving.setItem(0, last);
        }
        workshop.grid(CAN+"liquid_trash_can",2,DRAIN);
        workshop.expect("freight_overflow",false);
        workshop.grid(CAN+"ultimate_trash_can",2,OUTLET);
        workshop.expect("freight_overflow",true);
        // The original four recipes must stay replaced even after every output unlocks.
        for(String core : new String[]{"chest","bucket","redstone"})
            workshop.grid(null,3,"stone","stone","stone","cobblestone",core,"cobblestone","cobblestone","cobblestone","cobblestone");
        workshop.grid(null,3,CAN+"item_trash_can",CAN+"liquid_trash_can",CAN+"energy_trash_can");
        var outlet=store.above(2);
        workshop.placeItem(CAN+"ultimate_trash_can",outlet);
        var sink=EnergyStorage.SIDED.find(level,outlet,net.minecraft.core.Direction.UP);
        try(var tx=Transaction.openOuter()){
            if(sink==null || sink.insert(137,tx)!=137 || sink.extract(1,tx)!=0)
                throw new IllegalStateException("Universal outlet must accept Fabric E and supply none");
            tx.commit();
        }
        System.out.println("AFTERHOURS_OVERFLOW_OK four recipe gates and universal energy sink");
    }

    private void programFreightChannel(TileEntityController xnet, BlockPos chest, BlockPos store) {
        // Exercise the same server-side operations as the channel editor.
        try {
            var channel = TileEntityController.class.getDeclaredMethod("createChannel", int.class, String.class);
            channel.setAccessible(true);
            channel.invoke(xnet, 0, "xnet.item");
            var connector = TileEntityController.class.getDeclaredMethod("createConnector", int.class, SidedPos.class);
            connector.setAccessible(true);
            var network = XNetBlobData.get(level).getWorldBlob(level);
            for (var endpoint : new BlockPos[]{chest, store}) {
                var side = xnet.getConnectedBlockPositions().stream().filter(p -> p.pos().equals(endpoint)).findFirst().orElseThrow();
                connector.invoke(xnet, 0, side);
                // XNet 10.0.5 returns void. Look up the connector on its face toward the inventory.
                var consumer = network.getConsumerAt(endpoint.relative(side.side()));
                var info = xnet.getChannels().get(0).getConnectors().get(new SidedConsumer(consumer, side.side().getOpposite()));
                if (info == null) throw new IllegalStateException("Missing freight connector at " + side);
                var settings = (ItemConnectorSettings)info.getConnectorSettings();
                var values = settings.writeToJson();
                values.addProperty("itemMode", endpoint.equals(chest) ? "EXT" : "INS");
                settings.readFromJson(values);
            }
            xnet.getChannels().get(0).setEnabled(true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not configure the XNet freight channel", e);
        }
    }
}
