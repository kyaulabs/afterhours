import dev.alaindustrial.block.entity.DistillationColumnBlockEntity;
import mcjty.deepresonance.modules.machines.block.CrystallizerTileEntity;
import mcjty.deepresonance.modules.tank.blocks.TankTileEntity;
import mcjty.deepresonance.modules.tank.util.TankTransfers;
import mcjty.deepresonance.util.LiquidCrystalData;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import team.reborn.energy.api.EnergyStorage;

/** Follow the crafting, transfer and machine-output paths in the later ages. */
class IndustryProbe {
    private static final String X = "xnet:", D = "deepresonance:", A = "alaindustrial:";
    private final EpochProbe workshop;
    private final ServerLevel level;
    private final ServerPlayer player;

    IndustryProbe(MinecraftServer server, EpochProbe workshop) {
        this.workshop = workshop;
        level = server.overworld();
        player = server.getPlayerList().getPlayers().getFirst();
    }

    void run(BlockPos pos) {
        String plate = "energizedpower:copper_plate", circuit = "techreborn:electronic_circuit";
        String brass = "redcraft:brass_ingot", gear = "energizedpower:iron_gear", tin = "techreborn:tin_ingot";
        String rp = D+"resonating_plate", ip = "energizedpower:iron_plate", tank = A+"fluid_tank";
        String[] buffer = {brass,"glass_pane",brass,"glass_pane",gear,"glass_pane",tin,"glass_pane",tin};
        String[] smelter = {rp,"",rp,ip,tank,ip,"","furnace",""};
        String[] column = {rp,"iron_ingot",rp,brass,tank,brass,"iron_ingot",circuit,"iron_ingot"};
        String[] router = {X+"advanced_connector_blue","comparator",X+"advanced_connector_blue",rp,X+"controller",rp,"","ender_pearl",""};
        String[] station = {plate,"",plate,ip,"hexagens:charging_rack",ip,"",circuit,""};
        workshop.grid(null,3,station);
        workshop.grid(null, 3, buffer);
        workshop.grid(null, 3, "repeater","comparator","repeater","redstone","rftoolsbase:machine_frame","redstone","iron_ingot","gold_ingot","iron_ingot");
        workshop.village.checkFreightRecipes(false);
        workshop.grid(X+"controller", 3, plate,"",plate,"repeater","redcraft:transposer","repeater",plate,circuit,plate);
        workshop.expect("switchboard", true);
        workshop.grid("hexagens:hex_charging_station",3,station);
        workshop.village.runFreight(pos.south(7));
        workshop.grid(null, 3, smelter);
        workshop.grid(tank, 3, buffer);
        connectWorkshop(pos.west(5));
        workshop.grid(D+"smelter", 3, smelter);
        workshop.expect("ore_smelter", true);
        workshop.grid(null, 3, column);
        workshop.grid(D+"crystallizer", 3, "glass","gold_ingot","glass","quartz",D+"machine_frame","quartz","iron_ingot","iron_ingot","iron_ingot");
        workshop.collect(D+"resonating_crystal_natural");
        workshop.expect("grown_crystal", false);
        growCrystal(pos);
        workshop.expect("grown_crystal", true);
        workshop.grid(D+"generator_controller", 3, "redstone_block","comparator","redstone_block","iron_ingot",D+"machine_frame",
                "iron_ingot",rp,"iron_ingot",rp);
        workshop.grid(A+"distillation_column", 3, column);
        workshop.grid(null, 3, router);
        distillOil(pos.east(4));
        workshop.expect("fuel_batch", true);
        checkUpgrade(pos.west(4), true);
        String shield = A+"shielding_alloy_plate", tempered = A+"tempered_iron_plate", casing = A+"machine_casing";
        String[] wall = {tempered,tempered,tempered,shield,casing,shield,tempered,tempered,tempered};
        String[] reactor = {shield,A+"reactor_circuit",shield,X+"router",A+"advanced_machine_casing",A+"shielding_alloy_reinforced_plate",
                shield,A+"control_rod_drive",shield};
        workshop.grid(null, 3, wall);
        workshop.grid(X+"router", 3, router);
        workshop.grid(null, 3, reactor);
        workshop.grid(A+"reactor_casing", 3, wall);
        workshop.grid(null, 2, A+"empty_fuel_rod",A+"refined_uranium");
        String[] quarryFortune={"lapis_lazuli","emerald","lapis_lazuli",A+"advanced_circuit",A+"module_blank",A+"advanced_circuit",
                "lapis_lazuli","emerald","lapis_lazuli"};
        workshop.grid(null,3,quarryFortune);
        workshop.grid(A+"reactor_controller", 3, reactor);
        workshop.grid(A+"quarry_fortune_module",3,quarryFortune);
        workshop.grid(A+"uranium_fuel_rod", 2, A+"empty_fuel_rod",A+"refined_uranium");
        workshop.expect("reactor_controls", true);
        System.out.println("AFTERHOURS_INDUSTRY_OK");
    }

    private void connectWorkshop(BlockPos pos) {
        var buffer = pos.east(4);
        workshop.placeItem(A+"fluid_tank", buffer);
        workshop.placeItem(X+"connector_blue", buffer.west());
        workshop.placeItem(X+"netcable_blue", pos.east(2));
        workshop.placeItem(X+"connector_blue", pos.east());
        workshop.placeItem(X+"controller", pos);
        var controller = (mcjty.xnet.modules.controller.blocks.TileEntityController)level.getBlockEntity(pos);
        if (controller.getNetworkId() == null || controller.getConnectedBlockPositions().stream().noneMatch(side -> side.pos().equals(buffer)))
            throw new IllegalStateException("XNet did not discover the Ala tank on the blue cable");
        checkUpgrade(pos.east(), false);
    }

    private void checkUpgrade(BlockPos pos, boolean unlocked) {
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var original = player.getMainHandItem().copy();
        var upgrade = workshop.stack(X+"connector_upgrade");
        player.setItemInHand(hand, upgrade);
        try {
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), Direction.UP, pos, false);
            upgrade.useOn(new net.minecraft.world.item.context.UseOnContext(player, hand, hit));
            boolean changed = level.getBlockEntity(pos) instanceof mcjty.xnet.modules.cables.blocks.AdvancedConnectorTileEntity;
            if (changed != unlocked || (!unlocked && player.getMainHandItem().getCount() != 1))
                throw new IllegalStateException("Wrong in-world connector upgrade at this age");
        } finally {
            player.setItemInHand(hand, original);
        }
    }

    private void growCrystal(BlockPos pos) {
        workshop.placeItem(D+"tank", pos);
        workshop.placeItem(D+"crystallizer", pos.above());
        var tank = (TankTileEntity)level.getBlockEntity(pos);
        var grower = (CrystallizerTileEntity)level.getBlockEntity(pos.above());
        int fill = TankTransfers.insert(tank.getFluidHandler(), LiquidCrystalData.makeLiquidCrystalStack(6000, 1f, .8f, .5f, .5f));
        if (fill != 6000) throw new IllegalStateException("Resonance tank accepted " + fill);
        var power = EnergyStorage.SIDED.find(level, pos.above(), Direction.EAST);
        if (power == null) throw new IllegalStateException("Crystal plant has no compatible energy input");
        for (int tick = 0; tick < 1250 && !grower.hasCrystal(); tick++) {
            try (var tx = Transaction.openOuter()) {
                power.insert(200, tx);
                tx.commit();
            }
            grower.tickServer();
        }
        if (!grower.hasCrystal()) throw new IllegalStateException("Powered crystallizer did not grow a crystal");
        var outlet = ItemStorage.SIDED.find(level, pos.above(), Direction.EAST);
        if (outlet != null) {
            try (var tx = Transaction.openOuter()) {
                for (var slot : outlet) {
                    var item = slot.getResource();
                    if (item.getItem() == workshop.stack(D+"resonating_crystal_generated").getItem()
                            && slot.extract(item, 1, tx) == 1) {
                        tx.commit();
                        player.getInventory().add(item.toStack());
                        player.inventoryMenu.broadcastChanges();
                        return;
                    }
                }
            }
        }
        throw new IllegalStateException("Cannot extract the grown crystal through its output");
    }

    private void distillOil(BlockPos pos) {
        for (int height = 0; height < 3; height++) workshop.placeItem(A+"distillation_column", pos.above(height));
        var state = level.getBlockState(pos);
        if (!state.getValue(dev.alaindustrial.block.DistillationColumnBlock.FORMED))
            throw new IllegalStateException("The three column sections did not form a tower");
        var column = (DistillationColumnBlockEntity)level.getBlockEntity(pos);
        int input = DistillationColumnBlockEntity.OIL_FILL_INPUT_SLOT;
        int empty = DistillationColumnBlockEntity.OIL_FILL_OUTPUT_SLOT;
        int drain = DistillationColumnBlockEntity.FUEL_OIL_DRAIN_INPUT_SLOT;
        int output = DistillationColumnBlockEntity.FUEL_OIL_DRAIN_OUTPUT_SLOT;
        column.setItem(drain, workshop.stack("bucket"));
        int supplied = 0;
        for (int tick = 0; tick < 6000 && column.getItem(output).isEmpty(); tick++) {
            if (supplied < 5 && column.getItem(input).isEmpty()) {
                column.setItem(input, workshop.stack(A+"oil_bucket"));
                supplied++;
            }
            column.setItem(empty, ItemStack.EMPTY);
            column.getEnergyStorage().receiveInternal(400);
            column.serverTick(level, pos, state);
        }
        var fuel = column.removeItem(output, 1);
        if (!fuel.is(workshop.stack(A+"fuel_oil_bucket").getItem()))
            throw new IllegalStateException("Column received " + supplied + " buckets; remaining crude "
                    + column.oilTank.amount + ", diesel " + column.dieselTank.amount + ", heavy fuel " + column.fuelOilTank.amount);
        player.getInventory().add(fuel);
        player.inventoryMenu.broadcastChanges();
    }
}
