package net.kyaulabs.hexagens;

import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import mcjty.deepresonance.modules.core.block.ResonatingCrystalTileEntity;
import mcjty.deepresonance.modules.generator.block.GeneratorPartTileEntity;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import team.reborn.energy.api.EnergyStorage;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class CrucibleTrial {
    static final BlockPos POS = new BlockPos(100,129,100);
    private long supplied;
    private static final BlockPos PART = POS.east(6);
    private static final BlockPos COLLECTOR = PART.above();
    private static final BlockPos FUEL = COLLECTOR.south();
    private boolean built, discharged;
    private int age;

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0,.5,0),Direction.UP,pos,false);
    }

    private static boolean viewsReady(String shot, ServerPlayer witness) {
        return has(shot+"-HexTester") && (witness == null || has(shot+"-HexWitness"));
    }

    static void checkLockedFuel(ServerLevel level, ServerPlayer player) {
        var collector = BuiltInRegistries.BLOCK.getValue(Identifier.parse("deepresonance:energy_collector"));
        level.setBlockAndUpdate(COLLECTOR,collector.defaultBlockState());
        var shard = new ItemStack(Hexagens.PARTS.get("infinity_shard"));
        player.setItemInHand(InteractionHand.MAIN_HAND,shard);
        player.setShiftKeyDown(true);
        var mount = new BlockHitResult(Vec3.atCenterOf(COLLECTOR).add(0,0,.5),Direction.SOUTH,COLLECTOR,false);
        shard.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,mount));
        player.setShiftKeyDown(false);
        check(shard.getCount()==1 && level.getBlockState(FUEL).isAir(),"Borrowed crystal bypassed the Vector drive");
        level.setBlockAndUpdate(COLLECTOR,Blocks.AIR.defaultBlockState());
    }

    private static void checkRemovalAndUpgrade(ServerLevel level, ServerPlayer player) {
        at(player,level,POS.south(2));
        for (var struck : java.util.List.of(POS.above(),POS)) {
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
            check(player.gameMode.destroyBlock(struck) && level.isEmptyBlock(POS) && level.isEmptyBlock(POS.above()),
                    "Breaking either half must remove the assembly");
            var drops = level.getEntitiesOfClass(ItemEntity.class,new AABB(POS).inflate(3),e->e.getItem().is(Hexagens.CRUCIBLE.asItem()));
            check(drops.size()==1 && drops.getFirst().getItem().getCount()==1,"Mining a Crucible must drop exactly one kit");
            var kit = drops.getFirst().getItem().copy();
            drops.getFirst().discard();
            if (struck.equals(POS.above())) {
                player.setItemInHand(InteractionHand.MAIN_HAND,kit);
                kit.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit(POS.below())));
                check(kit.isEmpty(),"Mined Crucible kit must be placeable again");
            }
        }
        level.setBlockAndUpdate(POS.above(),Blocks.OBSIDIAN.defaultBlockState());
        level.setBlockAndUpdate(POS,Hexagens.CRUCIBLE.defaultBlockState());
        level.setBlockAndUpdate(POS.west(),Hexagens.VOIDSTONE.defaultBlockState());
        var old = (WyrmheartCrucible.Chamber)level.getBlockEntity(POS);
        old.input.amount=17;
        old.tick(level);
        check(level.getBlockState(POS.above()).is(Blocks.OBSIDIAN) && old.input.amount==17,"Obstructed legacy machine spent power or replaced a block");
        level.removeBlock(POS.above(),false);
        old.tick(level);
        check(WyrmheartCrucible.isHalf(level.getBlockState(POS.above()),true) && old.input.amount==0
                && old.saveWithFullMetadata(level.registryAccess()).getLongOr("invested",0)==17,"Legacy machine did not resume after clearing its crown");
    }

    boolean tick(ServerLevel level, ServerPlayer player, ServerPlayer witness, BlockPos floor) {
        if (!built) {
            var benchPos = floor.west(9).above();
            at(player,level,benchPos.north());
            for (var entry : WyrmheartCrucible.materials().entrySet())
                if (entry.getKey() != VoidHunt.WYRM.prize) player.addItem(new ItemStack(entry.getKey(),entry.getValue()));
            level.getBlockState(benchPos).useWithoutItem(level,player,hit(benchPos));
            ((HexBenchMenu)player.containerMenu).clicked(WyrmheartCrucible.BENCH_SLOT,0,ContainerInput.PICKUP,player);
            player.closeContainer();
            var inventory = player.getInventory();
            int slot = inventory.findSlotMatchingItem(new ItemStack(Hexagens.CRUCIBLE));
            check(slot >= 0 && Hexagens.has(player,"afterhours_epochs:wyrmheart_crucible"),"Earned Heart did not make a Crucible");
            check(inventory.findSlotMatchingItem(new ItemStack(VoidHunt.WYRM.prize)) < 0,"Crucible craft kept the Heart");
            var kit = inventory.removeItem(slot,1);
            at(player,level,POS.south(2).east());
            player.setItemInHand(InteractionHand.MAIN_HAND,kit);
            level.setBlockAndUpdate(POS.above(),Blocks.OBSIDIAN.defaultBlockState());
            kit.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit(POS.below())));
            check(kit.getCount()==1 && level.isEmptyBlock(POS) && level.getBlockState(POS.above()).is(Blocks.OBSIDIAN),
                    "Insufficient headroom consumed the kit or replaced the ceiling");
            level.removeBlock(POS.above(),false);
            kit.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit(POS.below())));
            check(kit.isEmpty() && WyrmheartCrucible.isHalf(level.getBlockState(POS),false)
                    && WyrmheartCrucible.isHalf(level.getBlockState(POS.above()),true),"Place both halves of the crafted Crucible");
            if (witness != null) at(witness,level,POS.south(2).west());
            level.setBlockAndUpdate(POS.west(),Hexagens.VOIDSTONE.defaultBlockState());
            level.setBlockAndUpdate(POS.north(),Hexagens.REFINED_VOIDSTONE.defaultBlockState());
            var part = BuiltInRegistries.BLOCK.getValue(Identifier.parse("deepresonance:generator_part"));
            var controller = BuiltInRegistries.BLOCK.getValue(Identifier.parse("deepresonance:generator_controller"));
            var collector = BuiltInRegistries.BLOCK.getValue(Identifier.parse("deepresonance:energy_collector"));
            for (var entry : java.util.List.of(java.util.Map.entry(PART,part),
                    java.util.Map.entry(PART.east(),controller), java.util.Map.entry(COLLECTOR,collector))) {
                var pos = entry.getKey();
                level.setBlockAndUpdate(pos,entry.getValue().defaultBlockState());
                entry.getValue().setPlacedBy(level,pos,level.getBlockState(pos),player,new ItemStack(entry.getValue()));
            }
            level.setBlockAndUpdate(PART.east(2),Blocks.REDSTONE_BLOCK.defaultBlockState());
            var shard = new ItemStack(Hexagens.PARTS.get("infinity_shard"));
            player.setItemInHand(InteractionHand.MAIN_HAND,shard);
            player.setShiftKeyDown(true);
            var mount = new BlockHitResult(Vec3.atCenterOf(COLLECTOR).add(0,0,.5),Direction.SOUTH,COLLECTOR,false);
            shard.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,mount));
            player.setShiftKeyDown(false);
            check(shard.isEmpty() && Hexagens.has(player,"afterhours_epochs:crystal_current"),"Mount one Infinity Crystal in the collector");
            var fuel = (ResonatingCrystalTileEntity)level.getBlockEntity(FUEL);
            check(fuel != null && fuel.getPower()==100 && fuel.getStrength()==200 && fuel.getEfficiency()==200,"Native fuel stats");
            int normal = ResonatingCrystalTileEntity.getRfPerTick(100,100);
            check(normal==256 && fuel.getRfPerTick()==2*normal, "Perfect and Infinity E/t: "+normal+" / "+fuel.getRfPerTick());
            check(ResonatingCrystalTileEntity.getTotalPower(fuel.getStrength(),fuel.getPurity())==2_000_000_000L,"Infinity fuel capacity");
            if (witness != null) check(!Hexagens.has(witness,"afterhours_epochs:crystal_current"),"Shared room paid a bystander");
            built = true;
        }
        age++;
        var turbine = ((GeneratorPartTileEntity)level.getBlockEntity(PART)).getBlob();
        var fuel = (ResonatingCrystalTileEntity)level.getBlockEntity(FUEL);
        if (!discharged && turbine != null && turbine.getLastRfPerTick()==512 && turbine.getEnergy()>0 && fuel.getPower()<100) {
            var drops = net.minecraft.world.level.block.Block.getDrops(level.getBlockState(FUEL),level,FUEL,fuel);
            var recovered = drops.getFirst().get(mcjty.deepresonance.modules.core.CoreModule.ITEM_CRYSTAL_DATA.get());
            check(recovered != null && recovered.power()==fuel.getPower() && recovered.efficiency()==200,
                    "Recovering the crystal reset its charge or tier");
            discharged = true;
            System.out.println("AFTERHOURS_INFINITY_GENERATOR_OK "+turbine.getLastRfPerTick()+" E/t");
        }
        if (!discharged && age==1200) throw new IllegalStateException("Collector did not drain fuel: power="+fuel.getPower()+
                ", network="+(turbine==null?"missing":turbine.isActive()+" stored="+turbine.getEnergy()+" rate="+turbine.getLastRfPerTick()));
        // Accelerate only the machine clock. Every E still enters the real sided storage, one paid cycle at a time.
        if (age == 220) {
            var state = level.getBlockState(POS);
            var saved = level.getBlockEntity(POS).saveWithFullMetadata(level.registryAccess());
            check(saved.getLongOr("invested",0) > Integer.MAX_VALUE, "Reload must exercise a 64-bit energy total");
            level.removeBlockEntity(POS);
            var restored = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(POS,state,saved,level.registryAccess());
            level.setBlockEntity(java.util.Objects.requireNonNull(restored));
        }
        var sink = EnergyStorage.SIDED.find(level,POS,Direction.NORTH);
        check(sink!=null && sink==EnergyStorage.SIDED.find(level,POS.above(),Direction.UP),"Both halves must share one energy buffer");
        var chamber = (WyrmheartCrucible.Chamber)level.getBlockEntity(POS);
        int cycles = age<45 ? 1 : 160;
        for (int i=0; i<cycles && supplied<WyrmheartCrucible.ORE_COST; i++) {
            try (var tx = Transaction.openOuter()) {
                long offered = Math.min(WyrmheartCrucible.RATE,WyrmheartCrucible.ORE_COST-supplied);
                if (age==1) offered=17;
                supplied += sink.insert(offered,tx);
                tx.commit();
            }
            if (i+1 < cycles) chamber.tick(level);
        }
        if (age==3) {
            // Photograph through the glass at Heart height, with the ore bed visible on the left.
            for (int x=-2; x<=2; x++) for (int z=1; z<=3; z++) {
                level.setBlockAndUpdate(POS.offset(x,-2,z),Hexagens.VOIDSTONE.defaultBlockState());
                level.setBlockAndUpdate(POS.offset(x,-1,z),Blocks.AIR.defaultBlockState());
            }
            level.setBlockAndUpdate(POS.offset(1,-1,3),Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState());
            player.teleportTo(level,POS.getX()+1.12,POS.getY()-.5,POS.getZ()+3.12,java.util.Set.of(),0,0,true);
            if (witness!=null) at(witness,level,POS.west().south(2).below());
            mark("crucible-view");
        }
        if (!has("crucible-angle") && viewsReady("crucible-view",witness) && level.getBlockState(POS.west()).is(Hexagens.ORE)) {
            level.setBlockAndUpdate(POS.east(2).south(2).below(),Hexagens.VOIDSTONE.defaultBlockState());
            player.teleportTo(level,POS.getX()+2.34,POS.getY(),POS.getZ()+2.25,java.util.Set.of(),0,0,true);
            if (witness!=null) {
                level.setBlockAndUpdate(POS.west().south(2).below(),Hexagens.VOIDSTONE.defaultBlockState());
                at(witness,level,POS.west().south(2));
            }
            mark("crucible-angle");
        }
        if (!level.getBlockState(POS.west()).is(Hexagens.ORE) || !discharged
                || !viewsReady("crucible-angle",witness)) return false;
        check(supplied == WyrmheartCrucible.ORE_COST && sink.getAmount()==0, "Crucible growth ledger");
        check(level.getBlockState(POS.north()).is(Hexagens.REFINED_VOIDSTONE),"Crucible grew the wrong substrate");
        checkRemovalAndUpgrade(level,player);
        System.out.println("AFTERHOURS_CRUCIBLE_OK input="+supplied+" harvested=1");
        return true;
    }
}
