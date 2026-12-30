package net.kyaulabs.hexagens;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import static net.kyaulabs.hexagens.SessionProbe.check;

final class ToolReserveTrial {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final InteractionHand OFF = InteractionHand.OFF_HAND;
    private int stage;
    private ItemStack battery, sword;

    boolean tick(ServerPlayer player, ServerPlayer witness) {
        var world = player.level();
        if (stage == 0) {
            EquipmentPowerTrial.empty(player);
            battery = new ItemStack(Hexagens.BATTERY);
            player.setItemInHand(OFF,battery);
            var pick = equip(player,"infinity_pickaxe");
            var site = player.blockPosition().offset(2,0,1);
            var ore = Blocks.DIAMOND_ORE.defaultBlockState();
            Hexagens.BATTERY.setStoredEnergy(battery,InfinityBattery.CAPACITY-1);
            check(player.getDestroySpeed(ore) == 0 && !player.hasCorrectToolForDrops(ore), "Unarmed battery powered a pickaxe");
            Hexagens.BATTERY.setStoredEnergy(battery,InfinityBattery.CAPACITY);
            var gear = (EnergyGear)pick.getItem();
            gear.setStoredEnergy(pick,1);
            world.setBlockAndUpdate(site,Blocks.STONE.defaultBlockState());
            check(player.gameMode.destroyBlock(site) && gear.getStoredEnergy(pick) == 0
                    && charge() == InfinityBattery.CAPACITY, "Ordinary mining did not use the local cell first");

            if (witness != null) {
                EquipmentPowerTrial.empty(witness);
                equip(witness,"infinity_pickaxe");
                check(witness.getDestroySpeed(ore) == 0 && !witness.hasCorrectToolForDrops(ore), "A bystander drew from the owner's battery");
            }
            long before = charge();
            world.setBlockAndUpdate(site,ore);
            world.setBlockAndUpdate(site.east(),ore);
            check(player.getDestroySpeed(ore) > 1 && player.hasCorrectToolForDrops(ore)
                    && player.gameMode.destroyBlock(site) && world.isEmptyBlock(site.east())
                    && gear.getStoredEnergy(pick) == 0 && before-charge() == 33, "Reserve-powered vein mining");

            player.setItemInHand(MAIN,new ItemStack(Hexagens.COUNTERWEIGHT));
            world.setBlockAndUpdate(site,ore);
            before = charge();
            check(player.getDestroySpeed(ore) >= 54 && player.hasCorrectToolForDrops(ore)
                    && player.gameMode.destroyBlock(site) && before-charge() == Counterweight.COST, "Reserve-powered Phase Cutter");

            var hoe = equip(player,"infinity_hoe");
            var direction = player.getDirection();
            for (int i=0;i<3;i++) world.setBlockAndUpdate(site.relative(direction,i),Blocks.DIRT.defaultBlockState());
            before = charge();
            var hit = new BlockHitResult(Vec3.atCenterOf(site),Direction.UP,site,false);
            check(hoe.useOn(new UseOnContext(player,MAIN,hit)).consumesAction()
                    && world.getBlockState(site.relative(direction,2)).is(Blocks.FARMLAND)
                    && before-charge() == 65, "Reserve-powered hoe tilling");

            var bow = equip(player,"infinity_bow");
            var power = (EnergyGear)bow.getItem();
            power.setStoredEnergy(bow,10);
            var arrows = new ItemStack(Items.ARROW,2);
            player.getInventory().setItem(6,arrows);
            before = charge();
            check(bow.use(world,player,MAIN).consumesAction()
                    && bow.getItem().releaseUsing(bow,world,player,bow.getUseDuration(player)-20), "Reserve-powered bow did not fire");
            player.stopUsingItem();
            var shots = world.getEntitiesOfClass(AbstractArrow.class,player.getBoundingBox().inflate(3),shot -> shot.getOwner() == player);
            check(shots.size() == 1 && arrows.getCount() == 1
                    && before-charge() == 70 && power.getStoredEnergy(bow) == 0, "Arc shot did not split 80 E across both sources");
            shots.forEach(AbstractArrow::discard);

            var boots = new ItemStack(Hexagens.SUIT.get(EquipmentSlot.FEET));
            HexSuit.put(boots,"installed",Hex.RECALL.bit());
            HexSuit.put(boots,"enabled",Hex.RECALL.bit());
            CustomData.update(DataComponents.CUSTOM_DATA,boots,tag -> tag.putBoolean("home",true));
            player.setItemSlot(EquipmentSlot.FEET,boots);
            Hexagens.BATTERY.setStoredEnergy(battery,HexSuit.RETURN_COST);
            player.setItemInHand(MAIN,pick);
            check(HexSuit.reserve(player) == 600 && player.getDestroySpeed(ore) == 0,
                    "A tool used the energy set aside for Recall");
            player.setItemSlot(EquipmentSlot.FEET,ItemStack.EMPTY);
            Hexagens.BATTERY.setStoredEnergy(battery,1);
            pick.hurtWithoutBreaking(1,player);
            check(charge() == 0 && !InfinityBattery.ready(battery), "An exhausted battery stayed armed");
            Hexagens.BATTERY.setStoredEnergy(battery,200);
            check(player.getDestroySpeed(ore) == 0, "A partially refilled reserve rearmed");

            sword = equip(player,"infinity_sword");
            stage = 1;
            return false;
        }
        if (stage == 1) {
            // Leave the same empty sword equipped so only the battery changes across ticks.
            if (player.getAttributeValue(Attributes.ATTACK_DAMAGE) > 1) return false;
            Hexagens.BATTERY.setStoredEnergy(battery,InfinityBattery.CAPACITY);
            stage = 2;
            return false;
        }
        if (stage == 2) {
            if (player.getAttributeValue(Attributes.ATTACK_DAMAGE) < 40) return false;
            Hexagens.SWORD.toggle(sword,player);
            check(InfinitySword.energized(sword) && charge() == InfinityBattery.CAPACITY-4,
                    "An empty sword could not energize from the reserve");
            stage = 3;
            return false;
        }
        if (charge() == InfinityBattery.CAPACITY-4) return false;
        check(InfinitySword.energized(sword) && charge() == InfinityBattery.CAPACITY-8,
                "The energized sword did not draw 4 E for the next tick");
        System.out.println("AFTERHOURS_TOOL_RESERVE_OK local first, player isolation, vein mining, Phase Cutter, hoe, bow, Recall, depletion, sword");
        return true;
    }

    private long charge() {
        return Hexagens.BATTERY.getStoredEnergy(battery);
    }

    private static ItemStack equip(ServerPlayer player, String item) {
        var stack = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(Hexagens.id(item)).orElseThrow().getDefaultInstance();
        player.setItemInHand(MAIN,stack);
        return stack;
    }
}
