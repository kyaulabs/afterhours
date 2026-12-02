package net.kyaulabs.hexagens;

import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import team.reborn.energy.api.EnergyStorage;
import static net.kyaulabs.hexagens.SessionProbe.check;

/** Ordinary survival wear, saved stacks, shared armor supply and slot decoration boundaries. */
final class EquipmentPowerTrial {
    static final List<String> TOOLS=List.of("infinity_pickaxe","infinity_axe","infinity_shovel","infinity_hoe",
            "infinity_sword","infinity_bow","counterweight");
    static final List<EquipmentSlot> SLOTS=List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET);
    static final int[] HAND_CHARGE={64000,48000,32000,16000,1,0,63999};
    static final int[] ARMOR_CHARGE={0,2000,4000,8000};
    static final int[] PREVIEW_SLOTS={18,27,21};

    private static ItemStack tool(String name){
        return BuiltInRegistries.ITEM.getOptional(Hexagens.id(name)).orElseThrow().getDefaultInstance();
    }
    static void empty(ServerPlayer p){
        p.getInventory().clearContent();
        for(var slot:SLOTS)p.setItemSlot(slot,ItemStack.EMPTY);
        p.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
    }
    private static float hit(ServerPlayer p){
        p.setInvulnerableTime(0); p.damageCooldownTime=0; p.setHealth(p.getMaxHealth());
        float before=p.getHealth();p.hurtServer(p.level(),p.damageSources().cactus(),4f);
        return before-p.getHealth();
    }

    static void run(ServerPlayer p,BlockPos bench){
        empty(p);
        var world=p.level();
        var samples=new java.util.ArrayList<ItemStack>();
        for(var name:TOOLS)samples.add(tool(name));
        for(var slot:SLOTS)samples.add(new ItemStack(Hexagens.SUIT.get(slot)));
        for(var stack:samples){
            var gear=(EnergyGear)stack.getItem();
            long capacity=gear.getEnergyCapacity(stack);
            check(!stack.isDamageableItem() && !stack.has(DataComponents.MAX_DAMAGE) && !stack.has(DataComponents.DAMAGE)
                    && !stack.has(DataComponents.REPAIRABLE),"Vanilla wear components on "+stack);
            for(var pair:new long[][]{{0,0},{1,1},{capacity/2,7},{capacity-1,12},{capacity,13}}){
                gear.setStoredEnergy(stack,pair[0]);
                check(stack.isBarVisible() && stack.getBarWidth()==pair[1] && stack.getBarColor()==Hex.ENERGY_COLOR,"Charge bar on "+stack);
            }
            gear.setStoredEnergy(stack,3);
            stack.hurtAndBreak(2,world,p,s->{throw new AssertionError("Broke "+s);});
            check(gear.getStoredEnergy(stack)==1,"Wear did not debit "+stack);
            stack.hurtWithoutBreaking(100,p);
            stack.hurtAndBreak(100,world,p,s->{throw new AssertionError("Destroyed flat "+s);});
            stack.hurtWithoutBreaking(-100,p);
            check(!stack.isEmpty() && gear.getStoredEnergy(stack)==0 && stack.getDamageValue()==0,"Empty gear or free repair "+stack);
        }
        // Read the actual serialized shape of an older, damaged, named and socketed mantle.
        var mantle=new ItemStack(Hexagens.SUIT.get(EquipmentSlot.CHEST));
        var armor=(HexArmor)mantle.getItem();
        HexSuit.put(mantle,"installed",Hex.TETHER.bit());
        armor.setStoredEnergy(mantle,31);
        mantle.set(DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Workshop mantle"));
        mantle.set(DataComponents.MAX_DAMAGE,528);mantle.set(DataComponents.DAMAGE,527);
        var ops=world.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var saved=ItemStack.CODEC.encodeStart(ops,mantle).getOrThrow();
        mantle=ItemStack.CODEC.parse(ops,saved).getOrThrow();
        check(!mantle.has(DataComponents.MAX_DAMAGE) && !mantle.has(DataComponents.DAMAGE) && mantle.getHoverName().getString().equals("Workshop mantle")
                && HexSuit.get(mantle,"installed")==Hex.TETHER.bit() && armor.getStoredEnergy(mantle)==31,"Legacy mantle migration");

        float bare=hit(p);
        p.setItemSlot(EquipmentSlot.CHEST,mantle);
        armor.setStoredEnergy(mantle,1);
        float last=hit(p);
        check(last>0 && last<bare && armor.getStoredEnergy(mantle)==0 && !mantle.isEmpty(),"Last paid armor hit: "+bare+" / "+last+" / "+armor.getStoredEnergy(mantle));
        mantle.enchant(world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION),4);
        check(hit(p)==bare,"Empty armor or its enchantment still protected the wearer");
        var spare=new ItemStack(Hexagens.BATTERY);Hexagens.BATTERY.setStoredEnergy(spare,InfinityBattery.CAPACITY);
        p.getInventory().setItem(8,spare);
        check(hit(p)<bare && Hexagens.BATTERY.getStoredEnergy(spare)==InfinityBattery.CAPACITY-1,
                "Ready reserve did not power the empty mantle");
        p.getInventory().setItem(8,ItemStack.EMPTY);
        check(hit(p)==bare,"Removed battery still protected the wearer");
        armor.setStoredEnergy(mantle,10);
        check(hit(p)<bare && armor.getStoredEnergy(mantle)==9,"Recharging did not restore protection");
        empty(p);p.setHealth(p.getMaxHealth());

        var site=bench.east(2);world.setBlockAndUpdate(site,Blocks.DIAMOND_ORE.defaultBlockState());
        for(String id:TOOLS){
            var stack=tool(id);p.setItemInHand(InteractionHand.MAIN_HAND,stack);
            check(!p.gameMode.destroyBlock(site) && world.getBlockState(site).is(Blocks.DIAMOND_ORE)
                    && stack.getDestroySpeed(world.getBlockState(site))==0,"Flat tool broke ore: "+id);
        }
        var soil=bench.south(2);world.setBlockAndUpdate(soil,Blocks.DIRT.defaultBlockState());
        var hoe=tool("infinity_hoe");p.setItemInHand(InteractionHand.MAIN_HAND,hoe);
        var top=new BlockHitResult(Vec3.atCenterOf(soil),Direction.UP,soil,false);
        check(!hoe.useOn(new net.minecraft.world.item.context.UseOnContext(p,InteractionHand.MAIN_HAND,top)).consumesAction()
                && world.getBlockState(soil).is(Blocks.DIRT),"Flat hoe transformed dirt");
        var bow=tool("infinity_bow");var arrows=new ItemStack(Items.ARROW,4);
        p.setItemInHand(InteractionHand.MAIN_HAND,bow);p.getInventory().setItem(6,arrows);
        check(!bow.use(world,p,InteractionHand.MAIN_HAND).consumesAction()
                && !bow.getItem().releaseUsing(bow,world,p,bow.getUseDuration(p)-20) && arrows.getCount()==4,"Flat bow spent ammunition");
        var power=(EnergyGear)bow.getItem();power.setStoredEnergy(bow,1);
        check(bow.use(world,p,InteractionHand.MAIN_HAND).consumesAction(),"Charged bow did not draw");
        power.setStoredEnergy(bow,0);
        check(!bow.getItem().releaseUsing(bow,world,p,bow.getUseDuration(p)-20) && arrows.getCount()==4 && !bow.isEmpty(),"Bow emptied while drawing spent an arrow");
        p.stopUsingItem();

        var dummy=(net.minecraft.world.entity.Mob)BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("husk"))
                .create(world,net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        dummy.setNoAi(true);dummy.snapTo(p.position().add(2,0,0));world.addFreshEntity(dummy);
        for(String id:TOOLS){p.setItemInHand(InteractionHand.MAIN_HAND,tool(id));p.attack(dummy);}
        check(dummy.getHealth()==dummy.getMaxHealth(),"Flat weapon damaged its target");
        var blade=tool("infinity_sword");var bladePower=(EnergyGear)blade.getItem();
        p.setItemInHand(InteractionHand.MAIN_HAND,blade);bladePower.setStoredEnergy(blade,1);p.attack(dummy);
        check(dummy.getHealth()<dummy.getMaxHealth() && bladePower.getStoredEnergy(blade)==0 && !blade.isEmpty(),"Last powered sword strike");
        dummy.discard();

        var pick=tool("infinity_pickaxe");p.setItemInHand(InteractionHand.MAIN_HAND,pick);
        var rack=bench.east(3);world.setBlockAndUpdate(rack,Hexagens.RACK.defaultBlockState());
        var buffer=EnergyStorage.SIDED.find(world,rack,Direction.NORTH);
        try(var tx=Transaction.openOuter()){buffer.insert(1,tx);tx.commit();}
        UseBlockCallback.EVENT.invoker().interact(p,world,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(rack),Direction.UP,rack,false));
        check(((EnergyGear)pick.getItem()).getStoredEnergy(pick)==1 && p.gameMode.destroyBlock(site)
                && ((EnergyGear)pick.getItem()).getStoredEnergy(pick)==0 && !pick.isEmpty(),"Recharge/last powered cut");
        empty(p);
        for(int i=0;i<TOOLS.size();i++){
            var stack=tool(TOOLS.get(i));((EnergyGear)stack.getItem()).setStoredEnergy(stack,HAND_CHARGE[i]);
            p.getInventory().setItem(i,stack);p.getInventory().setItem(9+i,stack.copy());
        }
        var previews=List.of(pick,new ItemStack(Hexagens.SUIT.get(EquipmentSlot.CHEST)),new ItemStack(Hexagens.BATTERY));
        for(int row=0;row<previews.size();row++){
            for(int step=0;step<3;step++){
                var sample=previews.get(row).copy();
                var cell=(InfinityPower)sample.getItem();
                cell.setStoredEnergy(sample,cell.getEnergyCapacity(sample)*step/2);
                p.getInventory().setItem(PREVIEW_SLOTS[row]+step,sample);
            }
        }
        for(int i=0;i<SLOTS.size();i++){
            var slot=SLOTS.get(i);var stack=new ItemStack(Hexagens.SUIT.get(slot));((HexArmor)stack.getItem()).setStoredEnergy(stack,ARMOR_CHARGE[i]);
            p.setItemSlot(slot,stack);
        }
        p.inventoryMenu.broadcastChanges();
        System.out.println("AFTERHOURS_ENERGY_WEAR_OK 11 rechargeable items; legacy wear, reserve armor, last cut, empty weapons and 13-pixel bars");
    }
}
