package net.kyaulabs.hexagens;

import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

import static net.kyaulabs.hexagens.SessionProbe.check;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Each trial starts with an empty socket and uses the survival workbench's two normal operations. */
final class HexTrial {
    final ServerPlayer player;
    final BlockPos bench;
    final Hex hex;
    private Mob target;

    HexTrial(ServerPlayer player, BlockPos bench, Hex hex) {
        this.player=player;
        this.bench=bench;
        this.hex=hex;
        player.removeAllEffects();
        player.getInventory().clearContent();
        for (var slot : Hexagens.SUIT.keySet()) player.setItemSlot(slot, ItemStack.EMPTY);
        var armor = new ItemStack(Hexagens.SUIT.get(hex.slot));
        player.setItemSlot(hex.slot,armor);
        HexSuit.put(armor,"charge",5000);
        var world=player.level();
        var hit = new BlockHitResult(Vec3.atCenterOf(bench),Direction.UP,bench,false);
        world.getBlockState(bench).useWithoutItem(world,player,hit);
        check(player.containerMenu instanceof HexBenchMenu, "Workbench did not open for "+hex);
        for (var ingredient : HexBenchMenu.materials(hex).entrySet())
            player.addItem(new ItemStack(ingredient.getKey(),ingredient.getValue()));
        player.containerMenu.clicked(hex.ordinal(),0,ContainerInput.PICKUP,player);
        check(player.getInventory().getNonEquipmentItems().stream().anyMatch(s->s.is(Hexagens.MODULES.get(hex))),"Cannot craft "+hex);
        player.containerMenu.clicked(hex.ordinal(),1,ContainerInput.PICKUP,player);
        check(HexSuit.get(armor,"installed")==hex.bit() && !HexSuit.enabled(player,hex),"Cannot fit "+hex);
        player.closeContainer();
        if (hex==Hex.THREAT || hex==Hex.REPULSOR) {
            target=(Mob)net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                    .getValue(net.minecraft.resources.Identifier.withDefaultNamespace("husk")).create(world,EntitySpawnReason.COMMAND);
            target.snapTo(player.position().add(2,0,0)); target.setNoAi(true); target.setPersistenceRequired();
            target.setCustomName(net.minecraft.network.chat.Component.literal("HexTestTarget"));
            world.addFreshEntity(target);
        }
    }

    void exercise() {
        var p=player;
        var world=p.level();
        var armor=HexSuit.piece(p,hex.slot);
        check(HexSuit.powered(p,hex),"No power after remote toggle for "+hex);
        // Measure one activation apart from ordinary tick billing and previous effects.
        p.removeAllEffects();
        int before=HexSuit.charge(p), tick=p.tickCount, cost=hex.energy;
        try {
            switch (hex) {
                case THREAT -> {
                    HexAbilities.pulse(p);
                    check(HexSuit.paidInterval(p,hex) && !target.isCurrentlyGlowing(),"Visor marked a shared entity");
                }
                case LOWLIGHT -> { HexAbilities.pulse(p); check(p.hasEffect(MobEffects.NIGHT_VISION),"Night vision"); }
                case AEGIS -> { HexAbilities.pulse(p); check(p.getEffect(MobEffects.RESISTANCE).getAmplifier()==0,"Resistance I"); }
                case IMPULSE -> { HexAbilities.pulse(p); check(p.getEffect(MobEffects.JUMP_BOOST).getAmplifier()==1,"Jump II"); }
                case CRUISE -> {
                    p.setSprinting(false); HexAbilities.pulse(p);
                    check(!p.hasEffect(MobEffects.SPEED) && HexSuit.charge(p)==before,"Cruise while walking");
                    p.setSprinting(true); HexAbilities.pulse(p);
                    check(p.getEffect(MobEffects.SPEED).getAmplifier()==2,"Sprint speed III");
                }
                case HAULER -> {
                    for(int i=0;i<11;i++) p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE));
                    HexAbilities.pulse(p);
                    check(!p.hasEffect(MobEffects.SPEED) && HexSuit.charge(p)==before,"Hauler below threshold");
                    p.getInventory().setItem(11,new ItemStack(Items.COBBLESTONE)); HexAbilities.pulse(p);
                    check(p.getEffect(MobEffects.SPEED).getAmplifier()==0,"Hauler at twelve slots");
                }
                case BRAKE -> {
                    p.setOnGround(false); p.setKnownMovement(new Vec3(0,-1,0)); HexAbilities.pulse(p);
                    check(p.hasEffect(MobEffects.SLOW_FALLING),"Fall brake");
                }
                case ANCHOR -> {
                    p.setOnGround(false); p.setKnownMovement(new Vec3(.2,-1,.1));
                    p.setDeltaMovement(.2,-1,.1); p.fallDistance=8; p.setShiftKeyDown(true); HexAbilities.pulse(p);
                    check(p.getDeltaMovement().lengthSqr()==0 && p.fallDistance==0,"Midair anchor");
                }
                case BRACE -> {
                    p.setShiftKeyDown(true); HexAbilities.pulse(p);
                    check(p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)>=1,"Crouching brace");
                    p.setShiftKeyDown(false); HexAbilities.pulse(p);
                    check(p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)<1,"Brace stuck after standing");
                }
                case QUIET_STEP -> {
                    // One remaining E must never buy an unlimited vibration suppressor.
                    net.minecraft.world.item.component.CustomData.update(DataComponents.CUSTOM_DATA,armor,t->t.remove("quiet_step_until"));
                    HexSuit.put(armor,"charge",1); HexAbilities.pulse(p);
                    check(!p.dampensVibrations() && HexSuit.charge(p)==1,"Unpaid Quiet Step");
                    HexSuit.put(armor,"charge",2); HexAbilities.pulse(p);
                    check(p.dampensVibrations() && HexSuit.charge(p)==0,"Last paid Quiet Step interval");
                    before=2;
                }
                case ASSAY, TETHER -> {
                    var block=p.blockPosition().south(3).above();
                    world.setBlockAndUpdate(block,Blocks.LAPIS_BLOCK.defaultBlockState());
                    p.lookAt(Anchor.EYES,Vec3.atCenterOf(block));
                    if (hex==Hex.ASSAY) {
                        p.tickCount=60; p.setShiftKeyDown(true); HexAbilities.pulse(p);
                    } else {
                        p.setDeltaMovement(Vec3.ZERO); HexAbilities.trigger(p,false);
                        check(p.getDeltaMovement().z>1 && p.getDeltaMovement().length()>1.29,"Tether direction");
                    }
                }
                case SURVEYOR -> {
                    var far=world.getServer().getLevel(Hexagens.VOID);
                    p.teleportTo(far,bench.getX()+.5,110,bench.getZ()+.5,java.util.Set.of(),0,0,true);
                    p.tickCount=60; p.setShiftKeyDown(true); HexAbilities.pulse(p);
                }
                case REPULSOR -> {
                    target.setDeltaMovement(Vec3.ZERO); HexAbilities.trigger(p,false);
                    check(target.getDeltaMovement().dot(target.position().subtract(p.position()))>0 && target.getDeltaMovement().y>.1,"Repulsor push");
                }
                case RECALL -> {
                    var rack=bench.east(3); world.setBlockAndUpdate(rack,Hexagens.RACK.defaultBlockState());
                    p.setShiftKeyDown(true); HexSuit.service(p,MAIN_HAND,rack); p.setShiftKeyDown(false);
                    check(HexSuit.reserve(p)==600,"Recall reserve");
                    HexSuit.put(armor,"charge",600); before=600;
                    check(!HexSuit.spend(p,1,false),"Ordinary draw used recall reserve");
                    HexAbilities.trigger(p,true);
                    check(p.blockPosition().equals(rack.above()),"Bound rack destination");
                }
                case BORE -> {
                    p.teleportTo(world,bench.getX()+4.5,bench.getY(),bench.getZ()-1.5,java.util.Set.of(),0,0,true);
                    var center=p.blockPosition().south(2).above();
                    for(int x=-1;x<=1;x++) for(int y=-1;y<=1;y++)
                        world.setBlockAndUpdate(center.offset(x,y,0),Blocks.DEEPSLATE.defaultBlockState());
                    p.setItemInHand(MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
                    p.lookAt(Anchor.EYES,Vec3.atCenterOf(center));
                    check(p.gameMode.destroyBlock(center),"Could not mine center");
                    for(int x=-1;x<=1;x++) for(int y=-1;y<=1;y++)
                        check(world.isEmptyBlock(center.offset(x,y,0)),"Bore left a matching neighbor");
                    cost*=8;
                }
                case VECTOR -> {
                    p.tickCount=20; p.getAbilities().flying=false; HexSuit.tick(p);
                    check(p.getAbilities().mayfly && before-HexSuit.charge(p)==Hex.FLIGHT_STANDBY,"Vector standby");
                    before=HexSuit.charge(p); p.getAbilities().flying=true; HexSuit.tick(p);
                    check(p.getAbilities().flying,"Vector sustained flight");
                }
            }
            if(java.util.EnumSet.of(Hex.BRACE,Hex.VECTOR,Hex.BRAKE,Hex.BORE,Hex.TETHER,Hex.SURVEYOR,Hex.ASSAY,Hex.IMPULSE).contains(hex)) {
                var cue=HexSuit.data(armor).getCompoundOrEmpty(HexVisuals.KEY);
                check(HexVisuals.active(cue,hex,p.getId(),p.level().getGameTime()),"Missing paid visual for "+hex);
                if(hex==Hex.SURVEYOR || hex==Hex.TETHER)
                    check(cue.contains(hex.key()+"_x") && cue.contains(hex.key()+"_z"),"Missing target for "+hex);
            }
            check(before-HexSuit.charge(p)==cost,hex+" expected "+cost+" E, drew "+(before-HexSuit.charge(p)));
        } finally {
            p.tickCount=tick;
            p.setShiftKeyDown(false); p.setSprinting(false); p.setDeltaMovement(Vec3.ZERO);
        }
    }

    void finish() {
        check(!HexSuit.enabled(player,hex),"Server failed to disable "+hex);
        if (hex==Hex.VECTOR) {
            HexSuit.tick(player);
            check(!player.getAbilities().mayfly && !player.getAbilities().flying,"Flight survived disabling Vector");
        }
        if (hex==Hex.QUIET_STEP) check(!player.dampensVibrations(),"Quiet Step survived disabling");
        if (target!=null) target.discard();
        System.out.println("AFTERHOURS_HEX_EFFECT_OK "+hex);
    }
}
